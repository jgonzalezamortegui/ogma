package app.ogma.core.transcription

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.ogma.core.data.ApplicationScope
import app.ogma.core.data.IdeaRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ModelState {
    data object Missing : ModelState
    data object WaitingForNetwork : ModelState
    data object Interrupted : ModelState
    data class Downloading(val progress: Float) : ModelState
    data object Failed : ModelState
    data object Ready : ModelState
}

const val MODEL_MEGABYTES = 190

/** Keeps recordings flowing into words. Work continues if the app closes. */
@Singleton
class Transcriptions @Inject constructor(
    @ApplicationContext private val context: Context,
    private val model: SpeechModel,
    private val repository: IdeaRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val work get() = WorkManager.getInstance(context)

    val modelState: Flow<ModelState> = combine(model.ready, work.getWorkInfosForUniqueWorkFlow(DOWNLOAD)) { ready, infos ->
        val info = infos.lastOrNull()
        when {
            ready -> ModelState.Ready
            info == null -> ModelState.Missing
            info.state == WorkInfo.State.RUNNING -> ModelState.Downloading(info.progress.getFloat(DownloadWorker.PROGRESS, 0f))
            info.state == WorkInfo.State.ENQUEUED && info.runAttemptCount > 0 -> ModelState.Interrupted
            info.state == WorkInfo.State.ENQUEUED -> ModelState.WaitingForNetwork
            info.state == WorkInfo.State.FAILED -> ModelState.Failed
            else -> ModelState.Missing
        }
    }.distinctUntilChanged()

    /** Starts work whenever a recording joins the queue and the model is there. Call once. */
    fun wake() {
        scope.launch {
            // Nothing can be running yet, so a note that says so was cut off and would look busy for nothing.
            repository.failInterruptedTranscriptions()
            var before = 0
            combine(model.ready, repository.observeQueueLength()) { ready, waiting -> if (ready) waiting else 0 }
                .collect { waiting ->
                    if (waiting > before) enqueue()
                    before = waiting
                }
        }
    }

    /** Only call after the person agreed to download [MODEL_MEGABYTES] MB. */
    fun download() {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        // Replacing, so asking again skips the wait before an automatic retry. What arrived is kept.
        work.enqueueUniqueWork(DOWNLOAD, ExistingWorkPolicy.REPLACE, request)
    }

    fun retry(noteId: Long) { scope.launch { repository.queueTranscription(noteId) } }

    private suspend fun enqueue() {
        val request = OneTimeWorkRequestBuilder<TranscriptionWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        val running = withContext(Dispatchers.IO) { work.getWorkInfosForUniqueWork(TRANSCRIBE).get() }
            .any { it.state == WorkInfo.State.RUNNING }
        // Appending, so a recording that arrives just as the queue empties is never missed. But work that was
        // cut off waits longer each time before Android runs it again, and nothing should wait behind it.
        val policy = if (running) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
        work.enqueueUniqueWork(TRANSCRIBE, policy, request)
    }

    private companion object {
        const val DOWNLOAD = "download-model"
        const val TRANSCRIBE = "transcribe"
    }
}
