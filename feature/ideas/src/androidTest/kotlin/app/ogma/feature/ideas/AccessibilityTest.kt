package app.ogma.feature.ideas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaTheme
import app.ogma.core.model.Idea
import app.ogma.core.model.IdeaSummary
import app.ogma.core.model.Note
import app.ogma.core.audio.MelodyNote
import app.ogma.core.model.MelodySettings
import app.ogma.core.model.TranscriptionStatus
import app.ogma.core.transcription.ModelState
import org.junit.Rule
import org.junit.Test

/** Google's own checks: names, touch sizes and contrast of everything on screen. */
class AccessibilityTest {
    @get:Rule val compose = createComposeRule()

    private fun check(content: @Composable () -> Unit) {
        compose.enableAccessibilityChecks()
        compose.setContent { OgmaTheme { Box(Modifier.background(OgmaColors.Night)) { content() } } }
        compose.waitForIdle()
        compose.onRoot().tryPerformAccessibilityChecks()
    }

    @Test fun page() {
        val notes = listOf(
            Note(1, 5, "Typed words", null, 0, "", TranscriptionStatus.Ready),
            Note(2, 5, "", "a.wav", 12_000, "0f8", TranscriptionStatus.Pending),
            Note(3, 5, "", "b.wav", 4_000, "0f8", TranscriptionStatus.Failed),
        )
        check { IdeaScreen(false, "Lamp", OgmaColors.Ember, notes, { null }, IdeaActions(), model = ModelState.Missing, colorIndex = 1) }
        compose.onNodeWithText("Color").performClick()
        compose.waitForIdle()
        compose.onRoot().tryPerformAccessibilityChecks()
    }

    @Test fun melody() {
        val note = Note(1, 5, "Chorus", "a.wav", 4_000, "0f8", TranscriptionStatus.Pending, MelodySettings())
        val tune = listOf(MelodyNote(62, 0.5f, 1.5f, 90), MelodyNote(69, 1.5f, 3.5f, 90))
        check { IdeaScreen(false, "Lamp", OgmaColors.Ember, listOf(note), { null }, IdeaActions(hear = { _, _ -> tune }), colorIndex = 1) }
        compose.onNodeWithText("Adjust").performClick()
        compose.waitForIdle()
        compose.onRoot().tryPerformAccessibilityChecks()
    }

    @Test fun choosingAPlace() {
        val note = Note(2, null, "", "a.wav", 12_000, "0f8", TranscriptionStatus.Pending)
        check { PlaceSheet(note, listOf(IdeaSummary(Idea(1, "Lamp", 2, false), 1, "Words")), true, {}, {}, {}, ModelState.Missing) }
    }

    @Test fun more() = check { MoreScreen(BackupState.Idle, {}, {}, {}, {}, {}, {}) }

    @Test fun list() {
        val rows = List(3) {
            IdeaSummary(Idea(it + 1L, "Idea $it", it, pinned = it == 0), 2, "Some words".takeIf { _ -> it != 1 }, 3_000, "0f8")
        }
        check { IdeasScreen(IdeasUiState.Loaded(rows), {}, { _, _ -> }, {}) }
        compose.onNodeWithText("Idea 1").performTouchInput { longClick() }
        compose.onNodeWithText("Color").performClick()
        compose.waitForIdle()
        compose.onRoot().tryPerformAccessibilityChecks()
    }
}
