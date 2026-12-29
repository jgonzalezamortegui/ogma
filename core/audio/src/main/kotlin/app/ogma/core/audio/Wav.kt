package app.ogma.core.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

/** 16 kHz mono is what Whisper listens to, so recordings never need converting. */
const val SAMPLE_RATE = 16_000
private const val HEADER = 44
private const val BYTES_PER_SAMPLE = 2

/** Appends to disk as it goes. If the app dies, only the sizes in the header are wrong: see [repairWav]. */
internal class WavWriter(file: File) : AutoCloseable {
    private val out = RandomAccessFile(file, "rw").apply {
        setLength(0)
        write(header(0))
    }

    fun append(samples: ShortArray, count: Int) {
        val bytes = ByteBuffer.allocate(count * BYTES_PER_SAMPLE).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asShortBuffer().put(samples, 0, count)
        out.write(bytes.array())
    }

    override fun close() = out.use { it.finishHeader() }
}

fun repairWav(file: File) = RandomAccessFile(file, "rw").use { it.finishHeader() }

private fun RandomAccessFile.finishHeader() {
    val data = (length() - HEADER).coerceAtLeast(0)
    seek(0)
    write(header((data - data % BYTES_PER_SAMPLE).toInt()))
}

private fun header(dataSize: Int, rate: Int = SAMPLE_RATE): ByteArray = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN)
    .put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVEfmt ".toByteArray())
    .putInt(16).putShort(1).putShort(1)
    .putInt(rate).putInt(rate * BYTES_PER_SAMPLE)
    .putShort(BYTES_PER_SAMPLE.toShort()).putShort(16)
    .put("data".toByteArray()).putInt(dataSize).array()

/** All the samples of a recording made by Ogma. */
internal fun readWav(file: File): ShortArray {
    val bytes = file.readBytes()
    val samples = ShortArray((bytes.size - HEADER).coerceAtLeast(0) / BYTES_PER_SAMPLE)
    if (samples.isNotEmpty()) {
        ByteBuffer.wrap(bytes, HEADER, samples.size * BYTES_PER_SAMPLE).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
    }
    return samples
}

/** [samples] go from -1 to 1. */
internal fun writeWav(file: File, samples: FloatArray, rate: Int) = file.outputStream().buffered(1 shl 16).use { out ->
    out.write(header(samples.size * BYTES_PER_SAMPLE, rate))
    for (sample in samples) {
        val value = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt()
        out.write(value)
        out.write(value shr 8)
    }
}

/** [levels] is the shape of the recording: one hex digit of loudness per slice. */
data class AudioSummary(val durationMs: Long, val levels: String)

fun summarizeWav(file: File, slices: Int = 46): AudioSummary {
    val samples = ((file.length() - HEADER).coerceAtLeast(0) / BYTES_PER_SAMPLE)
    if (samples == 0L) return AudioSummary(0, "")
    val perSlice = (samples / slices).coerceAtLeast(1)
    val levels = StringBuilder()
    file.inputStream().buffered(1 shl 16).use { input ->
        input.skipNBytes(HEADER.toLong())
        // A slice is judged by up to a quarter second from its start, so long recordings stay quick to read.
        val window = ShortArray(minOf(perSlice, SAMPLE_RATE / 4L).toInt())
        val bytes = ByteArray(window.size * BYTES_PER_SAMPLE)
        while (levels.length < slices) {
            val read = input.readNBytes(bytes, 0, bytes.size) / BYTES_PER_SAMPLE
            if (read == 0) break
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(window, 0, read)
            levels.append((loudness(window, read) * 15).toInt().digitToChar(16))
            val rest = (perSlice - window.size) * BYTES_PER_SAMPLE
            if (rest > 0) input.skip(rest)
        }
    }
    return AudioSummary(samples * 1000 / SAMPLE_RATE, levels.toString())
}

/** 0 for a quiet room, 1 for a raised voice, following decibels the way ears do. */
internal fun loudness(samples: ShortArray, count: Int): Float {
    if (count == 0) return 0f
    var sum = 0.0
    for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
    val rms = sqrt(sum / count) / Short.MAX_VALUE
    return if (rms <= 0.0) 0f else ((20 * log10(rms) + 50) / 40).toFloat().coerceIn(0f, 1f)
}
