package io.github.stephenjoy98.pulse.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import io.github.stephenjoy98.pulse.touch.HeatGrid

/** From nothing through all [HeatColours]. */
private val RAMP = listOf(HeatColours[0].copy(alpha = 0f)) + HeatColours

/** Points per square each way in the picture. */
private const val FINE = 4

/** Every level worked out once, as a picture has many points. */
private val COLOURS = IntArray(1024) { colourAt(RAMP, it / 1023f).toArgb() }

/** [grid] as heat, filling the space given; [turned] draws it as seen with the phone sideways. [label]: for screen readers. */
@Composable
fun HeatPicture(grid: IntArray, label: String, modifier: Modifier = Modifier, turned: Boolean = false) {
    val picture = remember(grid, turned) {
        val levels = HeatGrid.smooth(grid).let { if (turned) HeatGrid.sideways(it) else it }
        // Levels are enlarged, not colours: halfway between green and red is yellow, not brown.
        val fine = HeatGrid.enlarge(levels, if (turned) HeatGrid.ROWS else HeatGrid.COLUMNS, FINE)
        val pixels = IntArray(fine.size) { COLOURS[(fine[it] * (COLOURS.size - 1)).toInt()] }
        val w = FINE * if (turned) HeatGrid.ROWS else HeatGrid.COLUMNS
        val h = fine.size / w
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Canvas(modifier.semantics { contentDescription = label }) {
        drawRect(HeatBackground)
        drawImage(picture, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.High)
    }
}
