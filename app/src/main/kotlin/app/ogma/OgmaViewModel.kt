package app.ogma

import androidx.lifecycle.ViewModel
import app.ogma.core.audio.NotePlayer
import app.ogma.core.data.ApplicationScope
import app.ogma.feature.ideas.Undoable
import app.ogma.feature.record.RecordingSession
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class OgmaViewModel @Inject constructor(
    val session: RecordingSession,
    val player: NotePlayer,
    val recordRequest: RecordRequest,
    @ApplicationScope private val scope: CoroutineScope,
) : ViewModel() {
    fun finish() { scope.launch { session.finish() } }

    fun discard(onDiscarded: (Undoable) -> Unit) {
        scope.launch {
            val discarded = session.discard() ?: return@launch
            val undoable = Undoable(
                undo = { scope.launch { session.restore(discarded) } },
                expire = { session.purge(discarded) },
            )
            withContext(Dispatchers.Main) { onDiscarded(undoable) }
        }
    }
}
