package app.ogma.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsTest {
    @Test fun `titles are the first words without stray punctuation`() {
        assertEquals("Qué tal si hacemos", titleFrom("¿Qué tal si hacemos un mapa?"))
        assertEquals("Slow lamp", titleFrom("  Slow   lamp... "))
        assertEquals("", titleFrom(" … "))
    }

    @Test fun `durations read like a clock`() {
        assertEquals("0:07", formatDuration(7_900))
        assertEquals("12:00", formatDuration(720_000))
    }
}
