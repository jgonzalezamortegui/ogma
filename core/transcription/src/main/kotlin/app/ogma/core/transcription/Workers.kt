package app.ogma.core.transcription

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal const val TAG = "Ogma"

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WorkerEntryPoint {
    fun model(): SpeechModel
    fun queue(): TranscriptionQueue
    fun io(): CoroutineDispatcher
}

private fun Context.entryPoint() = EntryPointAccessors.fromApplication(applicationContext, WorkerEntryPoint::class.java)

internal class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun getForegroundInfo() = foreground(progress = 0f)

    override suspend fun doWork(): Result {
        showIfAllowed(getForegroundInfo())
        val entry = applicationContext.entryPoint()
        return try {
            withContext(entry.io()) {
                entry.model().download {
                    setProgress(workDataOf(PROGRESS to it))
                    if ((it * 100).toInt() % 5 == 0) showIfAllowed(foreground(it))
                }
            }
            Result.success()
        } catch (e: CorruptModelException) {
            Log.w(TAG, "Download rejected", e)
            Result.failure()
        } catch (e: IOException) {
            Log.w(TAG, "Download interrupted", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private fun foreground(progress: Float) =
        applicationContext.foregroundInfo(2, R.string.transcription_downloading, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, progress)

    companion object { const val PROGRESS = "progress" }
}

internal class TranscriptionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun getForegroundInfo() = applicationContext.foregroundInfo(
        3, R.string.transcription_running,
        if (Build.VERSION.SDK_INT >= 35) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )

    override suspend fun doWork(): Result {
        val entry = applicationContext.entryPoint()
        if (!entry.model().ready.value) return Result.success()
        showIfAllowed(getForegroundInfo())
        entry.queue().drain()
        return Result.success()
    }
}

/** From the background Android may refuse. The work then goes on, just with less time per run. */
private suspend fun CoroutineWorker.showIfAllowed(info: ForegroundInfo) {
    try {
        setForeground(info)
    } catch (_: IllegalStateException) {
    }
}

private fun Context.foregroundInfo(id: Int, @StringRes title: Int, type: Int, progress: Float? = null): ForegroundInfo {
    val channel = "work"
    getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(channel, getString(R.string.transcription_channel), NotificationManager.IMPORTANCE_LOW),
    )
    val notification = NotificationCompat.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_transcription)
        .setContentTitle(getString(title))
        .setProgress(100, ((progress ?: 0f) * 100).toInt(), progress == null)
        .setOngoing(true)
        .setSilent(true)
        .build()
    return ForegroundInfo(id, notification, type)
}
