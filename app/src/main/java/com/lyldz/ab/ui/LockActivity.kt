package com.lyldz.ab.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyldz.ab.AbApp
import com.lyldz.ab.R
import com.lyldz.ab.core.canSnooze
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.SOURCE_LOCK
import com.lyldz.ab.notify.Notifier
import com.lyldz.ab.ui.theme.AbTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Test kilidi: ekran açılır ama su kaydı, sayaç ve alarm değişmez. */
const val EXTRA_LOCK_TEST = "lock_test"

/** "Su zamanı" tam ekran uyarısı (Su Kilidi yumuşak kademesi). Kilit ekranının üstünde açılır. */
class LockActivity : ComponentActivity() {
    private var handled = false
    private val isTest get() = intent.getBooleanExtra(EXTRA_LOCK_TEST, false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        val app = application as AbApp
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finishWith(app) { it.reminders.reschedule() }
        })
        setContent {
            val today by app.repo.today().collectAsStateWithLifecycle(initialValue = null)
            var snoozesUsed by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(Unit) { snoozesUsed = app.repo.lockSnoozeCount() }
            val t = today
            val used = snoozesUsed
            if (t != null && used != null) {
                val s = t.settings
                val policy = s.lockPolicy()
                AbTheme(s.themeMode) {
                    LockScreen(
                        t = t,
                        canSnooze = canSnooze(used, policy),
                        snoozeMin = policy.snoozeMin,
                        autoReleaseMin = policy.autoReleaseMin,
                        onDrink = { finishWith(app) { it.addWater(s.cupMl, SOURCE_LOCK) } },
                        onSnooze = { finishWith(app) { a -> if (a.repo.snoozeLock()) a.reminders.reschedule() } },
                        onDismiss = { finishWith(app) { it.reminders.reschedule() } },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    /** Eylem ilk çağrıda bir kez çalışır (çift dokunuş/otomatik kapanma yarışı); iş ekran kapandıktan sonra da sürer. */
    private fun finishWith(app: AbApp, action: suspend (AbApp) -> Unit) {
        if (handled) return
        handled = true
        Notifier.cancelLock(this)
        if (!isTest) {
            app.appScope.launch {
                try {
                    action(app)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("ab", "lock action failed", e)
                }
            }
        }
        finish()
    }
}

@Composable
internal fun LockScreen(
    t: AbRepository.Today,
    canSnooze: Boolean,
    snoozeMin: Int,
    autoReleaseMin: Int,
    onDrink: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val unit = t.settings.unit
    val since = remember(t.entries) { lockSinceText(ctx, t.entries.maxOfOrNull { it.atMs }, System.currentTimeMillis()) }
    LaunchedEffect(autoReleaseMin) {
        delay(autoReleaseMin * 60_000L)
        onDismiss()
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.lock_title),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Text(since, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.lock_progress, fmtVol(t.drankMl, unit), fmtVol(t.goalMl, unit)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onDrink, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.lock_drink, fmtVol(t.settings.cupMl, unit)))
            }
            if (canSnooze) {
                OutlinedButton(onClick = onSnooze, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.lock_snooze, snoozeMin))
                }
            } else {
                OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.lock_snooze, snoozeMin))
                }
                Text(
                    stringResource(R.string.lock_snooze_exhausted),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onDismiss, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.lock_dismiss))
            }
            Text(
                stringResource(R.string.lock_medical_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
