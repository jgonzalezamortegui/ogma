package app.ogma.core.transcription

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Needs the real model: adb push ggml-small-q5_1.bin /data/local/tmp/. Skipped without it. */
class WhisperTest {
    private val model = File("/data/local/tmp/ggml-small-q5_1.bin").also { assumeTrue("No model on device", it.canRead()) }
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun speech(name: String) = File(instrumentation.targetContext.cacheDir, name).apply {
        instrumentation.context.assets.open(name).use { input -> outputStream().use(input::copyTo) }
    }

    private fun hear(name: String): String = runBlocking {
        val whisper = WhisperTranscriber(model::openWhole, Dispatchers.IO)
        try { withTimeout(2.minutes) { whisper.transcribe(speech(name)) } } finally { whisper.release() }
    }

    @Test fun englishStaysEnglish() = hear("en.wav").lowercase().let {
        println("OGMA en: $it")
        listOf("lamp", "slowly", "brighter", "evening").forEach { word -> assertTrue(it, word in it) }
    }

    @Test fun spanishStaysSpanish() = hear("es.wav").lowercase().let {
        println("OGMA es: $it")
        listOf("caminata", "barrio", "esquina", "historia", "vivió").forEach { word -> assertTrue(it, word in it) }
    }

    @Test fun cancellingStopsWhisperQuickly() = runBlocking {
        val whisper = WhisperTranscriber(model::openWhole, Dispatchers.IO)
        val job = async { whisper.transcribe(speech("en.wav")) }
        delay(1_500)
        job.cancel()
        withTimeout(10_000) { try { job.await() } catch (_: CancellationException) { } }
        whisper.release()
    }

    @Test fun aMissingRecordingIsAnErrorNotACrash() {
        val whisper = WhisperTranscriber(model::openWhole, Dispatchers.IO)
        assertThrows(IOException::class.java) { runBlocking { whisper.transcribe(File("/nope.wav")) } }
        runBlocking { whisper.release() }
    }
}
