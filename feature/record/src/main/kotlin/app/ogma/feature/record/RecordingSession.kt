package app.ogma.feature.record

import app.ogma.core.audio.AudioStore
import app.ogma.core.audio.NotePlayer
import app.ogma.core.audio.Recorder
import app.ogma.core.audio.RecorderState
import app.ogma.core.audio.repairWav
import app.ogma.core.audio.summarizeWav
import app.ogma.core.data.ApplicationScope
import app.ogma.core.data.IdeaRepository
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A new recording in the Inbox that hasn't been given a place. [marks] is its ring, ready to unroll. */
data class SavedNote(val noteId: Long, val marks: List<Float>)

data class DiscardedRecording(val fileName: String, val ideaId: Long?, val marks: List<Float>)

enum class RecordingProblem { MicrophoneUnavailable, TooShort }

/** Quiets anything that is playing. An interface so tests need no Android player. */
fun interface Silencer { suspend fun silence() }

internal class PlayerSilencer @Inject constructor(private val player: NotePlayer) : Silencer {
    override suspend fun silence() = withContext(Dispatchers.Main.immediate) { player.stop() }
}

/**
 * One recording from start to saved note. Lives as long as the app, so the notification and the
 * screen drive the same session. A recording is always stored before anyone is asked about it.
 */
@Singleton
class RecordingSession @Inject constructor(
    private val recorder: Recorder,
    private val store: AudioStore,
    private val repository: IdeaRepository,
    private val silencer: Silencer,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private class Current(val file: File, val ideaId: Long?)

    val state: StateFlow<RecorderState> = recorder.state
    private val _saved = MutableStateFlow<SavedNote?>(null)
    val saved: StateFlow<SavedNote?> = _saved.asStateFlow()
    private val _problem = MutableStateFlow<RecordingProblem?>(null)
    val problem: StateFlow<RecordingProblem?> = _problem.asStateFlow()

    private val lock = Mutex()
    private var current: Current? = null
    private val recovery = scope.async(start = CoroutineStart.LAZY) { recover() }

    /** Rescues recordings cut off by a crash. Call once when the app starts. */
    fun wake() { recovery.start() }

    suspend fun start(ideaId: Long?) {
        recovery.await()
        lock.withLock {
            if (current != null) return
            silencer.silence()
            _saved.value = null
            val next = Current(store.create(), ideaId)
            try {
                recorder.start(next.file, scope) { scope.launch { finish() } }
                current = next
            } catch (_: IOException) {
                next.file.delete()
                _problem.value = RecordingProblem.MicrophoneUnavailable
            }
        }
    }

    fun togglePause() = recorder.togglePause()

    suspend fun finish() = end { current, marks -> save(current.file, current.ideaId, marks) }

    suspend fun discard(): DiscardedRecording? {
        var discarded: DiscardedRecording? = null
        end { current, marks ->
            store.trash(current.file.name)
            discarded = DiscardedRecording(current.file.name, current.ideaId, marks)
        }
        return discarded
    }

    suspend fun restore(discarded: DiscardedRecording) {
        store.restore(discarded.fileName)
        save(store.file(discarded.fileName), discarded.ideaId, discarded.marks)
    }

    fun purge(discarded: DiscardedRecording) = store.purge(discarded.fileName)
    fun clearSaved() { _saved.value = null }
    fun clearProblem() { _problem.value = null }

    private suspend fun end(use: suspend (Current, List<Float>) -> Unit) = lock.withLock {
        val ending = current ?: return@withLock
        recorder.stop()
        try {
            use(ending, (recorder.state.value as? RecorderState.Active)?.marks.orEmpty())
        } finally {
            current = null
            recorder.clear()
        }
    }

    private suspend fun save(file: File, ideaId: Long?, marks: List<Float>) {
        val summary = withContext(Dispatchers.IO) { summarizeWav(file) }
        if (summary.durationMs < SHORTEST_MS) {
            file.delete()
            _problem.value = RecordingProblem.TooShort
            return
        }
        val id = repository.addRecording(file.name, summary, ideaId)
        if (ideaId == null) _saved.update { SavedNote(id, marks) }
    }

    private suspend fun recover() {
        store.emptyTrash()
        repository.dropBlanks()
        val known = repository.audioFiles()
        withContext(Dispatchers.IO) {
            store.recordings().filter { it.name !in known }.forEach { file ->
                repairWav(file)
                val summary = summarizeWav(file)
                if (summary.durationMs < SHORTEST_MS) file.delete() else repository.addRecording(file.name, summary, null)
            }
        }
    }

    private companion object { const val SHORTEST_MS = 300 }
}
