package io.github.stephenjoy98.pulse.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import io.github.stephenjoy98.pulse.touch.HeatGrid

// The heatmap keeps the icon's colours in every theme: they mean "how many", so they can't follow the wallpaper.

/** Behind the heat: the icon's background. */
val HeatBackground = Color(0xFF101820)

/** Few to many: teal, green, yellow, orange, deep red. */
val HeatColours = listOf(Color(0xFF21B6C9), Color(0xFF63C96F), Color(0xFFF7D038), Color(0xFFF5722A), Color(0xFFC2183F))

/** Bars, and the bar that stands out. */
val BarColour = Color(0xFF2E93A0)
val BarHighlight = Color(0xFFF7D038)

private fun heatColour(level: Float): Color {
    val ramp = listOf(HeatColours[0].copy(alpha = 0f)) + HeatColours
    val at = level.coerceIn(0f, 1f) * (ramp.size - 1)
    val i = at.toInt().coerceAtMost(ramp.size - 2)
    return lerp(ramp[i], ramp[i + 1], at - i)
}

/** [grid] as heat, filling the space given; [turned] draws it as seen with the phone sideways. [label]: for screen readers. */
@Composable
fun HeatPicture(grid: IntArray, label: String, modifier: Modifier = Modifier, turned: Boolean = false) {
    val picture = remember(grid, turned) {
        val levels = HeatGrid.smooth(grid).let { if (turned) HeatGrid.sideways(it) else it }
        val pixels = IntArray(levels.size) { heatColour(levels[it]).toArgb() }
        val (w, h) = if (turned) HeatGrid.ROWS to HeatGrid.COLUMNS else HeatGrid.COLUMNS to HeatGrid.ROWS
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Canvas(modifier.semantics { contentDescription = label }) {
        drawRect(HeatBackground)
        drawImage(picture, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.High)
    }
}
