package com.lyldz.ab.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lyldz.ab.R
import com.lyldz.ab.core.LockMode
import com.lyldz.ab.core.LockPolicy
import com.lyldz.ab.core.isValidCupMl
import com.lyldz.ab.core.seriesName
import com.lyldz.ab.data.Settings
import com.lyldz.ab.data.Updater
import com.lyldz.ab.data.WeatherApi
import com.lyldz.ab.ui.theme.Ab
import com.lyldz.ab.ui.theme.AbColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private const val SETTINGS_LAST_END_MIN = 23 * 60 + 30

/**
 * Uygulama ayarları (5 grup): Hedef ve gün düzeni (katlanır Gelişmiş), Bildirimler, Bardak ve kısayollar,
 * Görünüm ve su efektleri, Veri ve uygulama (katlanır). Profil ayrı ekrandır (onOpenProfile).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    s: Settings,
    onSave: (Settings) -> Unit,
    onReset: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    /** Bugünün günlük üst sınırı (ml); salt okuma bilgi satırı. null ise gösterilmez. */
    capMl: Int? = null,
    onBack: () -> Unit,
) {
    var themeMode by rememberSaveable { mutableIntStateOf(s.themeMode) }
    var language by rememberSaveable { mutableStateOf(s.language) }
    var unit by rememberSaveable { mutableIntStateOf(s.unit) }
    var remindersEnabled by rememberSaveable { mutableStateOf(s.remindersEnabled) }
    var statusNotificationEnabled by rememberSaveable { mutableStateOf(s.statusNotificationEnabled) }
    var weatherNotificationEnabled by rememberSaveable { mutableStateOf(s.weatherNotificationEnabled) }
    var preferExactAlarm by rememberSaveable { mutableStateOf(s.preferExactAlarm) }
    var customIntervalEnabled by rememberSaveable { mutableStateOf(s.customReminderIntervalMin != null) }
    var customIntervalMin by rememberSaveable { mutableIntStateOf(s.customReminderIntervalMin ?: 60) }
    var stopBeforeBedMin by rememberSaveable { mutableIntStateOf(s.stopBeforeBedMin) }
    var notifSecondActionMl by rememberSaveable { mutableIntStateOf(s.notifSecondActionMl) }
    var start by rememberSaveable { mutableIntStateOf(s.windowStartMin) }
    var end by rememberSaveable { mutableIntStateOf(s.windowEndMin) }

    var cupMl by rememberSaveable { mutableIntStateOf(s.cupMl) }
    var cupPresets by remember { mutableStateOf(s.cupPresets) }
    var newPresetText by remember { mutableStateOf("") }
    var widgetAmounts by remember { mutableStateOf(s.widgetQuickAmounts) }
    var newWidgetText by remember { mutableStateOf("") }
    var tileToastEnabled by rememberSaveable { mutableStateOf(s.tileToastEnabled) }
    var enableBeverages by rememberSaveable { mutableStateOf(s.enableBeverages) }

    var motionWater by rememberSaveable { mutableStateOf(s.motionWater) }
    var dropletStyle by rememberSaveable { mutableStateOf(s.dropletStyle) }
    var waterWaveAnimation by rememberSaveable { mutableStateOf(s.waterWaveAnimation) }
    var showOverflowEffect by rememberSaveable { mutableStateOf(s.showOverflowEffect) }
    var showHints by rememberSaveable { mutableStateOf(s.showHints) }
    var undoBannerMs by rememberSaveable { mutableIntStateOf(s.undoBannerMs) }

    var mlPerKg by rememberSaveable { mutableIntStateOf(s.mlPerKg) }
    var minGoalMl by rememberSaveable { mutableIntStateOf(s.minGoalMl) }
    var goalWarnMl by rememberSaveable { mutableIntStateOf(s.goalWarnMl) }
    var paceToleranceMl by rememberSaveable { mutableIntStateOf(s.paceToleranceMl) }
    var defaultStatsDays by rememberSaveable { mutableIntStateOf(s.defaultStatsDays) }
    var historyDays by rememberSaveable { mutableIntStateOf(s.historyDays) }
    var streakWindowDays by rememberSaveable { mutableIntStateOf(s.streakWindowDays) }
    var minReminderMl by rememberSaveable { mutableIntStateOf(s.minReminderMl) }
    var maxReminderMl by rememberSaveable { mutableIntStateOf(s.maxReminderMl) }
    var maxHints by rememberSaveable { mutableIntStateOf(s.maxHints) }
    var networkTimeoutSec by rememberSaveable { mutableIntStateOf(s.networkTimeoutSec) }
    var backgroundWeatherTimeoutSec by rememberSaveable { mutableIntStateOf(s.backgroundWeatherTimeoutSec) }

    var lockMode by rememberSaveable { mutableStateOf(s.lockMode) }
    var lockFirstMin by rememberSaveable { mutableIntStateOf(s.lockFirstMin) }
    var lockSecondMin by rememberSaveable { mutableIntStateOf(s.lockSecondMin) }
    var lockRepeatMin by rememberSaveable { mutableIntStateOf(s.lockRepeatMin) }
    var lockMaxPerDay by rememberSaveable { mutableIntStateOf(s.lockMaxPerDay) }
    var lockSnoozeMin by rememberSaveable { mutableIntStateOf(s.lockSnoozeMin) }
    var lockMaxSnoozePerDay by rememberSaveable { mutableIntStateOf(s.lockMaxSnoozePerDay) }
    var lockAutoReleaseMin by rememberSaveable { mutableIntStateOf(s.lockAutoReleaseMin) }
    var lockWhitelist by rememberSaveable { mutableStateOf<List<String>>(ArrayList(s.lockWhitelist)) }

    var timeDialog by remember { mutableStateOf<Int?>(null) } // 0 kalkış, 1 yatış
    var resetDialog by remember { mutableStateOf(false) }
    var restoredFromBackup by remember { mutableStateOf(false) }
    var lastSentDraft by remember { mutableStateOf<Settings?>(null) }
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)

    // Dışarıdan sıfırlama/geri yükleme yapıldığında yerel alanları güncelle; kendi kaydetme yankımızı ezme (B-02)
    LaunchedEffect(s) {
        if (lastSentDraft != null && s == lastSentDraft) {
            lastSentDraft = null
            return@LaunchedEffect
        }
        themeMode = s.themeMode
        language = s.language
        unit = s.unit
        remindersEnabled = s.remindersEnabled
        statusNotificationEnabled = s.statusNotificationEnabled
        weatherNotificationEnabled = s.weatherNotificationEnabled
        preferExactAlarm = s.preferExactAlarm
        customIntervalEnabled = s.customReminderIntervalMin != null
        customIntervalMin = s.customReminderIntervalMin ?: 60
        stopBeforeBedMin = s.stopBeforeBedMin
        notifSecondActionMl = s.notifSecondActionMl
        start = s.windowStartMin
        end = s.windowEndMin
        cupMl = s.cupMl
        cupPresets = s.cupPresets
        widgetAmounts = s.widgetQuickAmounts
        tileToastEnabled = s.tileToastEnabled
        enableBeverages = s.enableBeverages
        motionWater = s.motionWater
        dropletStyle = s.dropletStyle
        waterWaveAnimation = s.waterWaveAnimation
        showOverflowEffect = s.showOverflowEffect
        showHints = s.showHints
        undoBannerMs = s.undoBannerMs
        mlPerKg = s.mlPerKg
        minGoalMl = s.minGoalMl
        goalWarnMl = s.goalWarnMl
        paceToleranceMl = s.paceToleranceMl
        defaultStatsDays = s.defaultStatsDays
        historyDays = s.historyDays
        streakWindowDays = s.streakWindowDays
        minReminderMl = s.minReminderMl
        maxReminderMl = s.maxReminderMl
        maxHints = s.maxHints
        networkTimeoutSec = s.networkTimeoutSec
        backgroundWeatherTimeoutSec = s.backgroundWeatherTimeoutSec
        lockMode = s.lockMode
        lockFirstMin = s.lockFirstMin
        lockSecondMin = s.lockSecondMin
        lockRepeatMin = s.lockRepeatMin
        lockMaxPerDay = s.lockMaxPerDay
        lockSnoozeMin = s.lockSnoozeMin
        lockMaxSnoozePerDay = s.lockMaxSnoozePerDay
        lockAutoReleaseMin = s.lockAutoReleaseMin
        lockWhitelist = ArrayList(s.lockWhitelist)
    }

    val draft = s.copy(
        themeMode = themeMode,
        language = language,
        unit = unit,
        remindersEnabled = remindersEnabled,
        statusNotificationEnabled = statusNotificationEnabled,
        weatherNotificationEnabled = weatherNotificationEnabled,
        preferExactAlarm = preferExactAlarm,
        customReminderIntervalMin = if (customIntervalEnabled) customIntervalMin else null,
        stopBeforeBedMin = stopBeforeBedMin,
        notifSecondActionMl = notifSecondActionMl,
        windowStartMin = start,
        windowEndMin = end,
        cupMl = cupMl,
        cupPresets = cupPresets,
        widgetQuickAmounts = widgetAmounts,
        tileToastEnabled = tileToastEnabled,
        enableBeverages = enableBeverages,
        motionWater = motionWater,
        dropletStyle = dropletStyle,
        waterWaveAnimation = waterWaveAnimation,
        showOverflowEffect = showOverflowEffect,
        showHints = showHints,
        undoBannerMs = undoBannerMs,
        mlPerKg = mlPerKg,
        minGoalMl = minGoalMl,
        goalWarnMl = goalWarnMl,
        paceToleranceMl = paceToleranceMl,
        defaultStatsDays = defaultStatsDays,
        historyDays = historyDays,
        streakWindowDays = streakWindowDays,
        minReminderMl = minReminderMl,
        maxReminderMl = maxReminderMl,
        maxHints = maxHints,
        networkTimeoutSec = networkTimeoutSec,
        backgroundWeatherTimeoutSec = backgroundWeatherTimeoutSec,
        lockMode = lockMode,
        lockFirstMin = lockFirstMin,
        lockSecondMin = lockSecondMin,
        lockRepeatMin = lockRepeatMin,
        lockMaxPerDay = lockMaxPerDay,
        lockSnoozeMin = lockSnoozeMin,
        lockMaxSnoozePerDay = lockMaxSnoozePerDay,
        lockAutoReleaseMin = lockAutoReleaseMin,
        lockWhitelist = lockWhitelist.toSet(),
    )
    val latestDraft by rememberUpdatedState(draft)
    val latestSaved by rememberUpdatedState(s)
    val latestOnSave by rememberUpdatedState(onSave)
    val latestRestored by rememberUpdatedState(restoredFromBackup)
    var langSaved by remember { mutableStateOf(false) }

    LaunchedEffect(draft) {
        if (draft != s) {
            delay(150)
            lastSentDraft = draft.sanitized()
            onSave(draft)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (!latestRestored && !langSaved && latestDraft != latestSaved) {
                latestOnSave(latestDraft)
            }
        }
    }

    val version = remember { Updater.currentVersion(ctx) }
    val series = remember(version) { seriesName(version) }
    val versionBadge = if (series.isEmpty()) version else "$version · $series"

    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineLarge)

        // 1. Hedef ve Gün Düzeni
        SettingsGroup(stringResource(R.string.grp_goal_day)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onOpenProfile),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.grp_profile_goal), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.desc_profile_shortcut), style = MaterialTheme.typography.bodySmall, color = Ab.muted)
                }
                Text("\u203A", style = MaterialTheme.typography.titleLarge, color = Ab.muted)
            }
            HorizontalDivider(color = Ab.line)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeCard(stringResource(R.string.onb_from), start, Modifier.weight(1f)) { timeDialog = 0 }
                TimeCard(stringResource(R.string.onb_to), (end + stopBeforeBedMin) % 1440, Modifier.weight(1f)) { timeDialog = 1 }
            }
            Text(
                stringResource(R.string.window_note_dyn, fmtTime(start), fmtTime(end), stopBeforeBedMin),
                style = MaterialTheme.typography.bodySmall,
                color = Ab.muted,
            )
            if (capMl != null) {
                SettingLabel(
                    stringResource(R.string.set_today_cap, fmtCap(capMl, unit)),
                    stringResource(R.string.desc_today_cap),
                )
            }
            InlineCollapsible(title = stringResource(R.string.grp_advanced_inline)) {
            SettingStepper(
                label = stringResource(R.string.set_ml_per_kg),
                description = stringResource(R.string.desc_ml_per_kg),
                value = "$mlPerKg ml/kg",
                onMinus = { mlPerKg = (mlPerKg - 1).coerceIn(15, 50) },
                onPlus = { mlPerKg = (mlPerKg + 1).coerceIn(15, 50) },
            )
            SettingStepper(
                label = stringResource(R.string.set_min_goal),
                description = stringResource(R.string.desc_min_goal),
                value = fmtVol(minGoalMl, unit),
                onMinus = { minGoalMl = (minGoalMl - 100).coerceIn(500, 3000) },
                onPlus = { minGoalMl = (minGoalMl + 100).coerceIn(500, 3000) },
            )
            SettingStepper(
                label = stringResource(R.string.set_goal_warn_threshold),
                description = stringResource(R.string.desc_goal_warn_threshold),
                value = fmtVol(goalWarnMl, unit),
                onMinus = { goalWarnMl = (goalWarnMl - 250).coerceIn(2000, 8000) },
                onPlus = { goalWarnMl = (goalWarnMl + 250).coerceIn(2000, 8000) },
            )
            SettingStepper(
                label = stringResource(R.string.set_pace_tolerance),
                description = stringResource(R.string.desc_pace_tolerance),
                value = fmtVol(paceToleranceMl, unit),
                onMinus = { paceToleranceMl = (paceToleranceMl - 10).coerceIn(0, 500) },
                onPlus = { paceToleranceMl = (paceToleranceMl + 10).coerceIn(0, 500) },
            )
            HorizontalDivider(color = Ab.line)
            SettingLabel(stringResource(R.string.set_default_stats_days), stringResource(R.string.desc_default_stats_days))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = defaultStatsDays == 7, onClick = { defaultStatsDays = 7 }, label = { Text(stringResource(R.string.stats_week)) })
                FilterChip(selected = defaultStatsDays == 30, onClick = { defaultStatsDays = 30 }, label = { Text(stringResource(R.string.stats_month)) })
            }
            SettingStepper(
                label = stringResource(R.string.set_history_days),
                description = stringResource(R.string.desc_history_days),
                value = stringResource(R.string.days_fmt, historyDays),
                onMinus = { historyDays = (historyDays - 5).coerceIn(7, 365) },
                onPlus = { historyDays = (historyDays + 5).coerceIn(7, 365) },
            )
            SettingStepper(
                label = stringResource(R.string.set_streak_window),
                description = stringResource(R.string.desc_streak_window),
                value = stringResource(R.string.days_fmt, streakWindowDays),
                onMinus = { streakWindowDays = (streakWindowDays - 15).coerceIn(30, 365) },
                onPlus = { streakWindowDays = (streakWindowDays + 15).coerceIn(30, 365) },
            )
            }
        }

        // 2. Bildirimler
        SettingsGroup(stringResource(R.string.grp_notifications)) {
            SwitchRow(stringResource(R.string.set_reminders), remindersEnabled, stringResource(R.string.desc_reminders)) {
                remindersEnabled = it
            }
            SwitchRow(stringResource(R.string.set_custom_interval), customIntervalEnabled, stringResource(R.string.desc_custom_interval)) {
                customIntervalEnabled = it
            }
            if (customIntervalEnabled) {
                SettingStepper(
                    label = stringResource(R.string.set_custom_interval_val),
                    description = stringResource(R.string.desc_custom_interval_val),
                    value = stringResource(R.string.minutes_fmt, customIntervalMin),
                    onMinus = { customIntervalMin = (customIntervalMin - 5).coerceIn(15, 240) },
                    onPlus = { customIntervalMin = (customIntervalMin + 5).coerceIn(15, 240) },
                )
            }
            SettingStepper(
                label = stringResource(R.string.set_stop_before_bed),
                description = stringResource(R.string.desc_stop_before_bed),
                value = stringResource(R.string.minutes_fmt, stopBeforeBedMin),
                onMinus = {
                    val bed = end + stopBeforeBedMin
                    val next = (stopBeforeBedMin - 15).coerceIn(0, 240)
                    stopBeforeBedMin = next
                    end = (bed - next).coerceIn(start + 60, SETTINGS_LAST_END_MIN)
                },
                onPlus = {
                    val bed = end + stopBeforeBedMin
                    val next = (stopBeforeBedMin + 15).coerceIn(0, 240)
                    stopBeforeBedMin = next
                    end = (bed - next).coerceIn(start + 60, SETTINGS_LAST_END_MIN)
                },
            )
            HorizontalDivider(color = Ab.line)
            SwitchRow(stringResource(R.string.set_status_notif), statusNotificationEnabled, stringResource(R.string.desc_status_notif)) {
                statusNotificationEnabled = it
            }
            SwitchRow(stringResource(R.string.set_weather_notif), weatherNotificationEnabled, stringResource(R.string.desc_weather_notif)) {
                weatherNotificationEnabled = it
            }
            SwitchRow(stringResource(R.string.set_exact_alarm), preferExactAlarm, stringResource(R.string.desc_exact_alarm)) {
                preferExactAlarm = it
            }
            SettingStepper(
                label = stringResource(R.string.set_notif_second_ml),
                description = stringResource(R.string.desc_notif_second_ml),
                value = fmtVol(notifSecondActionMl, unit),
                onMinus = { notifSecondActionMl = (notifSecondActionMl - 50).coerceIn(50, 2000) },
                onPlus = { notifSecondActionMl = (notifSecondActionMl + 50).coerceIn(50, 2000) },
            )
            SettingStepper(
                label = stringResource(R.string.set_min_reminder),
                description = stringResource(R.string.desc_min_reminder),
                value = fmtVol(minReminderMl, unit),
                onMinus = { minReminderMl = (minReminderMl - 50).coerceIn(50, 500) },
                onPlus = {
                    val next = (minReminderMl + 50).coerceIn(50, 500)
                    minReminderMl = next
                    if (next > maxReminderMl) maxReminderMl = next
                },
            )
            SettingStepper(
                label = stringResource(R.string.set_max_reminder),
                description = stringResource(R.string.desc_max_reminder),
                value = fmtVol(maxReminderMl, unit),
                onMinus = { maxReminderMl = (maxReminderMl - 50).coerceIn(100, 2000).coerceAtLeast(minReminderMl) },
                onPlus = { maxReminderMl = (maxReminderMl + 50).coerceIn(100, 2000) },
            )
            SettingStepper(
                label = stringResource(R.string.set_bg_weather_timeout),
                description = stringResource(R.string.desc_bg_weather_timeout),
                value = "$backgroundWeatherTimeoutSec s",
                onMinus = { backgroundWeatherTimeoutSec = (backgroundWeatherTimeoutSec - 1).coerceIn(3, 30) },
                onPlus = { backgroundWeatherTimeoutSec = (backgroundWeatherTimeoutSec + 1).coerceIn(3, 30) },
            )
            HorizontalDivider(color = Ab.line)
            PermissionsContent()
        }

        // Su Kilidi
        SettingsGroup(stringResource(R.string.grp_lock)) {
            LockSetupSection(
                mode = lockMode,
                onMode = { lockMode = it },
                policy = LockPolicy(
                    lockFirstMin, lockSecondMin, lockRepeatMin, lockMaxPerDay, lockSnoozeMin, lockMaxSnoozePerDay, lockAutoReleaseMin,
                ),
                onPolicy = {
                    lockFirstMin = it.firstMin
                    lockSecondMin = it.secondMin
                    lockRepeatMin = it.repeatMin
                    lockMaxPerDay = it.maxPerDay
                    lockSnoozeMin = it.snoozeMin
                    lockMaxSnoozePerDay = it.maxSnoozePerDay
                    lockAutoReleaseMin = it.autoReleaseMin
                },
                whitelist = lockWhitelist.toSet(),
                onWhitelist = { lockWhitelist = ArrayList(it) },
            )
        }

        // 3. Bardak ve Kısayollar
        SettingsGroup(stringResource(R.string.grp_cups_shortcuts)) {
            SettingStepper(
                label = stringResource(R.string.set_cup),
                description = stringResource(R.string.desc_cup),
                value = fmtVol(cupMl, unit),
                onMinus = { cupMl = (cupMl - 25).coerceIn(50, 2000) },
                onPlus = { cupMl = (cupMl + 25).coerceIn(50, 2000) },
            )
            HorizontalDivider(color = Ab.line)
            SettingLabel(stringResource(R.string.set_cup_presets), stringResource(R.string.desc_cup_presets))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                cupPresets.forEach { ml ->
                    InputChip(
                        selected = ml == cupMl,
                        onClick = {
                            if (cupPresets.size > 1) cupPresets = cupPresets - ml
                        },
                        label = { Text("${fmtVol(ml, unit)} ×") },
                    )
                }
            }
            val parsedPreset = newPresetText.toIntOrNull()?.takeIf(::isValidCupMl)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newPresetText,
                    onValueChange = { newPresetText = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.set_add_preset_hint)) },
                    suffix = { Text(stringResource(R.string.unit_ml)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = {
                        parsedPreset?.let { ml ->
                            if (ml !in cupPresets && cupPresets.size < 8) {
                                cupPresets = (cupPresets + ml).distinct().sorted()
                                newPresetText = ""
                            }
                        }
                    },
                    enabled = parsedPreset != null && parsedPreset !in cupPresets && cupPresets.size < 8,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.ok_add)) }
            }
            HorizontalDivider(color = Ab.line)
            SettingLabel(stringResource(R.string.set_widget_amounts), stringResource(R.string.desc_widget_amounts))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                widgetAmounts.forEach { ml ->
                    InputChip(
                        selected = false,
                        onClick = {
                            if (widgetAmounts.size > 1) widgetAmounts = widgetAmounts - ml
                        },
                        label = { Text("${fmtVol(ml, unit)} ×") },
                    )
                }
            }
            val parsedWidget = newWidgetText.toIntOrNull()?.takeIf(::isValidCupMl)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newWidgetText,
                    onValueChange = { newWidgetText = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.set_add_preset_hint)) },
                    suffix = { Text(stringResource(R.string.unit_ml)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = {
                        parsedWidget?.let { ml ->
                            if (ml !in widgetAmounts && widgetAmounts.size < 3) {
                                widgetAmounts = (widgetAmounts + ml).distinct().sorted()
                                newWidgetText = ""
                            }
                        }
                    },
                    enabled = parsedWidget != null && parsedWidget !in widgetAmounts && widgetAmounts.size < 3,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.ok_add)) }
            }
            HorizontalDivider(color = Ab.line)
            SwitchRow(stringResource(R.string.set_tile_toast), tileToastEnabled, stringResource(R.string.desc_tile_toast)) {
                tileToastEnabled = it
            }
            SwitchRow(stringResource(R.string.set_enable_beverages), enableBeverages, stringResource(R.string.desc_enable_beverages)) {
                enableBeverages = it
            }
        }

        // 4. Görünüm ve Su Efektleri
        SettingsGroup(stringResource(R.string.grp_look_effects)) {
            SettingLabel(stringResource(R.string.set_theme), stringResource(R.string.desc_theme))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark).forEachIndexed { i, label ->
                    FilterChip(selected = themeMode == i, onClick = { themeMode = i }, label = { Text(stringResource(label)) })
                }
            }
            SettingLabel(stringResource(R.string.set_language), stringResource(R.string.desc_language))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("" to R.string.lang_system, "tr" to R.string.lang_tr, "en" to R.string.lang_en).forEach { (tag, label) ->
                    FilterChip(
                        selected = language == tag,
                        onClick = {
                            if (language != tag) {
                                language = tag
                                langSaved = true
                                onSave(draft.copy(language = tag))
                                if (AppLocale.apply(ctx, tag)) {
                                    (ctx as? android.app.Activity)?.recreate()
                                }
                            }
                        },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            SettingLabel(stringResource(R.string.set_unit), stringResource(R.string.desc_unit))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(UNIT_ML to R.string.unit_ml, UNIT_OZ to R.string.unit_oz).forEach { (u, label) ->
                    FilterChip(
                        selected = unit == u,
                        onClick = { unit = u },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            HorizontalDivider(color = Ab.line)
            Text(stringResource(R.string.sub_water_effects), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SwitchRow(stringResource(R.string.set_motion), motionWater, stringResource(R.string.desc_motion)) {
                motionWater = it
            }
            SettingLabel(stringResource(R.string.set_droplet_style), stringResource(R.string.desc_droplet_style))
            var previewReplayNonce by remember { mutableIntStateOf(0) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    DropletStyle.BUBBLE to R.string.droplet_style_bubble,
                    DropletStyle.TAIL to R.string.droplet_style_tail,
                    DropletStyle.CLUSTER to R.string.droplet_style_cluster,
                ).forEach { (style, label) ->
                    FilterChip(
                        selected = dropletStyle == style,
                        enabled = motionWater,
                        onClick = {
                            dropletStyle = style
                            previewReplayNonce++
                        },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            DropletStylePreview(
                style = dropletStyle,
                enabled = motionWater,
                replayNonce = previewReplayNonce,
                onReplay = { previewReplayNonce++ },
            )
            SwitchRow(stringResource(R.string.set_water_wave), waterWaveAnimation, stringResource(R.string.desc_water_wave)) {
                waterWaveAnimation = it
            }
            SwitchRow(stringResource(R.string.set_overflow_effect), showOverflowEffect, stringResource(R.string.desc_overflow_effect)) {
                showOverflowEffect = it
            }
            HorizontalDivider(color = Ab.line)
            SwitchRow(stringResource(R.string.set_show_hints), showHints, stringResource(R.string.desc_show_hints)) {
                showHints = it
            }
            SettingStepper(
                label = stringResource(R.string.set_max_hints),
                description = stringResource(R.string.desc_max_hints),
                value = "$maxHints",
                onMinus = { maxHints = (maxHints - 1).coerceIn(1, 10) },
                onPlus = { maxHints = (maxHints + 1).coerceIn(1, 10) },
            )
            SettingStepper(
                label = stringResource(R.string.set_undo_duration),
                description = stringResource(R.string.desc_undo_duration),
                value = String.format(Locale.US, "%.1f s", undoBannerMs / 1000.0),
                onMinus = { undoBannerMs = (undoBannerMs - 200).coerceIn(1000, 10000) },
                onPlus = { undoBannerMs = (undoBannerMs + 200).coerceIn(1000, 10000) },
            )
        }

        // 5. Veri ve Uygulama (katlanabilir)
        CollapsibleSettingsGroup(title = stringResource(R.string.grp_data_app), badge = versionBadge) {
            BackupSection(onRestored = {
                restoredFromBackup = true
                onBack()
            })
            HorizontalDivider(color = Ab.line)
            SettingLabel(stringResource(R.string.reset_defaults_title), stringResource(R.string.reset_defaults_desc))
            OutlinedButton(
                onClick = { resetDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.reset_defaults_btn))
            }
            HorizontalDivider(color = Ab.line)
            SettingStepper(
                label = stringResource(R.string.set_network_timeout),
                description = stringResource(R.string.desc_network_timeout),
                value = "$networkTimeoutSec s",
                onMinus = { networkTimeoutSec = (networkTimeoutSec - 1).coerceIn(3, 30) },
                onPlus = { networkTimeoutSec = (networkTimeoutSec + 1).coerceIn(3, 30) },
            )
            HorizontalDivider(color = Ab.line)
            UpdateSection(showCurrentVersion = false)
            HorizontalDivider(color = Ab.line)
            Text(stringResource(R.string.about_license), style = MaterialTheme.typography.bodySmall, color = Ab.muted)
            Text(stringResource(R.string.about_source), style = MaterialTheme.typography.bodySmall, color = Ab.muted)
        }

        Text(
            stringResource(R.string.settings_autosave),
            style = MaterialTheme.typography.bodySmall,
            color = Ab.muted,
        )
    }

    if (resetDialog) {
        AlertDialog(
            onDismissRequest = { resetDialog = false },
            title = { Text(stringResource(R.string.reset_confirm_title)) },
            text = { Text(stringResource(R.string.reset_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        resetDialog = false
                        restoredFromBackup = true
                        onReset()
                        if (AppLocale.apply(ctx, "")) {
                            (ctx as? android.app.Activity)?.recreate()
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.reset_defaults_btn)) }
            },
            dismissButton = {
                TextButton(onClick = { resetDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    timeDialog?.let { which ->
        val maxBed = SETTINGS_LAST_END_MIN + stopBeforeBedMin
        val bed = end + stopBeforeBedMin
        TimePickDialog(
            initialMin = (if (which == 0) start else bed) % 1440,
            onDismiss = { timeDialog = null },
            onPick = { h, m ->
                timeDialog = null
                val picked = h * 60 + m
                if (which == 0) {
                    start = picked.coerceIn(0, (end - 60).coerceAtLeast(0))
                } else {
                    val minBed = start + 60 + stopBeforeBedMin
                    val b = if (picked < minBed) picked + 1440 else picked
                    val clampedBed = b.coerceIn(minBed, maxBed)
                    end = (clampedBed - stopBeforeBedMin).coerceIn(start + 60, SETTINGS_LAST_END_MIN)
                }
            },
        )
    }
}

/** Ayar başlığı ve altında kısa açıklama metni. */
@Composable
internal fun SettingLabel(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(description, style = MaterialTheme.typography.bodySmall, color = Ab.muted)
    }
}

/** Açıklamalı sayısal ayar artır/azalt satırı. */
@Composable
internal fun SettingStepper(
    label: String,
    description: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Stepper(
            label = label,
            value = value,
            minusDesc = stringResource(R.string.less),
            plusDesc = stringResource(R.string.more),
            onMinus = onMinus,
            onPlus = onPlus,
        )
        Text(description, style = MaterialTheme.typography.bodySmall, color = Ab.muted)
    }
}

/** Ayarlar'da gruplanmış bölüm: başlık + içerik, kenarlıklı yuvarlak kart. */
@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, Ab.line, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

/** Seyrek kullanılan ayar grupları için dokununca açılan katlanabilir kart. */
@Composable
private fun CollapsibleSettingsGroup(
    title: String,
    badge: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val toggleDesc = stringResource(if (expanded) R.string.collapse_section else R.string.expand_section)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, Ab.line, shape),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics(mergeDescendants = true) { contentDescription = "$title, $toggleDesc" }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            if (badge != null) {
                Text(badge, style = MaterialTheme.typography.bodySmall, color = Ab.muted)
            }
            Text(if (expanded) "\u25B4" else "\u25BE", color = Ab.muted, style = MaterialTheme.typography.titleMedium)
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

/** Grup içinde, varsayılan kapalı, başlık satırına dokununca açılan katlanır bölüm. */
@Composable
private fun InlineCollapsible(title: String, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    val toggleDesc = stringResource(if (expanded) R.string.collapse_section else R.string.expand_section)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(color = Ab.line)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics(mergeDescendants = true) { contentDescription = "$title, $toggleDesc" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(if (expanded) "\u25B4" else "\u25BE", color = Ab.muted, style = MaterialTheme.typography.titleMedium)
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

/** Şehir adı yazılır; yalnızca bu metin Open-Meteo arama servisine gider. */
@Composable
internal fun CityDialog(onDismiss: () -> Unit, onPick: (WeatherApi.City) -> Unit, timeoutMs: Int = 10_000) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<WeatherApi.City>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.city_dialog_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    label = { Text(stringResource(R.string.city_query)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            results = WeatherApi.searchCities(query, timeoutMs)
                            busy = false
                        }
                    },
                    enabled = query.trim().length >= 2 && !busy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.city_search_btn)) }
                results?.let { list ->
                    if (list.isEmpty()) {
                        Text(stringResource(R.string.city_none), color = MaterialTheme.colorScheme.tertiary)
                    }
                    list.forEach { c ->
                        TextButton(onClick = { onPick(c) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(c.label, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    description: String? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = Ab.muted)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * Seçili [DropletStyle] uçuş + çarpma animasyonunu gösteren kompakt canlı önizleme kutusu (~92dp).
 * Stil çipi değiştirildiğinde otomatik oynar, kutuya dokunulduğunda tekrar eder.
 */
@Composable
private fun DropletStylePreview(
    style: DropletStyle,
    enabled: Boolean,
    replayNonce: Int,
    onReplay: () -> Unit,
) {
    // phase: 0 = bekleme, 1 = uçuş, 2 = çarpma
    var phase by remember { mutableIntStateOf(0) }
    var animProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(style, replayNonce, enabled) {
        if (!enabled) {
            phase = 0
            animProgress = 0f
            return@LaunchedEffect
        }
        phase = 1
        animProgress = 0f
        var flightStart = 0L
        while (true) {
            val done = withFrameNanos { now ->
                if (flightStart == 0L) flightStart = now
                val elapsedMs = ((now - flightStart) / 1_000_000L).coerceAtLeast(0L)
                if (hasDropletImpacted(elapsedMs, DROPLET_FLIGHT_MS)) {
                    animProgress = 1f
                    true
                } else {
                    animProgress = dropletProgress(elapsedMs, DROPLET_FLIGHT_MS)
                    false
                }
            }
            if (done) break
        }
        phase = 2
        animProgress = 0f
        var splashStart = 0L
        while (true) {
            val done = withFrameNanos { now ->
                if (splashStart == 0L) splashStart = now
                val elapsedMs = ((now - splashStart) / 1_000_000L).coerceAtLeast(0L)
                if (hasDropletImpacted(elapsedMs, SPLASH_DURATION_MS)) {
                    animProgress = 1f
                    true
                } else {
                    animProgress = dropletProgress(elapsedMs, SPLASH_DURATION_MS)
                    false
                }
            }
            if (done) break
        }
        phase = 0
        animProgress = 0f
    }

    val previewCd = stringResource(R.string.droplet_preview_cd)
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(shape)
            .background(Color(0xFF071726).copy(alpha = if (enabled) 1f else 0.55f))
            .border(1.dp, AbColors.Aqua1.copy(alpha = if (enabled) 0.26f else 0.12f), shape)
            .semantics { contentDescription = previewCd }
            .clickable(enabled = enabled, role = Role.Button, onClick = onReplay),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            val surfaceY = h * 0.76f
            val start = Point2D(w * 0.14f, h * 0.68f)
            val end = Point2D(w * 0.78f, surfaceY)
            val control = Point2D(w * 0.46f, h * 0.08f)

            // Alt mini su seviyesi dolgusu
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        AbColors.Teal.copy(alpha = if (enabled) 0.34f else 0.18f),
                        AbColors.DeepTeal.copy(alpha = if (enabled) 0.68f else 0.36f),
                    ),
                    startY = surfaceY,
                    endY = h,
                ),
                topLeft = Offset(0f, surfaceY),
                size = Size(w, h - surfaceY),
            )
            // Mini su yüzeyi çizgisi (çarpma anında hafif dalgalanır)
            val waveAmp = if (enabled && phase == 2) 3.2.dp.toPx() * (1f - animProgress) else 0f
            val surfacePath = Path().apply {
                val steps = 32
                for (i in 0..steps) {
                    val x = w * i / steps.toFloat()
                    val distFromImpact = kotlin.math.abs(x - end.x) / (w * 0.32f).coerceAtLeast(1f)
                    val envelope = (1f - distFromImpact).coerceIn(0f, 1f)
                    val y = surfaceY + waveAmp * envelope * sin((distFromImpact * 2.5f - animProgress * 3.5f) * PI.toFloat())
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = surfacePath,
                color = AbColors.Aqua1.copy(alpha = if (enabled) 0.85f else 0.38f),
                style = Stroke(width = 1.6.dp.toPx()),
            )
            // Sol tarafta kalkış noktası işareti
            drawCircle(
                color = AbColors.Aqua1.copy(alpha = if (enabled) 0.28f else 0.14f),
                radius = 4.5.dp.toPx(),
                center = Offset(start.x, start.y),
            )

            if (enabled && phase == 1) {
                val eased = easeInOutDroplet(animProgress)
                val alpha = 1f - ((animProgress - 0.88f) / 0.12f).coerceIn(0f, 1f) * 0.35f
                drawStyledDroplet(
                    drop = FlyingDroplet(
                        id = replayNonce.toLong(),
                        ml = 200,
                        start = start,
                        control = control,
                        end = end,
                        style = style,
                        progress = animProgress,
                    ),
                    volScale = dropletVolumeScale(200),
                    eased = eased,
                    alpha = alpha,
                    isDarkTheme = true,
                )
            } else if (enabled && phase == 2) {
                drawImpactSplash(
                    splash = ImpactSplash(
                        id = replayNonce.toLong(),
                        origin = end,
                        ml = 200,
                        style = style,
                        impactDirX = 1f,
                        progress = animProgress,
                    ),
                    isDarkTheme = true,
                )
            }
        }
        Text(
            text = stringResource(R.string.droplet_preview_replay),
            style = MaterialTheme.typography.labelSmall,
            color = AbColors.Aqua2.copy(alpha = if (enabled) 0.68f else 0.36f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
