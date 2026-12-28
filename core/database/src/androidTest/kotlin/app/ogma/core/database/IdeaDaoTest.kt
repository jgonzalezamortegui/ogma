package app.ogma.core.database

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IdeaDaoTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        OgmaDatabase::class.java,
    ).build()
    private val dao = db.ideaDao()

    @After fun close() = db.close()

    @Test fun pinnedIdeasComeFirstThenNewest() = runTest {
        dao.insert(IdeaEntity(title = "old pinned", colorIndex = 0, pinned = true, createdAt = 1))
        dao.insert(IdeaEntity(title = "older", colorIndex = 0, createdAt = 2))
        dao.insert(IdeaEntity(title = "newest", colorIndex = 0, createdAt = 3))
        assertEquals(listOf("old pinned", "newest", "older"), dao.observeIdeas().first().map { it.idea.title })
    }

    @Test fun summaryCountsNotesAndShowsTheLatest() = runTest {
        val id = dao.insert(IdeaEntity(title = "lamp", colorIndex = 0, createdAt = 1))
        dao.insert(NoteEntity(ideaId = id, text = "first", createdAt = 1))
        dao.insert(NoteEntity(ideaId = id, text = "second", createdAt = 2))
        val row = dao.observeIdeas().first().single()
        assertEquals(2, row.noteCount)
        assertEquals("second", row.latestText)
    }

    @Test fun removingAnIdeaNeverLosesItsNotes() = runTest {
        val idea = IdeaEntity(id = 7, title = "lamp", colorIndex = 0, createdAt = 1)
        dao.insert(idea)
        dao.insert(NoteEntity(ideaId = 7, text = "keep me", createdAt = 1))
        assertEquals(0, dao.observeInbox().first().noteCount)
        dao.delete(idea)
        assertEquals(InboxStats(1, "keep me", 0, ""), dao.observeInbox().first())
    }
}
