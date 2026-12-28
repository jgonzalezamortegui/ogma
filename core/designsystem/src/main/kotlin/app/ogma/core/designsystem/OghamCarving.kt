package app.ogma.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

private const val MAX_STEPS = 17

/** The opening letters of [text], carved upwards along a vertical stem as they appear. */
@Composable
fun OghamCarving(text: String, color: Color, modifier: Modifier = Modifier, delayMillis: Int = 0) {
    val strokes = remember(text) { Ogham.carve(text, MAX_STEPS) }
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(700, delayMillis, LinearEasing)) }
    Canvas(modifier) {
        val step = 5.4.dp.toPx()
        val length = (strokes.lastOrNull()?.position ?: 0) * step
        val bottom = center.y + length / 2
        strokes.forEachIndexed { index, stroke ->
            val grown = (progress.value * (strokes.size + 6) - index).div(6f).coerceIn(0f, 1f)
            if (grown > 0f) drawStroke(stroke.kind, Offset(center.x, bottom - stroke.position * step), color, grown)
        }
    }
}

private fun DrawScope.drawStroke(kind: StrokeKind, at: Offset, color: Color, grown: Float) {
    val (from, to) = when (kind) {
        StrokeKind.Right -> Offset.Zero to Offset(13f, 0f)
        StrokeKind.Left -> Offset.Zero to Offset(-13f, 0f)
        StrokeKind.Across -> Offset(-11f, 4f) to Offset(11f, -4f)
        StrokeKind.Notch -> Offset(-4f, 0f) to Offset(4f, 0f)
    }
    val start = at + from * density
    val end = start + (to - from) * density * grown
    drawLine(color, start, end, 7.dp.toPx(), StrokeCap.Round, alpha = 0.13f * grown)
    drawLine(color, start, end, 2.6.dp.toPx(), StrokeCap.Round, alpha = grown)
}
