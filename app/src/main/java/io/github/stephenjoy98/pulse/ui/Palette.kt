package io.github.stephenjoy98.pulse.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

// Pulse's palette, picked by the user (docs/design/colours-mockup.png). Where the colour itself says "how many", it's from a
// height map; bars are plain, with the highest marked. These stay the same in every theme and don't follow the wallpaper.
// Everything else is app-common's theme.

/** Behind the heat: the icon's background. */
val HeatBackground = Color(0xFF101820)

/** Heatmaps, few to many: purple and blue over green and yellow to deep red. */
val HeatColours = listOf(
    Color(0xFF4A1486), Color(0xFF23329A), Color(0xFF26699A), Color(0xFF558B73), Color(0xFF99BA48),
    Color(0xFFE1C11F), Color(0xFFFC9710), Color(0xFFF2460E), Color(0xFFD9160F), Color(0xFF8E0A2E),
)

/** The hours of a week, few to many: the same with lighter ends, as the dark ones would be lost on a dark card. */
val GridColours = listOf(
    Color(0xFF7440B8), Color(0xFF4458C8), Color(0xFF3A8EC2), Color(0xFF5FA583), Color(0xFF99BA48),
    Color(0xFFE1C11F), Color(0xFFFC9710), Color(0xFFF2460E), Color(0xFFDE2A22),
)

/** The keyboard, few to many: one colour, brighter for more. The other way round on a light page, where dark stands out. */
private val TEAL = listOf(Color(0xFF15302F), Color(0xFF175A5C), Color(0xFF1B8792), Color(0xFF2DB8C6), Color(0xFF92E6EE))
private val TEAL_LIGHT = listOf(Color(0xFFC9F1F5), Color(0xFF92DCE5), Color(0xFF3FB0BD), Color(0xFF1B8792), Color(0xFF175A5C))

@Composable
@ReadOnlyComposable
fun keyColours(): List<Color> = if (isDark()) TEAL else TEAL_LIGHT

@Composable
@ReadOnlyComposable
private fun isDark() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * The greys of the graphs, all on a card. [off]: it was off; [outline]: around a day; [unused]: still to come, or not known;
 * [later]: around a day still to come.
 */
class Greys(val off: Color, val outline: Color, val unused: Color, val later: Color)

/** Mixed from the theme, so they suit colours from the wallpaper too. Solid, as they lie on each other. */
@Composable
@ReadOnlyComposable
fun greys(): Greys {
    val c = MaterialTheme.colorScheme
    val dark = isDark()
    fun grey(share: Float) = c.onSurface.copy(alpha = share).compositeOver(c.surfaceContainer)
    return Greys(grey(if (dark) 0.05f else 0.1f), grey(if (dark) 0.2f else 0.3f), lerp(c.surfaceContainer, c.background, 0.42f), grey(if (dark) 0.06f else 0.12f))
}

/** Bars, and the highest of them: the user's own choice, as are the next two and the battery's. */
val BarColour = Color(0xFF1565C0)
val HighestColour = Color(0xFFC62828)

/** Time the screen was on, and time on the charger or connected. */
val ScreenColour = BarColour
val ChargerColour = Color(0xFF38B000)

/** The battery, empty to full. */
private val LEVELS = arrayOf(0f to Color(0xFFC40000), 0.15f to Color(0xFFFF9900), 0.3f to Color(0xFFDBD800), 1f to Color(0xFF14CC00))

/** The colour [level] (0 to 1) of the way through [colours]. */
fun colourAt(colours: List<Color>, level: Float): Color {
    val at = level.coerceIn(0f, 1f) * (colours.size - 1)
    val i = at.toInt().coerceAtMost(colours.size - 2)
    return lerp(colours[i], colours[i + 1], at - i)
}

/** The battery's colours as a picture one pixel wide, full at the top. */
private val levelPicture: Bitmap by lazy {
    val high = 256
    Bitmap.createBitmap(IntArray(high) { levelColour(100 * (high - it - 0.5) / high).toArgb() }, 1, high, Bitmap.Config.ARGB_8888)
}

/**
 * For the battery in a graph with 0% at [low] and 100% at [high]. From a picture, not a gradient: filling the detailed day's
 * area with a gradient of four colours made the Android 16 emulator hang and quit (4 of 4 runs, never with the picture).
 */
fun levelBrush(low: Float, high: Float): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader = BitmapShader(levelPicture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply { setScale(1f, (low - high) / levelPicture.height); postTranslate(0f, high) })
    }
}

/** The battery's colour at [percent]. */
fun levelColour(percent: Double): Color {
    val at = (percent / 100).toFloat().coerceIn(0f, 1f)
    val i = LEVELS.indexOfLast { it.first <= at }.coerceAtMost(LEVELS.size - 2)
    val (a, b) = LEVELS[i] to LEVELS[i + 1]
    return lerp(a.second, b.second, (at - a.first) / (b.first - a.first))
}
