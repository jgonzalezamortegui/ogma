package app.ogma.feature.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ogma.core.audio.RecorderState
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.StackedButton
import app.ogma.core.model.formatDuration

@Composable
fun RecordingScreen(state: RecorderState, onPause: () -> Unit, onDiscard: () -> Unit, modifier: Modifier = Modifier) {
    val active = state as? RecorderState.Active ?: RecorderState.Active()
    Box(modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.align(Alignment.TopCenter).padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                formatDuration(active.elapsedMs),
                color = OgmaColors.Bone,
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                stringResource(if (active.paused) R.string.record_paused else R.string.record_finish_hint),
                Modifier.padding(top = 8.dp),
                color = OgmaColors.Dim,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), Arrangement.spacedBy(24.dp)) {
            StackedButton(stringResource(R.string.record_discard), OgmaIcons.Delete, OgmaColors.Bone, onClick = onDiscard)
            StackedButton(
                stringResource(if (active.paused) R.string.record_resume else R.string.record_pause),
                if (active.paused) OgmaIcons.Play else OgmaIcons.Pause,
                OgmaColors.Bone,
                onClick = onPause,
            )
        }
    }
}
