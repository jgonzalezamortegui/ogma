package app.ogma.core.transcription

import android.content.res.AssetFileDescriptor
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class ModelSource(val url: String, val bytes: Long, val sha256: String)

/** Whisper small, compressed. Pinned to one exact revision, so its contents can never change. */
internal val WhisperSmall = ModelSource(
    url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-small-q5_1.bin",
    bytes = 190_085_487,
    sha256 = "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",
)

/** The downloaded file was not the one expected, so it was thrown away. */
internal class CorruptModelException : IOException("The speech model did not match its fingerprint")

/**
 * The speech model. It comes inside the app if it was built with it, otherwise it is downloaded.
 * [file] is the downloaded one, and only ever exists complete and verified.
 */
class SpeechModel internal constructor(
    dir: File,
    private val source: ModelSource,
    private val inApp: (name: String) -> AssetFileDescriptor? = { null },
) {
    val file = File(dir, source.url.substringAfterLast('/'))
    private val part = File(dir, "${file.name}.part")
    private val oneAtATime = Mutex()
    private val comesWithApp = inApp(file.name)?.use { it.length == source.bytes } == true
    private val _ready = MutableStateFlow(comesWithApp || file.exists())
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        dir.mkdirs()
        // Left by a version without it. Nobody needs it twice.
        if (comesWithApp) listOf(file, part).forEach { it.delete() }
    }

    /** Close it after reading. */
    internal fun open(): AssetFileDescriptor =
        (if (comesWithApp) inApp(file.name) else null) ?: file.openWhole()

    /** Downloads what is missing, continuing where an earlier attempt stopped. */
    internal suspend fun download(onProgress: suspend (Float) -> Unit) = oneAtATime.withLock {
        if (comesWithApp || file.exists()) { _ready.value = true; return@withLock }
        if (part.length() > source.bytes) part.delete()
        if (part.length() < source.bytes) fetch(onProgress)
        if (part.length() < source.bytes) throw IOException("The connection ended early")
        if (sha256(part) != source.sha256) {
            part.delete()
            throw CorruptModelException()
        }
        if (!part.renameTo(file)) throw IOException("The speech model could not be stored")
        _ready.value = true
    }

    private suspend fun fetch(onProgress: suspend (Float) -> Unit) {
        val have = part.length()
        if (part.parentFile!!.usableSpace < source.bytes - have) throw IOException("Not enough free space")
        val connection = URL(source.url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        if (have > 0) connection.setRequestProperty("Range", "bytes=$have-")
        try {
            val resumed = when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> true
                HttpURLConnection.HTTP_OK -> false
                else -> throw IOException("The server answered $code")
            }
            RandomAccessFile(part, "rw").use { out ->
                if (!resumed) out.setLength(0)
                out.seek(out.length())
                val buffer = ByteArray(1 shl 16)
                var shown = -1
                connection.inputStream.use { input ->
                    while (out.filePointer <= source.bytes) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        val percent = (out.filePointer * 100 / source.bytes).toInt()
                        if (percent != shown) {
                            shown = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}

internal fun File.openWhole() = AssetFileDescriptor(ParcelFileDescriptor.open(this, ParcelFileDescriptor.MODE_READ_ONLY), 0, length())

private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
