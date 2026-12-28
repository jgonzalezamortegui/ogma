package app.ogma.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OghamTest {
    @Test fun `ogma uses its historical letters`() {
        val kinds = Ogham.carve("Ogma").map { it.kind }
        assertEquals(List(2) { StrokeKind.Notch } + List(2) { StrokeKind.Across } + StrokeKind.Across + StrokeKind.Notch, kinds)
    }

    @Test fun `letters are separated by an empty step`() =
        assertEquals(listOf(0, 2, 3), Ogham.carve("bl").map { it.position })

    @Test fun `spanish accents carve like plain letters`() =
        assertEquals(Ogham.carve("canon"), Ogham.carve("cañón"))

    @Test fun `stops at a whole letter when space runs out`() =
        assertEquals(Ogham.carve("b"), Ogham.carve("bn", maxSteps = 5))

    @Test fun `text without letters carves nothing`() = assertTrue(Ogham.carve("2026 _!").isEmpty())

    @Test fun `glyphs follow the unicode ogham block`() {
        assertEquals("\u1691\u168C\u168B\u1690", "Ogma".map(Ogham::glyph).joinToString(""))
        assertEquals(Ogham.glyph('o'), Ogham.glyph('ó'))
        assertEquals(null, Ogham.glyph(' '))
    }

    @Test fun `emerging text keeps its length and ends readable`() {
        val text = "Una caminata por el barrio, 2 veces."
        assertEquals(text, emerging(text, 1f))
        listOf(0f, 0.3f, 0.6f, 0.99f).forEach { assertEquals(text.length, emerging(text, it).length) }
        assertTrue(emerging(text, 0.3f).startsWith("Una"))
        assertEquals("", emerging("", 0.5f))
    }

    @Test fun `a soft voice has a shape and silence is flat`() {
        val soft = voiceShape("3456543", 7)
        assertEquals(1f, soft.max(), 0.001f)
        assertTrue(soft.min() < 0.5f)
        assertEquals(List(5) { 0f }, voiceShape("0000", 5))
        assertEquals(List(5) { 0f }, voiceShape("", 5))
        assertEquals(20, voiceShape("0F8C", 20).size)
        assertTrue(voiceShape("8888", 4).all { it == 1f })
    }
}
