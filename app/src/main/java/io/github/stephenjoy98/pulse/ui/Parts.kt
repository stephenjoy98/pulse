package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.winter.snowCap
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import io.github.stephenjoy98.pulse.data.Bars
import io.github.stephenjoy98.pulse.data.Device
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.theme.LocalExpressive
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.theme.fastSpatialSpring
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.AppNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/** Every page, with the one that Back goes to. */
enum class Page(val parent: Page?) {
    TODAY(null), HEATMAP(TODAY), APPS(TODAY), RECORDS(TODAY), SETTINGS(TODAY),
    /** One app; Back goes to where it was opened from. */
    APP(APPS),
    REPORT(TODAY), KEYBOARD(TODAY),
    ACCOUNT(SETTINGS), BACKUP(ACCOUNT), DEVICES(ACCOUNT),
    LOOK(SETTINGS), COUNTING(SETTINGS), PRIVACY(SETTINGS), NOT_COUNTED(PRIVACY), DELETE(PRIVACY),
    /** Back goes to where it was opened from. */
    HOW(PRIVACY), UPDATES(SETTINGS),
    ABOUT(SETTINGS), FEATURES(ABOUT), CHANGELOG(ABOUT);

    val tab: Tab? get() = Tab.entries.firstOrNull { it.page == this }
}

/** The pages in the dock. */
enum class Tab(val page: Page, val label: String, @DrawableRes val icon: Int) {
    TODAY(Page.TODAY, "Today", R.drawable.ic_home), HEATMAP(Page.HEATMAP, "Heatmap", R.drawable.ic_touch_app),
    APPS(Page.APPS, "Apps", R.drawable.ic_grid_view), RECORDS(Page.RECORDS, "Records", R.drawable.ic_insights),
    SETTINGS(Page.SETTINGS, "Settings", R.drawable.ic_settings)
}

private val DOCK_HEIGHT = 64.dp
private val DOCK_GAP = 12.dp

/** The room to leave under a page for the dock. */
@Composable
fun dockInset(): Dp = DOCK_HEIGHT + DOCK_GAP * 2 + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** The floating dock, as in Waypoint: a step lighter than the cards it floats over. */
@Composable
fun Dock(tab: Tab, onTab: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val haptic = rememberHaptic()
    val c = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = DOCK_GAP),
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(DOCK_HEIGHT / 2), shadowElevation = 8.dp, modifier = Modifier.height(DOCK_HEIGHT),
            color = if (c.background.luminance() < 0.5f) c.surfaceContainerHigh else c.surfaceContainerHighest,
        ) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (t in Tab.entries) {
                    val chosen = t == tab
                    val pill by animateColorAsState(c.secondaryContainer.copy(alpha = if (chosen) 1f else 0f), effectsSpring(), label = "pill")
                    val pop by animateFloatAsState(if (chosen) 1.1f else 1f, fastSpatialSpring(), label = "pop")
                    Box(
                        Modifier.width(60.dp).height(48.dp).clip(RoundedCornerShape(24.dp)).background(pill)
                            .clickable { haptic(if (chosen) Haptic.TAP else Haptic.SELECT); onTab(t) }
                            .semantics { contentDescription = t.label; selected = chosen },
                        contentAlignment = Alignment.Center,
                    ) {
                        MaterialIcon(t.icon, null, Modifier.scale(pop), if (chosen) c.onSecondaryContainer else c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** The corner of cards, as settings tiles have it. */
@Composable
fun cardCorner(): Dp = if (LocalExpressive.current) 24.dp else 16.dp

/** The winter theme's snow for tile [i] of a list: it settles on the first one. Put it after the padding. */
@Composable
fun Modifier.snowOnFirst(i: Int): Modifier = if (i == 0) snowCap(cardCorner()) else this

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier.snowCap(cardCorner()), RoundedCornerShape(cardCorner()), MaterialTheme.colorScheme.surfaceContainer, content = content)

/** [app]'s name and icon, once loaded. */
@Composable
fun appInfo(app: String): State<AppNames.Info?> {
    val context = LocalContext.current
    return produceState<AppNames.Info?>(null, app) { value = withContext(Dispatchers.IO) { AppNames.of(context, app) } }
}

/** An app's icon; a plain tile while it loads or when there's none. */
@Composable
fun AppIcon(info: AppNames.Info?, size: Dp, modifier: Modifier = Modifier) {
    val icon = info?.icon
    if (icon != null) Image(icon, null, modifier.size(size))
    else Box(
        modifier.size(size).clip(RoundedCornerShape(size / 4)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) { MaterialIcon(R.drawable.ic_grid_view, null, Modifier.size(size / 2), MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** A thin bar, filled for [share] of its width; a full one is the highest of its list, in its own colour unless [colour] is given. */
@Composable
fun Meter(share: Float, colour: Color = if (share >= 1f) HighestColour else BarColour) = Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(5.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)) {
    Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(colour, CircleShape))
}

/** Whose counts a page shows, under its title, when they're another device's. */
@Composable
fun DeviceLine(other: Device) = Text(
    "${other.name} · up to date as of ${moment(LocalContext.current, other.upTo)}", style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
)

/** Touches over time as bars, the highest in its own colour. [onClick]: opens more about it. */
@Composable
fun BarChart(bars: Bars, onClick: (() -> Unit)? = null) = Card(Modifier.fillMaxWidth()) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val most = bars.values.max()
    val highest = if (most > 0) bars.values.indexOf(most) else -1
    Column((if (onClick != null) Modifier.clickable(onClickLabel = "Open the report", onClick = tapped(onClick = onClick)) else Modifier).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(bars.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(bars.note, style = MaterialTheme.typography.bodyMedium, color = grey)
            if (onClick != null) MaterialIcon(R.drawable.ic_chevron_right, null, Modifier.padding(start = 4.dp).size(20.dp), grey)
        }
        val gap = if (bars.values.size <= 12) 4.dp else 3.dp
        Row(
            Modifier.padding(top = 14.dp).fillMaxWidth().height(96.dp)
                .clearAndSetSemantics { contentDescription = "Touches, ${bars.title.lowercase()}. ${bars.note}, at most ${number(most)}" },
            horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom,
        ) {
            bars.values.forEachIndexed { i, n ->
                Box(
                    Modifier.weight(1f).heightIn(min = 2.dp).fillMaxHeight(if (most > 0) n / most.toFloat() else 0f)
                        .background(if (i == highest) HighestColour else BarColour, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                )
            }
        }
        HorizontalDivider()
        // A label under each bar, or a few from end to end.
        val each = bars.labels.size == bars.values.size
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = if (each) Arrangement.spacedBy(gap) else Arrangement.SpaceBetween) {
            for (l in bars.labels) Text(l, if (each) Modifier.weight(1f) else Modifier, grey, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

/** A small grey heading above a group of tiles. */
@Composable
fun Heading(text: String) = Text(
    text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
)

fun number(n: Int): String = NumberFormat.getIntegerInstance().format(n)

/** "24 cm", "124 m", "3.1 km". */
fun distance(metres: Double): String = when {
    metres < 1 -> "${(metres * 100).roundToInt()} cm"
    metres < 10 -> String.format(Locale.getDefault(), "%.1f m", metres)
    metres < 1000 -> "${metres.toInt()} m"
    else -> String.format(Locale.getDefault(), "%.1f km", metres / 1000)
}

/** "4 h 37 min", "52 min". */
fun duration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        ms in 1 until 60_000 -> "under a minute"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}
