package app.ogma.core.transcription

import app.ogma.core.audio.AudioStore
import app.ogma.core.data.IdeaRepository
import app.ogma.core.model.Note
import app.ogma.core.model.TranscriptionStatus
import app.ogma.core.model.TranscriptionStatus.Failed
import app.ogma.core.model.TranscriptionStatus.Pending
import app.ogma.core.model.TranscriptionStatus.Ready
import app.ogma.core.model.TranscriptionStatus.Running
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TranscriptionQueueTest {
    @get:Rule val folder = TemporaryFolder()
    private val notes = linkedMapOf<Long, Note>()
    private var released = 0

    private val unused = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IdeaRepository::class.java)) { _, method, _ ->
        error("${method.name} is not expected here")
    } as IdeaRepository
    private val repository = object : IdeaRepository by unused {
        override suspend fun nextToTranscribe() = notes.values.firstOrNull { it.status == Pending }
        override suspend fun queueTranscription(noteId: Long) = set(noteId, Pending)
        override suspend fun startTranscription(noteId: Long) = set(noteId, Running)
        override suspend fun failTranscription(noteId: Long) = set(noteId, Failed)
        override suspend fun finishTranscription(noteId: Long, text: String) {
            notes[noteId] = notes.getValue(noteId).copy(text = text, status = Ready)
        }
        override suspend fun failInterruptedTranscriptions() = notes.values.filter { it.status == Running }.forEach { set(it.id, Failed) }
        private fun set(id: Long, status: TranscriptionStatus) { notes[id] = notes.getValue(id).copy(status = status) }
    }

    private fun queue(hear: suspend (File) -> String) = TranscriptionQueue(
        repository, AudioStore(folder.root),
        object : Transcriber {
            override suspend fun transcribe(recording: File) = hear(recording)
            override suspend fun release() { released++ }
        },
    )

    private fun waiting(id: Long, levels: String = "0f8", status: TranscriptionStatus = Pending) {
        notes[id] = Note(id, null, "", "$id.wav", 1_000, levels, status)
    }

    @Test fun `one bad recording doesn't stop the others`() = runTest {
        waiting(1); waiting(2); waiting(3)
        queue { if (it.name == "2.wav") throw IOException() else "words ${it.name}" }.drain()
        assertEquals(listOf(Ready, Failed, Ready), notes.values.map { it.status })
        assertEquals("words 3.wav", notes[3]?.text)
        assertEquals(1, released)
    }

    @Test fun `silence is never sent to be imagined`() = runTest {
        waiting(1, levels = "0000")
        queue { error("Should not listen") }.drain()
        assertEquals(Ready, notes[1]?.status)
        assertEquals("", notes[1]?.text)
    }

    @Test fun `being stopped puts the recording back in the queue`() = runTest {
        waiting(1)
        val job = launch { queue { awaitCancellation() }.drain() }
        runCurrent()
        assertEquals(Running, notes[1]?.status)
        job.cancel()
        runCurrent()
        assertEquals(Pending, notes[1]?.status)
        assertEquals(1, released)
    }

    @Test fun `a recording that killed the app waits to be asked again`() = runTest {
        waiting(1, status = Running)
        queue { error("Should not listen") }.drain()
        assertEquals(Failed, notes[1]?.status)
        assertTrue(released > 0)
    }
}
