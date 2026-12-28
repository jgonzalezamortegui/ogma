package app.ogma.feature.ideas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.QuietButton
import app.ogma.core.transcription.MODEL_MEGABYTES
import app.ogma.core.transcription.ModelState

/** Asks before downloading the speech model, then shows how it's going. Gone once the model is ready. */
@Composable
internal fun ModelOffer(state: ModelState, onDownload: () -> Unit, modifier: Modifier = Modifier, onPage: Boolean = false) {
    val writing = if (onPage) OgmaColors.Ink else OgmaColors.Mist
    val accent = if (onPage) OgmaColors.ink(0) else OgmaColors.Verdigris
    if (state == ModelState.Ready) return
    Column(modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
        Text(
            when (state) {
                is ModelState.Downloading -> stringResource(R.string.model_downloading, (state.progress * 100).toInt())
                ModelState.WaitingForNetwork -> stringResource(R.string.model_waiting)
                ModelState.Interrupted -> stringResource(R.string.model_interrupted)
                ModelState.Failed -> stringResource(R.string.model_failed)
                else -> stringResource(R.string.model_offer, MODEL_MEGABYTES)
            },
            color = writing,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (state is ModelState.Downloading) {
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
                color = accent,
                trackColor = writing.copy(alpha = 0.18f),
            )
        }
        if (state == ModelState.Missing || state == ModelState.Interrupted || state == ModelState.Failed) {
            val first = state == ModelState.Missing
            QuietButton(
                stringResource(if (first) R.string.model_download else R.string.note_retry),
                accent,
                Modifier.offset(x = (-8).dp),
                if (first) OgmaIcons.Download else OgmaIcons.Retry,
                onDownload,
            )
        }
    }
}
