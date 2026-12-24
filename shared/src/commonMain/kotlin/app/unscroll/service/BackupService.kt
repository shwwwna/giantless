package app.unscroll.service

import app.unscroll.data.BackupException
import app.unscroll.data.ExportBundle
import app.unscroll.data.Repository
import app.unscroll.data.parseBackup
import app.unscroll.platform.PlatformBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface RestoreState {
    data object Idle : RestoreState
    /** A file was chosen and read. Nothing has changed yet. */
    data class Ready(val backup: ExportBundle) : RestoreState
    data class Failed(val message: String) : RestoreState
    data object Done : RestoreState
}

/** Restoring an export: choose a file, confirm, replace. Lives outside the screen, which Android may recreate meanwhile. */
class BackupService(
    private val repo: Repository,
    private val platform: PlatformBridge,
    private val blocker: Blocker,
    private val evaluation: EvaluationService,
) {
    private val _state = MutableStateFlow<RestoreState>(RestoreState.Idle)
    val state: StateFlow<RestoreState> = _state.asStateFlow()

    suspend fun choose() = reportingErrors("Couldn't read that file.") {
        val text = platform.pickTextFile() ?: return@reportingErrors
        _state.value = RestoreState.Ready(parseBackup(text))
    }

    suspend fun confirm() = reportingErrors("The export couldn't be restored. Nothing was changed.") {
        val backup = (_state.value as? RestoreState.Ready)?.backup ?: return@reportingErrors
        // Strict mode may have started while the file was being chosen.
        if (blocker.strictActive()) throw BackupException("Strict mode is on. Restore after it ends.")
        repo.restore(backup)
        _state.value = RestoreState.Done
        // Days since the export are scored from Android's own history, as far back as it goes.
        runCatching { evaluation.catchUp() }
    }

    fun dismiss() {
        _state.value = RestoreState.Idle
    }

    private suspend fun reportingErrors(fallback: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupException) {
            _state.value = RestoreState.Failed(e.message)
        } catch (_: Exception) {
            _state.value = RestoreState.Failed(fallback)
        }
    }
}
