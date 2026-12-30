package com.miscalebridge.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.miscalebridge.app.backup.Backup
import com.miscalebridge.app.backup.BackupSession
import com.miscalebridge.app.ble.S400Measurement
import com.miscalebridge.app.ble.ScaleScanner
import com.miscalebridge.app.ble.ScanController
import com.miscalebridge.app.ble.weighInKey
import com.miscalebridge.app.compose.DerivedComposition
import com.miscalebridge.app.compose.computeDerived
import com.miscalebridge.app.db.AppDatabase
import com.miscalebridge.app.health.AutoWriteGate
import com.miscalebridge.app.health.HealthConnectImporter
import com.miscalebridge.app.health.HealthConnectWriter
import com.miscalebridge.app.history.MeasurementHistory
import com.miscalebridge.app.history.WeighInDeletion
import com.miscalebridge.app.profile.ProfileStore
import com.miscalebridge.app.profile.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

private val Context.dataStore by preferencesDataStore(name = "miscale_bridge")

class MiScaleApp : Application() {
    lateinit var profileStore: ProfileStore
        private set
    lateinit var scanController: ScanController
        private set
    private lateinit var healthWriter: HealthConnectWriter
    lateinit var history: MeasurementHistory
        private set
    lateinit var hcImporter: HealthConnectImporter
        private set
    lateinit var backupSession: BackupSession
        private set
    lateinit var deletion: WeighInDeletion
        private set

    private val _latestDerived =
        MutableStateFlow<Pair<S400Measurement, DerivedComposition>?>(null)
    /** Read derived metrics here, as [computeDerived] is expensive and logs; an edit of the profile recomputes them
     *  only when it changes the profile id. */
    val latestDerived: StateFlow<Pair<S400Measurement, DerivedComposition>?> = _latestDerived

    /** Hold it to store a scale reading or a Health Connect import, or to write to Health Connect: a deletion holds
     *  it too, and work that ran alongside one could bring the weigh-in back. */
    private val weighInLock = Mutex()

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        profileStore = ProfileStore(dataStore)
        healthWriter = HealthConnectWriter(this)
        val database = AppDatabase.build(this)
        val dao = database.weighInDao()
        history = MeasurementHistory(dao, appScope)
        hcImporter = HealthConnectImporter(this, profileStore, dao, weighInLock)
        backupSession = BackupSession(
            appScope,
            Backup(contentResolver, database, profileStore, healthWriter),
            profileStore,
        )

        scanController = ScanController(this, ScaleScanner(this), profileStore.config)
        appScope.launch(Dispatchers.Main) { scanController.run() }
        deletion = WeighInDeletion(appScope, weighInLock, dao, healthWriter, packageName) { weighIn ->
            withContext(Dispatchers.Main) { scanController.weighInDeleted(weighIn) }
        }

        appScope.launch {
            val autoWriteGate = AutoWriteGate()
            combine(
                scanController.weighIns,
                profileStore.config,
                profileStore.autoWrite,
            ) { weighIns, p, auto -> Triple(weighIns.reading, p, auto) }
                .distinctUntilChangedBy { (m, p, _) ->
                    // Auto-write is left out: saving the reading already on screen needs the user's confirmation.
                    m?.readingKey() to p?.profileId
                }
                .collect { (m, p, auto) ->
                    if (m == null || p == null) {
                        _latestDerived.value = null
                        return@collect
                    }
                    val isNewReading = _latestDerived.value?.first?.readingKey() != m.readingKey()
                    val derived = computeDerived(m, p)
                    _latestDerived.value = m to derived
                    // A profile change alone must not write the reading on screen again.
                    if (!isNewReading) return@collect
                    unlessDeleted(m.weighInKey) {
                        val written = if (autoWriteGate.allows(m, auto)) {
                            healthWriter.write(m, p).getOrDefault(0)
                        } else 0
                        history.add(
                            MeasurementHistory.Entry(
                                measurement = m,
                                derived = derived,
                                writtenRecordCount = written,
                                dataOriginPackageName = packageName,
                            )
                        )
                    }
                }
        }
    }

    /** A rotation would cancel a write started from the screen, and a cancelled write may still have reached
     *  Health Connect. */
    fun saveToHealthConnect(m: S400Measurement, profile: UserProfile) {
        appScope.launch {
            unlessDeleted(m.weighInKey) {
                // The second impedance can arrive while the user decides, and healthWriter writes a weigh-in only once.
                val newest = scanController.weighIns.value.reading?.takeIf { it.weighInKey == m.weighInKey } ?: m
                val written = healthWriter.write(newest, profile).getOrDefault(0)
                if (written > 0) history.markWritten(newest, written)
            }
        }
    }

    private suspend fun unlessDeleted(weighIn: Pair<Int, Instant>, block: suspend () -> Unit) = weighInLock.withLock {
        if (!scanController.weighIns.value.isDeleted(weighIn)) block()
    }
}

private fun S400Measurement.readingKey(): List<Any?> =
    listOf(weightKg, timestamp, impedanceOhm, impedanceLowOhm)
