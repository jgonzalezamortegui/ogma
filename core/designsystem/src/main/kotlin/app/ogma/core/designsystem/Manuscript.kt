package app.ogma.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// How the scribe of the Book of Ballymote (folio 170r, about 1390) begins and ends a line of Ogham.

private const val CURL_POINTS = 30

/**
 * The start of a line: it splits into two curls, one to each side, that roll up into themselves.
 * [at] is where they meet the line, [along] the direction the line runs in, [radius] the size of a curl.
 */
fun lineStart(at: Offset, along: Offset, radius: Float): Path = Path().apply {
    val out = Offset(along.y, -along.x)
    // The second curl is a little smaller and shorter. Nobody draws the same curl twice.
    curl(at, along, out, radius, turns = 1.42f)
    curl(at, along, -out, radius * 0.84f, turns = 1.2f)
}

private fun Path.curl(at: Offset, along: Offset, out: Offset, radius: Float, turns: Float) {
    val center = at + out * radius
    for (i in 0..CURL_POINTS) {
        val t = i / CURL_POINTS.toFloat()
        val angle = -t * turns * 2 * PI.toFloat()
        val point = center + (along * sin(angle) - out * cos(angle)) * (radius * (1 - 0.7f * t))
        if (i == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
    }
}

/** The end of a line: it runs on alone, getting thinner until the pen lifts. */
fun lineEnd(from: Offset, to: Offset, width: Float): Path = Path().apply {
    val along = (to - from) / (to - from).getDistance()
    val side = Offset(-along.y, along.x) * (width / 2)
    val middle = (from + to) / 2f - side * 1.6f
    moveTo(from.x + side.x, from.y + side.y)
    quadraticTo(middle.x + side.x, middle.y + side.y, to.x, to.y)
    quadraticTo(middle.x - side.x, middle.y - side.y, from.x - side.x, from.y - side.y)
    close()
}

fun DrawScope.drawLineStart(at: Offset, along: Offset, radius: Float, color: Color, alpha: Float = 1f) {
    val curls = lineStart(at, along, radius)
    drawPath(curls, color, alpha * 0.13f, Stroke(6.dp.toPx(), cap = StrokeCap.Round))
    drawPath(curls, color, alpha, Stroke(2.dp.toPx(), cap = StrokeCap.Round))
}

/** A long tail with the small cross that closes some of the lines. */
fun DrawScope.drawLineEnd(from: Offset, to: Offset, color: Color) {
    drawPath(lineEnd(from, to, 2.4.dp.toPx()), color)
    val along = (to - from) / (to - from).getDistance()
    val side = Offset(-along.y, along.x)
    val center = from + (to - from) * 0.62f
    val arm = 5.dp.toPx()
    drawLine(color, center - (along + side) * arm, center + (along + side) * arm, 1.8.dp.toPx(), StrokeCap.Round)
    drawLine(color, center - (along - side) * arm, center + (along - side) * arm, 1.8.dp.toPx(), StrokeCap.Round)
}
