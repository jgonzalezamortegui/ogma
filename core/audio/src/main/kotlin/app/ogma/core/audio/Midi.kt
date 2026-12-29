package app.ogma.core.audio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.roundToInt

private const val TICKS = 480
private const val BPM = 120
private const val HARP = 46

/** [notes] as a MIDI file with one instrument. The tempo is only a ruler: the notes keep the time they were sung in. */
fun midiFile(notes: List<MelodyNote>): ByteArray {
    fun ticks(seconds: Float) = (seconds * BPM / 60.0 * TICKS).roundToInt().coerceAtLeast(0)
    // At the same moment a note ends before the next one starts.
    val events = notes.flatMap { note ->
        val start = ticks(note.start)
        listOf(
            Triple(start, 1, byteArrayOf(0x90.toByte(), note.midi.toByte(), note.velocity.toByte())),
            Triple(ticks(note.end).coerceAtLeast(start + 1), 0, byteArrayOf(0x80.toByte(), note.midi.toByte(), 0)),
        )
    }.sortedWith(compareBy({ it.first }, { it.second }))

    val track = ByteArrayOutputStream()
    val beat = 60_000_000 / BPM
    track.write(byteArrayOf(0, 0xFF.toByte(), 0x51, 3, (beat shr 16).toByte(), (beat shr 8).toByte(), beat.toByte()))
    track.write(byteArrayOf(0, 0xC0.toByte(), HARP.toByte()))
    var last = 0
    for ((tick, _, message) in events) {
        track.writeLength(tick - last)
        track.write(message)
        last = tick
    }
    track.write(byteArrayOf(0, 0xFF.toByte(), 0x2F, 0))
    return ByteBuffer.allocate(22 + track.size())
        .put("MThd".toByteArray()).putInt(6).putShort(0).putShort(1).putShort(TICKS.toShort())
        .put("MTrk".toByteArray()).putInt(track.size()).put(track.toByteArray()).array()
}

/** Seven bits at a time, the highest first. Every byte but the last is flagged. */
private fun ByteArrayOutputStream.writeLength(value: Int) {
    for (shift in intArrayOf(21, 14, 7)) if (value shr shift > 0) write((value shr shift and 0x7F) or 0x80)
    write(value and 0x7F)
}
