package app.ogma.core.designsystem

import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where the orb rests. It is one object that travels between screens, never a new button. */
enum class OrbPose {
    Home,
    Recording,

    /** A recording was just saved: the orb rises and its ring unrolls into a line. */
    Saved,

    /** Choosing a place for an older note. */
    Placing,
    Docked,
}

private const val RING_MARKS = 84

/** The mist is painted this many times smaller than the screen. */
private const val MIST_SCALE = 4

/**
 * Mist, orb and ring behind [content], with the orb's touch target on top.
 *
 * [energy] (0..1) and [marks] are read once per frame while drawing, so sound never recomposes the
 * screens. A null [orbLabel] means the orb can't be touched in this pose.
 */
@Composable
fun OrbStage(
    pose: OrbPose,
    orbLabel: String?,
    onOrbClick: () -> Unit,
    modifier: Modifier = Modifier,
    energy: () -> Float = { 0f },
    marks: () -> List<Float> = { emptyList() },
    content: @Composable () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    var time by remember { mutableFloatStateOf(3f) }
    var mistTime by remember { mutableFloatStateOf(3f) }
    var level by remember { mutableFloatStateOf(0f) }
    val currentEnergy by rememberUpdatedState(energy)
    val currentMarks by rememberUpdatedState(marks)
    if (!reduced) {
        LaunchedEffect(Unit) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now ->
                val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                level += (currentEnergy() - level) * (dt * 9f).coerceAtMost(1f)
                time += dt * (1 + level * 1.5f)
                // The mist is too slow to need every frame.
                if (time - mistTime > 0.05f) mistTime = time
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val short = minOf(width, height)
        val dockedY = with(density) { height - WindowInsets.navigationBars.getBottom(this) - 58.dp.toPx() }
        val (targetY, targetRadius) = when (pose) {
            OrbPose.Home -> height * 0.44f to short * 0.27f
            OrbPose.Recording -> height * 0.47f to short * 0.25f
            OrbPose.Saved, OrbPose.Placing -> height * 0.14f to short * 0.085f
            OrbPose.Docked -> dockedY to with(density) { 32.dp.toPx() }
        }
        val motion = if (reduced) snap<Float>() else spring(0.68f, Spring.StiffnessMediumLow, 0.5f)
        val y by animateFloatAsState(targetY, motion, label = "orbY")
        val radius by animateFloatAsState(targetRadius, motion, label = "orbRadius")
        val heat by animateFloatAsState(if (pose == OrbPose.Recording) 1f else 0f, tween(700), label = "heat")
        val idleRing by animateFloatAsState(if (pose == OrbPose.Home) 1f else 0f, label = "idleRing")
        val microphone by animateFloatAsState(if (pose == OrbPose.Docked || pose == OrbPose.Home) 1f else 0f, label = "microphone")
        val stop by animateFloatAsState(if (pose == OrbPose.Recording) 1f else 0f, label = "stop")
        val carved = pose == OrbPose.Recording || pose == OrbPose.Saved
        val carvedAlpha by animateFloatAsState(if (carved) 1f else 0f, label = "carved")
        val unroll = remember { Animatable(0f) }
        LaunchedEffect(pose) {
            when (pose) {
                OrbPose.Recording -> unroll.snapTo(0f)
                OrbPose.Saved -> if (reduced) unroll.snapTo(1f) else unroll.animateTo(1f, tween(1_400, easing = LinearEasing))
                else -> Unit
            }
        }

        val mist = remember { RuntimeShader(MIST_SHADER) }
        val mistBrush = remember(mist) { ShaderBrush(mist) }
        Spacer(
            Modifier
                .layout { measurable, limits ->
                    val small = measurable.measure(Constraints.fixed(limits.maxWidth / MIST_SCALE + 1, limits.maxHeight / MIST_SCALE + 1))
                    layout(limits.maxWidth, limits.maxHeight) { small.place(0, 0) }
                }
                .graphicsLayer {
                    scaleX = MIST_SCALE.toFloat()
                    scaleY = MIST_SCALE.toFloat()
                    transformOrigin = TransformOrigin(0f, 0f)
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawBehind {
                    mist.setFloatUniform("size", size.width, size.height)
                    mist.setFloatUniform("time", mistTime)
                    mist.setFloatUniform("heat", heat)
                    drawRect(mistBrush)
                },
        )

        val shader = remember { RuntimeShader(ORB_SHADER) }
        val brush = remember(shader) { ShaderBrush(shader) }
        val ring = remember { Ogham.carve("ogma".repeat(5)) }
        // The last carving, kept while it fades after the recording itself is gone.
        val held = remember { arrayOf(emptyList<Float>()) }
        Canvas(Modifier.fillMaxSize()) {
            shader.setFloatUniform("orb", size.width / 2, y, radius.coerceAtLeast(1f))
            shader.setFloatUniform("time", time)
            shader.setFloatUniform("amp", level.coerceIn(0f, 1f))
            shader.setFloatUniform("heat", heat)
            val center = Offset(size.width / 2, y)
            // Further out its glow is too faint to see.
            val glow = radius * (2.3f + level.coerceIn(0f, 1f))
            drawRect(brush, center - Offset(glow, glow), Size(glow * 2, glow * 2))
            if (idleRing > 0.01f) drawRing(ring, center, radius * 1.42f, time, idleRing)
            if (carvedAlpha > 0.01f) {
                val latest = currentMarks()
                if (latest.isNotEmpty() || pose == OrbPose.Recording) held[0] = latest
                // The ring stays where it was carved while the orb itself moves on.
                drawCarvedVoice(held[0], Offset(center.x, height * 0.47f), short * 0.25f * 1.42f, unroll.value, carvedAlpha)
            }
        }

        content()

        Box(
            Modifier
                .layout { measurable, _ ->
                    val side = (radius * 2).roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(Constraints.fixed(side, side))
                    layout(side, side) {
                        placeable.place(((width - side) / 2).roundToInt(), (y - side / 2f).roundToInt())
                    }
                }
                .clip(CircleShape)
                .then(if (orbLabel == null) Modifier else Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = orbLabel,
                    role = Role.Button,
                    onClick = onOrbClick,
                ).semantics { contentDescription = orbLabel }),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // Bigger on a bigger orb, but never as much bigger.
                val unit = 1.dp.toPx() * (size.minDimension / 64.dp.toPx()).pow(0.6f)
                drawMicrophone(microphone, unit)
                if (stop > 0.01f) {
                    val side = 15f * unit
                    drawRoundRect(OgmaColors.Bone, center - Offset(side, side) / 2f, Size(side, side), CornerRadius(4f * unit), alpha = 0.92f * stop)
                }
            }
        }
    }
}

private fun DrawScope.drawRing(ring: List<OghamStroke>, center: Offset, radius: Float, time: Float, alpha: Float) {
    drawCircle(OgmaColors.Verdigris, radius, center, alpha = 0.3f * alpha, style = Stroke(1.5.dp.toPx()))
    val steps = ring.last().position + 2
    val reach = 11.dp.toPx()
    ring.forEach { stroke ->
        val angle = stroke.position / steps.toFloat() * 2 * PI.toFloat() + time * 0.07f
        val out = Offset(cos(angle), sin(angle))
        val along = Offset(-out.y, out.x)
        val stem = center + out * radius
        val (from, to) = when (stroke.kind) {
            StrokeKind.Right -> Offset.Zero to out * reach
            StrokeKind.Left -> out * -reach to Offset.Zero
            StrokeKind.Across -> (out * -reach - along * (reach * 0.3f)) to (out * reach + along * (reach * 0.3f))
            StrokeKind.Notch -> out * (-reach * 0.25f) to out * (reach * 0.25f)
        }
        val glow = 0.5f + 0.4f * sin(time * 1.3f - stroke.position * 0.22f)
        drawLine(OgmaColors.Bone, stem + from, stem + to, 2.dp.toPx(), StrokeCap.Round, alpha = glow * alpha)
    }
}

/**
 * Your voice, carved around the orb. As [unroll] goes to 1 the ring first turns until its opening faces
 * down, then straightens like a strip of metal, keeping its top edge in the middle of the final line.
 */
private fun DrawScope.drawCarvedVoice(marks: List<Float>, center: Offset, radius: Float, unroll: Float, alpha: Float) {
    val turn = FastOutSlowInEasing.transform((unroll / 0.35f).coerceIn(0f, 1f))
    val open = FastOutSlowInEasing.transform(((unroll - 0.35f) / 0.65f).coerceIn(0f, 1f))
    val full = 2 * PI.toFloat()
    val sweep = full * (1 - open)
    val length = lerp(full * radius, size.width * 0.8f, open)
    val top = lerp(center.y - radius, size.height * 0.27f, open)

    // [place] runs from 0 to 1 along the strip. Returns the point there and the direction facing outwards.
    fun at(place: Float): Pair<Offset, Offset> {
        val along = place - 0.5f
        if (sweep < 0.01f) return Offset(center.x + along * length, top) to Offset(0f, -1f)
        val angle = along * sweep + PI.toFloat() * (1 - turn)
        val bend = length / sweep
        return Offset(center.x + bend * sin(angle), top + bend * (1 - cos(angle))) to Offset(sin(angle), -cos(angle))
    }

    val stemColor = lerp(OgmaColors.Ember, OgmaColors.Bone, unroll)
    var previous = at(0f).first
    for (i in 1..RING_MARKS) {
        val next = at(i / RING_MARKS.toFloat()).first
        drawLine(stemColor, previous, next, 1.8.dp.toPx(), StrokeCap.Round, alpha = 0.4f * alpha)
        previous = next
    }
    val color = lerp(Color(0xFFFFD9B8), OgmaColors.Bone, unroll)
    marks.forEachIndexed { index, level ->
        val (stem, out) = at(index / RING_MARKS.toFloat())
        val along = Offset(-out.y, out.x)
        val reach = (5 + level * 24).dp.toPx()
        val (from, to) = when (index / 4 % 3) {
            0 -> Offset.Zero to out * reach
            1 -> out * -reach to Offset.Zero
            else -> (out * -reach - along * (reach * 0.35f)) * 0.8f to (out * reach + along * (reach * 0.35f)) * 0.8f
        }
        drawLine(color, stem + from, stem + to, 2.4.dp.toPx(), StrokeCap.Round, alpha = 0.95f * alpha)
    }
    // Once straight, it gets the start and the end every line in the book has.
    val written = ((open - 0.75f) / 0.25f).coerceIn(0f, 1f) * alpha
    if (written > 0f) {
        val first = at(0f).first
        val start = first - Offset(16.dp.toPx(), 0f)
        drawLine(stemColor, start, first, 1.8.dp.toPx(), StrokeCap.Round, alpha = 0.6f * written)
        drawLineStart(start, Offset(1f, 0f), 9.dp.toPx(), stemColor, written)
        val end = at(1f).first
        drawPath(lineEnd(end, end + Offset(26.dp.toPx(), -2.dp.toPx()), 1.8.dp.toPx()), stemColor, 0.6f * written)
    }
}

private fun DrawScope.drawMicrophone(alpha: Float, unit: Float) {
    if (alpha < 0.01f) return
    val line = Stroke(2.4f * unit, cap = StrokeCap.Round)
    drawRoundRect(
        OgmaColors.Bone, center + Offset(-3.5f, -11f) * unit, Size(7f, 13f) * unit, CornerRadius(3.5f * unit), alpha = alpha,
    )
    drawArc(OgmaColors.Bone, 0f, 180f, false, center + Offset(-7.5f, -9f) * unit, Size(15f, 15f) * unit, alpha, line)
    drawLine(OgmaColors.Bone, center + Offset(0f, 6f) * unit, center + Offset(0f, 11f) * unit, 2.4f * unit, StrokeCap.Round, alpha = alpha)
}
