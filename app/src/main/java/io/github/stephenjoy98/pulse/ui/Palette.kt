package io.github.stephenjoy98.pulse.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// Pulse's palette: the colours of a height map the user picked (docs/design/colours-mockup.png). They mean "how many" or
// "how full", so they stay the same in every theme and don't follow the wallpaper. Everything else is app-common's theme.

/** Behind the heat: the icon's background. */
val HeatBackground = Color(0xFF101820)

/** Heatmaps, few to many: purple and blue over green and yellow to deep red. */
val HeatColours = listOf(
    Color(0xFF4A1486), Color(0xFF23329A), Color(0xFF26699A), Color(0xFF558B73), Color(0xFF99BA48),
    Color(0xFFE1C11F), Color(0xFFFC9710), Color(0xFFF2460E), Color(0xFFD9160F), Color(0xFF8E0A2E),
)

/** Graphs, few to many: the same with lighter ends, as the dark ones would be lost on a dark card. */
val GraphColours = listOf(
    Color(0xFF7440B8), Color(0xFF4458C8), Color(0xFF3A8EC2), Color(0xFF5FA583), Color(0xFF99BA48),
    Color(0xFFE1C11F), Color(0xFFFC9710), Color(0xFFF2460E), Color(0xFFDE2A22),
)

/** Time the screen was on, and time on the charger: picked by the user, not from the height map. */
val ScreenColour = Color(0xFF0077B6)
val ChargerColour = Color(0xFF38B000)

/** The battery, empty to full: the other way round, as red is what to look out for. */
private val LEVELS = arrayOf(0f to GraphColours[8], 0.25f to GraphColours[6], 0.5f to GraphColours[5], 0.85f to GraphColours[4], 1f to GraphColours[4])

/** The colour [level] (0 to 1) of the way through [colours]. */
fun colourAt(colours: List<Color>, level: Float): Color {
    val at = level.coerceIn(0f, 1f) * (colours.size - 1)
    val i = at.toInt().coerceAtMost(colours.size - 2)
    return lerp(colours[i], colours[i + 1], at - i)
}

/** For bars that stand on [low] in a graph that goes up to [high] (y, in pixels): the higher a bar, the more of the colours it shows. */
fun barBrush(low: Float, high: Float) = Brush.verticalGradient(GraphColours, startY = low, endY = high)

/** For the battery in a graph with 0% at [low] and 100% at [high]. */
fun levelBrush(low: Float, high: Float) = Brush.verticalGradient(*LEVELS, startY = low, endY = high)

/** The battery's colour at [percent]. */
fun levelColour(percent: Double): Color {
    val at = (percent / 100).toFloat().coerceIn(0f, 1f)
    val i = LEVELS.indexOfLast { it.first <= at }.coerceAtMost(LEVELS.size - 2)
    val (a, b) = LEVELS[i] to LEVELS[i + 1]
    return lerp(a.second, b.second, (at - a.first) / (b.first - a.first))
}
