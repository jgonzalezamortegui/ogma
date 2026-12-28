package app.ogma.core.designsystem

import android.content.res.Resources
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp

private val Burnt = Color(0xFF4A2B12)
private val PageLight = Color(0xFFE2CDA2)
private val PageShade = Color(0xFF8A6D45)

private var skin: ImageBitmap? = null

/** Painted by design/make_vellum.py. Kept, because opening an idea should never wait for it. */
internal fun vellum(resources: Resources): ImageBitmap =
    skin ?: ImageBitmap.imageResource(resources, R.drawable.vellum).also { skin = it }

/**
 * An old page that unrolls when first opened and scrolls along with [list], which must be inside [content].
 * It dissolves before the docked orb. [light] is what leaks out from behind it.
 */
@Composable
fun VellumPage(list: LazyListState, light: () -> Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val reduced = LocalReducedMotion.current
    var opened by rememberSaveable { mutableStateOf(reduced) }
    val open = remember { Animatable(if (opened) 1f else 0f) }
    LaunchedEffect(Unit) {
        open.animateTo(1f, tween(1_000, easing = FastOutSlowInEasing))
        opened = true
    }
    val resources = LocalResources.current
    val image = remember(resources) { vellum(resources) }
    val shader = remember(image) {
        RuntimeShader(PAGE_SHADER).apply {
            val skin = BitmapShader(image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.REPEAT)
            setInputShader("skin", skin.apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
        }
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    val scroll = remember { PageScroll() }
    Box(modifier.fadeUnderOrb().drawWithContent {
        if (open.value < 1f) drawUnrolling(open.value, light()) else drawContent()
        // Once scrolled, the page goes into the dark instead of being cut off.
        val under = if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / 40.dp.toPx()).coerceAtMost(1f)
        if (under > 0f) drawRect(Brush.verticalGradient(listOf(OgmaColors.Night, Color.Transparent), endY = 30.dp.toPx()), alpha = under)
    }) {
        Spacer(
            Modifier.matchParentSize().drawBehind {
                val leak = light()
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("unit", density)
                shader.setFloatUniform("moved", scroll.follow(list.layoutInfo))
                shader.setFloatUniform("scale", size.width / image.width)
                shader.setFloatUniform("light", leak.red, leak.green, leak.blue)
                drawRect(brush)
            },
        )
        content()
    }
}

/** The rolled part goes down and leaves the page behind it, with light along the fold. */
private fun ContentDrawScope.drawUnrolling(open: Float, light: Color) {
    val y = size.height * open
    clipRect(bottom = y) { this@drawUnrolling.drawContent() }
    val roll = 34.dp.toPx() * (1 - 0.55f * open)
    val side = 5.dp.toPx()
    val glow = 90.dp.toPx()
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, light, Color.Transparent), y - glow, y + glow + roll),
        Offset(0f, y - glow), Size(size.width, 2 * glow + roll), alpha = 0.4f * (1 - open),
    )
    drawRoundRect(
        Brush.verticalGradient(0f to Burnt, 0.22f to PageShade, 0.45f to PageLight, 0.7f to PageShade, 1f to Burnt, startY = y, endY = y + roll),
        Offset(side, y), Size(size.width - 2 * side, roll), CornerRadius(roll / 3),
    )
}

/** In pixels. Enough to hide the upper edge of the page and its shadow. */
private const val OUT_OF_SIGHT = -240f

/** How far the page has moved. A lazy list only knows what is visible, so this follows one item to the next. */
internal class PageScroll {
    private var moved = 0f
    private var places = emptyMap<Any, Int>()

    fun follow(info: LazyListLayoutInfo): Float = follow(info.visibleItemsInfo.associate { it.key to it.offset }, info.visibleItemsInfo.firstOrNull()?.index)

    fun follow(now: Map<Any, Int>, firstIndex: Int?): Float {
        // Item 0 starts the page, so its place is exact and corrects anything that was missed.
        val shared = now.keys.firstOrNull { it in places }
        moved = when {
            firstIndex == null -> moved
            firstIndex == 0 -> now.values.first().toFloat()
            // Notes added higher up move the others without scrolling. The top still has to stay out of sight.
            shared != null -> (moved + now.getValue(shared) - places.getValue(shared)).coerceAtMost(OUT_OF_SIGHT)
            else -> moved
        }
        places = now
        return moved
    }
}
