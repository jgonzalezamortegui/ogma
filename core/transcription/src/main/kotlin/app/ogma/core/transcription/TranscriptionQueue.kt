package app.ogma.core.transcription

import app.ogma.core.audio.AudioStore
import app.ogma.core.data.IdeaRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Works through recordings waiting for words, newest first, since that's the one being looked at. */
class TranscriptionQueue @Inject constructor(
    private val repository: IdeaRepository,
    private val audio: AudioStore,
    private val transcriber: Transcriber,
) {
    /** Run one at a time. */
    suspend fun drain() {
        // Still marked as running means the app died on it. Trying again by itself could loop forever.
        repository.failInterruptedTranscriptions()
        try {
            while (true) {
                val note = repository.nextToTranscribe() ?: break
                val fileName = note.audioFile ?: break
                repository.startTranscription(note.id)
                try {
                    // Whisper imagines words in silence, so silence never reaches it.
                    val silent = note.levels.all { it == '0' }
                    val text = if (silent) "" else transcriber.transcribe(audio.file(fileName))
                    repository.finishTranscription(note.id, text)
                } catch (e: CancellationException) {
                    withContext(NonCancellable) { repository.queueTranscription(note.id) }
                    throw e
                } catch (_: IOException) {
                    repository.failTranscription(note.id)
                }
            }
        } finally {
            withContext(NonCancellable) { transcriber.release() }
        }
    }
}
