package io.github.stephenjoy98.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.touch.TouchReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale
import kotlin.math.pow

private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
private const val MOST_SHOWN = 10

/** Which letters were pressed how often. [viewed]: as in [Devices.viewed]. */
@Composable
fun KeyboardScreen(viewed: String?, other: Device?, day: LocalDate, connection: Connection.State, open: (Page) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val version by Counts.version.collectAsStateWithLifecycle()
    val counting by Prefs.countLetters.collectAsStateWithLifecycle()
    var at by rememberSaveable { mutableIntStateOf(Period.WEEK.ordinal) }
    val period = Period.entries[at]
    val letters by produceState<Pair<Period, Map<String, Int>>?>(null, version, viewed, day, period) {
        value = period to withContext(Dispatchers.IO) {
            Devices.sources(context, viewed).flatMap { it.counts.letters(period.from(), Long.MAX_VALUE).entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        }
    }
    SettingsPage("Keyboard", onBack) {
        if (other != null) DeviceLine(other)
        ConnectedButtonGroup(listOf("Day", "Week", "Month", "All"), at, { at = it }, Modifier.padding(horizontal = 12.dp))
        // Not another period's while the new one loads.
        val counts = letters?.takeIf { it.first == period }?.second ?: return@SettingsPage
        val sorted = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        Column(Modifier.padding(horizontal = 12.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text(number(counts.values.sum()), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        "letters pressed " + if (period == Period.ALL) "in all" else period.label.replaceFirstChar(Char::lowercase),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // For another alphabet these keys would all be empty.
            if (counts.isEmpty() || ROWS.any { row -> row.any { "$it" in counts } }) Board(counts, sorted.firstOrNull()?.value ?: 0)
            if (sorted.isNotEmpty()) Column {
                Heading("Most pressed")
                val shown = sorted.take(MOST_SHOWN)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    shown.forEachIndexed { i, (letter, n) ->
                        Surface(shape = tileShape(i, shown.size, cardCorner()), color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(letter.uppercase(Locale.getDefault()), Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) { Meter(n / shown[0].value.toFloat()) }
                                Text(number(n), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            // More than once, as something else can be over the keyboard for a moment.
            val silent = connection.status?.let { it.getInt(TouchReader.KEYS_SILENT) > 2 && it.getInt(TouchReader.LETTERS) == 0 } == true
            val note = when {
                viewed == null && !counting -> "Counting letters is off. You can turn it on in Settings, Counting."
                viewed != null && counts.isEmpty() -> "No letters here. They're only in the backup of a device where “Include letter counts” is on."
                viewed == null && counts.isEmpty() && silent -> "Your keyboard doesn't tell where its letters are, so they can't be counted. Its taps still are."
                else -> "Only how often each letter was pressed, for a whole day. Never the order, the words or the app, and nothing in password boxes. Swiped words aren't counted."
            }
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                MaterialIcon(R.drawable.ic_info, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                Text(note, Modifier.padding(start = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        SettingsGroup(null) { tile { SettingRow(R.drawable.ic_help_outline, "How Pulse counts", "What is kept and what never is", chevron = true, onClick = { open(Page.HOW) }) } }
    }
}

/** The letters as on a keyboard, the brighter the more they were pressed. */
@Composable
private fun Board(counts: Map<String, Int>, most: Int) = Card(Modifier.fillMaxWidth()) {
    val none = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (row in ROWS) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // Shorter rows are set in, so all keys are as wide as in the first.
            val side = (ROWS[0].length - row.length) / 2f
            if (side > 0) Spacer(Modifier.weight(side))
            for (c in row) {
                val n = counts["$c"] ?: 0
                val colour = if (n == 0) none else lerp(none, HeatColours[0], 0.15f + 0.85f * (n / most.toFloat()).pow(0.7f))
                val ink = if (colour.luminance() > 0.3f) Color(0xFF0E0E0E) else Color(0xFFE9E9E9)
                Column(
                    Modifier.weight(1f).background(colour, RoundedCornerShape(8.dp)).padding(vertical = 7.dp)
                        .clearAndSetSemantics { contentDescription = "${c.uppercase()}: ${number(n)}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(c.uppercase(), color = ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(short(n), color = ink, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1, softWrap = false)
                }
            }
            if (side > 0) Spacer(Modifier.weight(side))
        }
    }
}
