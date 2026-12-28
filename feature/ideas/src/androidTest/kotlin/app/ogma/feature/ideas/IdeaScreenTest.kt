package app.ogma.feature.ideas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import app.ogma.core.designsystem.OgmaTheme
import app.ogma.core.model.Note
import app.ogma.core.model.TranscriptionStatus
import app.ogma.core.transcription.ModelState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class IdeaScreenTest {
    @get:Rule val compose = createComposeRule()
    private val typed = Note(1, 5, "First words", null, 0, "", TranscriptionStatus.Ready)
    private val spoken = Note(2, 5, "", "a.wav", 12_000, "0f8", TranscriptionStatus.Pending)

    private fun show(notes: () -> List<Note>, actions: IdeaActions, focused: Long? = null, model: ModelState = ModelState.Ready) = compose.setContent {
        OgmaTheme { IdeaScreen(false, "Lamp", Color.Green, notes(), { null }, actions, focusedNote = focused, model = model) }
    }

    /** Between the curls and the tail of the line, where the strokes are. */
    private fun TouchInjectionScope.at(place: Float) = 25.dp.toPx() + (width - 49.dp.toPx()) * place

    @Test fun editingSavesOnceTypingStops() {
        val saves = mutableListOf<Pair<Long, String>>()
        show({ listOf(typed) }, IdeaActions(setText = { id, text -> saves += id to text }))
        compose.onNodeWithContentDescription("Note text").performTextReplacement("Second thoughts")
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals(listOf(1L to "Second thoughts"), saves)
    }

    @Test fun deletingHandsOverTheNewestText() {
        var deleted: String? = null
        show({ listOf(typed) }, IdeaActions(delete = { _, text -> deleted = text }))
        compose.onNodeWithContentDescription("Note text").performTextReplacement("Just typed")
        compose.onNodeWithText("Delete").performClick()
        assertEquals("Just typed", deleted)
    }

    @Test fun textFromElsewhereAppearsButNeverOverTyping() {
        var note by mutableStateOf(spoken)
        show({ listOf(note) }, IdeaActions())
        compose.onNodeWithText("Waiting to be written down").assertIsDisplayed()
        compose.runOnIdle { note = spoken.copy(text = "Hola") }
        compose.onNodeWithText("Hola").assertIsDisplayed()
        compose.onNodeWithContentDescription("Note text").performClick()
        compose.onNodeWithContentDescription("Note text").performTextInput("!")
        compose.runOnIdle { note = spoken.copy(text = "Replaced") }
        compose.onNodeWithText("Hola!").assertIsDisplayed()
    }

    @Test fun recordingsCanBePlayedAndNewNotesAreReadyToType() {
        var played = 0L
        show({ listOf(typed, spoken) }, IdeaActions(play = { played = it.id }))
        compose.onNodeWithContentDescription("Play recording").performClick()
        assertEquals(2L, played)
        compose.onNodeWithText("0:12").assertIsDisplayed()
    }

    @Test fun aNewNoteIsFocused() {
        show({ listOf(typed.copy(text = "")) }, IdeaActions(), focused = 1)
        compose.onNodeWithContentDescription("Note text").assertIsFocused()
    }

    @Test fun aNewNoteFarDownIsBroughtIntoView() {
        val many = List(20) { typed.copy(id = 10L + it, text = "Note $it") } + typed.copy(id = 99, text = "")
        var focused by mutableStateOf<Long?>(null)
        compose.setContent {
            OgmaTheme { IdeaScreen(false, "Lamp", Color.Green, many, { null }, IdeaActions(), focusedNote = focused, onFocused = { focused = null }) }
        }
        compose.runOnIdle { focused = 99 }
        compose.onNodeWithText("Write your note").assertIsDisplayed()
        compose.runOnIdle { assertEquals(null, focused) }
    }

    @Test fun theModelIsOfferedOnlyWhenARecordingNeedsIt() {
        var asked = 0
        var notes by mutableStateOf(listOf(typed))
        show({ notes }, IdeaActions(download = { asked++ }), model = ModelState.Missing)
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.runOnIdle { notes = listOf(typed, spoken) }
        compose.onNodeWithText("Download").performClick()
        assertEquals(1, asked)
    }

    @Test fun aFailedTranscriptionCanBeTriedAgain() {
        var retried = 0L
        show({ listOf(spoken.copy(status = TranscriptionStatus.Failed)) }, IdeaActions(retry = { retried = it }))
        compose.onNodeWithText("Try again").performClick()
        assertEquals(2L, retried)
    }

    @Test fun colorsAreOfferedOnRequestAndPinningToggles() {
        val chosen = mutableListOf<Int?>()
        val pins = mutableListOf<Boolean>()
        show({ emptyList() }, IdeaActions(color = { chosen += it }, pin = { pins += it }))
        compose.onNodeWithContentDescription("Gold").assertDoesNotExist()
        compose.onNodeWithText("Color").performClick()
        compose.onNodeWithContentDescription("Gold").performClick()
        compose.onNodeWithText("Pin").performClick()
        assertEquals(listOf(2), chosen)
        assertEquals(listOf(true), pins)
    }

    @Test fun touchingTheWavePlaysFromThere() {
        var from = -1f
        show({ listOf(spoken) }, IdeaActions(playFrom = { _, progress -> from = progress }))
        compose.onNodeWithContentDescription("Place in the recording").performTouchInput { click(Offset(at(0.75f), height / 2f)) }
        assertEquals(0.75f, from, 0.02f)
        compose.onNodeWithContentDescription("Place in the recording").performTouchInput { swipeRight(at(0.1f), at(0.5f)) }
        assertEquals(0.5f, from, 0.05f)
    }
}
