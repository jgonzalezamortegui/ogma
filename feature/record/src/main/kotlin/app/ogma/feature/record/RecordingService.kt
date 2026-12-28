package app.ogma.feature.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.ogma.core.audio.RecorderState
import app.ogma.core.data.ApplicationScope
import app.ogma.core.model.formatDuration
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

/** Keeps the microphone on when the phone is locked or another app is open, and shows that it is. */
@AndroidEntryPoint
class RecordingService : Service() {
    @Inject lateinit var session: RecordingSession
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> session.togglePause()
            ACTION_FINISH -> appScope.launch { session.finish() }
            ACTION_START -> begin(intent.getLongExtra(EXTRA_IDEA, 0).takeIf { it != 0L })
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun begin(ideaId: Long?) {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.record_channel), NotificationManager.IMPORTANCE_LOW),
        )
        startForeground(NOTIFICATION, notification(RecorderState.Active()), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        scope.launch {
            session.start(ideaId)
            session.state
                .takeWhile { it is RecorderState.Active }
                .distinctUntilChangedBy { (it as RecorderState.Active).paused }
                .collect {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(it as RecorderState.Active))
                }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(state: RecorderState.Active): Notification {
        val open = packageManager.getLaunchIntentForPackage(packageName)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_record_notification)
            .setContentTitle(getString(if (state.paused) R.string.record_paused else R.string.record_listening))
            .setContentText(if (state.paused) formatDuration(state.elapsedMs) else null)
            .setUsesChronometer(!state.paused)
            .setShowWhen(!state.paused)
            .setWhen(System.currentTimeMillis() - state.elapsedMs)
            .setContentIntent(open?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) })
            .addAction(0, getString(if (state.paused) R.string.record_resume else R.string.record_pause), action(ACTION_PAUSE))
            .addAction(0, getString(R.string.record_finish), action(ACTION_FINISH))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun action(name: String) = PendingIntent.getService(
        this, 0, Intent(this, RecordingService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val CHANNEL = "recording"
        private const val NOTIFICATION = 1
        private const val ACTION_START = "start"
        private const val ACTION_PAUSE = "pause"
        private const val ACTION_FINISH = "finish"
        private const val EXTRA_IDEA = "idea"

        /** Call only while the app is on screen and holds the microphone permission. */
        fun start(context: Context, ideaId: Long?) = ContextCompat.startForegroundService(
            context,
            Intent(context, RecordingService::class.java).setAction(ACTION_START).putExtra(EXTRA_IDEA, ideaId ?: 0L),
        )
    }
}
