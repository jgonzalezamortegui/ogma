package app.ogma.feature.ideas

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.annotation.StringRes
import app.ogma.core.data.ApplicationScope
import app.ogma.core.data.Backup
import app.ogma.core.data.NewerBackupException
import app.ogma.core.data.NotABackupException
import app.ogma.core.data.Restored
import app.ogma.core.model.Note
import app.ogma.core.model.formatDuration
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface BackupState {
    data object Idle : BackupState

    /** A null [progress] means there's no telling how long it takes. */
    data class Working(val progress: Float?) : BackupState
    data object Saved : BackupState
    data class Added(val restored: Restored) : BackupState
    data class Failed(@param:StringRes val reason: Int) : BackupState
}

/** One backup, restore or export at a time. It goes on when its screen is left. */
@Singleton
class Backups @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backup: Backup,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    fun save(to: Uri) = write(to) { out -> backup.write(out) { _state.value = BackupState.Working(it) } }

    fun saveWords(to: Uri) = write(to) { out ->
        val text = backup.markdown(
            name = { title ->
                when {
                    title == null -> context.getString(R.string.ideas_inbox)
                    else -> title.ifBlank { context.getString(R.string.ideas_unnamed) }
                }
            },
            untranscribed = context::describeRecording,
        )
        out.write(text.toByteArray())
    }

    fun restore(from: Uri) = work {
        val input = context.contentResolver.openInputStream(from) ?: throw IOException("Nothing to read")
        BackupState.Added(input.use { backup.restore(it, File(context.cacheDir, "restore")) })
    }

    private fun write(to: Uri, use: suspend (java.io.OutputStream) -> Unit) = work {
        try {
            val out = context.contentResolver.openOutputStream(to, "wt") ?: throw IOException("Nowhere to write")
            out.use { use(it) }
            BackupState.Saved
        } catch (e: Exception) {
            // Half a file would only be mistaken for a good one.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, to) }
            throw e
        }
    }

    private fun work(block: suspend () -> BackupState) {
        val before = _state.value
        if (before is BackupState.Working || !_state.compareAndSet(before, BackupState.Working(null))) return
        scope.launch {
            _state.value = try {
                block()
            } catch (_: NotABackupException) {
                BackupState.Failed(R.string.backup_foreign)
            } catch (_: NewerBackupException) {
                BackupState.Failed(R.string.backup_newer)
            } catch (e: IOException) {
                failed(e)
            } catch (e: SecurityException) {
                failed(e)
            }
        }
    }

    private fun failed(e: Exception): BackupState {
        Log.w("Ogma", "Backup work failed", e)
        return BackupState.Failed(R.string.backup_failed)
    }

    /** Old results shouldn't greet the next visit. */
    fun forget() { _state.value.let { if (it !is BackupState.Working) _state.compareAndSet(it, BackupState.Idle) } }
}

internal fun Context.describeRecording(note: Note) =
    getString(if (note.melody == null) R.string.ideas_recording else R.string.ideas_melody, formatDuration(note.durationMs))
