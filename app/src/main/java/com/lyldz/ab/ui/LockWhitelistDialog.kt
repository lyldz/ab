package com.lyldz.ab.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lyldz.ab.R
import com.lyldz.ab.core.MAX_LOCK_WHITELIST
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class LaunchableApp(val pkg: String, val label: String)

/** Başlatılabilir, tarayıcı olmayan yüklü uygulamalar (kendimiz hariç); okuma hatasında boş liste. */
internal fun loadLaunchableApps(ctx: Context): List<LaunchableApp> = runCatching {
    val pm = ctx.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val browser = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
    val browsers = pm.resolve(browser).map { it.activityInfo.packageName }.toSet()
    pm.resolve(launcher)
        .map { it.activityInfo.packageName to it }
        .filter { (pkg, _) -> pkg != ctx.packageName && pkg !in browsers }
        .distinctBy { it.first }
        .map { (pkg, ri) -> LaunchableApp(pkg, ri.loadLabel(pm).toString()) }
        .sortedBy { it.label.lowercase(java.util.Locale.ROOT) }
}.getOrDefault(emptyList())

private fun PackageManager.resolve(intent: Intent): List<ResolveInfo> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        queryIntentActivities(intent, 0)
    }

/** Beyaz liste seçici: yüklü uygulamalar arasından en çok [MAX_LOCK_WHITELIST] tanesi işaretlenir. */
@Composable
internal fun LockWhitelistDialog(selected: Set<String>, onChange: (Set<String>) -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<LaunchableApp>?>(null) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.Default) { loadLaunchableApps(ctx) } }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.lock_whitelist_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.lock_whitelist_nav), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.lock_whitelist_limit, MAX_LOCK_WHITELIST), style = MaterialTheme.typography.bodySmall)
                val list = apps
                when {
                    list == null -> Text(stringResource(R.string.lock_whitelist_loading))
                    list.isEmpty() -> Text(stringResource(R.string.lock_whitelist_empty))
                    else -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(list, key = { it.pkg }) { app ->
                            val checked = app.pkg in selected
                            val canAdd = selected.size < MAX_LOCK_WHITELIST
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable(enabled = checked || canAdd) {
                                        onChange(if (checked) selected - app.pkg else selected + app.pkg)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null, enabled = checked || canAdd)
                                Text(app.label, Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.lock_whitelist_done)) } },
    )
}
