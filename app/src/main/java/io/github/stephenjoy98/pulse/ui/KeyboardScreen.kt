package io.github.stephenjoy98.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.touch.Keys
import io.github.stephenjoy98.pulse.touch.TouchReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale
import kotlin.math.pow

private val ROWS = listOf(
    letters("1234567890"), letters("qwertyuiop"), letters("asdfghjkl"), listOf(Keys.SHIFT) + letters("zxcvbnm") + Keys.BACKSPACE,
    listOf(Keys.COMMA, Keys.SPACE, Keys.FULL_STOP, Keys.ENTER),
)
private fun letters(row: String) = row.map { "$it" }
private val LATIN = ('a'..'z').map { "$it" }.toSet()
private const val MOST_SHOWN = 10

/** Which keys were pressed how often, opened from Today. [viewed]: as in [Devices.viewed]. */
@Composable
fun KeyboardScreen(viewed: String?, other: Device?, day: LocalDate, connection: Connection.State, open: (Page) -> Unit, onBack: () -> Unit) {
    var at by rememberSaveable { mutableIntStateOf(Period.WEEK.ordinal) }
    SettingsPage("Keyboard", onBack) {
        if (other != null) DeviceLine(other)
        ConnectedButtonGroup(listOf("Day", "Week", "Month", "All"), at, { at = it }, Modifier.padding(horizontal = 12.dp))
        LetterCounts(viewed, Period.entries[at], day, connection)
        SettingsGroup(null) { tile { SettingRow(R.drawable.ic_help_outline, "How Pulse counts", "What is kept and what never is", chevron = true, onClick = { open(Page.HOW) }) } }
    }
}

/** The keys pressed in [period] on a keyboard, each as its share of all, and the most pressed of them; also on the Heatmap page. */
@Composable
fun LetterCounts(viewed: String?, period: Period, day: LocalDate, connection: Connection.State) {
    val context = LocalContext.current
    val version by Counts.version.collectAsStateWithLifecycle()
    val counting by Prefs.countLetters.collectAsStateWithLifecycle()
    val letters by produceState<Pair<Period, Map<String, Int>>?>(null, version, viewed, day, period) {
        value = period to withContext(Dispatchers.IO) {
            Devices.sources(context, viewed).flatMap { it.counts.letters(period.from(), Long.MAX_VALUE).entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        }
    }
    // Not another period's while the new one loads.
    val counts = letters?.takeIf { it.first == period }?.second ?: return
    val sorted = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    val total = counts.values.sum()
    val most = sorted.firstOrNull()?.value ?: 0
    val colours = keyColours()
    Column(Modifier.padding(horizontal = 12.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
                Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(number(total), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        (if (total == 1) "key" else "keys") + " pressed " + if (period == Period.ALL) "in all" else period.label.replaceFirstChar(Char::lowercase), Modifier.weight(1f).padding(start = 12.dp),
                        MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                // For another alphabet these keys would all be empty.
                if (counts.isEmpty() || counts.keys.none { it.length == 1 && it[0].isLetter() } || counts.keys.any { it in LATIN }) {
                    Spacer(Modifier.height(14.dp))
                    Board(counts, most, total, colours)
                    FewToMany(colours, Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp))
                }
            }
        }
        if (sorted.isNotEmpty()) Column {
            Heading("Most pressed")
            val shown = sorted.take(MOST_SHOWN)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                shown.forEachIndexed { i, (key, n) ->
                    Surface(Modifier.snowOnFirst(i), shape = tileShape(i, shown.size, cardCorner()), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "${keyName(key)}: ${percent(n, total)}" }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(28.dp), Alignment.Center) { Face(key, MaterialTheme.typography.titleMedium) }
                            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) { Meter(n / most.toFloat(), keyColour(colours, n, most)) }
                            Text(percent(n, total), Modifier.widthIn(min = 56.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                        }
                    }
                }
            }
        }
        // More than once, as something else can be over the keyboard for a moment.
        val silent = connection.status?.let { it.getInt(TouchReader.KEYS_SILENT) > 2 && it.getInt(TouchReader.LETTERS) == 0 } == true
        val note = when {
            viewed == null && !counting -> "Counting keys is off. You can turn it on in Settings, Counting."
            viewed != null && counts.isEmpty() -> "No keys here. They're only in the backup of a device where “Include key counts” is on."
            viewed == null && counts.isEmpty() && silent -> "Your keyboard doesn't tell where its keys are, so they can't be counted. Its taps still are."
            else -> "Only how often each key was pressed, for a whole day. Never the order, the words or the app, and nothing in password boxes or on number pads. Swiped words aren't counted."
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            MaterialIcon(R.drawable.ic_info, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            Text(note, Modifier.padding(start = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The colour of a key pressed [n] times, when the first was pressed [most] times. */
private fun keyColour(colours: List<Color>, n: Int, most: Int) = colourAt(colours, (n / most.toFloat()).pow(0.7f))

/** [n] of [total] as "12.2%". What would round to nothing is "<0.1%", as only a key never pressed is "0%". */
fun percent(n: Int, total: Int, locale: Locale = Locale.getDefault()): String {
    val of = if (total == 0) 0.0 else n * 100.0 / total
    return if (n == 0) "0%" else if (of < 0.05) String.format(locale, "<%.1f%%", 0.1) else String.format(locale, "%.1f%%", of)
}

/** What a key is called when read out. */
private fun keyName(key: String) = when (key) {
    Keys.SPACE -> "Space"
    Keys.BACKSPACE -> "Backspace"
    Keys.SHIFT -> "Shift"
    Keys.ENTER -> "Enter"
    Keys.COMMA -> "Comma"
    Keys.FULL_STOP -> "Full stop"
    else -> key.uppercase(Locale.getDefault())
}

private fun keyIcon(key: String) = when (key) {
    Keys.SPACE -> R.drawable.ic_space_bar
    Keys.BACKSPACE -> R.drawable.ic_backspace
    Keys.SHIFT -> R.drawable.ic_keyboard_capslock
    Keys.ENTER -> R.drawable.ic_keyboard_return
    else -> null
}

/** What's on a key: its letter or sign, or an icon. */
@Composable
private fun Face(key: String, style: TextStyle, ink: Color = Color.Unspecified) {
    val icon = keyIcon(key)
    if (icon == null) Text(key.uppercase(Locale.getDefault()), color = ink, style = style, fontWeight = FontWeight.SemiBold)
    // As high as the text, with any text size.
    else MaterialIcon(icon, null, Modifier.size(with(LocalDensity.current) { style.lineHeight.toDp() }), if (ink == Color.Unspecified) MaterialTheme.colorScheme.onSurface else ink)
}

/** The keys as on a keyboard, coloured by how often they were pressed. */
@Composable
private fun Board(counts: Map<String, Int>, most: Int, total: Int, colours: List<Color>) {
    val none = greys().off
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (row in ROWS) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // Shorter rows are set in, so all letters are as wide as in the first.
            val side = (ROWS[0].size - row.sumOf { width(it).toDouble() }.toFloat()) / 2
            if (side > 0.01f) Spacer(Modifier.weight(side))
            for (key in row) {
                val n = counts[key] ?: 0
                val colour = if (n == 0) none else keyColour(colours, n, most)
                val ink = if (n == 0) MaterialTheme.colorScheme.onSurfaceVariant else if (colour.luminance() > 0.18f) Color(0xFF0E0E0E) else Color(0xFFE9E9E9)
                Column(
                    Modifier.weight(width(key)).background(colour, RoundedCornerShape(8.dp)).padding(vertical = 7.dp)
                        .clearAndSetSemantics { contentDescription = "${keyName(key)}: ${percent(n, total)}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Face(key, MaterialTheme.typography.titleSmall, ink)
                    Text(percent(n, total), color = ink, fontSize = 9.5.sp, lineHeight = 13.sp, letterSpacing = (-0.2).sp, maxLines = 1, softWrap = false)
                }
            }
            if (side > 0.01f) Spacer(Modifier.weight(side))
        }
    }
}

/** How wide a key is, in letters. */
private fun width(key: String) = when (key) {
    Keys.SPACE -> 5f
    Keys.SHIFT, Keys.BACKSPACE, Keys.ENTER -> 1.5f
    else -> 1f
}
