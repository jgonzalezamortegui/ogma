package app.ogma.core.audio

import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO)

    /** Speaks a constant tone, about 20 times faster than real time. */
    private class Tone(private val failAfter: Int = Int.MAX_VALUE) : PcmSource {
        val reads = AtomicInteger()
        @Volatile var running = false
        @Volatile var closed = false
        override fun start() { running = true }
        override fun stop() { running = false }
        override fun close() { closed = true }
        override fun read(buffer: ShortArray): Int {
            check(running) { "Read while paused" }
            Thread.sleep(4)
            if (reads.incrementAndGet() > failAfter) return -1
            buffer.fill(8000)
            return buffer.size
        }
    }

    private suspend fun Recorder.await(test: (RecorderState.Active) -> Boolean) =
        withTimeout(5_000) { state.first { it is RecorderState.Active && test(it) } } as RecorderState.Active

    @Test fun `what was heard is what is on disk`() = runBlocking {
        val tone = Tone()
        val recorder = Recorder({ tone }, Dispatchers.IO)
        val file = folder.newFile("a.wav")
        recorder.start(file, scope) {}
        recorder.await { it.elapsedMs > 1_000 }
        recorder.stop()
        val summary = summarizeWav(file)
        assertEquals((recorder.state.value as RecorderState.Active).elapsedMs, summary.durationMs)
        assertEquals(46, summary.levels.length)
        assertTrue(tone.closed)
    }

    @Test fun `pausing turns the microphone off and time stands still`() = runBlocking {
        val tone = Tone()
        val recorder = Recorder({ tone }, Dispatchers.IO)
        recorder.start(folder.newFile("a.wav"), scope) {}
        recorder.await { it.elapsedMs > 200 }
        recorder.togglePause()
        val paused = recorder.await { it.paused }
        assertTrue(!tone.running)
        Thread.sleep(60)
        assertEquals(paused, recorder.state.value)
        recorder.togglePause()
        recorder.await { !it.paused && it.elapsedMs > paused.elapsedMs }
        recorder.stop()
    }

    @Test fun `can finish while paused`() = runBlocking {
        val recorder = Recorder({ Tone() }, Dispatchers.IO)
        recorder.start(folder.newFile("a.wav"), scope) {}
        recorder.togglePause()
        recorder.await { it.paused }
        withTimeout(2_000) { recorder.stop() }
    }

    @Test fun `a failing microphone keeps what it heard`() = runBlocking {
        val interrupted = CompletableDeferred<Unit>()
        val file = folder.newFile("a.wav")
        Recorder({ Tone(failAfter = 6) }, Dispatchers.IO).start(file, scope) { interrupted.complete(Unit) }
        withTimeout(5_000) { interrupted.await() }
        assertEquals(6 * 85L, summarizeWav(file).durationMs)
    }

    @Test fun `a busy microphone leaves the recorder ready to try again`() {
        val recorder = Recorder({ throw IOException("busy") }, Dispatchers.IO)
        assertThrows(IOException::class.java) { runBlocking { recorder.start(folder.newFile(), scope) {} } }
        assertEquals(RecorderState.Idle, recorder.state.value)
    }

    @Test fun `a recording cut off by a crash can be repaired`() {
        val file = folder.newFile("a.wav")
        WavWriter(file).append(ShortArray(SAMPLE_RATE) { 8000 }, SAMPLE_RATE) // never closed
        repairWav(file)
        val bytes = file.readBytes()
        assertEquals(SAMPLE_RATE * 2, bytes.copyOfRange(40, 44).foldRight(0) { b, acc -> (acc shl 8) or (b.toInt() and 0xff) })
        assertEquals(1_000L, summarizeWav(file).durationMs)
    }

    @Test fun `trash can be undone or purged`() {
        val store = AudioStore(File(folder.root, "r"))
        val file = store.create().apply { writeText("x") }
        store.trash(file.name)
        assertTrue(store.recordings().isEmpty())
        store.restore(file.name)
        assertEquals(listOf(file), store.recordings())
        store.trash(file.name)
        store.purge(file.name)
        store.restore(file.name)
        assertTrue(store.recordings().isEmpty())
    }
}
