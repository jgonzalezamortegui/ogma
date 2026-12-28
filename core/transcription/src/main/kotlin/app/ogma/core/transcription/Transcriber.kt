package app.ogma.core.transcription

import android.content.res.AssetFileDescriptor
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Turns speech into text in the language that was spoken. Replace this to use another engine. */
interface Transcriber {
    /** @throws IOException when the recording or the engine can't be used. */
    suspend fun transcribe(recording: File): String

    /** Frees the memory held between recordings. It is taken again when needed. */
    suspend fun release()
}

internal class WhisperNative {
    /** The model is [length] bytes from [offset] in the open file [fd], which stays the caller's to close. */
    external fun open(fd: Int, offset: Long, length: Long): Long
    external fun transcribe(handle: Long, wav: String, threads: Int): ByteArray?
    external fun cancel(handle: Long)
    external fun close(handle: Long)

    companion object {
        init { System.loadLibrary("ogma_whisper") }
    }
}

/** Use from one coroutine at a time. */
internal class WhisperTranscriber(private val model: () -> AssetFileDescriptor, private val io: CoroutineDispatcher) : Transcriber {
    @Inject constructor(model: SpeechModel, io: CoroutineDispatcher) : this(model::open, io)

    private val native by lazy { WhisperNative() }
    private var handle = 0L

    override suspend fun transcribe(recording: File): String = coroutineScope {
        if (handle == 0L) handle = withContext(io) { open() }
        // Whisper blocks its thread, so cancelling has to be passed on by someone else.
        val watcher = launch { try { awaitCancellation() } finally { native.cancel(handle) } }
        val bytes = try {
            async(io) { native.transcribe(handle, recording.path, threads()) }.await()
        } finally {
            watcher.cancel()
        }
        ensureActive()
        tidy(bytes?.decodeToString() ?: throw IOException("Whisper could not read ${recording.name}"))
    }

    private fun open(): Long {
        val cpu = File("/proc/cpuinfo").readText()
        if (android.os.Build.SUPPORTED_ABIS.first() == "arm64-v8a" && ("asimddp" !in cpu || "asimdhp" !in cpu)) {
            throw IOException("This phone's processor is too old for Ogma's speech engine")
        }
        return model().use { native.open(it.parcelFileDescriptor.fd, it.startOffset, it.length) }
            .also { if (it == 0L) throw IOException("The speech model could not be opened") }
    }

    override suspend fun release() = withContext(io) {
        if (handle != 0L) native.close(handle)
        handle = 0
    }

    private fun threads() = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
}

private val soundEffect = Regex("""\[[^\]]*]|\([^)]*\)|♪""")

/** Whisper describes noises in brackets, such as [Music]. Those are not the speaker's words. */
internal fun tidy(text: String) = text.replace(soundEffect, " ").replace(Regex("""\s+"""), " ").trim()
