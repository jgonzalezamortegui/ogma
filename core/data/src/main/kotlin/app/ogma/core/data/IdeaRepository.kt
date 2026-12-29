package app.ogma.core.data

import app.ogma.core.audio.AudioStore
import app.ogma.core.audio.AudioSummary
import app.ogma.core.database.IdeaDao
import app.ogma.core.database.IdeaEntity
import app.ogma.core.database.InboxEntity
import app.ogma.core.database.NoteEntity
import app.ogma.core.model.Idea
import app.ogma.core.model.IdeaSummary
import app.ogma.core.model.MelodySettings
import app.ogma.core.model.Note
import app.ogma.core.model.SearchHit
import app.ogma.core.model.TranscriptionStatus
import app.ogma.core.model.search
import app.ogma.core.model.titleFrom
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Proof of a deletion, needed to undo it. */
class DeletedNote internal constructor(internal val note: NoteEntity)
class DeletedIdea internal constructor(internal val idea: IdeaEntity, internal val noteIds: List<Long>)

/** Ideas and their notes. Wherever an idea id may be null, null means the Inbox. */
interface IdeaRepository {
    /** The Inbox first when it holds something, then pinned ideas, then the newest. */
    fun observeSummaries(): Flow<List<IdeaSummary>>
    fun search(query: String): Flow<List<SearchHit>>
    fun observeIdea(id: Long): Flow<Idea?>
    fun observeNotes(ideaId: Long?): Flow<List<Note>>
    fun observeNote(id: Long): Flow<Note?>

    suspend fun createIdea(): Long
    suspend fun renameIdea(id: Long, title: String)
    suspend fun setColor(id: Long, colorIndex: Int)
    suspend fun setPinned(id: Long, pinned: Boolean)

    /** Null while the Inbox is plain. */
    fun observeInboxColor(): Flow<Int?>
    suspend fun setInboxColor(colorIndex: Int?)

    /** The idea's notes move to the Inbox. */
    suspend fun deleteIdea(id: Long): DeletedIdea?
    suspend fun restore(deleted: DeletedIdea)

    suspend fun addRecording(fileName: String, summary: AudioSummary, ideaId: Long?): Long
    suspend fun addTypedNote(ideaId: Long?): Long
    suspend fun setText(noteId: Long, text: String)

    /** Null makes it a voice note again, and it waits for words if it never had any. */
    suspend fun setMelody(noteId: Long, settings: MelodySettings?)

    /** For a recording that was just made: what was transcribed meanwhile are words imagined in the singing. */
    suspend fun startMelody(noteId: Long)
    suspend fun place(noteId: Long, ideaId: Long?)
    suspend fun placeInNewIdea(noteId: Long): Long

    suspend fun deleteNote(id: Long): DeletedNote?
    suspend fun restore(deleted: DeletedNote)

    /** Ends the chance to undo and removes the audio for good. */
    fun purge(deleted: DeletedNote)

    /** Removes typed notes and ideas that were opened but never written. */
    suspend fun dropBlanks()
    suspend fun audioFiles(): Set<String>

    /** How many recordings are waiting for words. */
    fun observeQueueLength(): Flow<Int>
    suspend fun nextToTranscribe(): Note?
    suspend fun queueTranscription(noteId: Long)
    suspend fun startTranscription(noteId: Long)

    /** Adds the words, and names the idea after them if it has no name yet. */
    suspend fun finishTranscription(noteId: Long, text: String)
    suspend fun failTranscription(noteId: Long)
    suspend fun failInterruptedTranscriptions()
}

class OfflineIdeaRepository @Inject constructor(
    private val dao: IdeaDao,
    private val audio: AudioStore,
) : IdeaRepository {
    override fun observeSummaries(): Flow<List<IdeaSummary>> =
        combine(dao.observeInbox(), dao.observeIdeas(), dao.observeInboxColor()) { inbox, ideas, inboxColor ->
            buildList {
                if (inbox.noteCount > 0) {
                    add(IdeaSummary(null, inbox.noteCount, inbox.latestText, inbox.latestDurationMs ?: 0, inbox.latestLevels.orEmpty(), inboxColor, inbox.latestIsMelody == true))
                }
                ideas.mapTo(this) {
                    IdeaSummary(it.idea.toModel(), it.noteCount, it.latestText, it.latestDurationMs ?: 0, it.latestLevels.orEmpty(), latestIsMelody = it.latestIsMelody == true)
                }
            }
        }

    override fun search(query: String) = combine(dao.observeAllIdeas(), dao.observeAllNotes(), dao.observeInboxColor()) { ideas, notes, inboxColor ->
        search(query, ideas.map { it.toModel() }, notes.map { it.toModel() })
            .map { if (it.summary.idea == null) it.copy(summary = it.summary.copy(inboxColor = inboxColor)) else it }
    }.flowOn(Dispatchers.Default)

    override fun observeIdea(id: Long) = dao.observeIdea(id).map { it?.toModel() }
    override fun observeNotes(ideaId: Long?) = dao.observeNotes(ideaId).map { notes -> notes.map { it.toModel() } }
    override fun observeNote(id: Long) = dao.observeNote(id).map { it?.toModel() }

    override suspend fun createIdea() = dao.insert(newIdea(""))
    override suspend fun renameIdea(id: Long, title: String) = dao.rename(id, title)
    override suspend fun setColor(id: Long, colorIndex: Int) = dao.setColor(id, colorIndex)
    override suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)
    override fun observeInboxColor() = dao.observeInboxColor()
    override suspend fun setInboxColor(colorIndex: Int?) = dao.save(InboxEntity(colorIndex = colorIndex))

    override suspend fun deleteIdea(id: Long): DeletedIdea? {
        val idea = dao.observeIdea(id).first() ?: return null
        val notes = dao.observeNotes(id).first().map { it.id }
        dao.delete(idea)
        return DeletedIdea(idea, notes)
    }

    override suspend fun restore(deleted: DeletedIdea) = dao.restore(deleted.idea, deleted.noteIds)

    override suspend fun addRecording(fileName: String, summary: AudioSummary, ideaId: Long?) = dao.insert(
        NoteEntity(
            ideaId = ideaId,
            text = "",
            audioFile = fileName,
            durationMs = summary.durationMs,
            levels = summary.levels,
            status = TranscriptionStatus.Pending,
            createdAt = System.currentTimeMillis(),
        ),
    )

    override suspend fun addTypedNote(ideaId: Long?) =
        dao.insert(NoteEntity(ideaId = ideaId, text = "", createdAt = System.currentTimeMillis()))

    override suspend fun setText(noteId: Long, text: String) = dao.setText(noteId, text)

    override suspend fun setMelody(noteId: Long, settings: MelodySettings?) =
        settings?.safe().let { dao.setMelody(noteId, it?.string, it?.hold) }

    override suspend fun startMelody(noteId: Long) {
        // In this order, or the words could arrive in between.
        setMelody(noteId, MelodySettings())
        dao.forgetTranscript(noteId)
    }

    override suspend fun place(noteId: Long, ideaId: Long?) = dao.place(listOf(noteId), ideaId)

    override suspend fun placeInNewIdea(noteId: Long) =
        dao.placeInNewIdea(noteId, newIdea(titleFrom(dao.note(noteId)?.text.orEmpty())))

    override suspend fun deleteNote(id: Long): DeletedNote? {
        val note = dao.note(id) ?: return null
        dao.delete(note)
        note.audioFile?.let(audio::trash)
        return DeletedNote(note)
    }

    override suspend fun restore(deleted: DeletedNote) {
        deleted.note.audioFile?.let(audio::restore)
        // Its idea may have been removed meanwhile; then it returns to the Inbox.
        val ideaId = deleted.note.ideaId?.takeIf { dao.observeIdea(it).first() != null }
        // If it was being transcribed when it was deleted, that result is lost, so it queues again.
        val status = deleted.note.status.let { if (it == TranscriptionStatus.Running) TranscriptionStatus.Pending else it }
        dao.insert(deleted.note.copy(ideaId = ideaId, status = status))
    }

    override fun purge(deleted: DeletedNote) { deleted.note.audioFile?.let(audio::purge) }

    override suspend fun dropBlanks() {
        dao.dropBlankNotes()
        dao.dropBlankIdeas()
    }

    override suspend fun audioFiles() = dao.audioFiles().toSet()

    override fun observeQueueLength() = dao.observePendingCount()
    override suspend fun nextToTranscribe() = dao.nextPending()?.toModel()
    override suspend fun queueTranscription(noteId: Long) = dao.setStatus(noteId, TranscriptionStatus.Pending)
    override suspend fun startTranscription(noteId: Long) = dao.setStatus(noteId, TranscriptionStatus.Running)
    override suspend fun finishTranscription(noteId: Long, text: String) =
        dao.finishTranscription(noteId, text, titleFrom(text))
    override suspend fun failTranscription(noteId: Long) = dao.setStatus(noteId, TranscriptionStatus.Failed)
    override suspend fun failInterruptedTranscriptions() = dao.failRunning()

    private suspend fun newIdea(title: String) =
        IdeaEntity(title = title, colorIndex = dao.ideaCount(), createdAt = System.currentTimeMillis())
}

internal fun IdeaEntity.toModel() = Idea(id, title, colorIndex, pinned)
internal fun NoteEntity.toModel() = Note(id, ideaId, text, audioFile, durationMs, levels, status, melody)
