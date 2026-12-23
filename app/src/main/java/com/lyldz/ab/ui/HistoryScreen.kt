package com.lyldz.ab.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyldz.ab.R
import com.lyldz.ab.core.DayStat
import com.lyldz.ab.core.summarize
import com.lyldz.ab.core.summarizeMonth
import com.lyldz.ab.data.BEVERAGE_COFFEE
import com.lyldz.ab.data.BEVERAGE_SPARKLING
import com.lyldz.ab.data.BEVERAGE_TEA
import com.lyldz.ab.data.BEVERAGE_WATER
import com.lyldz.ab.data.Intake
import com.lyldz.ab.ui.theme.Ab
import com.lyldz.ab.ui.theme.AbColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.time.temporal.WeekFields

/** Geçmiş günlerin takvimi ve günlük toplamları; listedeki aralık ayarlardan yönetilir. */
@Composable
fun HistoryScreen(
    stats: List<DayStat>,
    calendarStats: List<DayStat>,
    calendarMonth: YearMonth,
    calendarSelectedDay: LocalDate,
    calendarEntries: List<Intake>,
    onCalendarDaySelect: (LocalDate) -> Unit,
    onCalendarMonthChange: (YearMonth) -> Unit,
    onBack: () -> Unit,
    defaultCupMl: Int = 200,
    unit: Int = UNIT_ML,
    onAddForDay: ((LocalDate, Int, Int) -> Unit)? = null,
) {
    BackHandler(onBack = onBack)
    val fmt = DateTimeFormatter.ofPattern("EEE, d MMM", LocalConfiguration.current.locales[0])
    val today = stats.lastOrNull()?.day ?: LocalDate.now()
    var addingDay by remember { mutableStateOf<LocalDate?>(null) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.nav_history),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Ab.strong,
            )
            if (onAddForDay != null) {
                OutlinedButton(
                    onClick = { addingDay = today.minusDays(1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.history_add_past))
                }
            }
        }
        HistoryCalendarArea(
            month = calendarMonth,
            stats = calendarStats,
            selectedDay = calendarSelectedDay,
            entries = calendarEntries,
            today = today,
            unit = unit,
            onMonthChange = onCalendarMonthChange,
            onSelectDay = onCalendarDaySelect,
            onAdd = if (onAddForDay == null) null else ({ addingDay = calendarSelectedDay }),
        )
        // yalnızca kayıt olan günler ve bugün; yeni kullanıcıya 29 boş kart gösterilmez
        val shown = stats.filter { it.ml > 0 || it.day == today }.asReversed()
        if (shown.none { it.ml > 0 }) Text(stringResource(R.string.history_empty), color = Ab.muted)
        shown.forEach { d ->
            val dayText = d.day.format(fmt)
            val desc = if (d.reached) {
                stringResource(R.string.history_day_reached, dayText, fmtVolNum(d.ml, unit), fmtVol(d.goalMl, unit))
            } else {
                stringResource(R.string.history_day_progress, dayText, fmtVolNum(d.ml, unit), fmtVol(d.goalMl, unit))
            }
            val shape = RoundedCornerShape(20.dp)
            Card(
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .let { m -> if (onAddForDay != null) m.clickable(role = Role.Button) { addingDay = d.day } else m }
                    .semantics(mergeDescendants = true) { contentDescription = desc },
                shape = shape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, if (d.reached) AbColors.Aqua1.copy(alpha = if (Ab.isDark) 0.45f else 0.70f) else Ab.line),
                elevation = CardDefaults.cardElevation(0.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(dayText, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Ab.strong)
                        Text(
                            "${fmtVolNum(d.ml, unit)} / ${fmtVol(d.goalMl, unit)}" + if (d.reached) "  \u2713" else "",
                            fontWeight = if (d.reached) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                d.reached -> MaterialTheme.colorScheme.primary
                                d.ml > 0 -> Ab.strong
                                else -> Ab.faint
                            },
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (d.ml.toFloat() / d.goalMl.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                        color = if (d.reached) AbColors.Teal else AbColors.Aqua1,
                        trackColor = Ab.line,
                    )
                }
            }
        }
    }

    if (onAddForDay != null) {
        addingDay?.let { initialDay ->
            PastDayAddDialog(
                today = today,
                initialDay = initialDay,
                defaultCupMl = defaultCupMl,
                onDismiss = { addingDay = null },
                onAdd = { day, ml, min ->
                    addingDay = null
                    onAddForDay(day, ml, min)
                },
            )
        }
    }
}

@Composable
private fun HistoryCalendar(
    month: YearMonth,
    stats: List<DayStat>,
    today: LocalDate,
    unit: Int,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: ((LocalDate) -> Unit)?,
    selectedDay: LocalDate? = null,
    showMonthlySummary: Boolean = false,
) {
    val locale = LocalConfiguration.current.locales[0]
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val dayFormatter = remember(locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale) }
    val currentMonth = YearMonth.from(today)
    val statsByDay = remember(stats) { stats.associateBy { it.day } }
    val reachedDays = remember(stats) { summarize(stats).reachedDays }
    val firstWeekday = WeekFields.of(locale).firstDayOfWeek
    val firstOffset = (month.atDay(1).dayOfWeek.value - firstWeekday.value + 7) % 7
    val dayCount = month.lengthOfMonth()
    val cellCount = ((firstOffset + dayCount + 6) / 7) * 7
    val weekdays = (0..6).map { firstWeekday.plus(it.toLong()) }
    val unitLabel = stringResource(if (unit == UNIT_OZ) R.string.unit_oz else R.string.unit_ml)
    val previousMonthDescription = stringResource(R.string.history_previous_month)
    val nextMonthDescription = stringResource(R.string.history_next_month)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Ab.line),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onPreviousMonth,
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = previousMonthDescription
                    },
                ) {
                    Text("‹", style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    month.atDay(1).format(monthFormatter),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Ab.strong,
                    textAlign = TextAlign.Center,
                )
                IconButton(
                    onClick = onNextMonth,
                    enabled = month < currentMonth,
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = nextMonthDescription
                    },
                ) {
                    Text("›", style = MaterialTheme.typography.headlineSmall)
                }
            }
            if (showMonthlySummary) {
                val summary = remember(stats) { summarizeMonth(stats) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CalendarSummaryItem(
                        value = fmtVol(summary.totalMl, unit),
                        label = stringResource(R.string.history_month_total_label),
                        modifier = Modifier.weight(1f),
                    )
                    CalendarSummaryItem(
                        value = summary.reachedDays.toString(),
                        label = stringResource(R.string.history_month_goal_days_label),
                        modifier = Modifier.weight(1f),
                    )
                    CalendarSummaryItem(
                        value = fmtVol(summary.avgMl, unit),
                        label = stringResource(R.string.history_month_average_label),
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    stringResource(R.string.history_calendar_goal_days, reachedDays),
                    style = MaterialTheme.typography.labelLarge,
                    color = Ab.strong,
                )
            }
            Text(
                stringResource(R.string.history_calendar_amount_unit, unitLabel),
                style = MaterialTheme.typography.labelSmall,
                color = Ab.muted,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                weekdays.forEach { weekday ->
                    Text(
                        weekday.getDisplayName(DateTextStyle.SHORT, locale),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = Ab.muted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
            (0 until cellCount).chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    week.forEach { index ->
                        val dayNumber = index - firstOffset + 1
                        if (dayNumber in 1..dayCount) {
                            val day = month.atDay(dayNumber)
                            CalendarDay(
                                date = day,
                                stat = statsByDay[day],
                                today = today,
                                unit = unit,
                                formatter = dayFormatter,
                                onClick = onSelectDay,
                                selected = day == selectedDay,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            androidx.compose.foundation.layout.Spacer(
                                Modifier.weight(1f).heightIn(min = 50.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate,
    stat: DayStat?,
    today: LocalDate,
    unit: Int,
    formatter: DateTimeFormatter,
    onClick: ((LocalDate) -> Unit)?,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val reached = stat != null && stat.ml > 0 && stat.reached
    val dayLabel = date.format(formatter)
    val description = when {
        stat == null -> stringResource(R.string.history_calendar_no_data, dayLabel)
        stat.ml > 0 && stat.reached -> stringResource(R.string.history_calendar_day_reached, dayLabel, fmtVol(stat.ml, unit))
        stat.ml > 0 -> stringResource(
            R.string.history_calendar_day_progress,
            dayLabel,
            fmtVol(stat.ml, unit),
            fmtVol(stat.goalMl, unit),
        )
        else -> stringResource(R.string.history_calendar_day_empty, dayLabel)
    }
    val todayLabel = stringResource(R.string.history_calendar_today)
    val selectedLabel = stringResource(R.string.history_calendar_selected)
    val accessibleDescription = listOfNotNull(
        description,
        todayLabel.takeIf { date == today },
        selectedLabel.takeIf { selected },
    ).joinToString(", ")
    val shape = RoundedCornerShape(10.dp)
    val background = when {
        reached -> MaterialTheme.colorScheme.primaryContainer
        date == today || selected -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val foreground = if (reached) MaterialTheme.colorScheme.onPrimaryContainer else Ab.strong
    val amountText = stat?.let { fmtVolNum(it.ml, unit) } ?: "–"

    Column(
        modifier
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(background)
            .border(
                width = if (reached || date == today || selected) 1.dp else 0.dp,
                color = when {
                    reached || selected -> MaterialTheme.colorScheme.primary
                    date == today -> AbColors.Aqua1
                    else -> background
                },
                shape = shape,
            )
            .then(if (onClick != null && date <= today) Modifier.clickable(role = Role.Button) { onClick(date) } else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = accessibleDescription }
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(
                date.dayOfMonth.toString(),
                color = foreground,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (date == today || reached) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
            )
            if (reached) {
                Text(
                    "✓",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(50),
                        )
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            amountText,
            color = if (reached) MaterialTheme.colorScheme.onPrimaryContainer else Ab.muted,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun CalendarSummaryItem(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Ab.strong, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ab.muted, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun HistoryCalendarArea(
    month: YearMonth,
    stats: List<DayStat>,
    selectedDay: LocalDate,
    entries: List<Intake>,
    today: LocalDate,
    unit: Int,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onAdd: (() -> Unit)?,
) {
    val locale = LocalConfiguration.current.locales[0]
    val selectedDayFormatter = remember(locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale) }
    val entryTimeFormatter = remember(locale) { DateTimeFormatter.ofPattern("HH:mm", locale) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HistoryCalendar(
            month = month,
            stats = stats,
            today = today,
            unit = unit,
            onPreviousMonth = {
                val previous = month.minusMonths(1)
                onMonthChange(previous)
                onSelectDay(previous.atEndOfMonth())
            },
            onNextMonth = {
                val next = month.plusMonths(1)
                onMonthChange(next)
                onSelectDay(minOf(next.atEndOfMonth(), today))
            },
            onSelectDay = onSelectDay,
            selectedDay = selectedDay,
            showMonthlySummary = true,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, Ab.line),
            elevation = CardDefaults.cardElevation(0.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    selectedDay.format(selectedDayFormatter),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Ab.strong,
                )
                if (onAdd != null && selectedDay in today.minusDays(6)..today) {
                    OutlinedButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.history_add_past))
                    }
                }
                if (entries.isEmpty()) {
                    Text(stringResource(R.string.history_empty), color = Ab.muted)
                } else {
                    entries.sortedByDescending { it.atMs }.forEach { entry ->
                        val beverageLabel = when (entry.beverage) {
                            BEVERAGE_TEA -> R.string.beverage_tea
                            BEVERAGE_COFFEE -> R.string.beverage_coffee
                            BEVERAGE_SPARKLING -> R.string.beverage_sparkling
                            else -> R.string.beverage_water
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                Instant.ofEpochMilli(entry.atMs).atZone(ZoneId.systemDefault()).format(entryTimeFormatter),
                                color = Ab.strong,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                stringResource(beverageLabel),
                                Modifier.weight(1f).padding(horizontal = 10.dp),
                                color = Ab.muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(fmtVol(entry.ml, unit), color = Ab.strong, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PastDayAddDialog(
    today: LocalDate,
    initialDay: LocalDate,
    defaultCupMl: Int,
    onDismiss: () -> Unit,
    onAdd: (LocalDate, Int, Int) -> Unit,
) {
    val chipFmt = DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0])
    val recentDays = remember(today) { (0L..6L).map { today.minusDays(it) } }
    var selectedDay by remember(initialDay) { mutableStateOf(initialDay) }
    var text by remember { mutableStateOf(defaultCupMl.toString()) }
    var minute by remember { mutableIntStateOf(12 * 60) }
    val ml = text.toIntOrNull()?.takeIf { it in 1..5000 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_add_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.history_pick_day), style = MaterialTheme.typography.labelLarge, color = Ab.muted)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    recentDays.forEach { d ->
                        FilterChip(
                            selected = d == selectedDay,
                            onClick = { selectedDay = d },
                            label = { Text(d.format(chipFmt)) },
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val mlUnit = stringResource(R.string.unit_ml)
                    listOf(200, 250, 330, 500).forEach { preset ->
                        FilterChip(
                            selected = text == preset.toString(),
                            onClick = { text = preset.toString() },
                            label = { Text("$preset $mlUnit") },
                        )
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(4) },
                    suffix = { Text(stringResource(R.string.unit_ml)) },
                    isError = ml == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Stepper(
                    stringResource(R.string.edit_time),
                    fmtTime(minute),
                    stringResource(R.string.earlier),
                    stringResource(R.string.later),
                    { minute = (minute - 15).coerceIn(0, 1439) },
                    { minute = (minute + 15).coerceIn(0, 1439) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { ml?.let { onAdd(selectedDay, it, minute) } }, enabled = ml != null) {
                Text(stringResource(R.string.ok_add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
