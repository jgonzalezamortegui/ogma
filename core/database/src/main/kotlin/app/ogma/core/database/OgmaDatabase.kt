package app.ogma.core.database

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import app.ogma.core.model.TranscriptionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface IdeaDao {
    @Query(
        """
        SELECT ideas.*,
            (SELECT COUNT(*) FROM notes WHERE ideaId = ideas.id) AS noteCount,
            (SELECT text FROM notes WHERE ideaId = ideas.id
                ORDER BY createdAt DESC, id DESC LIMIT 1) AS latestText,
            (SELECT durationMs FROM notes WHERE ideaId = ideas.id
                ORDER BY createdAt DESC, id DESC LIMIT 1) AS latestDurationMs,
            (SELECT levels FROM notes WHERE ideaId = ideas.id
                ORDER BY createdAt DESC, id DESC LIMIT 1) AS latestLevels,
            (SELECT melody_string IS NOT NULL FROM notes WHERE ideaId = ideas.id
                ORDER BY createdAt DESC, id DESC LIMIT 1) AS latestIsMelody
        FROM ideas ORDER BY pinned DESC, createdAt DESC, id DESC
        """,
    )
    fun observeIdeas(): Flow<List<IdeaWithStats>>

    @Query(
        """
        SELECT COUNT(*) AS noteCount,
            (SELECT text FROM notes WHERE ideaId IS NULL
                ORDER BY createdAt DESC, id DESC LIMIT 1) AS latestText,
            (SELECT durationMs FROM notes WHERE ideaId IS NULL
                ORDER BY createdAt DESC, id DESC LIMIT 1) AS latestDurationMs,
            (SELECT levels FROM notes WHERE ideaId IS NULL
                ORDER BY createdAt DESC, id DESC LIMIT 1) AS latestLevels,
            (SELECT melody_string IS NOT NULL FROM notes WHERE ideaId IS NULL
                ORDER BY createdAt DESC, id DESC LIMIT 1) AS latestIsMelody
        FROM notes WHERE ideaId IS NULL
        """,
    )
    fun observeInbox(): Flow<InboxStats>

    @Query("SELECT colorIndex FROM inbox WHERE id = 0")
    fun observeInboxColor(): Flow<Int?>

    @Query("SELECT colorIndex FROM inbox WHERE id = 0")
    suspend fun inboxColor(): Int?

    @Upsert
    suspend fun save(inbox: InboxEntity)

    @Query("SELECT * FROM ideas WHERE id = :id")
    fun observeIdea(id: Long): Flow<IdeaEntity?>

    /** IS, unlike =, also matches the Inbox when [ideaId] is null. */
    @Query("SELECT * FROM notes WHERE ideaId IS :ideaId ORDER BY createdAt DESC, id DESC")
    fun observeNotes(ideaId: Long?): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    fun observeNote(id: Long): Flow<NoteEntity?>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun note(id: Long): NoteEntity?

    @Query("SELECT audioFile FROM notes WHERE audioFile IS NOT NULL")
    suspend fun audioFiles(): List<String>

    @Query("SELECT COUNT(*) FROM ideas")
    suspend fun ideaCount(): Int

    @Insert
    suspend fun insert(idea: IdeaEntity): Long

    @Insert
    suspend fun insert(note: NoteEntity): Long

    @Delete
    suspend fun delete(idea: IdeaEntity)

    @Delete
    suspend fun delete(note: NoteEntity)

    @Query("UPDATE notes SET text = :text WHERE id = :id")
    suspend fun setText(id: Long, text: String)

    @Query("UPDATE notes SET ideaId = :ideaId WHERE id IN (:ids)")
    suspend fun place(ids: List<Long>, ideaId: Long?)

    @Query("UPDATE ideas SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("UPDATE ideas SET colorIndex = :colorIndex WHERE id = :id")
    suspend fun setColor(id: Long, colorIndex: Int)

    @Query("UPDATE ideas SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("SELECT * FROM ideas ORDER BY pinned DESC, createdAt DESC, id DESC")
    fun observeAllIdeas(): Flow<List<IdeaEntity>>

    @Query("SELECT * FROM notes ORDER BY createdAt DESC, id DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM ideas ORDER BY pinned DESC, createdAt DESC, id DESC")
    suspend fun allIdeas(): List<IdeaEntity>

    @Query("SELECT * FROM notes ORDER BY createdAt DESC, id DESC")
    suspend fun allNotes(): List<NoteEntity>

    /** Everything, from one moment in time. */
    @Transaction
    suspend fun everything() = Everything(allIdeas(), allNotes(), inboxColor())

    /** Adds ideas and notes under new ids. [known] says which of the notes' idea ids already exist, and as what. */
    @Transaction
    suspend fun addAll(ideas: List<IdeaEntity>, notes: List<NoteEntity>, known: Map<Long, Long>) {
        val ids = known + ideas.associate { it.id to insert(it.copy(id = 0)) }
        notes.forEach { note -> insert(note.copy(id = 0, ideaId = note.ideaId?.let(ids::get))) }
    }

    /** A melody keeps the status it had. If it never was transcribed, it waits again once it is a voice note. */
    @Query(
        """
        UPDATE notes SET melody_string = :string, melody_hold = :hold,
            status = CASE status WHEN 'Running' THEN 'Pending' ELSE status END
        WHERE id = :id
        """,
    )
    suspend fun setMelody(id: Long, string: Float?, hold: Float?)

    @Query("UPDATE notes SET text = '', status = 'Pending' WHERE id = :id")
    suspend fun forgetTranscript(id: Long)

    @Query("SELECT COUNT(*) FROM notes WHERE audioFile IS NOT NULL AND status = 'Pending' AND melody_string IS NULL")
    fun observePendingCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM notes WHERE audioFile IS NOT NULL AND status = 'Pending' AND melody_string IS NULL
        ORDER BY createdAt DESC, id DESC LIMIT 1
        """,
    )
    suspend fun nextPending(): NoteEntity?

    @Query("UPDATE notes SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: TranscriptionStatus)

    @Query("UPDATE notes SET status = 'Failed' WHERE status = 'Running'")
    suspend fun failRunning()

    /** Words typed while waiting are kept, with the transcript after them. A melody takes none. */
    @Query(
        """
        UPDATE notes SET status = 'Ready', text = CASE
            WHEN TRIM(text) = '' THEN :transcript
            WHEN :transcript = '' THEN text
            ELSE text || char(10) || char(10) || :transcript END
        WHERE id = :id AND melody_string IS NULL
        """,
    )
    suspend fun addTranscript(id: Long, transcript: String)

    @Query("UPDATE ideas SET title = :title WHERE id = :id AND TRIM(title) = ''")
    suspend fun nameIfBlank(id: Long, title: String)

    @Transaction
    suspend fun finishTranscription(noteId: Long, transcript: String, title: String) {
        addTranscript(noteId, transcript)
        note(noteId)?.takeIf { it.melody == null }?.ideaId?.let { nameIfBlank(it, title) }
    }

    @Query("DELETE FROM notes WHERE audioFile IS NULL AND TRIM(text) = ''")
    suspend fun dropBlankNotes()

    @Query("DELETE FROM ideas WHERE TRIM(title) = '' AND id NOT IN (SELECT ideaId FROM notes WHERE ideaId IS NOT NULL)")
    suspend fun dropBlankIdeas()

    @Transaction
    suspend fun placeInNewIdea(noteId: Long, idea: IdeaEntity): Long {
        val id = insert(idea)
        place(listOf(noteId), id)
        return id
    }

    /** Puts a removed idea back together with the notes it had. */
    @Transaction
    suspend fun restore(idea: IdeaEntity, noteIds: List<Long>) {
        insert(idea)
        place(noteIds, idea.id)
    }
}

@Database(
    entities = [IdeaEntity::class, NoteEntity::class, InboxEntity::class],
    version = 4,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class OgmaDatabase : RoomDatabase() {
    abstract fun ideaDao(): IdeaDao
}
