package app.ogma.core.designsystem

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object OgmaColors {
    val Night = Color(0xFF07100F)
    val Bone = Color(0xFFECE6D6)
    val Mist = Color(0xFFB9C4BD)
    val Dim = Color(0xFFA3B0A9)
    val Verdigris = Color(0xFF6FDCC0)
    val Ember = Color(0xFFFF9560)

    /** Colors an idea can take. Stored by index, so only append to this list. */
    val Ideas = listOf(Verdigris, Ember, Color(0xFFE8C86A), Color(0xFF8FB8FF), Color(0xFFF08FA8))

    fun idea(index: Int): Color = Ideas[index.mod(Ideas.size)]

    /** Iron ink, for writing on the page. */
    val Ink = Color(0xFF2B1B0F)
    val InkSoft = Color(0xFF423018)

    /** The same idea colors as [Ideas], as a scribe could have mixed them. Readable on the page. */
    val Inks = listOf(Color(0xFF093F34), Color(0xFF6E1F06), Color(0xFF4A3606), Color(0xFF1A3868), Color(0xFF681B34))

    fun ink(index: Int): Color = Inks[index.mod(Inks.size)]
}

/** True when the person turned system animations off. Everything still works, nothing drifts. */
val LocalReducedMotion = staticCompositionLocalOf { false }

private val Colors = darkColorScheme(
    primary = OgmaColors.Verdigris,
    onPrimary = OgmaColors.Night,
    background = OgmaColors.Night,
    onBackground = OgmaColors.Bone,
    surface = OgmaColors.Night,
    onSurface = OgmaColors.Bone,
    onSurfaceVariant = OgmaColors.Dim,
)

/** Calligraphic, for names and titles. */
@OptIn(ExperimentalTextApi::class)
private val Alegreya = FontFamily(
    Font(R.font.alegreya, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
)

/** Its plain sibling, for reading and for buttons. */
private val AlegreyaSans = FontFamily(
    Font(R.font.alegreya_sans, FontWeight.Normal),
    Font(R.font.alegreya_sans_medium, FontWeight.Medium),
)

/** Old Irish book lettering. Only for Ogma's own name. */
val NameStyle = TextStyle(fontFamily = FontFamily(Font(R.font.uncial_antiqua)), fontSize = 46.sp, lineHeight = 52.sp)

/** Digits as tall as capitals and all equally wide, so running time doesn't wobble. */
const val STEADY_DIGITS = "lnum, tnum"

private fun title(size: Int, line: Int) =
    TextStyle(fontFamily = Alegreya, fontWeight = FontWeight.Medium, fontSize = size.sp, lineHeight = line.sp)

private fun reading(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = AlegreyaSans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

// Alegreya's letters are small for their size, so these numbers are larger than usual.
private val Type = Typography(
    displaySmall = title(52, 56).copy(fontFeatureSettings = STEADY_DIGITS),
    headlineMedium = title(35, 40),
    titleLarge = title(26, 30),
    bodyLarge = reading(19, 26),
    bodyMedium = reading(18, 24),
    labelLarge = reading(17, 22, FontWeight.Medium),
    labelMedium = reading(16, 20, FontWeight.Medium).copy(fontFeatureSettings = STEADY_DIGITS),
)

@Composable
fun OgmaTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    var reduced by remember { mutableStateOf(resolver.animationsOff()) }
    // Followed while open, so turning animations off works without restarting the app.
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = resolver.animationsOff()
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { vellum(context.resources) } }
    CompositionLocalProvider(LocalReducedMotion provides reduced) {
        MaterialTheme(colorScheme = Colors, typography = Type, content = content)
    }
}

private fun ContentResolver.animationsOff() = Settings.Global.getFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
