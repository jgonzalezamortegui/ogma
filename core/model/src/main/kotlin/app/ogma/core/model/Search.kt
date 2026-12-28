package app.ogma.core.model

import java.text.Normalizer

/** An idea that matches a search. Its latest text is the part that matched, with [marks] where. */
data class SearchHit(val summary: IdeaSummary, val marks: List<IntRange>)

private const val LEAD = 40

/** Finds ideas holding every word of [query] in their name and one note. Accents and capitals don't matter. */
fun search(query: String, ideas: List<Idea>, notes: List<Note>): List<SearchHit> {
    val words = fold(query).split(' ', '\n', '\t').filter { it.isNotEmpty() }.distinct()
    if (words.isEmpty()) return emptyList()
    val byIdea = notes.groupBy { it.ideaId }
    return (listOf(null) + ideas).mapNotNull { idea ->
        val inside = byIdea[idea?.id].orEmpty()
        val title = fold(idea?.title.orEmpty())
        val missing = words.filter { it !in title }
        val note = if (missing.isEmpty()) {
            inside.firstOrNull { note -> fold(note.text).let { text -> words.any { it in text } } } ?: inside.firstOrNull()
        } else {
            inside.firstOrNull { note -> fold(note.text).let { text -> missing.all { it in text } } } ?: return@mapNotNull null
        }
        val (excerpt, marks) = excerpt(note?.text.orEmpty(), words)
        SearchHit(IdeaSummary(idea, inside.size, excerpt, note?.durationMs ?: 0, note?.levels.orEmpty()), marks)
    }
}

/** Starts a little before the first match, at a whole word, so the match is visible in a short preview. */
private fun excerpt(text: String, words: List<String>): Pair<String, List<IntRange>> {
    val first = fold(text).let { folded -> words.map { folded.indexOf(it) }.filter { it >= 0 }.minOrNull() } ?: 0
    val start = if (first <= LEAD) 0 else text.indexOf(' ', first - LEAD).let { if (it in 0..<first) it + 1 else first }
    val shown = (if (start > 0) "…" else "") + text.substring(start).replace('\n', ' ')
    val folded = fold(shown)
    val marks = words.flatMap { word ->
        generateSequence(folded.indexOf(word)) { folded.indexOf(word, it + word.length) }
            .takeWhile { it >= 0 }.map { it..<it + word.length }.toList()
    }
    return shown to marks.sortedBy { it.first }
}

/** Lower case without accents. Always as long as [text], so positions in one are positions in the other. */
internal fun fold(text: String): String = buildString(text.length) {
    text.forEach { char ->
        val lower = char.lowercaseChar()
        append(if (lower.code < 128) lower else Normalizer.normalize(lower.toString(), Normalizer.Form.NFD).first())
    }
}
