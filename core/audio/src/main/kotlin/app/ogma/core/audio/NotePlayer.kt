package app.ogma.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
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

/** [level] is how loud the voice is right now, from 0 to 1. */
data class Playback(val noteId: Long, val progress: Float, val playing: Boolean, val level: Float = 0f)

/** Plays one note at a time. Call from the main thread. */
@Singleton
class NotePlayer @Inject constructor(@ApplicationContext context: Context, private val store: AudioStore) {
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

    /** Plays, pauses or resumes. Returns false when the recording can't be opened. */
    fun toggle(noteId: Long, fileName: String, levels: String): Boolean {
        val current = _state.value
        if (current?.noteId == noteId) {
            if (current.playing) pause() else resume()
            return true
        }
        if (!open(noteId, fileName, levels)) return false
        resume()
        return true
    }

    /** Goes to [progress], from 0 to 1, and plays from there. */
    fun playFrom(progress: Float, noteId: Long, fileName: String, levels: String): Boolean {
        if (_state.value?.noteId != noteId && !open(noteId, fileName, levels)) return false
        val active = player ?: return false
        // The very end would stop at once, which feels like nothing happened.
        val place = progress.coerceIn(0f, 0.98f)
        active.seekTo((active.duration * place).toLong(), MediaPlayer.SEEK_CLOSEST)
        _state.value = _state.value?.copy(progress = place)
        if (_state.value?.playing != true) resume()
        return true
    }

    private fun open(noteId: Long, fileName: String, levels: String): Boolean {
        stop()
        val next = MediaPlayer()
        try {
            next.setAudioAttributes(voice)
            next.setDataSource(store.file(fileName).path)
            next.prepare()
        } catch (_: IOException) {
            next.release()
            return false
        }
        next.setOnCompletionListener { stop() }
        player = next
        loudness = levels.map { it.digitToInt(16) / 15f }
        _state.value = Playback(noteId, 0f, false)
        return true
    }

    private fun resume() {
        val active = player ?: return
        manager.requestAudioFocus(focus)
        active.start()
        _state.value = _state.value?.copy(playing = true)
        ticker = scope.launch {
            while (true) {
                val length = active.duration.coerceAtLeast(1)
                val progress = (active.currentPosition / length.toFloat()).coerceIn(0f, 1f)
                val level = loudness.getOrElse((progress * loudness.size).toInt()) { 0f }
                _state.value = _state.value?.copy(progress = progress, level = level)
                delay(40)
            }
        }
    }

    private fun pause() {
        ticker?.cancel()
        player?.takeIf { it.isPlaying }?.pause()
        _state.value = _state.value?.copy(playing = false, level = 0f)
    }

    fun stop() {
        ticker?.cancel()
        player?.release()
        player = null
        manager.abandonAudioFocusRequest(focus)
        _state.value = null
    }
}
