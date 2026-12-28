package app.ogma.core.transcription

import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpeechModelTest {
    @get:Rule val folder = TemporaryFolder()
    private val content = Random(1).nextBytes(300_000)
    private val sha = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
    private val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    private val ranges = mutableListOf<Int>()

    /** Cuts the first [cuts] answers short, like a lost connection. */
    private fun serve(cuts: Int = 0) = thread(isDaemon = true) {
        var left = cuts
        while (!server.isClosed) runCatching {
            server.accept().use { socket ->
                val lines = generateSequence(socket.getInputStream().bufferedReader()::readLine).takeWhile { it.isNotEmpty() }.toList()
                val from = lines.firstNotNullOfOrNull { Regex("Range: bytes=(\\d+)-").find(it)?.groupValues?.get(1)?.toInt() } ?: 0
                ranges += from
                val out = socket.getOutputStream()
                val status = if (from > 0) "206 Partial Content" else "200 OK"
                out.write("HTTP/1.1 $status\r\nContent-Length: ${content.size - from}\r\nConnection: close\r\n\r\n".toByteArray())
                out.write(content, from, if (left-- > 0) 100_000 else content.size - from)
                out.flush()
                // Closing at once can drop bytes the client has not read yet, so wait until it hangs up.
                socket.shutdownOutput()
                while (socket.getInputStream().read() >= 0) Unit
            }
        }
    }

    private fun model(sha256: String = sha) =
        SpeechModel(folder.root, ModelSource("http://127.0.0.1:${server.localPort}/model.bin", content.size.toLong(), sha256))

    @After fun close() = server.close()

    @Test fun `downloads, verifies and reports progress`() = runBlocking {
        serve()
        val model = model()
        val seen = mutableListOf<Float>()
        model.download { seen += it }
        assertTrue(model.ready.value)
        assertArrayEquals(content, model.file.readBytes())
        assertEquals(1f, seen.last())
    }

    @Test fun `a lost connection continues where it stopped`() = runBlocking {
        serve(cuts = 1)
        val model = model()
        assertThrows(IOException::class.java) { runBlocking { model.download {} } }
        assertFalse(model.ready.value)
        model.download {}
        assertTrue(ranges.last() > 0)
        assertArrayEquals(content, model.file.readBytes())
    }

    @Test fun `a file that isn't the expected one is thrown away`() {
        serve()
        val model = model(sha256 = "0".repeat(64))
        assertThrows(CorruptModelException::class.java) { runBlocking { model.download {} } }
        assertFalse(model.ready.value)
        assertEquals(emptyList<File>(), folder.root.listFiles()!!.toList())
    }

    @Test fun `sound descriptions are not words`() {
        assertEquals("Hola, qué tal.", tidy(" [Música] Hola,  qué tal. (risas) ♪"))
        assertEquals("", tidy("[BLANK_AUDIO]"))
    }
}
