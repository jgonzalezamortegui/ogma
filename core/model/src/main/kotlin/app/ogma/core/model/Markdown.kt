package app.ogma.core.model

/** One idea as Markdown, oldest note first, the way it was thought. [untranscribed] stands in for missing words. */
fun markdown(title: String, notes: List<Note>, untranscribed: (Note) -> String): String {
    val bodies = notes.asReversed().mapNotNull { note ->
        when {
            note.text.isNotBlank() -> note.text.trim()
            note.audioFile != null -> "*${untranscribed(note)}*"
            else -> null
        }
    }
    return "# ${title.trim()}\n\n" + bodies.joinToString("\n\n---\n\n", postfix = "\n")
}
