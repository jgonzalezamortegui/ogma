package app.ogma.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/** Found words surface as Ogham and turn into letters. Screen readers get the finished text at once. */
@Composable
fun EmergingText(
    text: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    onDone: () -> Unit = {},
) {
    val reduced = LocalReducedMotion.current
    val progress = remember(text) { Animatable(if (reduced) 1f else 0f) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(text) {
        progress.animateTo(1f, tween(1_700, easing = LinearEasing))
        done()
    }
    Box(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
        // The finished text sets the size, since Ogham is wider and would push things around.
        Text(text, Modifier.alpha(0f), style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        Text(
            emerging(text, progress.value),
            Modifier.matchParentSize().clipToBounds(),
            color = color,
            style = style,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
