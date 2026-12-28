package app.ogma.feature.record

import app.ogma.core.audio.AudioStore
import app.ogma.core.audio.AudioSummary
import app.ogma.core.audio.PcmSource
import app.ogma.core.audio.Recorder
import app.ogma.core.audio.RecorderState
import app.ogma.core.data.IdeaRepository
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingSessionTest {
    @get:Rule val folder = TemporaryFolder()
    private val store by lazy { AudioStore(File(folder.root, "r")) }
    private val notes = CopyOnWriteArrayList<Pair<String, Long?>>()

    private val unused = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IdeaRepository::class.java)) { _, method, _ ->
        error("${method.name} is not expected here")
    } as IdeaRepository
    private val repository = object : IdeaRepository by unused {
        override suspend fun addRecording(fileName: String, summary: AudioSummary, ideaId: Long?): Long {
            notes += fileName to ideaId
            return notes.size.toLong()
        }
        override suspend fun dropBlanks() = Unit
        override suspend fun audioFiles() = notes.map { it.first }.toSet()
    }

    private class Tone : PcmSource {
        override fun start() = Unit
        override fun stop() = Unit
        override fun close() = Unit
        override fun read(buffer: ShortArray): Int {
            Thread.sleep(4)
            buffer.fill(8000)
            return buffer.size
        }
    }

    private fun session(source: PcmSource.Factory = PcmSource.Factory { Tone() }) =
        RecordingSession(Recorder(source, Dispatchers.IO), store, repository, {}, CoroutineScope(Dispatchers.Default))

    private suspend fun RecordingSession.speak(ideaId: Long? = null) {
        start(ideaId)
        withTimeout(5_000) { state.first { it is RecorderState.Active && it.elapsedMs > 500 } }
    }

    @Test fun `finishing stores the note before asking where it belongs`() = runBlocking {
        val session = session()
        session.speak()
        session.finish()
        assertEquals(1, notes.size)
        assertEquals(1L, session.saved.value?.noteId)
        assertTrue(session.saved.value!!.marks.isNotEmpty())
        assertEquals(RecorderState.Idle, session.state.value)
    }

    @Test fun `recording inside an idea needs no question`() = runBlocking {
        val session = session()
        session.speak(ideaId = 9)
        session.finish()
        assertEquals(9L, notes.single().second)
        assertNull(session.saved.value)
    }

    @Test fun `finishing twice saves once`() = runBlocking {
        val session = session()
        session.speak()
        session.finish()
        session.finish()
        assertEquals(1, notes.size)
    }

    @Test fun `a discarded recording can be brought back`() = runBlocking {
        val session = session()
        session.speak(ideaId = 4)
        val discarded = session.discard()
        assertNotNull(discarded)
        assertTrue(notes.isEmpty() && store.recordings().isEmpty())
        session.restore(discarded!!)
        assertEquals(4L, notes.single().second)
        assertEquals(1, store.recordings().size)
    }

    @Test fun `an accidental double tap leaves nothing behind`() = runBlocking {
        val session = session()
        session.start(null)
        session.finish()
        assertEquals(RecordingProblem.TooShort, session.problem.value)
        assertTrue(notes.isEmpty() && store.recordings().isEmpty())
    }

    @Test fun `a busy microphone is reported and leaves no file`() = runBlocking {
        val session = session { throw IOException("busy") }
        session.start(null)
        assertEquals(RecordingProblem.MicrophoneUnavailable, session.problem.value)
        assertTrue(store.recordings().isEmpty())
    }

    @Test fun `recordings orphaned by a crash return to the inbox`() = runBlocking {
        val orphan = store.create().apply { writeBytes(ByteArray(44 + 32_000)) }
        val session = session()
        session.speak()
        session.finish()
        assertEquals(orphan.name to null, notes.first())
        assertEquals(2, notes.size)
    }
}
