package app.ogma.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val PERFORMANCE_RATE = 32_000

private fun hertz(midi: Double) = 440 * 2.0.pow((midi - 69) / 12)

/** Plays [notes] on a harp, with a bowed string under it as loud as [string]. Made from nothing but numbers. */
internal fun perform(notes: List<MelodyNote>, string: Float, rate: Int = PERFORMANCE_RATE): FloatArray {
    val out = FloatArray((((notes.lastOrNull()?.end ?: 0f) + 3) * rate).roundToInt())
    notes.forEach { pluck(out, rate, it, 0.5) }
    if (string > 0) bow(out, rate, notes, 0.42 * string)
    room(out, rate, 0.22f)
    val top = out.maxOfOrNull { abs(it) } ?: 0f
    if (top > 0) for (i in out.indices) out[i] *= 0.85f / top
    return out
}

/** A harp string: a burst of noise going round a loop that softens it. It rings on by itself. */
internal fun pluck(out: FloatArray, rate: Int, note: MelodyNote, gain: Double) {
    val f = hertz(note.midi.toDouble())
    val period = rate / f - 0.5
    val size = period.toInt()
    val part = period - size
    val force = note.velocity / 127.0
    var seed = 22222 + note.midi * 97
    var smooth = 0.0
    val noise = DoubleArray(size + 1) {
        // Rounded like a Double on purpose: this exact noise is what gives each string its color.
        seed = (seed * 1103515245.0 + 12345).toLong().toInt() and 0x7fffffff
        smooth += (0.25 + 0.5 * force) * (seed / 1073741823.0 - 1 - smooth)
        smooth
    }
    // Plucked away from the end of the string, which takes the harshness out.
    val spot = max(1, (size * 0.38).roundToInt())
    val line = DoubleArray(size + 1) { noise[it] - noise[(it + size + 1 - spot) % (size + 1)] }
    val mean = line.average()
    for (i in line.indices) line[i] -= mean
    val top = line.maxOf { abs(it) }.takeIf { it > 0 } ?: 1.0
    val ring = min(4.5, 2.2 + 220 / f)
    val loss = 10.0.pow(-3 / (f * ring))
    val start = (note.start * rate).roundToInt().coerceAtLeast(0)
    val length = min(out.size - start, (rate * ring).roundToInt())
    val level = gain * force / top
    var read = 0
    var last = 0.0
    for (i in 0 until length) {
        val now = line[read]
        val following = if (read == size) 0 else read + 1
        val between = now + (line[following] - now) * (1 - part)
        out[start + i] += (now * level * min(1.0, (length - i) / (rate * 0.05))).toFloat()
        line[read] = loss * (0.5 * between + 0.5 * last)
        last = between
        read = following
    }
}

private val DETUNE = doubleArrayOf(1.0, 1.0021, 0.9983)

/** A bowed string that lasts exactly as long as each note was held. Notes that touch are played in one stroke. */
internal fun bow(out: FloatArray, rate: Int, notes: List<MelodyNote>, gain: Double) {
    val strokes = mutableListOf<MutableList<MelodyNote>>()
    for (note in notes) {
        val last = strokes.lastOrNull()?.last()
        if (last != null && note.start - last.end < 0.06f && note.midi != last.midi) strokes.last() += note else strokes += mutableListOf(note)
    }
    for (stroke in strokes) {
        val from = stroke.first().start.toDouble()
        val sung = stroke.last().end - from
        val attack = min(0.09, sung * 0.35)
        val release = 0.14
        val start = (from * rate).roundToInt().coerceAtLeast(0)
        val length = min(out.size - start, ((sung + release) * rate).roundToInt())
        val phases = doubleArrayOf(0.0, 0.33, 0.71)
        var index = 0
        var pitch = stroke[0].midi.toDouble()
        var force = stroke[0].velocity / 127.0
        var dark = 0.0
        var darker = 0.0
        var lowest = 0.0
        val glide = 1 - exp(-1 / (rate * 0.012))
        val swell = 1 - exp(-1 / (rate * 0.03))
        val rumble = 1 - exp(-2 * PI * 150 / rate)
        var f = 0.0
        var open = 0.0
        for (i in 0 until length) {
            val t = i / rate.toDouble()
            while (index + 1 < stroke.size && from + t >= stroke[index + 1].start) index++
            val note = stroke[index]
            pitch += (note.midi - pitch) * glide
            force += (note.velocity / 127.0 - force) * swell
            // Pitch moves slowly enough to be worked out now and then instead of for every sample.
            if (i % 16 == 0) {
                val wave = 0.16 * ((from + t - note.start - 0.22) / 0.35).coerceIn(0.0, 1.0) * sin(2 * PI * 5.2 * t)
                f = hertz(pitch + wave)
                open = 1 - exp(-2 * PI * min(5200.0, 900 + f * 2.2 * (0.6 + force)) / rate)
            }
            var v = 0.0
            for (k in 0..2) {
                val step = f * DETUNE[k] / rate
                val p = (phases[k] + step) % 1
                phases[k] = p
                var saw = 2 * p - 1
                // Rounds the corner of the wave, which would whistle otherwise.
                if (p < step) {
                    val c = p / step
                    saw -= c + c - c * c - 1
                } else if (p > 1 - step) {
                    val c = (p - 1) / step
                    saw -= c * c + c + c + 1
                }
                v += saw / 3
            }
            dark += open * (v - dark)
            darker += open * (dark - darker)
            lowest += rumble * (darker - lowest)
            val fade = if (t > sung) max(0.0, 1 - (t - sung) / release).pow(2) else 1.0
            out[start + i] += ((darker - lowest * 0.6) * min(1.0, t / attack) * fade * gain * (0.45 + 0.55 * force)).toFloat()
        }
    }
}

/** A line of sound that comes back after a while. */
private class Delay(seconds: Double, rate: Int) {
    private val line = FloatArray((seconds * rate).roundToInt())
    private var at = 0
    var soft = 0f
    val now get() = line[at]
    fun put(value: Float) {
        line[at] = value
        at = if (at == line.size - 1) 0 else at + 1
    }
}

/** Puts [sound] in a small stone room. */
private fun room(sound: FloatArray, rate: Int, amount: Float) {
    val walls = listOf(0.0297, 0.0371, 0.0411, 0.0437).map { Delay(it, rate) }
    val keep = floatArrayOf(0.8f, 0.78f, 0.76f, 0.75f)
    val stones = listOf(0.005, 0.0017).map { Delay(it, rate) }
    for (i in sound.indices) {
        var wet = 0f
        for (k in 0..3) {
            val wall = walls[k]
            val v = wall.now
            wall.soft += 0.45f * (v - wall.soft)
            wall.put(sound[i] + wall.soft * keep[k])
            wet += v * 0.25f
        }
        for (k in 0..1) {
            val v = stones[k].now
            val inside = wet + v * 0.6f
            stones[k].put(inside)
            wet = v - inside * 0.6f
        }
        sound[i] += wet * amount
    }
}
