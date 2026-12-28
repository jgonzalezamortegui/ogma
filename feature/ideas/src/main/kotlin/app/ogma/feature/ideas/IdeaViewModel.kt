package app.ogma.feature.ideas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ogma.core.audio.AudioStore
import app.ogma.core.audio.NotePlayer
import app.ogma.core.audio.Playback
import app.ogma.core.data.ApplicationScope
import app.ogma.core.data.IdeaRepository
import app.ogma.core.model.Idea
import app.ogma.core.model.Note
import app.ogma.core.transcription.Transcriptions
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Something deleted that can still come back. Exactly one of [undo] and [expire] should be called. */
class Undoable(val undo: () -> Unit, val expire: () -> Unit = {})

/** A null [idea] is the Inbox. */
data class IdeaUiState(val idea: Idea?, val notes: List<Note>, val inboxColor: Int? = null)

/** Edits run in the application scope, so leaving the screen never loses the last words typed. */
@HiltViewModel(assistedFactory = IdeaViewModel.Factory::class)
class IdeaViewModel @AssistedInject constructor(
    @Assisted private val ideaId: Long?,
    private val repository: IdeaRepository,
    private val player: NotePlayer,
    private val transcriptions: Transcriptions,
    private val audio: AudioStore,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    @AssistedFactory
    fun interface Factory { fun create(ideaId: Long?): IdeaViewModel }

    /** Null until loaded. */
    val state: StateFlow<IdeaUiState?> = combine(
        ideaId?.let(repository::observeIdea) ?: flowOf(null),
        repository.observeNotes(ideaId),
        if (ideaId == null) repository.observeInboxColor() else flowOf(null),
        ::IdeaUiState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val playback: StateFlow<Playback?> = player.state
    val model = transcriptions.modelState

    fun download() = transcriptions.download()
    fun retry(noteId: Long) = transcriptions.retry(noteId)

    fun rename(title: String) { ideaId?.let { appScope.launch { repository.renameIdea(it, title) } } }
    fun setColor(index: Int?) {
        appScope.launch { if (ideaId == null) repository.setInboxColor(index) else if (index != null) repository.setColor(ideaId, index) }
    }
    fun setPinned(pinned: Boolean) { ideaId?.let { appScope.launch { repository.setPinned(it, pinned) } } }

    /** Null when there is no recording, or it has gone missing. */
    fun recording(note: Note): File? = note.audioFile?.let(audio::file)?.takeIf { it.exists() }

    fun setText(noteId: Long, text: String) { appScope.launch { repository.setText(noteId, text) } }

    fun write(onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(repository.addTypedNote(ideaId)) }
    }

    fun togglePlay(note: Note): Boolean = player.toggle(note.id, note.audioFile ?: return false, note.levels)
    fun playFrom(note: Note, progress: Float): Boolean =
        player.playFrom(progress, note.id, note.audioFile ?: return false, note.levels)

    /** [text] is what the field shows now, which may be newer than what is stored. */
    fun delete(note: Note, text: String, onDeleted: (Undoable) -> Unit) {
        if (player.state.value?.noteId == note.id) player.stop()
        viewModelScope.launch {
            repository.setText(note.id, text)
            val deleted = repository.deleteNote(note.id) ?: return@launch
            onDeleted(
                Undoable(
                    undo = { appScope.launch { repository.restore(deleted) } },
                    expire = { repository.purge(deleted) },
                ),
            )
        }
    }

    fun deleteIdea(onDeleted: (Undoable) -> Unit) {
        val id = ideaId ?: return
        viewModelScope.launch {
            val deleted = repository.deleteIdea(id) ?: return@launch
            onDeleted(Undoable(undo = { appScope.launch { repository.restore(deleted) } }))
        }
    }

    override fun onCleared() {
        player.stop()
        appScope.launch { repository.dropBlanks() }
    }
}
