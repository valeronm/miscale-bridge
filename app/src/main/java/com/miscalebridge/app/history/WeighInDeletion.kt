package com.miscalebridge.app.history

import android.util.Log
import com.miscalebridge.app.db.WeighInDao
import com.miscalebridge.app.db.toEntry
import com.miscalebridge.app.health.HealthConnectWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

enum class DeletionFailure { NO_ACCESS, NOT_DELETED }

sealed interface DeletionState {
    data object Idle : DeletionState
    data object Working : DeletionState
    data class Failed(val time: Instant, val failure: DeletionFailure) : DeletionState
}

/** A rotation must not stop a deletion between Health Connect and the history. */
class WeighInDeletion(
    private val scope: CoroutineScope,
    private val weighInLock: Mutex,
    private val dao: WeighInDao,
    private val healthWriter: HealthConnectWriter,
    private val ownPackage: String,
    private val onDeleted: suspend (Pair<Int, Instant>) -> Unit,
) {
    private val _state = MutableStateFlow<DeletionState>(DeletionState.Idle)
    val state: StateFlow<DeletionState> = _state

    fun delete(weighIn: Pair<Int, Instant>) {
        if (!_state.compareAndSet(DeletionState.Idle, DeletionState.Working)) return
        scope.launch {
            val failure = try {
                weighInLock.withLock { deleteNow(weighIn) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "deletion failed", e)
                DeletionFailure.NOT_DELETED
            }
            _state.value = failure?.let { DeletionState.Failed(weighIn.second, it) } ?: DeletionState.Idle
        }
    }

    fun failureSeen() = _state.update { if (it is DeletionState.Failed) DeletionState.Idle else it }

    private suspend fun deleteNow(weighIn: Pair<Int, Instant>): DeletionFailure? {
        val (profileId, time) = weighIn
        // The row can have been marked as saved since the user opened it.
        val row = dao.findByKey(profileId, time.epochSecond) ?: return null
        when (deletionStep(row.toEntry().healthConnectCopy(ownPackage)) { healthWriter.canWrite() }) {
            DeletionStep.REFUSE -> return DeletionFailure.NO_ACCESS
            // A failure has to leave the row, which is what lets the user try again.
            DeletionStep.DELETE_BOTH -> healthWriter.delete(time)
            DeletionStep.DELETE_HERE -> Unit
        }
        dao.delete(profileId, time.epochSecond)
        onDeleted(weighIn)
        return null
    }

    private companion object { const val TAG = "WeighInDeletion" }
}
