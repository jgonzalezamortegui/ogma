package app.ogma.core.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.ogma.core.model.MelodySettings
import app.ogma.core.model.TranscriptionStatus

@Entity(tableName = "ideas")
data class IdeaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val colorIndex: Int,
    val pinned: Boolean = false,
    val createdAt: Long,
)

/** A null [ideaId] means the note is in the Inbox, which is also where notes land if their idea goes. */
@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(
            entity = IdeaEntity::class,
            parentColumns = ["id"],
            childColumns = ["ideaId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("ideaId")],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ideaId: Long?,
    val text: String,
    val audioFile: String? = null,
    val durationMs: Long = 0,
    @ColumnInfo(defaultValue = "") val levels: String = "",
    val status: TranscriptionStatus = TranscriptionStatus.Ready,
    val createdAt: Long,
    /** Null, in all of its columns, for everything that isn't a melody. */
    @Embedded(prefix = "melody_") val melody: MelodySettings? = null,
)

/** What the Inbox itself remembers. A single row, missing until something is chosen. */
@Entity(tableName = "inbox")
data class InboxEntity(@PrimaryKey val id: Int = 0, val colorIndex: Int?)

data class IdeaWithStats(
    @Embedded val idea: IdeaEntity,
    val noteCount: Int,
    val latestText: String?,
    val latestDurationMs: Long?,
    val latestLevels: String?,
    val latestIsMelody: Boolean?,
)

data class InboxStats(
    val noteCount: Int,
    val latestText: String?,
    val latestDurationMs: Long?,
    val latestLevels: String?,
    val latestIsMelody: Boolean? = false,
)

class Everything(val ideas: List<IdeaEntity>, val notes: List<NoteEntity>, val inboxColor: Int?)
