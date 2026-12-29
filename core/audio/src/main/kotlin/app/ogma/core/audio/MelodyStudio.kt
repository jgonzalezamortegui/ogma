package app.ogma.core.audio

import app.ogma.core.model.MelodySettings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Longer than this wouldn't fit in the phone's memory. */
const val LONGEST_MELODY_MS = 10 * 60_000L

/**
 * Turns a sung recording into notes, and the notes into music. Nothing here needs keeping: it all comes from the
 * recording and its settings again. [folder] is emptied little by little as new performances are made.
 */
class MelodyStudio(private val store: AudioStore, private val folder: File, private val work: CoroutineDispatcher) {
    private val lock = Mutex()
    /** Finding the pitch is the slow part, and it doesn't depend on the settings. */
    private val heard = object : LinkedHashMap<String, Contour>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Contour>) = size > 6
    }

    /** @throws IOException when the recording is missing or too long. */
    suspend fun notes(recording: String, settings: MelodySettings): List<MelodyNote> = withContext(work) {
        lock.withLock { listen(recording, settings) }
    }

    /** A sound file of the melody on harp and string. */
    suspend fun performance(recording: String, settings: MelodySettings): File = withContext(work) {
        lock.withLock {
            val file = File(folder, "$recording-${settings.string}-${settings.hold}.wav")
            if (!file.exists()) {
                val sound = perform(listen(recording, settings), settings.string)
                write(file) { writeWav(it, sound, PERFORMANCE_RATE) }
            }
            file.also { it.setLastModified(System.currentTimeMillis()) }
        }
    }

    suspend fun midi(recording: String, settings: MelodySettings): File = withContext(work) {
        lock.withLock {
            File(folder, "$recording-${settings.hold}.mid").also { file ->
                val notes = listen(recording, settings)
                write(file) { it.writeBytes(midiFile(notes)) }
            }
        }
    }

    private fun listen(recording: String, settings: MelodySettings): List<MelodyNote> {
        val contour = heard.getOrPut(recording) {
            val file = store.file(recording)
            if (file.length() > LONGEST_MELODY_MS / 1000 * SAMPLE_RATE * 2 + 1000) throw IOException("Too long for a melody")
            findPitch(readWav(file), SAMPLE_RATE)
        }
        return contour.notes(settings.hold)
    }

    /** Half a file never gets the real name. */
    private fun write(file: File, fill: (File) -> Unit) {
        folder.mkdirs()
        folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(7).forEach { it.delete() }
        val draft = File(folder, "draft")
        fill(draft)
        if (!draft.renameTo(file)) throw IOException("Could not keep ${file.name}")
    }
}
