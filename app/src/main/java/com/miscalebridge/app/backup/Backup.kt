package com.miscalebridge.app.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.room.withTransaction
import com.miscalebridge.app.db.AppDatabase
import com.miscalebridge.app.health.HealthConnectWriter
import com.miscalebridge.app.profile.ProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** [UNCHECKED]: a cloud folder can take a file and not yet give it back, so the file is kept. */
enum class ExportResult { WRITTEN, UNCHECKED, FAILED }

data class Restored(val weighIns: WeighInPlan, val withSettings: Boolean, val autoWrite: AutoWriteStep)

/** Exceptions are logged by class alone: their messages can quote the file, and the file holds the bindkey. */
class Backup(
    private val resolver: ContentResolver,
    private val database: AppDatabase,
    private val profileStore: ProfileStore,
    private val healthWriter: HealthConnectWriter,
) {
    suspend fun export(uri: Uri): ExportResult = withContext(Dispatchers.IO) {
        val bytes = attempt("export") {
            BackupFile.write(BackupContent(storedSettings(), database.weighInDao().getAll())).also { write(uri, it) }
        } ?: return@withContext ExportResult.FAILED
        val readBack = attempt("read-back") { read(uri) }
        if (readBack.contentEquals(bytes)) ExportResult.WRITTEN else ExportResult.UNCHECKED
    }

    private fun write(uri: Uri, bytes: ByteArray) {
        // "wt" also shortens an existing file that was longer.
        val out = resolver.openOutputStream(uri, "wt") ?: throw IOException()
        try {
            out.use { it.write(bytes) }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            throw e
        }
    }

    /** Null when the file can't be read. */
    suspend fun open(uri: Uri): BackupRead? = withContext(Dispatchers.IO) {
        attempt("open") { read(uri)?.let(BackupFile::read) ?: BackupRead.NotOurs }
    }

    /** Null when the stored settings can't be read. */
    suspend fun settingsStep(content: BackupContent): SettingsStep? =
        attempt("settings check") { settingsStep(storedSettings(), content.settings) }

    /** Null when nothing was restored. */
    suspend fun restore(content: BackupContent, withSettings: Boolean): Restored? =
        withContext(Dispatchers.IO) {
            attempt("restore") {
                val settings = content.settings.takeIf { withSettings }
                val step = autoWriteStep(
                    wanted = settings?.autoWrite == true,
                    available = attempt("availability check") { healthWriter.availability() } ==
                        HealthConnectClient.SDK_AVAILABLE,
                    permitted = attempt("permission check") { healthWriter.canWrite() } == true,
                )
                val dao = database.weighInDao()
                var undoSettings: (suspend () -> Unit)? = null
                val plan = try {
                    database.withTransaction {
                        val plan = planWeighIns(stored = dao.getAll(), backup = content.weighIns)
                        dao.upsertAll(plan.added + plan.replaced)
                        // A failed save has to roll the weigh-ins back.
                        undoSettings = settings?.let { profileStore.save(it.profile, autoWrite = step == AutoWriteStep.ON) }
                        plan
                    }
                } catch (e: Exception) {
                    // The transaction can still fail on its commit, after the settings were saved.
                    undoSettings?.invoke()
                    throw e
                }
                Restored(plan, withSettings = settings != null, step)
            }
        }

    private suspend fun storedSettings(): BackupSettings? =
        profileStore.config.first()?.let { BackupSettings(it, profileStore.autoWrite.first()) }

    /** Null above [MAX_BYTES]: the user can pick any file, and a large one would exhaust the memory. */
    private fun read(uri: Uri): ByteArray? =
        (resolver.openInputStream(uri) ?: throw IOException()).use { it.readUpTo(MAX_BYTES) }

    private fun InputStream.readUpTo(limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = read(buffer)
            if (count < 0) return out.toByteArray()
            if (out.size() + count > limit) return null
            out.write(buffer, 0, count)
        }
    }

    /** A document provider can throw any unchecked exception. */
    private inline fun <T> attempt(what: String, block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "$what failed: ${e.javaClass.simpleName}")
        null
    }

    private companion object {
        const val TAG = "Backup"
        const val MAX_BYTES = 32 * 1024 * 1024
    }
}
