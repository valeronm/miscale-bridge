package com.miscalebridge.app.backup

import android.net.Uri
import com.miscalebridge.app.profile.ProfileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ImportFailure { NEWER, DAMAGED, NOT_OURS, UNREADABLE, NOT_SAVED }

sealed interface BackupState {
    data object Idle : BackupState
    data object Working : BackupState
    data class Exported(val result: ExportResult) : BackupState
    data class AskAboutSettings(val content: BackupContent) : BackupState
    data class Imported(val restored: Restored) : BackupState
    data class ImportFailed(val failure: ImportFailure) : BackupState
}

/** Outlives the Settings screen, so that a rotation or a change of tab doesn't cut an import short. */
class BackupSession(
    private val scope: CoroutineScope,
    private val backup: Backup,
    private val profileStore: ProfileStore,
) {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state

    fun export(uri: Uri) = work { BackupState.Exported(backup.export(uri)) }

    fun import(uri: Uri) = work {
        when (val read = backup.open(uri)) {
            is BackupRead.Restorable -> when (backup.settingsStep(read.content)) {
                SettingsStep.ASK -> BackupState.AskAboutSettings(read.content)
                SettingsStep.RESTORE -> restore(read.content, withSettings = true)
                SettingsStep.KEEP -> restore(read.content, withSettings = false)
                null -> BackupState.ImportFailed(ImportFailure.NOT_SAVED)
            }
            BackupRead.Newer -> BackupState.ImportFailed(ImportFailure.NEWER)
            BackupRead.Damaged -> BackupState.ImportFailed(ImportFailure.DAMAGED)
            BackupRead.NotOurs -> BackupState.ImportFailed(ImportFailure.NOT_OURS)
            null -> BackupState.ImportFailed(ImportFailure.UNREADABLE)
        }
    }

    fun answer(withSettings: Boolean) {
        val asking = _state.value as? BackupState.AskAboutSettings ?: return
        work { restore(asking.content, withSettings) }
    }

    fun cancelImport() {
        _state.value = BackupState.Idle
    }

    fun resultSeen() = _state.update {
        when (it) {
            is BackupState.Exported, is BackupState.Imported, is BackupState.ImportFailed -> BackupState.Idle
            BackupState.Idle, BackupState.Working, is BackupState.AskAboutSettings -> it
        }
    }

    fun permissionRequested() = setAutoWriteStep(AutoWriteStep.NONE)

    fun permissionAnswered(granted: Boolean) {
        if (granted) scope.launch { profileStore.setAutoWrite(true) }
        else setAutoWriteStep(AutoWriteStep.STAYS_OFF)
    }

    private fun setAutoWriteStep(step: AutoWriteStep) = _state.update {
        if (it is BackupState.Imported) BackupState.Imported(it.restored.copy(autoWrite = step)) else it
    }

    private suspend fun restore(content: BackupContent, withSettings: Boolean): BackupState =
        backup.restore(content, withSettings)?.let(BackupState::Imported)
            ?: BackupState.ImportFailed(ImportFailure.NOT_SAVED)

    private fun work(block: suspend () -> BackupState) {
        _state.value = BackupState.Working
        scope.launch { _state.value = block() }
    }
}
