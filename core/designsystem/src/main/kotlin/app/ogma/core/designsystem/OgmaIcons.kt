package app.ogma.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** One family of icons, cut with the same round stroke as the carvings. */
object OgmaIcons {
    val Back = icon("M19,12H5M11,6L5,12L11,18")
    val Add = icon("M12,5V19M5,12H19")
    val Write = icon("M4,20L5,15.5L16.5,4L20,7.5L8.5,19ZM14,6.5L17.5,10")
    val Search = icon("M10.5,4A6.5,6.5 0 1,0 10.51,4ZM15.5,15.5L20,20")
    val Clear = icon("M6,6L18,18M18,6L6,18")
    val Share = icon("M12,15V4M8,8L12,4L16,8M6,12V20H18V12")
    val Pin = icon("M9,4H15L14,10L17,13V14.5H7V13L10,10ZM12,14.5V20")
    val Color = icon("M12,4C12,4 6,10.5 6,14.5A6,6 0 0,0 18,14.5C18,10.5 12,4 12,4Z")
    val Delete = icon("M5,7H19M10,7V4.5H14V7M7,7L8,20H16L17,7M10.5,11V16M13.5,11V16")
    val Move = icon("M4,18V6H9.5L11.5,8.5H20V18ZM9,13H15M12.7,10.7L15,13L12.7,15.3")
    val Retry = icon("M19,12A7,7 0 1,1 16.5,6.6M17,3.5V7H13.5")
    val List = icon("M9,6H20M9,12H20M9,18H20M4.5,6H5M4.5,12H5M4.5,18H5")
    val Pause = icon("M8.5,5.5V18.5M15.5,5.5V18.5", width = 3f)
    val Play = icon("M8.5,5.5L18.5,12L8.5,18.5Z", filled = true)
    val Download = icon("M12,4V15M8,11L12,15L16,11M5,19.5H19")
    val Backup = icon("M4,5H20V9H4ZM5.5,9V19.5H18.5V9M10,13H14")
    val Restore = icon("M5,12A7,7 0 1,0 7.5,6.6M7,3.5V7H10.5M12,8.5V12L14.5,13.5")
    val Document = icon("M6,3.5H14L18,7.5V20.5H6ZM9,11H15M9,15H15")
    val Melody = icon("M6,20V6C9,3 11,8.5 14.5,7.5C17,6.8 18,4.5 18,4.5C18.5,12 14,19 6,20M9.5,8.5V18.8M13,9.5V16.8")
    val Adjust = icon("M4,8H11M17,8H20M4,16H7M13,16H20M14,5.5V10.5M10,13.5V18.5")
    val Voice = icon("M4,10.5V13.5M8,7V17M12,4V20M16,8V16M20,10.5V13.5")
    val Widget = icon("M4,4H20V20H4ZM12,8A4,4 0 1,1 11.99,8Z")
    val Tile = icon("M4,4H10.5V10.5H4ZM13.5,4H20V10.5H13.5ZM4,13.5H10.5V20H4ZM16.75,13.5V20M13.5,16.75H20")
    val Inbox = icon("M4,13L6.5,5H17.5L20,13V19H4ZM4,13H9L10.5,15.5H13.5L15,13H20")
}

/** Drawn in white. Whoever shows it gives it its color. */
private fun icon(path: String, width: Float = 1.7f, filled: Boolean = false): ImageVector {
    val ink = SolidColor(Color.White)
    return ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            addPathNodes(path),
            fill = if (filled) ink else null,
            stroke = ink,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
