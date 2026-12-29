package app.ogma.core.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.ogma.core.audio.AudioStore
import app.ogma.core.audio.AudioSummary
import app.ogma.core.database.OgmaDatabase
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import app.ogma.core.model.MelodySettings
import org.junit.Test

class IdeaRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, OgmaDatabase::class.java).build()
    private val dir = File(context.cacheDir, "test-audio").apply { deleteRecursively() }
    private val audio = AudioStore(dir)
    private val repository = OfflineIdeaRepository(db.ideaDao(), audio)

    @After fun close() = db.close()

    private suspend fun recording(ideaId: Long? = null): Pair<Long, File> {
        val file = audio.create().apply { writeText("sound") }
        return repository.addRecording(file.name, AudioSummary(1_000, "0f"), ideaId) to file
    }

    @Test fun unplacedRecordingWaitsInTheInbox() = runTest {
        val (id, _) = recording()
        assertNull(repository.observeSummaries().first().single().idea)
        assertEquals(listOf(id), repository.observeNotes(null).first().map { it.id })
    }

    @Test fun newIdeaIsNamedAfterItsFirstWords() = runTest {
        val note = repository.addTypedNote(null)
        repository.setText(note, "A lamp that slowly gets brighter.")
        val idea = repository.placeInNewIdea(note)
        assertEquals("A lamp that slowly", repository.observeIdea(idea).first()?.title)
        assertTrue(repository.observeNotes(null).first().isEmpty())
    }

    @Test fun deletedNoteComesBackWithItsAudio() = runTest {
        val (id, file) = recording()
        val deleted = repository.deleteNote(id)!!
        assertFalse(file.exists())
        repository.restore(deleted)
        assertTrue(file.exists())
        assertEquals(id, repository.observeNotes(null).first().single().id)
    }

    @Test fun purgedAudioIsGoneForGood() = runTest {
        repository.purge(repository.deleteNote(recording().first)!!)
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test fun deletedIdeaSendsNotesToInboxAndUndoBringsThemHome() = runTest {
        val idea = repository.createIdea()
        val (note, _) = recording(idea)
        val deleted = repository.deleteIdea(idea)!!
        assertEquals(listOf(note), repository.observeNotes(null).first().map { it.id })
        repository.restore(deleted)
        assertEquals(listOf(note), repository.observeNotes(idea).first().map { it.id })
    }

    @Test fun undoingANoteAfterItsIdeaIsGoneUsesTheInbox() = runTest {
        val idea = repository.createIdea()
        val deleted = repository.deleteNote(recording(idea).first)!!
        repository.deleteIdea(idea)
        repository.restore(deleted)
        assertEquals(1, repository.observeNotes(null).first().size)
    }

    @Test fun onlyUnwrittenThingsAreDropped() = runTest {
        repository.createIdea()
        repository.addTypedNote(null)
        val kept = repository.createIdea().also { recording(it) }
        repository.dropBlanks()
        assertEquals(listOf(kept), repository.observeSummaries().first().map { it.idea?.id })
    }

    @Test fun transcriptNamesAnUnnamedIdeaButNotANamedOne() = runTest {
        val idea = repository.createIdea()
        val (first, _) = recording(idea)
        repository.finishTranscription(first, "Una caminata por el barrio donde")
        assertEquals("Una caminata por el", repository.observeIdea(idea).first()?.title)
        repository.finishTranscription(recording(idea).first, "Something else entirely now")
        assertEquals("Una caminata por el", repository.observeIdea(idea).first()?.title)
    }

    @Test fun transcriptNeverReplacesWhatWasTyped() = runTest {
        val (id, _) = recording()
        repository.setText(id, "My own words")
        repository.finishTranscription(id, "Spoken words")
        assertEquals("My own words\n\nSpoken words", repository.observeNote(id).first()?.text)
    }

    @Test fun queueHoldsOnlyWaitingRecordingsNewestFirst() = runTest {
        repository.addTypedNote(null)
        val (old, _) = recording()
        val (new, _) = recording()
        assertEquals(2, repository.observeQueueLength().first())
        assertEquals(new, repository.nextToTranscribe()?.id)
        repository.startTranscription(new)
        assertEquals(old, repository.nextToTranscribe()?.id)
    }

    @Test fun aMelodyIsNeverSearchedForWords() = runTest {
        val idea = repository.createIdea()
        val (id, _) = recording(idea)
        repository.startTranscription(id)
        repository.setText(id, "invented while singing")
        repository.startMelody(id)
        assertEquals(0, repository.observeQueueLength().first())
        assertEquals(null, repository.nextToTranscribe())
        // It was already being listened to.
        repository.finishTranscription(id, "la la la")
        repository.setText(id, "Chorus, in D")
        val melody = repository.observeNote(id).first()!!
        assertEquals("Chorus, in D" to MelodySettings(), melody.text to melody.melody)
        assertEquals("", repository.observeIdea(idea).first()?.title)
        assertEquals(true, repository.observeSummaries().first().single().latestIsMelody)

        repository.setMelody(id, MelodySettings(string = 7f, hold = 0.1f))
        assertEquals(MelodySettings(1f, 0.1f), repository.observeNote(id).first()?.melody)

        repository.setMelody(id, null)
        assertEquals(id, repository.nextToTranscribe()?.id)
        repository.finishTranscription(id, "Words")
        assertEquals("Chorus, in D\n\nWords", repository.observeNote(id).first()?.text)
        // Once transcribed, going back and forth doesn't add the words twice.
        repository.setMelody(id, MelodySettings())
        repository.setMelody(id, null)
        assertEquals(null, repository.nextToTranscribe())
    }

    @Test fun undoingADeleteDuringTranscriptionQueuesItAgain() = runTest {
        val (id, _) = recording()
        repository.startTranscription(id)
        repository.restore(repository.deleteNote(id)!!)
        assertEquals(id, repository.nextToTranscribe()?.id)
    }
}
