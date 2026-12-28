package app.ogma.core.designsystem

import java.text.Normalizer

/** The four families of Ogham letters, by how their strokes meet the stem line. */
enum class StrokeKind { Right, Left, Across, Notch }

/** One carved stroke. [position] counts steps along the stem, with a step left empty between letters. */
data class OghamStroke(val kind: StrokeKind, val position: Int)

/** Turns text into Ogham strokes. Letters the alphabet lacks borrow their closest sound. */
object Ogham {
    private val families = mapOf(
        StrokeKind.Right to "blfsn",
        StrokeKind.Left to "hdtcq",
        StrokeKind.Across to "mg_zr",
        StrokeKind.Notch to "aouei",
    )
    private val borrowed = mapOf('p' to 'b', 'v' to 'f', 'w' to 'u', 'k' to 'c', 'x' to 'c', 'j' to 'i', 'y' to 'i')
    private val accents = Regex("\\p{Mn}+")

    /** The Unicode letter for [char], or null when Ogham has none, as for spaces and digits. */
    fun glyph(char: Char): Char? {
        val plain = Normalizer.normalize(char.lowercase(), Normalizer.Form.NFD).first()
        val letter = borrowed[plain] ?: plain
        if (!letter.isLetter()) return null
        val family = families.values.indexOfFirst { letter in it }
        return if (family < 0) null else '\u1681' + family * 5 + families.values.elementAt(family).indexOf(letter)
    }

    /** Carves whole letters from the start of [text] until [maxSteps] would be exceeded. */
    fun carve(text: String, maxSteps: Int = Int.MAX_VALUE): List<OghamStroke> {
        val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(accents, "")
        val strokes = mutableListOf<OghamStroke>()
        var position = 0
        for (char in plain) {
            val letter = borrowed[char] ?: char
            val (kind, letters) = families.entries.firstOrNull { letter.isLetter() && letter in it.value } ?: continue
            val count = letters.indexOf(letter) + 1
            if (position + count > maxSteps) break
            repeat(count) { strokes += OghamStroke(kind, position++) }
            position++
        }
        return strokes
    }
}

/** How [text] looks while it emerges: still empty at the end, Ogham in the middle, readable at the start. */
internal fun emerging(text: String, progress: Float): String {
    if (progress >= 1f) return text
    // Long transcripts emerge at the top and simply appear below, so nobody waits to read.
    val span = text.length.coerceAtMost(280)
    return buildString(text.length) {
        text.forEachIndexed { index, char ->
            val turn = index.coerceAtMost(span) / span.toFloat() * 0.75f
            append(
                when {
                    progress > turn + 0.22f || char.isWhitespace() -> char
                    progress > turn -> Ogham.glyph(char) ?: char
                    else -> '\u2007'
                },
            )
        }
    }
}
