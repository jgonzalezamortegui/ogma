package app.ogma.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManuscriptTest {
    @Test fun `ink is readable even on the darkest patches of the page`() {
        val darkPatch = Color(0xFFC2AB83)
        for (ink in OgmaColors.Inks + OgmaColors.Ink + OgmaColors.InkSoft) {
            val contrast = (darkPatch.luminance() + 0.05f) / (ink.luminance() + 0.05f)
            assertTrue("$ink has only $contrast", contrast >= 4.5f)
        }
        assertEquals(OgmaColors.Ideas.size, OgmaColors.Inks.size)
    }

    @Test fun `written words are carved once and the line runs on`() {
        val line = lineStrokes("bl", 10, repeated = false)
        assertEquals(listOf(StrokeKind.Right, null, StrokeKind.Right, StrokeKind.Right), line.take(4))
        assertTrue(line.drop(4).all { it == null })
        assertTrue(lineStrokes(" 12 ", 10, repeated = false).all { it == null })
    }

    @Test fun `a recording fills its line, with Ogma's name when nothing was understood`() {
        for (words in listOf("", "123", "a", "Una caminata por el barrio")) {
            for (count in listOf(1, 3, 40, 110)) {
                val line = lineStrokes(words, count, repeated = true)
                assertEquals(count, line.size)
                // A letter that does not fit any more leaves at most its own width empty.
                assertTrue("$words $count", count < 6 || line.takeLast(7).any { it != null })
            }
        }
        assertEquals(Ogham.carve("ogma").first().kind, lineStrokes("", 40, repeated = true).first())
    }

    @Test fun `touches map to the part of the line that has strokes`() {
        val density = Density(2f)
        with(density) {
            assertEquals(0f, voicePlace(0f, 1000), 0f)
            assertEquals(1f, voicePlace(1000f, 1000), 0f)
            assertEquals(0.5f, voicePlace(501f, 1000), 0.001f)
        }
    }

    @Test fun `the page follows the notes, whichever of them are visible`() {
        val page = PageScroll()
        assertEquals(0f, page.follow(mapOf("title" to 0, "a" to 100), 0), 0f)
        assertEquals(-80f, page.follow(mapOf("title" to -80, "a" to 20, "b" to 300), 0), 0f)
        assertEquals(-250f, page.follow(mapOf("a" to -150, "b" to 130), 1), 0f)
        assertEquals(-400f, page.follow(mapOf("b" to -20, "c" to 200), 2), 0f)
        assertEquals(-400f, page.follow(emptyMap(), null), 0f)
        page.follow(mapOf("b" to -20), 2)
        assertTrue("an edge in the middle of the page", page.follow(mapOf("new" to 0, "b" to 900), 1) < -200f)
        assertEquals(0f, page.follow(mapOf("title" to 0, "a" to 100), 0), 0f)
    }
}
