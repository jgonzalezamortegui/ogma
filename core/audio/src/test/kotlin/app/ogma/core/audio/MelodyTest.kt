package app.ogma.core.audio

import app.ogma.core.model.MelodySettings
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MelodyTest {
    @get:Rule val folder = TemporaryFolder()

    /** Key, seconds, and the silence after it. */
    private val tune = listOf(
        Triple(62, .5, .03), Triple(65, .25, .0), Triple(67, .25, .0), Triple(69, 1.2, .08), Triple(69, .3, .05), Triple(69, .3, .05),
        Triple(72, .15, .0), Triple(70, .15, .0), Triple(69, .6, .3), Triple(67, .4, .0), Triple(65, .4, .0), Triple(62, 2.0, .0),
    )

    /** An imitation of someone singing [tune]. The strings of numbers are in semitones, seconds and loudness. */
    private fun sing(up: Int = 0, off: Double = .0, vibrato: Double = .35, noise: Double = .002, breath: Double = .01): Pair<ShortArray, List<MelodyNote>> {
        var t = .4
        val truth = tune.map { (key, length, gap) -> MelodyNote(key + up, t.toFloat(), (t + length).toFloat(), 0).also { t += length + gap } }
        val random = Random(7)
        var phase = .0
        var pitch = truth[0].midi.toDouble()
        var loud = .0
        var k = 0
        val sound = ShortArray(((t + .5) * SAMPLE_RATE).toInt()) { i ->
            val s = i / SAMPLE_RATE.toDouble()
            while (k + 1 < truth.size && s >= truth[k + 1].start) k++
            val note = truth[k]
            pitch += (note.midi - pitch) * (1 - exp(-1 / (SAMPLE_RATE * .017)))
            loud += ((if (s >= note.start && s < note.end) 1 else 0) - loud) * (1 - exp(-1 / (SAMPLE_RATE * .012)))
            val sway = vibrato * ((s - note.start - .2) / .3).coerceIn(.0, 1.0) * sin(2 * PI * 5.5 * s)
            val f = 440 * 2.0.pow((pitch + off + sway - 69) / 12)
            phase += f / SAMPLE_RATE
            var v = .0
            for (h in 1..11) if (h * f < 7000) v += (1 + 3 * exp(-((h * f - 700) / 200).pow(2))) / h * sin(2 * PI * h * phase)
            ((loud * (v * .1 + breath * random.nextDouble(-1.0, 1.0)) + noise * random.nextDouble(-1.0, 1.0)) * 32767).toInt().toShort()
        }
        return sound to truth
    }

    private fun check(name: String, song: Pair<ShortArray, List<MelodyNote>>, raised: Int = 0) {
        val found = findPitch(song.first, SAMPLE_RATE).notes(.08f)
        assertEquals(name, song.second.map { it.midi + raised }, found.map { it.midi })
        song.second.zip(found) { sung, heard ->
            assertEquals("$name start", sung.start, heard.start, .06f)
            assertEquals("$name length", sung.end - sung.start, heard.end - heard.start, .08f)
        }
    }

    @Test fun `finds every note and how long it was held`() {
        check("plain", sing())
        check("high", sing(up = 10))
        check("flat", sing(off = -.3))
        check("sharp", sing(off = .45))
        check("vibrato", sing(vibrato = .7))
        check("noisy", sing(noise = .02))
        check("breathy", sing(breath = .06))
    }

    @Test fun `a low voice is played an octave higher`() = check("low", sing(up = -19), raised = 12)

    @Test fun `more hold joins short notes`() {
        val contour = findPitch(sing().first, SAMPLE_RATE)
        assertTrue(contour.notes(.2f).size < contour.notes(.05f).size)
    }

    @Test fun `silence and tiny recordings have no melody`() {
        for (size in listOf(0, 1, 100, 16_000)) assertEquals(emptyList<MelodyNote>(), findPitch(ShortArray(size), SAMPLE_RATE).notes(.08f))
        assertTrue(perform(emptyList(), .6f).all { it == 0f })
    }

    @Test fun `both instruments are in tune and the string stops with the note`() {
        val wrong = mutableListOf<String>()
        for (key in 48..83) {
            val note = MelodyNote(key, .1f, 1.6f, 90)
            for ((name, play) in mapOf<String, (FloatArray) -> Unit>("harp" to { pluck(it, 32_000, note, .5) }, "string" to { bow(it, 32_000, listOf(note), .5) })) {
                val out = FloatArray(32_000 * 3).also(play)
                val pitches = findPitch(ShortArray(out.size) { (out[it] * 32767).toInt().toShort() }, 32_000).midi.slice(20..120).filter { !it.isNaN() }.sorted()
                val heard = pitches[pitches.size / 2]
                if (abs(heard - key) > .05f) wrong += "$name $key sounds like $heard"
            }
            val bowed = FloatArray(32_000 * 3).also { bow(it, 32_000, listOf(note), .5) }
            assertEquals(1.7f, bowed.indexOfLast { abs(it) > .002f } / 32_000f, .06f)
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun `the midi file keeps notes and lengths, also after long pauses`() {
        val notes = listOf(MelodyNote(62, .4f, .9f, 90), MelodyNote(65, .9f, 1.15f, 70), MelodyNote(65, 1.15f, 5.5f, 100), MelodyNote(60, 40f, 42.25f, 45))
        assertEquals(notes, readMidi(midiFile(notes)))
    }

    /** Small on purpose: it only knows what [midiFile] writes. */
    private fun readMidi(bytes: ByteArray): List<MelodyNote> {
        val data = ByteBuffer.wrap(bytes)
        fun text() = String(ByteArray(4).also(data::get))
        fun byte() = data.get().toInt() and 0xFF
        assertEquals("MThd", text())
        assertEquals(listOf(6, 1), listOf(data.int, data.int))
        val perSecond = data.short * 2f
        assertEquals("MTrk", text())
        assertEquals(data.int, data.remaining())
        val open = mutableMapOf<Int, Pair<Int, Int>>()
        val notes = mutableListOf<MelodyNote>()
        var tick = 0
        while (true) {
            var wait = 0
            do { val b = byte(); wait = wait shl 7 or (b and 0x7F) } while (b and 0x80 != 0)
            tick += wait
            when (byte()) {
                0xFF -> if (byte() == 0x2F) { byte(); assertEquals(0, data.remaining()); return notes } else { val skip = byte(); data.position(data.position() + skip) }
                0xC0 -> assertEquals(46, byte())
                0x90 -> open[byte()] = tick to byte()
                0x80 -> { val key = byte(); byte(); val (from, velocity) = open.remove(key)!!; notes += MelodyNote(key, from / perSecond, tick / perSecond, velocity) }
            }
        }
    }

    @Test fun `the studio plays the settings it is given`() = runTest {
        val store = AudioStore(folder.newFolder("recordings"))
        val (sound, truth) = sing()
        writeWav(store.file("a.wav"), FloatArray(sound.size) { sound[it] / 32768f }, SAMPLE_RATE)
        assertEquals(sound.size, readWav(store.file("a.wav")).size)
        val cache = File(folder.root, "melodies")
        val studio = MelodyStudio(store, cache, Dispatchers.Unconfined)
        assertEquals(truth.size, studio.notes("a.wav", MelodySettings()).size)
        val soft = studio.performance("a.wav", MelodySettings(string = 0f))
        val strong = studio.performance("a.wav", MelodySettings(string = 1f))
        assertTrue(!soft.readBytes().contentEquals(strong.readBytes()))
        assertEquals(((truth.last().end + 3) * 32_000).roundToInt() * 2f + 44, soft.length().toFloat(), 4_000f)
        assertArrayEquals(midiFile(studio.notes("a.wav", MelodySettings())), studio.midi("a.wav", MelodySettings()).readBytes())
        repeat(12) { studio.performance("a.wav", MelodySettings(string = it / 20f)) }
        assertTrue(cache.listFiles()!!.size <= 8)
        assertThrows(IOException::class.java) { kotlinx.coroutines.runBlocking { studio.notes("missing.wav", MelodySettings()) } }
    }
}
