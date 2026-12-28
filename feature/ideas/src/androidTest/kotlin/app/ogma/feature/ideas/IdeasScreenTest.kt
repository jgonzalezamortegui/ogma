package app.ogma.feature.ideas

import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollToIndexAction
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaTheme
import app.ogma.core.data.Restored
import app.ogma.core.model.Idea
import app.ogma.core.model.IdeaSummary
import app.ogma.core.model.SearchHit
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class IdeasScreenTest {
    @get:Rule val compose = createComposeRule()

    private val opened = mutableListOf<Long?>()

    private fun show(rows: List<IdeaSummary>) = compose.setContent {
        OgmaTheme { Box(Modifier.background(OgmaColors.Night)) { IdeasScreen(IdeasUiState.Loaded(rows), {}, { id, _ -> opened += id }, {}) } }
    }

    @Test fun listsInboxAndIdeasWithTheirLatestNote() {
        show(
            listOf(
                IdeaSummary(null, 1, "Call the workshop about the oak offcuts."),
                IdeaSummary(Idea(1, "Night garden", 0, true), 3, "The path stones could hold the warmth of the day."),
                IdeaSummary(Idea(2, "Historias del barrio", 2, false), 2, "Un mapa dibujado a mano, no uno digital."),
                IdeaSummary(Idea(3, "Slow lamp", 1, false), 0, null),
            ),
        )
        compose.onNodeWithText("Inbox").assertIsDisplayed()
        compose.onNodeWithText("3 notes").assertIsDisplayed()
        compose.onNodeWithText("Un mapa dibujado a mano, no uno digital.").assertIsDisplayed()
        compose.onNodeWithText("No notes yet").assertIsDisplayed()
        compose.onNodeWithText("Slow lamp").performClick()
        compose.onNodeWithText("Inbox").performClick()
        assertEquals(listOf(3L, null), opened)
        val out = File(InstrumentationRegistry.getInstrumentation().targetContext.externalMediaDirs.first(), "ideas.png")
        out.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun emptyStateInvitesTheFirstIdea() {
        show(emptyList())
        compose.onNodeWithText("Nothing carved yet. Your first idea will appear here.").assertIsDisplayed()
    }

    @Test fun searchingShowsHitsAndClearingBringsEverythingBack() {
        val lamp = IdeaSummary(Idea(3, "Slow lamp", 1, false), 1, "It gets brighter")
        val garden = IdeaSummary(Idea(1, "Night garden", 0, false), 1, "Path stones")
        var state by mutableStateOf(IdeasUiState.Loaded(listOf(lamp, garden)))
        val searches = mutableListOf<String>()
        compose.setContent { OgmaTheme { IdeasScreen(state, {}, { _, _ -> }, {}, onSearch = { searches += it }) } }
        compose.onNodeWithContentDescription("Search your words").performTextInput("bright")
        compose.runOnIdle { state = state.copy(hits = listOf(SearchHit(lamp, listOf(8..13)))) }
        assertEquals("bright", searches.last())
        compose.onNodeWithText("Slow lamp").assertIsDisplayed()
        compose.onNodeWithText("Night garden").assertDoesNotExist()
        compose.runOnIdle { state = state.copy(hits = emptyList()) }
        compose.onNodeWithText("Nothing here says that.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.waitForIdle()
        assertEquals("", searches.last())
    }

    @Test fun moreScreenLocksWhileWorkingAndTellsTheResult() {
        var state by mutableStateOf<BackupState>(BackupState.Working(0.4f))
        var saves = 0
        compose.setContent { OgmaTheme { MoreScreen(state, {}, { saves++ }, {}, {}, {}, {}) } }
        compose.onNodeWithText("Back up everything").performClick()
        assertEquals(0, saves)
        compose.runOnIdle { state = BackupState.Added(Restored(1, 3)) }
        compose.onNodeWithText("Added 1 idea and 3 notes.").assertIsDisplayed()
        compose.onNodeWithText("Back up everything").performClick()
        assertEquals(1, saves)
    }

    @Test fun backupIsAlwaysAtHand() {
        var opened = 0
        val rows = List(60) { IdeaSummary(Idea(it + 1L, "Idea $it", it, false), 1, "Words") }
        var state by mutableStateOf<IdeasUiState>(IdeasUiState.Loaded(rows))
        compose.setContent { OgmaTheme { IdeasScreen(state, {}, { _, _ -> }, {}, onMore = { opened++ }) } }
        compose.onNodeWithContentDescription("Backup and shortcuts").assertIsDisplayed().performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(59)
        compose.onNodeWithText("Idea 59").assertIsDisplayed()
        compose.onNodeWithContentDescription("Backup and shortcuts").assertIsDisplayed().performClick()
        compose.runOnIdle { state = IdeasUiState.Loaded(emptyList()) }
        compose.onNodeWithContentDescription("Backup and shortcuts").assertIsDisplayed().performClick()
        assertEquals(3, opened)
    }
}
