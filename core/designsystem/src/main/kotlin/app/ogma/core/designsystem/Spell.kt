package app.ogma.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Seconds a spell takes to cross what it works on. */
internal const val SPELL = 2.4f

/** While [on], [light] passes over the words again and again, in step with the spell on a [VoiceLine]. */
@Composable
fun Modifier.enchanted(on: Boolean, light: Color): Modifier {
    if (!on || LocalReducedMotion.current) return this
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { time = (it - start) / 1e9f }
    }
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val reach = 56.dp.toPx()
            val at = (time / SPELL) % 1f * (size.width + 2 * reach) - reach
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, light, Color.Transparent), at - reach, at + reach),
                blendMode = BlendMode.SrcAtop,
            )
        }
}
