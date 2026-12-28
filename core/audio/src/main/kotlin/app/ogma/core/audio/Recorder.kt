package app.ogma.core.audio

import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface RecorderState {
    data object Idle : RecorderState

    /** [marks] are the latest loudness readings, wrapping around like carvings on a ring of [RING_SIZE]. */
    data class Active(
        val elapsedMs: Long = 0,
        val paused: Boolean = false,
        val level: Float = 0f,
        val marks: List<Float> = emptyList(),
    ) : RecorderState
}

const val RING_SIZE = 84
private const val CHUNK = SAMPLE_RATE * 85 / 1000

/** Turns a [PcmSource] into a WAV file, one recording at a time. */
@Singleton
class Recorder @Inject constructor(
    private val sources: PcmSource.Factory,
    private val io: CoroutineDispatcher,
) {
    private enum class Command { Run, Pause, Stop }

    private val command = MutableStateFlow(Command.Run)
    private val _state = MutableStateFlow<RecorderState>(RecorderState.Idle)
    val state: StateFlow<RecorderState> = _state.asStateFlow()
    private var job: Job? = null

    /** Starts writing to [file]. [onInterrupted] runs if the microphone fails partway; what was heard is kept. */
    suspend fun start(file: File, scope: CoroutineScope, onInterrupted: () -> Unit) {
        check(_state.value == RecorderState.Idle) { "Already recording" }
        val source = withContext(io) {
            sources.open().also {
                try { it.start() } catch (e: IOException) { it.close(); throw e }
            }
        }
        command.value = Command.Run
        _state.value = RecorderState.Active()
        job = scope.launch(io) {
            val finished = source.use { WavWriter(file).use { writer -> listen(source, writer) } }
            if (!finished) onInterrupted()
        }
    }

    private suspend fun listen(source: PcmSource, writer: WavWriter): Boolean {
        val buffer = ShortArray(CHUNK)
        var samples = 0L
        var count = 0
        var marks = emptyList<Float>()
        while (true) {
            when (command.value) {
                Command.Stop -> return true
                Command.Pause -> {
                    source.stop()
                    update { it.copy(paused = true, level = 0f) }
                    if (command.first { it != Command.Pause } == Command.Stop) return true
                    source.start()
                    update { it.copy(paused = false) }
                }
                Command.Run -> {
                    val read = source.read(buffer)
                    if (read < 1) return false
                    writer.append(buffer, read)
                    samples += read
                    val level = loudness(buffer, read)
                    val at = count++ % RING_SIZE
                    marks = if (marks.size < RING_SIZE) marks + level else marks.toMutableList().also { it[at] = level }
                    update { it.copy(elapsedMs = samples * 1000 / SAMPLE_RATE, level = level, marks = marks) }
                }
            }
        }
    }

    private fun update(change: (RecorderState.Active) -> RecorderState.Active) {
        (_state.value as? RecorderState.Active)?.let { _state.value = change(it) }
    }

    fun togglePause() {
        command.compareAndSet(Command.Run, Command.Pause) || command.compareAndSet(Command.Pause, Command.Run)
    }

    /** Closes the file. The state stays active until [clear], so screens don't flicker while it is saved. */
    suspend fun stop() {
        command.value = Command.Stop
        job?.join()
        job = null
    }

    fun clear() { _state.value = RecorderState.Idle }
}
