package app.ogma.core.designsystem

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Rows dissolve before they reach the docked orb. The keyboard covers the orb, so then they don't. */
@Composable
fun Modifier.fadeUnderOrb(): Modifier {
    val keyboard = WindowInsets.ime
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val covered = keyboard.getBottom(this)
            val end = size.height - 110.dp.toPx() + covered
            val start = end - 60.dp.toPx()
            if (start < size.height) {
                drawRect(
                    Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = start, endY = end),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/** Keeps [space] free for the docked orb, but gives it back while the keyboard covers the orb. */
@Composable
fun orbPadding(space: Dp, start: Dp = 0.dp, top: Dp = 0.dp, end: Dp = 0.dp): PaddingValues {
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    return remember(keyboard, density, space, start, top, end) { OrbPadding(keyboard, density, space, start, top, end) }
}

/** Read while measuring, so a moving keyboard never recomposes the page. */
private class OrbPadding(
    private val keyboard: WindowInsets,
    private val density: Density,
    private val space: Dp,
    private val start: Dp,
    private val top: Dp,
    private val end: Dp,
) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = if (layoutDirection == LayoutDirection.Ltr) start else end
    override fun calculateRightPadding(layoutDirection: LayoutDirection) = if (layoutDirection == LayoutDirection.Ltr) end else start
    override fun calculateTopPadding() = top
    override fun calculateBottomPadding() = with(density) { (space - keyboard.getBottom(this).toDp()).coerceAtLeast(20.dp) }
}

/** Keeps whatever is being written in [content] a little away from the keyboard and from the upper edge. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RoomToWrite(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val room = remember(density) {
        val margin = with(density) { 26.dp.toPx() }
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
                super.calculateScrollDistance(offset - margin, size + 2 * margin, containerSize)
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides room, content)
}
