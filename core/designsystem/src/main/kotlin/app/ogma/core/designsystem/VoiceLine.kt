package app.ogma.core.designsystem

import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Where the strokes start and stop. The curls and the tail of the line are outside of them. */
private val Before = 25.dp
private val After = 24.dp

/** The place in the recording, from 0 to 1, at [x] on a [VoiceLine] that is [width] wide. */
fun Density.voicePlace(x: Float, width: Int): Float =
    ((x - Before.toPx()) / (width - (Before + After).toPx()).coerceAtLeast(1f)).coerceIn(0f, 1f)

/** A held note on a [VoiceLine]. [start] and [end] are places in the recording and [height] its pitch, all from 0 to 1. */
data class SungNote(val start: Float, val end: Float, val height: Float)

/**
 * A line of Ogham as the old scribes drew it, which spells [words] with the shape of the voice that said
 * them. A recording without words spells the name of Ogma. Without [levels] it is simply written once.
 *
 * While [active], what was heard burns in [light], a flame marks the place, and the strokes around it
 * swell. With [onPage] the page darkens behind it, as if the ink opened a window into the night.
 * With [melody] the line holds its notes instead: each one is cut where it is plucked, as high as it was sung and
 * as long as it was held, and the flame rides along with them.
 * While [casting], a light crosses the line again and again and carves its strokes anew each time, as
 * if it were looking for the right ones. [progress] is read while drawing, so playing never recomposes anything.
 */
@Composable
fun VoiceLine(
    levels: String,
    color: Color,
    modifier: Modifier = Modifier,
    words: String = "",
    melody: List<SungNote> = emptyList(),
    light: Color = color,
    onPage: Boolean = false,
    active: Boolean = false,
    playing: Boolean = false,
    casting: Boolean = false,
    progress: () -> Float = { 0f },
) {
    val reduced = LocalReducedMotion.current
    val target by rememberUpdatedState(progress)
    val enchanted = casting && !active
    val glow by animateFloatAsState(if (active || casting) 1f else 0f, tween(450), label = "glow")
    val spell by animateFloatAsState(if (enchanted) 1f else 0f, tween(450), label = "spell")
    var head by remember { mutableFloatStateOf(progress()) }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active, playing, enchanted, reduced) {
        if (!active && !enchanted) return@LaunchedEffect
        // The player reports a few times a second. Following it frame by frame makes the light glide.
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { now ->
            val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            if (enchanted) {
                if (!reduced) time += dt
                head = if (reduced) 1f else time / SPELL % 1f
                return@withInfiniteAnimationFrameNanos
            }
            val gap = target() - head
            head += if (reduced || abs(gap) > 0.12f) gap else gap * (dt * 16f).coerceAtMost(1f)
            if (playing && !reduced) time += dt
        }
    }
    // Carved once when first seen, not again each time it scrolls back.
    var carved by rememberSaveable(levels, words.isBlank()) { mutableStateOf(false) }
    val cut = remember(levels, words.isBlank()) { Animatable(if (carved || reduced) 1f else 0f) }
    LaunchedEffect(levels, words.isBlank()) {
        cut.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        carved = true
    }
    val night = remember { RuntimeShader(NIGHT_SHADER) }
    val nightBrush = remember(night) { ShaderBrush(night) }
    Spacer(
        modifier.drawWithCache {
            val step = 6.4.dp.toPx()
            val start = Before.toPx()
            val run = (size.width - start - After.toPx()).coerceAtLeast(step)
            val strokes = if (melody.isNotEmpty()) emptyList() else lineStrokes(words, (run / step).toInt().coerceIn(1, 110), repeated = levels.isNotEmpty())
            val shape = if (levels.isEmpty()) List(strokes.size) { 0.35f } else voiceShape(levels, strokes.size)
            val gap = run / strokes.size.coerceAtLeast(1)
            val middle = size.height / 2
            val most = middle - 2.dp.toPx()
            val least = most * 0.24f
            val width = 2.6.dp.toPx()
            val lit = lerp(light, OgmaColors.Bone, 0.3f)
            // Drawn by hand: never quite straight.
            fun line(x: Float) = middle + (0.9f * sin(x / density / 41) + 0.5f * sin(x / density / 17 + 1)) * density
            val radius = minOf(8.dp.toPx(), size.height * 0.21f)
            val from = Offset(radius + 2.dp.toPx(), line(radius))
            val curls = lineStart(from, Offset(1f, 0f), radius)
            val stem = Path().apply {
                moveTo(from.x, from.y)
                var x = from.x
                while (x < start + run) {
                    x = (x + 5.dp.toPx()).coerceAtMost(start + run)
                    lineTo(x, line(x))
                }
            }
            fun pitch(height: Float, x: Float) = line(x) + (0.5f - height) * (size.height - 26.dp.toPx())
            // Follows the same wobble as the rest of the line, so nobody sees where it begins.
            val tail = Path().apply {
                val points = (0..8).map { start + run + (size.width - start - run) * it / 8f }
                fun half(index: Int) = 0.9.dp.toPx() * (1 - index / 8f)
                points.forEachIndexed { i, x -> if (i == 0) moveTo(x, line(x) - half(i)) else lineTo(x, line(x) - half(i)) }
                points.indices.reversed().forEach { lineTo(points[it], line(points[it]) + half(it)) }
                close()
            }
            val thin = Stroke(1.8.dp.toPx())
            onDrawBehind {
                val end = size.width * cut.value
                val at = start + head * run
                val rest = 1 - glow
                val still = spell == 0f || reduced
                // The light rises at the start of the line and goes out at its end, so it never jumps.
                val flare = if (still) 1f else 1 - spell + spell * (minOf(head, 1 - head) * 9f).coerceAtMost(1f)
                val round = if (still) 0 else (time / SPELL).toInt()
                val faint = if (melody.isEmpty()) 1f else 0.3f
                if (onPage && glow > 0f) drawNight(night, nightBrush, glow)
                clipRect(right = end, top = -size.height, bottom = 2 * size.height) {
                    if (rest > 0f) {
                        drawPath(curls, color, rest, thin)
                        drawPath(stem, color, 0.85f * rest * faint, thin)
                        drawPath(tail, color, 0.85f * rest)
                    }
                    if (glow > 0f) {
                        drawPath(curls, light, 0.25f * glow, Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                        drawPath(curls, lit, glow, thin)
                        drawPath(stem, light, 0.4f * glow * faint, thin)
                        drawPath(tail, light, 0.4f * glow)
                        clipRect(right = at, top = 0f, bottom = size.height) { drawPath(stem, lit, glow * (1 - 0.7f * spell) * faint, thin) }
                    }
                }
                melody.forEachIndexed { index, note ->
                    val from = start + note.start * run
                    val to = minOf(maxOf(start + note.end * run, from + 1f), end)
                    if (from > end) return@forEachIndexed
                    val y = pitch(note.height, from)
                    val before = melody.getOrNull(index - 1)?.takeIf { from - (start + it.end * run) < 3.dp.toPx() }
                    val notch = 6.dp.toPx()
                    val held = 4.4.dp.toPx()
                    fun carve(ink: Color, until: Float, wide: Float, alpha: Float) {
                        if (before != null) drawLine(ink, Offset(from, pitch(before.height, from)), Offset(from, y), thin.width, alpha = 0.4f * alpha)
                        drawLine(ink, Offset(from, y - notch), Offset(from, y + notch), width * wide, StrokeCap.Round, alpha = alpha)
                        drawLine(ink, Offset(from, y), Offset(until, y), held * wide, StrokeCap.Round, alpha = alpha)
                    }
                    if (rest > 0f) carve(color, to, 1f, 0.92f * rest)
                    if (glow > 0f) {
                        carve(light, to, 1f, 0.45f * glow)
                        if (at >= from) {
                            val now = at <= to && !enchanted
                            carve(light, minOf(at, to), 2.6f, (if (now) 0.36f else 0.14f) * glow)
                            carve(lit, minOf(at, to), 1f, glow)
                        }
                    }
                }
                strokes.forEachIndexed { index, written ->
                    if (written == null) return@forEachIndexed
                    val x = start + gap * (index + 0.5f)
                    val kind = if (still) written else written.recarved(if (x < at) round + 1 else round, index)
                    val grown = ((end - x) / (size.width * 0.18f) + if (cut.value >= 1f) 1f else 0f).coerceIn(0f, 1f)
                    if (grown == 0f) return@forEachIndexed
                    val distance = (x - at) / (gap * 3.2f)
                    val near = exp(-distance * distance) * glow * flare
                    val ripple = 1f + near * (0.28f + 0.14f * sin(time * 9f - abs(x - at) / gap))
                    val reach = ((least + (most - least) * shape[index]) * ripple).coerceAtMost(middle) * grown
                    val (above, below, lean) = when (kind) {
                        StrokeKind.Right -> Triple(0f, reach, 0f)
                        StrokeKind.Left -> Triple(reach, 0f, 0f)
                        StrokeKind.Across -> Triple(reach * 0.9f, reach * 0.9f, reach * 0.34f)
                        StrokeKind.Notch -> Triple(reach * 0.5f, reach * 0.5f, 0f)
                    }
                    val y = line(x)
                    val first = Offset(x + lean, y - above)
                    val last = Offset(x - lean, y + below)
                    // The pen runs drier on some strokes than on others.
                    if (rest > 0f) drawLine(color, first, last, width, StrokeCap.Round, alpha = (0.92f - 0.16f * (index * 7 % 5) / 4f) * rest)
                    if (glow > 0f) {
                        // Behind a spell the strokes cool down again.
                        val cooled = if (still) 1f else 1 - spell * (1 - exp(-(at - x).coerceAtLeast(0f) / (run * 0.22f)) * flare)
                        val passed = ((at - x) / gap + 0.5f).coerceIn(0f, 1f) * glow * cooled
                        drawLine(light, first, last, width, StrokeCap.Round, alpha = 0.45f * glow)
                        if (passed > 0f) {
                            drawLine(light, first, last, width * 2.8f, StrokeCap.Round, alpha = (0.16f + 0.2f * near) * passed)
                            drawLine(lit, first, last, width, StrokeCap.Round, alpha = passed)
                        }
                    }
                }
                if (glow > 0f && !(enchanted && reduced)) {
                    val flame = Offset(at, if (melody.isEmpty()) line(at) else pitch(melody.heightAt(head), at))
                    if ((playing || !still) && !reduced) drawSparks(flame, light, time, glow * flare)
                    val halo = 13.dp.toPx() * (1f + if (playing) 0.12f * sin(time * 5f) else 0f)
                    drawCircle(Brush.radialGradient(listOf(lit.copy(alpha = 0.7f), Color.Transparent), flame, halo), halo, flame, alpha = glow * flare)
                    drawCircle(OgmaColors.Bone, 3.4.dp.toPx(), flame, alpha = glow * flare)
                }
            }
        },
    )
}

/** The pitch at [place]. Between two notes it is on its way from one to the other. */
internal fun List<SungNote>.heightAt(place: Float): Float {
    val next = indexOfFirst { it.end > place }
    if (next < 0) return last().height
    val note = this[next]
    val before = getOrNull(next - 1)
    if (place >= note.start || before == null) return note.height
    return before.height + (note.height - before.height) * ((place - before.end) / (note.start - before.end).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
}

/** Another stroke in the same place. Every round of a spell carves a different one. */
private fun StrokeKind.recarved(round: Int, index: Int): StrokeKind =
    if (round == 0) this else StrokeKind.entries[(ordinal + round * (1 + index % 3)) % StrokeKind.entries.size]

/** The page burns away behind the line. [shader] is a [NIGHT_SHADER]. */
private fun DrawScope.drawNight(shader: RuntimeShader, brush: Brush, alpha: Float) {
    val out = 16.dp.toPx()
    shader.setFloatUniform("size", size.width, size.height)
    shader.setFloatUniform("unit", density)
    // Eats its way outwards as it appears.
    shader.setFloatUniform("grown", alpha)
    drawRect(brush, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out))
}

/** What was heard rises from the flame and goes out. Placed by time alone, so nothing has to be remembered. */
private fun DrawScope.drawSparks(from: Offset, color: Color, time: Float, alpha: Float) {
    repeat(18) { index ->
        val chance = (index * 0.618034f) % 1f
        val age = (time * (0.45f + 0.3f * chance) + chance * 7f) % 1f
        val x = from.x + ((chance - 0.5f) * 16f - age * 14f + 5f * sin(age * 7f + index)) * density
        val y = from.y - age * age * 44f * density - 4f * density
        val fade = (age * 6f).coerceAtMost(1f) * (1 - age)
        drawCircle(color, (3.4f + chance) * density, Offset(x, y), alpha = 0.22f * fade * alpha)
        drawCircle(OgmaColors.Bone, (0.8f + chance * 0.8f) * density, Offset(x, y), alpha = fade * alpha)
    }
}

/**
 * Which stroke goes on each of [count] places, null between letters. [repeated] fills the whole line, so
 * all of a recording has strokes. Otherwise the words are written once and the line runs on empty.
 */
internal fun lineStrokes(words: String, count: Int, repeated: Boolean): List<StrokeKind?> {
    val said = words.take(count).takeIf { Ogham.carve(it).isNotEmpty() } ?: if (repeated) "ogma" else ""
    val text = if (repeated) said.repeat(count / said.length + 1) else said
    val places = arrayOfNulls<StrokeKind>(count)
    var used = 0
    while (true) {
        // Digits and spaces leave no strokes, so one round may not be enough.
        val strokes = Ogham.carve(text, count - used)
        strokes.forEach { places[used + it.position] = it.kind }
        if (!repeated || strokes.isEmpty()) break
        used += strokes.last().position + 2
        if (used >= count) break
    }
    return places.toList()
}

/**
 * [levels] as [count] heights from 0 to 1, relative to the recording's own loudest moment, so a soft
 * voice has a shape too. Levels follow the ear, which flattens speech into a block. Turning them most
 * of the way back into air pressure brings out the syllables and pauses.
 */
internal fun voiceShape(levels: String, count: Int): List<Float> {
    val heard = levels.mapNotNull { it.digitToIntOrNull(16) }.map { it / 15f }
    val top = heard.maxOrNull() ?: 0f
    if (top == 0f) return List(count) { 0f }
    return List(count) { index ->
        val from = index * heard.size / count
        val to = ((index + 1) * heard.size / count).coerceAtLeast(from + 1)
        val level = heard.subList(from, to).max()
        if (level == 0f) 0f else 10f.pow((level - top) * 1.7f)
    }
}
