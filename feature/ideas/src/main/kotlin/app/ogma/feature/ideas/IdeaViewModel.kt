package app.ogma.feature.ideas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ogma.core.audio.AudioStore
import app.ogma.core.audio.MelodyNote
import app.ogma.core.audio.MelodyStudio
import app.ogma.core.audio.NotePlayer
import app.ogma.core.audio.Playback
import app.ogma.core.audio.Sound
import app.ogma.core.data.ApplicationScope
import app.ogma.core.data.IdeaRepository
import app.ogma.core.model.Idea
import app.ogma.core.model.MelodySettings
import app.ogma.core.model.Note
import app.ogma.core.transcription.Transcriptions
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val studio: MelodyStudio,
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

    /** The note whose instruments are being made ready to play. */
    val preparing = MutableStateFlow<Long?>(null)
    private var performing: Job? = null

    fun togglePlay(note: Note): Boolean = player.toggle(note.voice() ?: return false)
    fun playFrom(note: Note, progress: Float): Boolean = player.playFrom(progress, note.voice() ?: return false)

    private fun Note.voice(): Sound? {
        performing?.cancel()
        return audioFile?.let { Sound(id, audio.file(it), levels) }
    }

    /** Plays the melody on harp and string, from [progress] if given. Otherwise it pauses or goes on. */
    fun playHarp(note: Note, progress: Float?, onFailed: () -> Unit) {
        val now = player.state.value
        if (progress == null && now?.noteId == note.id && now.harp && now.playing) player.pause() else perform(note, progress, onFailed)
    }

    private fun perform(note: Note, progress: Float?, onFailed: () -> Unit) {
        val recording = note.audioFile ?: return onFailed()
        val settings = note.melody ?: return onFailed()
        performing?.cancel()
        val stops = player.stops
        performing = viewModelScope.launch {
            preparing.value = note.id
            try {
                val sound = Sound(note.id, studio.performance(recording, settings), note.levels, harp = true, lengthMs = note.durationMs)
                // A recording may have started meanwhile, and nothing should play into it.
                if (player.stops != stops) return@launch
                if (!(if (progress == null) player.keepPlaying(sound) else player.playFrom(progress, sound))) onFailed()
            } catch (_: IOException) {
                onFailed()
            } finally {
                // A newer one may be under way already.
                if (performing == coroutineContext[Job]) preparing.value = null
            }
        }
    }

    /** Empty when there is nothing to find, or the recording can't be used. */
    suspend fun notes(note: Note, settings: MelodySettings): List<MelodyNote> = try {
        note.audioFile?.let { studio.notes(it, settings) }.orEmpty()
    } catch (_: IOException) {
        emptyList()
    }

    /** Heard at once if the melody is playing. */
    fun tune(note: Note, settings: MelodySettings) {
        appScope.launch { repository.setMelody(note.id, settings) }
        val now = player.state.value
        if (now?.noteId == note.id && now.harp && now.playing) perform(note.copy(melody = settings), null) {}
    }

    fun setMelody(note: Note, melody: Boolean) {
        performing?.cancel()
        if (player.state.value?.noteId == note.id) player.stop()
        appScope.launch { repository.setMelody(note.id, if (melody) MelodySettings() else null) }
    }

    /** Makes a file of the melody, to give away. */
    fun export(note: Note, midi: Boolean, onReady: (File?) -> Unit) {
        val recording = note.audioFile ?: return onReady(null)
        val settings = note.melody ?: return onReady(null)
        viewModelScope.launch {
            onReady(
                try {
                    if (midi) studio.midi(recording, settings) else studio.performance(recording, settings)
                } catch (_: IOException) {
                    null
                },
            )
        }
    }

    /** [text] is what the field shows now, which may be newer than what is stored. */
    fun delete(note: Note, text: String, onDeleted: (Undoable) -> Unit) {
        performing?.cancel()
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
