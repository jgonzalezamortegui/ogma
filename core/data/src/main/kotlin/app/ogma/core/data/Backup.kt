package app.ogma.core.data

import app.ogma.core.audio.AudioStore
import app.ogma.core.database.IdeaDao
import app.ogma.core.database.IdeaEntity
import app.ogma.core.database.InboxEntity
import app.ogma.core.database.NoteEntity
import app.ogma.core.model.MelodySettings
import app.ogma.core.model.Note
import app.ogma.core.model.TranscriptionStatus
import app.ogma.core.model.markdown
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Raise only when an older Ogma would misread the file. New fields with defaults don't need it. */
private const val FORMAT = 1
private const val CONTENTS = "ogma.json"
private const val RECORDINGS = "recordings/"

@Serializable
private data class Contents(
    val format: Int,
    val ideas: List<SavedIdea> = emptyList(),
    val notes: List<SavedNote> = emptyList(),
    val inboxColor: Int? = null,
)

@Serializable
private data class SavedIdea(val id: Long, val title: String, val color: Int, val pinned: Boolean, val createdAt: Long)

@Serializable
private data class SavedNote(
    val idea: Long?,
    val text: String,
    val audio: String?,
    val durationMs: Long,
    val levels: String,
    val status: String,
    val createdAt: Long,
    val melody: SavedMelody? = null,
)

@Serializable
private data class SavedMelody(val string: Float, val hold: Float)

/** The file isn't a complete Ogma backup. */
class NotABackupException(cause: Throwable? = null) : IOException("Not a complete Ogma backup", cause)

/** The file comes from a newer Ogma than this one. */
class NewerBackupException : IOException("Made by a newer Ogma")

data class Restored(val ideas: Int, val notes: Int)

/** Everything in one zip: the words as JSON, and the recordings as they are. */
class Backup @Inject constructor(
    private val dao: IdeaDao,
    private val audio: AudioStore,
    private val io: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    /** The contents go last, so a backup that was cut short can be told from a complete one. */
    suspend fun write(out: OutputStream, onProgress: (Float) -> Unit = {}) = withContext(io) {
        val everything = dao.everything()
        val recordings = everything.notes.mapNotNull { it.audioFile }
        ZipOutputStream(out.buffered(1 shl 16)).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            recordings.forEachIndexed { index, name ->
                currentCoroutineContext().ensureActive()
                onProgress(index / recordings.size.toFloat())
                try {
                    audio.file(name).inputStream().use {
                        zip.putNextEntry(ZipEntry(RECORDINGS + name))
                        it.copyTo(zip, 1 shl 16)
                        zip.closeEntry()
                    }
                } catch (_: FileNotFoundException) {
                    // Deleted a moment ago. Its words are still worth keeping.
                }
            }
            zip.putNextEntry(ZipEntry(CONTENTS))
            zip.write(json.encodeToString(everything.run { Contents(FORMAT, ideas.map { it.save() }, notes.map { it.save() }, inboxColor) }).toByteArray())
            zip.closeEntry()
        }
        onProgress(1f)
    }

    /**
     * Adds what [input] has and this phone doesn't. Nothing here is changed or removed, so restoring
     * the same file twice is harmless. [scratch] is an empty folder for unpacking; it is removed.
     */
    suspend fun restore(input: InputStream, scratch: File): Restored = withContext(io) {
        try {
            scratch.deleteRecursively()
            if (!scratch.mkdirs()) throw IOException("No room to unpack")
            val (contents, unpacked) = unpack(input, scratch)
            val here = dao.everything()
            val ideasHere = here.ideas.associateBy({ it.createdAt }, { it.id })
            val notesHere = here.notes.mapTo(HashSet()) { it.identity() }
            val (oldIdeas, newIdeas) = contents.ideas.partition { it.createdAt in ideasHere }
            val adopted = mutableListOf<String>()
            try {
                val newNotes = contents.notes.map { it.load() }.filter { it.identity() !in notesHere }.mapNotNull { note ->
                    val file = note.audioFile?.let(unpacked::get)
                    when {
                        file != null -> note.copy(audioFile = audio.adopt(file, note.audioFile.orEmpty()).also { adopted += it })
                        note.text.isBlank() -> null
                        else -> note.copy(audioFile = null, status = TranscriptionStatus.Ready)
                    }
                }
                dao.addAll(newIdeas.map { it.load() }, newNotes, oldIdeas.associate { it.id to ideasHere.getValue(it.createdAt) })
                contents.inboxColor?.takeIf { here.inboxColor == null }?.let { dao.save(InboxEntity(colorIndex = it)) }
                Restored(newIdeas.size, newNotes.size)
            } catch (e: Exception) {
                adopted.forEach { audio.file(it).delete() }
                throw e
            }
        } finally {
            scratch.deleteRecursively()
        }
    }

    /** Files are stored under numbers, never under names the zip chose. */
    private suspend fun unpack(input: InputStream, scratch: File): Pair<Contents, Map<String, File>> {
        val files = mutableMapOf<String, File>()
        var contents: Contents? = null
        try {
            ZipInputStream(input.buffered(1 shl 16)).use { zip ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.removePrefix(RECORDINGS)
                    if (entry.name == CONTENTS) {
                        contents = json.decodeFromString<Contents>(zip.readBytes().decodeToString())
                    } else if (name != entry.name && recordingName.matches(name)) {
                        files[name] = File(scratch, "${files.size}").also { file -> file.outputStream().use { zip.copyTo(it, 1 shl 16) } }
                    }
                }
            }
        } catch (e: ZipException) {
            throw NotABackupException(e)
        } catch (e: SerializationException) {
            throw NotABackupException(e)
        } catch (e: java.io.EOFException) {
            throw NotABackupException(e)
        }
        val found = contents ?: throw NotABackupException()
        if (found.format > FORMAT) throw NewerBackupException()
        return found to files
    }

    /** Only the words, ideas in the order of the list. [name] and [untranscribed] supply readable stand-ins. */
    suspend fun markdown(name: (String?) -> String, untranscribed: (Note) -> String): String {
        val everything = dao.everything()
        val notes = everything.notes.groupBy({ it.ideaId }, { it.toModel() })
        return (listOf(null) + everything.ideas)
            .filter { it != null || notes[null] != null }
            .joinToString("\n") { idea -> markdown(name(idea?.title), notes[idea?.id].orEmpty(), untranscribed) }
    }

    private companion object { val recordingName = Regex("""note-\d+\.wav""") }
}

/** What makes a note the same note on another phone, where its id and file name may differ. */
private fun NoteEntity.identity() = Triple(createdAt, durationMs, levels)

private fun IdeaEntity.save() = SavedIdea(id, title, colorIndex, pinned, createdAt)
private fun SavedIdea.load() = IdeaEntity(id, title, color, pinned, createdAt)
private fun NoteEntity.save() = SavedNote(ideaId, text, audioFile, durationMs, levels, status.name, createdAt, melody?.run { SavedMelody(string, hold) })
private fun SavedNote.load() = NoteEntity(
    ideaId = idea,
    text = text,
    audioFile = audio,
    durationMs = durationMs,
    levels = levels.filter { it.digitToIntOrNull(16) != null },
    // A transcription that was under way starts over.
    status = TranscriptionStatus.entries.find { it.name == status && it != TranscriptionStatus.Running } ?: TranscriptionStatus.Pending,
    createdAt = createdAt,
    melody = melody?.run { MelodySettings(string, hold).safe() },
)
