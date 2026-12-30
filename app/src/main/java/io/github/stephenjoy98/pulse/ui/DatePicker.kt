package io.github.stephenjoy98.pulse.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Span
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// What the graphs in Records show: the row under Day, Week and Month, and the calendar it opens.

/** "Today", "Mon 21 Dec", "This week", "14 to 20 December", "December 2026": the [span] with [day] in it. */
internal fun dateName(span: Span, day: LocalDate, today: LocalDate, zone: ZoneId): String {
    val start = span.startOf(day)
    return when (span) {
        Span.DAY -> windowName(wholeDay(day, zone), today, zone)
        Span.WEEK -> if (start == span.startOf(today)) "This week" else rangeName(span, start, start, today)
        else -> start.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    }
}

/** A pill that opens something. */
@Composable
private fun Opener(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Surface(onClick = tapped(onClick = onClick), modifier = modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }

/** Overview or Detailed. */
@Composable
internal fun StyleMenu(detailed: Boolean, onDetailed: (Boolean) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    Opener({ open = true }) {
        Text(if (detailed) "Detailed" else "Overview", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        MaterialIcon(R.drawable.ic_expand_more, "Change the graphs' style", Modifier.padding(start = 6.dp).size(20.dp))
    }
    val c = MaterialTheme.colorScheme
    // Lighter than the cards it opens over.
    DropdownMenu(open, { open = false }, shape = RoundedCornerShape(24.dp), containerColor = c.surfaceContainerHighest) {
        for ((of, name, text) in listOf(Triple(false, "Overview", "Large numbers"), Triple(true, "Detailed", "Every minute, to zoom into"))) DropdownMenuItem(
            text = {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge)
                    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            onClick = tapped(Haptic.SELECT) { open = false; onDetailed(of) },
            modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).background(if (of == detailed) c.secondaryContainer else Color.Transparent)
                .semantics { selected = of == detailed },
            leadingIcon = { if (of == detailed) MaterialIcon(R.drawable.ic_check, null) },
        )
    }
}

/** What the graphs show; opens the calendar. */
@Composable
internal fun DateButton(name: String, modifier: Modifier, onClick: () -> Unit) = Opener(onClick, modifier) {
    MaterialIcon(R.drawable.ic_calendar_month, "Pick a date", Modifier.size(20.dp))
    val style = MaterialTheme.typography.labelLarge
    // A part of two days is long; a little smaller is better than cut off.
    Text(name, Modifier.weight(1f).padding(horizontal = 8.dp), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(10.sp, style.fontSize, 0.5.sp))
    MaterialIcon(R.drawable.ic_expand_more, null, Modifier.size(20.dp))
}

/**
 * A calendar to pick a day, a week or a month from the one with [first] to the one with [today]; the one with [shown] is
 * filled. [onPick] gets which of them and a day in it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarSheet(span: Span, shown: LocalDate, first: LocalDate, today: LocalDate, onPick: (Span, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var of by rememberSaveable { mutableStateOf(span) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(shown)) }
    val pick: (LocalDate) -> Unit = { day ->
        // The first and the last period can go further than what there is.
        onPick(of, day.coerceIn(first, today))
        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            ConnectedButtonGroup(SPANS.map { it.label }, SPANS.indexOf(of), { of = SPANS[it] }, Modifier.fillMaxWidth())
            val years = of == Span.MONTH
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val step = if (years) 12L else 1L
                val from = YearMonth.from(first)
                val to = YearMonth.from(today)
                TipIconButton(
                    R.drawable.ic_chevron_left, if (years) "Year before" else "Month before", { month = maxOf(month.minusMonths(step), from) },
                    enabled = if (years) month.year > from.year else month > from,
                )
                Text(
                    if (years) "${month.year}" else month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                TipIconButton(
                    R.drawable.ic_chevron_right, if (years) "Year after" else "Month after", { month = minOf(month.plusMonths(step), to) },
                    enabled = if (years) month.year < to.year else month < to,
                )
            }
            if (years) Months(month.year, shown, first, today, pick) else Days(month, of, shown, first, today, pick)
            TextButton(tapped(Haptic.SELECT) { pick(today) }, Modifier.padding(top = 8.dp)) {
                Text(when (of) { Span.DAY -> "Today"; Span.WEEK -> "This week"; else -> "This month" })
            }
        }
    }
}

/** The days of [month] in rows from Monday to Sunday. */
@Composable
private fun Days(month: YearMonth, of: Span, shown: LocalDate, first: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(Modifier.clearAndSetSemantics { }) {
        for (d in DayOfWeek.entries) Text(
            d.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault()), Modifier.weight(1f).padding(vertical = 8.dp),
            MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
        )
    }
    val start = Span.WEEK.startOf(month.atDay(1))
    // Always six rows high, so the sheet and its arrows stay where they are.
    for (row in 0L..5) Row(Modifier.height(44.dp)) {
        for (i in 0L..6) {
            val day = start.plusWeeks(row).plusDays(i)
            if (YearMonth.from(day) != month) { Box(Modifier.weight(1f)); continue }
            val chosen = of.startOf(day) == of.startOf(shown)
            val week = of == Span.WEEK
            // A chosen week is one long pill, with round ends also where the month begins or ends.
            val left = if (!week || i == 0L || day.dayOfMonth == 1) 50 else 0
            val right = if (!week || i == 6L || day == month.atEndOfMonth()) 50 else 0
            Choice(
                "${day.dayOfMonth}", day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), chosen, day == today,
                // Of the first week all days can be tapped.
                enabled = day <= today && day >= if (week) Span.WEEK.startOf(first) else first,
                RoundedCornerShape(left, right, right, left), if (week && chosen) Modifier.fillMaxWidth() else Modifier.size(44.dp),
            ) { onPick(day) }
        }
    }
}

/** The months of [year]. */
@Composable
private fun Months(year: Int, shown: LocalDate, first: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (row in Month.entries.chunked(3)) Row(Modifier.height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in row) {
            val start = LocalDate.of(year, m, 1)
            Choice(
                m.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()), start.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                start == Span.MONTH.startOf(shown), start == Span.MONTH.startOf(today),
                enabled = start <= today && start >= Span.MONTH.startOf(first), CircleShape, Modifier.fillMaxWidth(),
            ) { onPick(start) }
        }
    }
}

/** One day or month: filled when [chosen], outlined when it's the [current] one, faint when there's nothing to see. */
@Composable
private fun RowScope.Choice(text: String, spoken: String, chosen: Boolean, current: Boolean, enabled: Boolean, shape: Shape, modifier: Modifier, onClick: () -> Unit) =
    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
        val c = MaterialTheme.colorScheme
        Box(
            modifier.fillMaxHeight().clip(shape).background(if (chosen) c.primary else Color.Transparent)
                .then(if (current && !chosen) Modifier.border(1.5.dp, c.outline, shape) else Modifier)
                .clickable(enabled, onClick = tapped(Haptic.SELECT, onClick)).semantics { contentDescription = spoken; selected = chosen },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text, Modifier.clearAndSetSemantics { }, if (chosen) c.onPrimary else if (enabled) c.onSurface else c.onSurface.copy(alpha = 0.38f),
                style = MaterialTheme.typography.bodyLarge, fontWeight = if (chosen) FontWeight.SemiBold else null,
            )
        }
    }
