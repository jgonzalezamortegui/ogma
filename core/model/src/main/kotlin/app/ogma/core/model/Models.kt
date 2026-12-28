package app.ogma.core.model

/** A thought worth keeping. Holds any number of notes. */
data class Idea(
    val id: Long,
    val title: String,
    val colorIndex: Int,
    val pinned: Boolean,
)

/** One row of the ideas list. A null [idea] is the Inbox: notes not placed under an idea yet. */
data class IdeaSummary(
    val idea: Idea?,
    val noteCount: Int,
    val latestText: String?,
    /** Length of the latest note, 0 when it was typed. */
    val latestDurationMs: Long = 0,
    /** The shape of the latest note, empty when it was typed. */
    val latestLevels: String = "",
    /** Only for the Inbox, and null until one is chosen. */
    val inboxColor: Int? = null,
)

/** Typed notes have no recording, so they are [Ready] from the start. */
enum class TranscriptionStatus { Pending, Running, Ready, Failed }

/** [levels] holds one hex digit of loudness per slice of the recording, for drawing its shape. */
data class Note(
    val id: Long,
    val ideaId: Long?,
    val text: String,
    val audioFile: String?,
    val durationMs: Long,
    val levels: String,
    val status: TranscriptionStatus,
)

/** An idea's name is the first words said about it. */
fun titleFrom(text: String): String =
    text.trim().split(Regex("\\s+")).take(4).joinToString(" ").trim { !it.isLetterOrDigit() }

fun formatDuration(ms: Long): String = (ms / 1000).let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }
