package com.lyldz.ab.ui

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lyldz.ab.R
import com.lyldz.ab.core.LockMode
import com.lyldz.ab.core.LockPolicy
import com.lyldz.ab.data.hasUsageAccess
import com.lyldz.ab.notify.Notifier
import com.lyldz.ab.ui.theme.Ab
import java.util.Locale

private val BRANDS_WITH_AUTOSTART = setOf("xiaomi", "redmi", "poco", "huawei", "honor", "samsung")

/** Telefon markası otomatik başlatma/pil kısıtı yapan üreticilerden mi? ASCII eşleşme için kök yerel ayar. */
internal fun needsAutostartHint(manufacturer: String): Boolean =
    manufacturer.lowercase(Locale.ROOT) in BRANDS_WITH_AUTOSTART

/**
 * Ayarlar → "Su Kilidi": mod anahtarı (Kapalı / Tam ekran / Sert kilit), süre ve hak ayarları, izin durumları,
 * sert kilit için beyaz liste ve test kilidi. Sert kilit seçilirken uyarı diyaloğu onay ister.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockSetupSection(
    mode: LockMode,
    onMode: (LockMode) -> Unit,
    policy: LockPolicy,
    onPolicy: (LockPolicy) -> Unit,
    whitelist: Set<String>,
    onWhitelist: (Set<String>) -> Unit,
) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val on = mode != LockMode.OFF
    val overlayMode = mode == LockMode.OVERLAY
    var confirmOverlay by remember { mutableStateOf(false) }
    var editWhitelist by remember { mutableStateOf(false) }
    val notifOn = remember(tick) { Notifier.hasPermission(ctx) }
    val exactApplicable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val exactOn = remember(tick) {
        !exactApplicable ||
            runCatching { ctx.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true }.getOrDefault(false)
    }
    val fullScreenApplicable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val fullScreenOn = remember(tick) { Notifier.canUseFullScreenIntent(ctx) }
    val overlayOn = remember(tick) { runCatching { AndroidSettings.canDrawOverlays(ctx) }.getOrDefault(false) }
    val usageOn = remember(tick) { hasUsageAccess(ctx) }

    val appDetails = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
    fun open(intent: Intent) {
        runCatching { ctx.startActivity(intent) }.onFailure { runCatching { ctx.startActivity(appDetails) } }
    }
    val notifSettings = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        if (!granted) open(notifSettings)
    }

    SettingLabel(stringResource(R.string.lock_mode_title), stringResource(R.string.lock_mode_desc))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(selected = !on, onClick = { onMode(LockMode.OFF) }, label = { Text(stringResource(R.string.lock_mode_off)) })
        FilterChip(
            selected = mode == LockMode.FULLSCREEN,
            onClick = { onMode(LockMode.FULLSCREEN) },
            label = { Text(stringResource(R.string.lock_mode_fullscreen)) },
        )
        FilterChip(
            selected = overlayMode,
            onClick = { if (!overlayMode) confirmOverlay = true },
            label = { Text(stringResource(R.string.lock_mode_overlay)) },
        )
    }
    if (confirmOverlay) {
        AlertDialog(
            onDismissRequest = { confirmOverlay = false },
            title = { Text(stringResource(R.string.lock_overlay_dialog_title)) },
            text = { Text(stringResource(R.string.lock_overlay_dialog_body, policy.autoReleaseMin)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmOverlay = false
                    onMode(LockMode.OVERLAY)
                }) { Text(stringResource(R.string.lock_overlay_dialog_yes)) }
            },
            dismissButton = { TextButton(onClick = { confirmOverlay = false }) { Text(stringResource(R.string.lock_overlay_dialog_no)) } },
        )
    }
    if (!on) return

    Text(stringResource(R.string.lock_medical_intro), style = MaterialTheme.typography.bodySmall, color = Ab.muted)
    HorizontalDivider(color = Ab.line)
    MinuteStepper(R.string.set_lock_first, R.string.desc_lock_first, policy.firstMin, 15, 720, 15) { onPolicy(policy.copy(firstMin = it)) }
    MinuteStepper(R.string.set_lock_second, R.string.desc_lock_second, policy.secondMin, 15, 720, 15) { onPolicy(policy.copy(secondMin = it)) }
    MinuteStepper(R.string.set_lock_repeat, R.string.desc_lock_repeat, policy.repeatMin, 15, 720, 15) { onPolicy(policy.copy(repeatMin = it)) }
    CountStepper(R.string.set_lock_max_per_day, R.string.desc_lock_max_per_day, policy.maxPerDay, 1, 12) { onPolicy(policy.copy(maxPerDay = it)) }
    MinuteStepper(R.string.set_lock_snooze, R.string.desc_lock_snooze, policy.snoozeMin, 1, 60, 1) { onPolicy(policy.copy(snoozeMin = it)) }
    CountStepper(R.string.set_lock_max_snooze, R.string.desc_lock_max_snooze, policy.maxSnoozePerDay, 0, 5) { onPolicy(policy.copy(maxSnoozePerDay = it)) }
    MinuteStepper(R.string.set_lock_auto_release, R.string.desc_lock_auto_release, policy.autoReleaseMin, 1, 15, 1) { onPolicy(policy.copy(autoReleaseMin = it)) }
    HorizontalDivider(color = Ab.line)

    PermissionRow(stringResource(R.string.perm_notifications), notifOn) {
        if (!notifOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            open(notifSettings)
        }
    }
    if (exactApplicable) {
        PermissionRow(stringResource(R.string.perm_exact_alarm), exactOn) {
            open(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
        }
    }
    if (fullScreenApplicable) {
        PermissionRow(stringResource(R.string.lock_perm_full_screen), fullScreenOn) {
            open(Intent(AndroidSettings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")))
        }
    }
    if (!notifOn || !exactOn || !fullScreenOn) {
        Text(stringResource(R.string.lock_perm_missing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
    }
    if (overlayMode) {
        PermissionRow(stringResource(R.string.lock_perm_overlay), overlayOn) {
            open(Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
        }
        if (!overlayOn) {
            Text(stringResource(R.string.lock_overlay_fallback), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
        }
        PermissionRow(stringResource(R.string.lock_perm_usage), usageOn) { open(Intent(AndroidSettings.ACTION_USAGE_ACCESS_SETTINGS)) }
        if (!usageOn) {
            Text(stringResource(R.string.lock_usage_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
        }
        SettingLabel(stringResource(R.string.lock_whitelist_title), stringResource(R.string.lock_whitelist_desc))
        OutlinedButton(
            onClick = { editWhitelist = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.lock_whitelist_edit, whitelist.size)) }
        Text(stringResource(R.string.lock_whitelist_nav), style = MaterialTheme.typography.bodySmall, color = Ab.muted)
        if (editWhitelist) {
            LockWhitelistDialog(selected = whitelist, onChange = onWhitelist, onDone = { editWhitelist = false })
        }
    }
    BatteryTipSection()
    Text(
        stringResource(if (needsAutostartHint(Build.MANUFACTURER.orEmpty())) R.string.lock_brand_hint else R.string.lock_generic_hint),
        style = MaterialTheme.typography.bodySmall,
        color = Ab.muted,
    )
    OutlinedButton(
        onClick = { ctx.startActivity(Intent(ctx, LockActivity::class.java).putExtra(EXTRA_LOCK_TEST, true)) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(stringResource(R.string.lock_test_btn)) }
}

@Composable
private fun MinuteStepper(label: Int, desc: Int, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit) {
    SettingStepper(
        label = stringResource(label),
        description = stringResource(desc),
        value = stringResource(R.string.lock_min_value, value),
        onMinus = { onChange((value - step).coerceIn(min, max)) },
        onPlus = { onChange((value + step).coerceIn(min, max)) },
    )
}

@Composable
private fun CountStepper(label: Int, desc: Int, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    SettingStepper(
        label = stringResource(label),
        description = stringResource(desc),
        value = stringResource(R.string.lock_count_value, value),
        onMinus = { onChange((value - 1).coerceIn(min, max)) },
        onPlus = { onChange((value + 1).coerceIn(min, max)) },
    )
}
