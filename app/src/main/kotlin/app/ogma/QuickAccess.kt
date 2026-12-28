package app.ogma

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import app.ogma.core.audio.RecorderState
import app.ogma.feature.record.RecordingSession
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A wish to record, made outside the app. Only in memory, so nothing can repeat it later. */
@Singleton
class RecordRequest @Inject constructor() {
    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()
    fun make() { _pending.value = true }
    fun clear() { _pending.value = false }
}

/**
 * Where the widget, the tile and the icon shortcut lead. It opens [MainActivity], since Android only
 * lets a visible app use the microphone, and is gone at once.
 *
 * It is private, so no other app can start a recording. And it is separate, because Android repeats
 * the intent that opened an app after updating it or from Recents, which must never start one either.
 */
@AndroidEntryPoint
class QuickRecord : ComponentActivity() {
    @Inject lateinit var request: RecordRequest

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request.make()
        startActivity(
            Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }
}

private fun Context.quickRecordIntent() = Intent(this, QuickRecord::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun Context.quickRecordPendingIntent() =
    PendingIntent.getActivity(this, 0, quickRecordIntent(), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

class RecordWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_record)
        views.setOnClickPendingIntent(R.id.widget_orb, context.quickRecordPendingIntent())
        manager.updateAppWidget(ids, views)
    }
}

@AndroidEntryPoint
class RecordTile : TileService() {
    @Inject lateinit var session: RecordingSession

    override fun onStartListening() {
        val tile = qsTile ?: return
        val recording = session.state.value is RecorderState.Active
        tile.state = if (recording) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = if (recording) getString(R.string.tile_recording) else null
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(quickRecordPendingIntent())
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(quickRecordIntent())
        }
    }
}

/** Asks the launcher to place the widget. False when it can't, and the person has to do it by hand. */
fun Context.offerWidget(): Boolean {
    val manager = getSystemService(AppWidgetManager::class.java)
    return manager.isRequestPinAppWidgetSupported &&
        manager.requestPinAppWidget(ComponentName(this, RecordWidget::class.java), null, null)
}

fun Context.offerTile(onAlreadyThere: () -> Unit) {
    getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(this, RecordTile::class.java),
        getString(R.string.quick_record),
        Icon.createWithResource(this, R.drawable.ic_tile),
        mainExecutor,
    ) { if (it == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) onAlreadyThere() }
}
