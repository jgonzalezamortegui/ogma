package app.ogma.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** One note of a melody, from [start] to [end] in seconds. [midi] is its key, where 69 is the A of 440 Hz. */
data class MelodyNote(val midi: Int, val start: Float, val end: Float, val velocity: Int)

private const val HOP = 0.01
private const val LOWEST = 65.0
private const val HIGHEST = 1050.0

/** Below this, a voice sits where the harp sounds dull. */
private const val LOW_VOICE = 55f

/** The pitch of a voice every 10 ms. [midi] has fractions, and is NaN where nobody sings. [db] is the loudness. */
internal class Contour(val midi: FloatArray, val db: FloatArray, val offset: Double) {
    val size get() = midi.size
    fun time(frame: Int) = (offset + frame * HOP).toFloat()
    val sung by lazy { midi.filter { !it.isNaN() }.sorted() }
}

/** Finds the pitch with the YIN method: how far the sound must be shifted to match itself again. */
internal fun findPitch(samples: ShortArray, rate: Int): Contour {
    val hop = (rate * HOP).roundToInt()
    val longest = ceil(rate / LOWEST).toInt()
    val shortest = floor(rate / HIGHEST).toInt()
    val count = max(0, (samples.size - 2 * longest - 3 + hop) / hop)
    val midi = FloatArray(count) { Float.NaN }
    val db = FloatArray(count)
    val diff = FloatArray(longest + 2)
    val x = FloatArray(2 * longest + 2)
    var peak = -120f
    for (frame in 0 until count) {
        val at = frame * hop
        for (i in x.indices) x[i] = samples[at + i] / 32768f
        var energy = 0f
        for (i in 0 until longest) energy += x[i] * x[i]
        db[frame] = 10 * log10(energy / longest + 1e-12f)
        peak = max(peak, db[frame])
        var running = 0f
        diff[0] = 1f
        for (shift in 1..longest + 1) {
            var sum = 0f
            for (i in 0 until longest) {
                val d = x[i] - x[i + shift]
                sum += d * d
            }
            running += sum
            diff[shift] = if (running > 0) sum * shift / running else 1f
        }
        // The first dip that is deep enough. A later one would be an octave too low.
        var shift = (shortest..longest).firstOrNull { diff[it] < 0.15f } ?: (shortest..longest).minBy { diff[it] }
        while (shift < longest && diff[shift + 1] < diff[shift]) shift++
        if (diff[shift] < 0.3f) {
            val before = diff[shift - 1]
            val after = diff[shift + 1]
            val bend = before - 2 * diff[shift] + after
            val exact = shift + if (bend > 0) (before - after) / (2 * bend) else 0f
            midi[frame] = (69 + 12 * log2(rate / exact / 440.0)).toFloat()
        }
    }
    val floor = max(peak - 38, -62f)
    for (frame in 0 until count) if (db[frame] < floor) midi[frame] = Float.NaN
    return Contour(midi, db, longest / rate.toDouble())
}

/** How far from concert pitch the person sings as a whole, from -0.5 to 0.5 semitones. */
private fun Contour.tuning(): Float {
    var x = 0.0
    var y = 0.0
    for (pitch in sung) {
        x += cos(2 * PI * pitch)
        y += sin(2 * PI * pitch)
    }
    return (atan2(y, x) / (2 * PI)).toFloat()
}

/**
 * Draws the steadiest line of semitones through the pitch. Straying from the voice has a cost, and so has every
 * change of note: [hold] seconds of being one semitone off. That way vibrato and slides don't become notes.
 * A low voice comes out an octave higher.
 */
internal fun Contour.notes(hold: Float): List<MelodyNote> {
    if (sung.isEmpty()) return emptyList()
    val shift = tuning()
    val low = floor(sung.first()).toInt() - 1
    val rest = ceil(sung.last()).toInt() - low + 2
    val change = hold / HOP.toFloat()
    val back = Array(size) { ShortArray(rest + 1) }
    var cost = FloatArray(rest + 1)
    var next = FloatArray(rest + 1)
    for (frame in 0 until size) {
        val cheapest = cost.indices.minBy { cost[it] }
        val least = cost[cheapest]
        for (state in 0..rest) {
            // Counted from the cheapest, so the numbers stay small and exact in long recordings.
            val stay = cost[state] - least
            back[frame][state] = (if (stay <= change) state else cheapest).toShort()
            val pitch = midi[frame]
            next[state] = min(stay, change) + when {
                state == rest -> if (pitch.isNaN()) 0f else 1f
                pitch.isNaN() -> 1.2f
                else -> min(abs(pitch - shift - (low + state)), 2f)
            }
        }
        cost = next.also { next = cost }
    }
    val path = IntArray(size)
    var state = cost.indices.minBy { cost[it] }
    for (frame in size - 1 downTo 0) {
        path[frame] = state
        state = back[frame][state].toInt()
    }

    val raise = if (sung[sung.size / 2] < LOW_VOICE) 12 else 0
    val found = mutableListOf<Pair<MelodyNote, Float>>()
    var from = 0
    while (from < size) {
        var to = from + 1
        while (to < size && path[to] == path[from] && (path[from] == rest || !struckAgain(to, from))) to++
        if (path[from] != rest && (to - from) * HOP >= 0.09) {
            val loud = db.copyOfRange(from, to).also { it.sort() }[(to - from) / 2]
            val half = HOP.toFloat() / 2
            found += MelodyNote(low + path[from] + raise, time(from) - half, time(to - 1) + half, 0) to loud
        }
        from = to
    }
    val top = found.maxOfOrNull { it.second } ?: return emptyList()
    return found.map { (note, loud) -> note.copy(velocity = (104 + (loud - top) * 2.4f).roundToInt().coerceIn(45, 112)) }
}

/** The same note sung twice, "la la", shows as a short dip in loudness. */
private fun Contour.struckAgain(at: Int, since: Int): Boolean {
    if (at - since < 9 || at + 9 > size) return false
    val here = db[at]
    if (db[at - 1] < here || db[at + 1] < here) return false
    val before = (at - 8 until at).maxOf { db[it] }
    val after = (at + 1..at + 8).maxOf { db[it] }
    return min(before, after) - here > 6
}
