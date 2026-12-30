package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.dockInset
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.HeatKind
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.touch.HeatGrid

/** What the heatmap is of. */
data class HeatChoice(
    val app: String? = null, val period: Period = Period.WEEK, val turned: Boolean = false, val kind: HeatKind = HeatKind.ALL,
    /** The letters instead of the screen; they have no app. */
    val keyboard: Boolean = false,
)

/**
 * The big heatmap: of any app, period, way of holding the phone, and of taps or swipes alone. [apps]: most touched first,
 * [screenRatio]: width / height of the device's screen. [letters] draws the keyboard, for a period. [basic]: how many of the touches chosen Basic mode counted; with any, a
 * switch puts their approximate places in the picture.
 */
@Composable
fun HeatmapScreen(choice: HeatChoice, grid: IntArray?, apps: List<String>, screenRatio: Float, corner: @Composable () -> Unit, basic: Int, approximate: Boolean, onApproximate: (Boolean) -> Unit, letters: @Composable (Period) -> Unit, onChoice: (HeatChoice) -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.padding(start = 24.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Heatmap", Modifier.weight(1f), MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.headlineMedium)
            corner()
        }
        ConnectedButtonGroup(
            listOf("Screen", "Keyboard"), if (choice.keyboard) 1 else 0, { onChoice(choice.copy(keyboard = it == 1)) }, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val name = choice.app?.let { appInfo(it).value?.name.orEmpty() } ?: "All apps"
            if (!choice.keyboard) ChoiceChip(name, R.drawable.ic_grid_view, chosen = true) { close ->
                AppItem(null) { close(); onChoice(choice.copy(app = null)) }
                for (app in apps) AppItem(app) { close(); onChoice(choice.copy(app = app)) }
            }
            ChoiceChip(choice.period.label) { close ->
                for (p in Period.entries) DropdownMenuItem({ Text(p.label) }, tapped(Haptic.SELECT) { close(); onChoice(choice.copy(period = p)) })
            }
            if (!choice.keyboard) ChoiceChip(if (choice.turned) "Sideways" else "Upright") { close ->
                DropdownMenuItem({ Text("Upright") }, tapped(Haptic.SELECT) { close(); onChoice(choice.copy(turned = false)) })
                DropdownMenuItem({ Text("Sideways") }, tapped(Haptic.SELECT) { close(); onChoice(choice.copy(turned = true)) })
            }
        }
        if (choice.keyboard) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = dockInset())) { letters(choice.period) }
            return@Column
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp, horizontal = 12.dp), contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(28.dp)
            val ratio = screenRatio.coerceIn(0.3f, 3f)
            // As large as fits: high for an upright phone, wide for a sideways one.
            val frame = Modifier.aspectRatio(if (choice.turned) 1 / ratio else ratio, matchHeightConstraintsFirst = !choice.turned)
                .clip(shape).border(2.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            if (grid != null) HeatPicture(grid, "Where you touched", frame, choice.turned)
            if (grid != null && grid.all { it == 0 }) Text(
                if (basic > 0 && !approximate) "Only approximate places here so far" else "No touches here yet", Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.bodyLarge, color = Color(0xFFE3E3E3), textAlign = TextAlign.Center,
            )
        }
        FewToMany(HeatColours, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp))
        ConnectedButtonGroup(
            listOf("All", "Taps", "Swipes"), choice.kind.ordinal, { onChoice(choice.copy(kind = HeatKind.entries[it])) },
            Modifier.padding(horizontal = 12.dp).padding(bottom = if (basic > 0) 8.dp else dockInset()),
        )
        if (basic > 0) Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = dockInset())) {
            SettingRow(
                R.drawable.ic_touch_app, "Include approximate places", "${number(basic)} ${if (basic == 1) "touch" else "touches"} from Basic mode",
                checked = approximate, onChecked = onApproximate,
            )
        }
    }
}

/** What [colours] mean. */
@Composable
fun FewToMany(colours: List<Color>, modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Text("Few", style = MaterialTheme.typography.bodySmall, color = grey)
    Box(Modifier.padding(horizontal = 10.dp).width(170.dp).height(8.dp).background(Brush.horizontalGradient(colours), RoundedCornerShape(4.dp)))
    Text("Many", style = MaterialTheme.typography.bodySmall, color = grey)
}

@Composable
private fun AppItem(app: String?, onClick: () -> Unit) {
    val info = app?.let { appInfo(it).value }
    DropdownMenuItem(
        text = { Text(if (app == null) "All apps" else info?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        onClick = tapped(Haptic.SELECT, onClick),
        leadingIcon = { if (app == null) MaterialIcon(R.drawable.ic_grid_view, null) else AppIcon(info, 28.dp) },
    )
}

/** A filled chip that opens a menu; [menu] gets what closes it. */
@Composable
private fun ChoiceChip(label: String, @DrawableRes icon: Int? = null, chosen: Boolean = false, menu: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Box {
        Surface(
            onClick = tapped { open = true }, shape = RoundedCornerShape(12.dp),
            color = if (chosen) c.secondaryContainer else c.surfaceContainerHigh,
            contentColor = if (chosen) c.onSecondaryContainer else c.onSurface,
        ) {
            Row(Modifier.height(36.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) MaterialIcon(icon, null, Modifier.padding(end = 6.dp).size(18.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                MaterialIcon(R.drawable.ic_expand_more, null, Modifier.padding(start = 6.dp).size(18.dp))
            }
        }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp)) { menu { open = false } }
    }
}
