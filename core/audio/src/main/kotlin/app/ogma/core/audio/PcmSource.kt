package app.ogma.core.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException
import javax.inject.Inject

/** Where sound comes from. The microphone in the app, plain numbers in tests. */
interface PcmSource : AutoCloseable {
    fun start()
    fun stop()

    /** Blocks until [buffer] has sound. Returns how many samples were read, or less than 1 on failure. */
    fun read(buffer: ShortArray): Int

    fun interface Factory { fun open(): PcmSource }
}

internal class Microphone private constructor(private val record: AudioRecord) : PcmSource {
    override fun start() {
        record.startRecording()
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw IOException("Microphone is busy")
    }
    override fun stop() = record.stop()
    override fun read(buffer: ShortArray) = record.read(buffer, 0, buffer.size)
    override fun close() = record.release()

    class Factory @Inject constructor() : PcmSource.Factory {
        @SuppressLint("MissingPermission") // Checked by the screen before recording can start.
        override fun open(): PcmSource {
            val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SAMPLE_RATE * 2),
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                throw IOException("Microphone is not available")
            }
            return Microphone(record)
        }
    }
}
