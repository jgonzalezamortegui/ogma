package app.ogma.feature.record

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ogma.core.designsystem.NameStyle
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.StackedButton

@Composable
fun HomeScreen(onOpenIdeas: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().safeDrawingPadding()) {
        Text(
            stringResource(R.string.record_app_mark),
            Modifier.align(Alignment.TopCenter).padding(top = 20.dp),
            color = OgmaColors.Bone,
            style = NameStyle,
        )
        Column(Modifier.align(BiasAlignment(0f, 0.56f)), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.record_hint),
                color = OgmaColors.Bone,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 24.sp),
            )
            Text(
                stringResource(R.string.record_languages),
                color = OgmaColors.Dim,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        StackedButton(
            stringResource(R.string.record_open_ideas), OgmaIcons.List, OgmaColors.Bone,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            onOpenIdeas,
        )
    }
}
