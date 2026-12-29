package app.ogma.core.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.ogma.core.audio.AudioStore
import app.ogma.core.audio.AudioSummary
import app.ogma.core.database.OgmaDatabase
import app.ogma.core.model.MelodySettings
import app.ogma.core.model.TranscriptionStatus
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scratch = File(context.cacheDir, "test-restore")

    private inner class Phone(name: String) {
        val audio = AudioStore(File(context.cacheDir, "test-$name").apply { deleteRecursively() })
        val dao = Room.inMemoryDatabaseBuilder(context, OgmaDatabase::class.java).build().ideaDao()
        val repository = OfflineIdeaRepository(dao, audio)
        val backup = Backup(dao, audio, Dispatchers.IO)

        suspend fun record(ideaId: Long?, sound: String): Long {
            delay(2)
            val file = audio.create().apply { writeText(sound) }
            return repository.addRecording(file.name, AudioSummary(1_000, "0F8c"), ideaId)
        }

        suspend fun save() = ByteArrayOutputStream().also { backup.write(it) }.toByteArray()
        suspend fun restore(file: ByteArray) = backup.restore(file.inputStream(), scratch)
        suspend fun titles() = dao.allIdeas().map { it.title }
    }

    private suspend fun Phone.fill(): Long {
        val idea = repository.createIdea()
        repository.renameIdea(idea, "Jardín")
        repository.setColor(idea, 3)
        repository.setPinned(idea, true)
        repository.finishTranscription(record(idea, "one"), "Piedras")
        repository.startTranscription(record(null, "two"))
        return idea
    }

    @Test fun everythingArrivesOnANewPhone() = runBlocking {
        val file = Phone("a").apply { fill() }.save()
        val b = Phone("b")
        repeat(5) { b.repository.createIdea() }
        b.repository.dropBlanks()
        assertEquals(Restored(1, 2), b.restore(file))
        val idea = b.dao.allIdeas().single()
        assertEquals(listOf("Jardín", 3, true), listOf(idea.title, idea.colorIndex, idea.pinned))
        val note = b.repository.observeNotes(idea.id).first().single()
        assertEquals("Piedras", note.text)
        assertEquals("0F8c", note.levels)
        assertEquals(Restored(0, 0), b.restore(file))
        assertEquals("one", b.audio.file(note.audioFile!!).readText())
        assertEquals(TranscriptionStatus.Pending, b.repository.observeNotes(null).first().single().status)
        assertFalse(scratch.exists())
    }

    @Test fun restoringNeverChangesOrRepeatsWhatIsHere() = runBlocking {
        val a = Phone("a")
        val idea = a.fill()
        val file = a.save()
        a.repository.renameIdea(idea, "Night garden")
        assertEquals(Restored(0, 0), a.restore(file))
        a.repository.deleteNote(a.repository.observeNotes(idea).first().single().id)
        assertEquals(Restored(0, 1), a.restore(file))
        assertEquals(listOf("Night garden"), a.titles())
        val back = a.repository.observeNotes(idea).first().single()
        assertEquals("one", a.audio.file(back.audioFile!!).readText())
    }

    @Test fun theInboxColorTravelsButNeverReplacesOne() = runBlocking {
        val a = Phone("a").apply { fill() }
        a.repository.setInboxColor(3)
        assertEquals(3, a.repository.observeSummaries().first().first().inboxColor)
        val b = Phone("b")
        b.restore(a.save())
        assertEquals(3, b.repository.observeInboxColor().first())
        b.repository.setInboxColor(1)
        b.restore(a.save())
        assertEquals(1, b.repository.observeInboxColor().first())
        b.repository.setInboxColor(null)
        assertEquals(null, b.repository.observeInboxColor().first())
    }

    @Test fun aMelodyArrivesWithItsSettings() = runBlocking {
        val a = Phone("a")
        val id = a.record(null, "la")
        a.repository.setMelody(id, MelodySettings(0.3f, 0.12f))
        val b = Phone("b")
        b.restore(a.save())
        assertEquals(MelodySettings(0.3f, 0.12f), b.repository.observeNotes(null).first().single().melody)
        assertEquals(null, b.repository.nextToTranscribe())
    }

    @Test fun aTakenFileNameIsNeverOverwritten() = runBlocking {
        val a = Phone("a").apply { fill() }
        val b = Phone("b")
        val name = a.dao.audioFiles().first()
        b.audio.file(name).writeText("mine")
        b.restore(a.save())
        assertEquals("mine", b.audio.file(name).readText())
        assertEquals(setOf("one", "two"), b.dao.audioFiles().map { b.audio.file(it).readText() }.toSet())
    }

    @Test fun brokenOrForeignFilesAreRefusedAndLeaveNoTrace() = runBlocking {
        val whole = Phone("a").apply { fill() }.save()
        val b = Phone("b")
        val foreign = ByteArrayOutputStream().also { out -> ZipOutputStream(out).use { it.putNextEntry(ZipEntry("../evil.wav")); it.write(1) } }
        listOf("hello".toByteArray(), ByteArray(0), foreign.toByteArray(), whole.copyOf(whole.size / 4), whole.copyOf(whole.size / 2)).forEach {
            assertThrows(NotABackupException::class.java) { runBlocking { b.restore(it) } }
        }
        val newer = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { it.putNextEntry(ZipEntry("ogma.json")); it.write("""{"format":99,"shape":"new"}""".toByteArray()) }
        }
        assertThrows(NewerBackupException::class.java) { runBlocking { b.restore(newer.toByteArray()) } }
        assertTrue(b.titles().isEmpty() && b.audio.recordings().isEmpty() && !scratch.exists())
    }

    @Test fun searchAndMarkdownReadWhatIsStored() = runBlocking {
        val a = Phone("a").apply { fill() }
        assertEquals("Jardín", a.repository.search("piedras").first().single().summary.idea?.title)
        val text = a.backup.markdown({ it ?: "Inbox" }, { "Recording" })
        assertEquals("# Inbox\n\n*Recording*\n\n# Jardín\n\nPiedras\n", text)
    }
}
