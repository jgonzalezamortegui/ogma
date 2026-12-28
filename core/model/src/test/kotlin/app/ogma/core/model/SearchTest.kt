package app.ogma.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val garden = Idea(1, "Jardín nocturno", 0, false)
    private val lamp = Idea(2, "Slow lamp", 1, false)
    private val notes = listOf(
        note(1, 1, "Piedras que guardan el calor del día."),
        note(2, 2, "It gets brighter as you read."),
        note(3, null, "Una caminata por el barrio, la esquina donde vivió mi abuela y todo lo que recuerda de aquella época."),
    )

    private fun note(id: Long, idea: Long?, text: String, audio: String? = null) =
        Note(id, idea, text, audio, if (audio == null) 0 else 12_000, "", TranscriptionStatus.Ready)

    private fun find(query: String) = search(query, listOf(garden, lamp), notes)

    @Test fun `accents and capitals don't matter, either way`() {
        assertEquals(listOf(null), find("VIVIO").map { it.summary.idea })
        assertEquals(listOf(garden), find("jardin").map { it.summary.idea })
        assertEquals(listOf(lamp), find("brightér").map { it.summary.idea })
    }

    @Test fun `every word has to be there, shared between name and note`() {
        assertEquals(listOf(garden), find("jardin calor").map { it.summary.idea })
        assertTrue(find("jardin brighter").isEmpty())
        assertTrue(find("   ").isEmpty())
    }

    @Test fun `marks point at the match, even in a shortened excerpt`() {
        val hit = find("abuela").single()
        val text = hit.summary.latestText!!
        assertTrue(text, text.startsWith("…"))
        assertEquals("abuela", text.substring(hit.marks.single()))
    }

    @Test fun `an idea found by name shows its latest note`() {
        assertEquals("It gets brighter as you read.", find("slow").single().summary.latestText)
    }

    @Test fun `markdown runs oldest to newest and names what has no words`() {
        val all = listOf(note(3, 1, " Last. "), note(2, 1, "", "a.wav"), note(1, 1, "First."), note(0, 1, ""))
        assertEquals("# Lamp\n\nFirst.\n\n---\n\n*Recording, 0:12*\n\n---\n\nLast.\n", markdown("Lamp", all) { "Recording, ${formatDuration(it.durationMs)}" })
    }
}
