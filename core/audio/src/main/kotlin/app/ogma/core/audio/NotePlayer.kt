package app.ogma.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [level] is how loud the voice is right now, from 0 to 1. [harp] is true for the instruments instead of the voice. */
data class Playback(val noteId: Long, val progress: Float, val playing: Boolean, val level: Float = 0f, val harp: Boolean = false)

/** Something to play for a note. [lengthMs] is what counts as all of it, when the file rings on for longer. */
data class Sound(val noteId: Long, val file: File, val levels: String, val harp: Boolean = false, val lengthMs: Long? = null)

/** Plays one note at a time. Call from the main thread. */
@Singleton
class NotePlayer @Inject constructor(@ApplicationContext context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager = context.getSystemService(AudioManager::class.java)
    private val voice = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(voice)
        .setOnAudioFocusChangeListener { if (it < 0) pause() }
        .build()
    private val _state = MutableStateFlow<Playback?>(null)
    val state: StateFlow<Playback?> = _state.asStateFlow()
    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var loudness = emptyList<Float>()
    private var sound: Sound? = null

    /** Changes when something else asks for quiet, so a sound that took a while to make knows it came too late. */
    var stops = 0
        private set

    /**
     * Plays, pauses or resumes. Another sound of the same note takes over at the place where this one was.
     * Returns false when it can't be opened.
     */
    fun toggle(next: Sound): Boolean {
        val current = _state.value
        if (sound == next && current != null) {
            if (current.playing) pause() else resume()
            return true
        }
        val place = current?.takeIf { it.noteId == next.noteId }?.progress ?: 0f
        if (place > 0f) return playFrom(place, next)
        if (!open(next)) return false
        resume()
        return true
    }

    /** Like [toggle], but never pauses. */
    fun keepPlaying(next: Sound): Boolean = sound == next && _state.value?.playing == true || toggle(next)

    /** Goes to [progress], from 0 to 1, and plays from there. */
    fun playFrom(progress: Float, next: Sound): Boolean {
        if (sound != next && !open(next)) return false
        val active = player ?: return false
        // The very end would stop at once, which feels like nothing happened.
        val place = progress.coerceIn(0f, 0.98f)
        active.seekTo((length(active) * place).toLong(), MediaPlayer.SEEK_CLOSEST)
        _state.value = _state.value?.copy(progress = place)
        if (_state.value?.playing != true) resume()
        return true
    }

    private fun length(active: MediaPlayer) = (sound?.lengthMs ?: active.duration.toLong()).coerceIn(1L, active.duration.coerceAtLeast(1).toLong())

    private fun open(wanted: Sound): Boolean {
        close()
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(voice)
            next.setDataSource(wanted.file.path)
            next.prepare()
        } catch (_: IOException) {
            next.release()
            return false
        }
        next.setOnCompletionListener { close() }
        player = next
        sound = wanted
        loudness = wanted.levels.map { it.digitToInt(16) / 15f }
        _state.value = Playback(wanted.noteId, 0f, false, harp = wanted.harp)
        return true
    }

    private fun resume() {
        val active = player ?: return
        manager.requestAudioFocus(focus)
        active.start()
        _state.value = _state.value?.copy(playing = true)
        ticker = scope.launch {
            while (true) {
                val progress = (active.currentPosition / length(active).toFloat()).coerceIn(0f, 1f)
                val level = loudness.getOrElse((progress * loudness.size).toInt()) { 0f }
                _state.value = _state.value?.copy(progress = progress, level = level)
                delay(40)
            }
        }
    }

    fun pause() {
        ticker?.cancel()
        player?.takeIf { it.isPlaying }?.pause()
        _state.value = _state.value?.copy(playing = false, level = 0f)
    }

    fun stop() {
        stops++
        close()
    }

    private fun close() {
        ticker?.cancel()
        player?.release()
        player = null
        sound = null
        manager.abandonAudioFocusRequest(focus)
        _state.value = null
    }
}
