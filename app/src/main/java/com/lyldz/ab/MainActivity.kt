package com.lyldz.ab

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lyldz.ab.ui.fmtCap
import androidx.compose.runtime.Composable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lyldz.ab.ui.AppLocale
import com.lyldz.ab.ui.BottomBar
import com.lyldz.ab.ui.HistoryScreen
import com.lyldz.ab.ui.HomeScreen
import com.lyldz.ab.ui.MainViewModel
import com.lyldz.ab.ui.OnboardingScreen
import com.lyldz.ab.ui.ProfileScreen
import com.lyldz.ab.ui.SettingsScreen
import com.lyldz.ab.ui.StatsScreen
import com.lyldz.ab.ui.theme.AbTheme
import kotlinx.coroutines.delay
import java.time.LocalTime

/** Widget "Özel" düğmesi: ana ekranı özel miktar penceresi açık başlatır. */
const val EXTRA_CUSTOM = "open_custom"

class MainActivity : ComponentActivity() {
    private var openCustomRequest by mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_CUSTOM, false)) {
            openCustomRequest = true
        }
        setContent {
            AbRoot(
                openCustom = openCustomRequest,
                onCustomConsumed = { openCustomRequest = false },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_CUSTOM, false)) {
            openCustomRequest = true
        }
    }
}

private fun currentMin(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

@Composable
private fun reducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    val resolver = context.contentResolver
    return Settings.Global.getFloat(
        resolver,
        Settings.Global.TRANSITION_ANIMATION_SCALE,
        1f,
    ) == 0f || Settings.Global.getFloat(
        resolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f || Settings.Global.getFloat(
        resolver,
        Settings.Global.WINDOW_ANIMATION_SCALE,
        1f,
    ) == 0f
}

@Composable
private fun AbRoot(openCustom: Boolean, onCustomConsumed: () -> Unit) {
    val app = LocalContext.current.applicationContext as AbApp
    val vm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(app) } })
    val today by vm.today.collectAsStateWithLifecycle()
    val mode = today?.settings?.themeMode ?: 0
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val activity = LocalContext.current as ComponentActivity
    // Durum ve gezinme çubuğu simgeleri seçilen temaya göre (sistemden bağımsız) açık ya da koyu olsun
    DisposableEffect(dark) {
        val bar = if (dark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        }
        activity.enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        onDispose {}
    }
    LaunchedEffect(Unit) {
        app.reminders.refreshWeather() // günde bir kez; bugün alındıysa hiçbir şey yapmaz
        app.reminders.reschedule() // uygulama açılışında alarmı tazele
        app.reminders.refreshNotification(force = true) // durum bildirimi hep görünsün (sessiz)
    }
    AbTheme(mode) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            today?.let { AbContent(it, vm, openCustom, onCustomConsumed) }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun AbContent(
    t: com.lyldz.ab.data.AbRepository.Today,
    vm: MainViewModel,
    openCustom: Boolean,
    onCustomConsumed: () -> Unit,
) {
    if (!t.settings.onboarded) {
        OnboardingScreen(vm::finishOnboarding)
    } else {
        var nowMin by remember { mutableIntStateOf(currentMin()) }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    nowMin = currentMin()
                    vm.refreshDate()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        LaunchedEffect(Unit) {
            while (true) {
                delay(30_000)
                nowMin = currentMin()
            }
        }
        var tab by rememberSaveable { mutableIntStateOf(0) } // 0 bugün, 1 grafikler, 2 geçmiş, 3 ayarlar
        var showProfile by rememberSaveable { mutableStateOf(false) }
        val pagerState = rememberPagerState(initialPage = tab, pageCount = { 4 })
        val reducedMotion = reducedMotionEnabled()
        LaunchedEffect(openCustom) {
            if (openCustom) {
                showProfile = false
                tab = 0
            }
        }
        LaunchedEffect(tab) {
            if (pagerState.currentPage != tab) {
                if (reducedMotion) {
                    pagerState.scrollToPage(tab)
                } else {
                    pagerState.animateScrollToPage(tab, animationSpec = tween(durationMillis = 180))
                }
            }
        }
        val snackbar = remember { SnackbarHostState() }
        val unit = t.settings.unit
        val calendarMonth by vm.historyMonth.collectAsStateWithLifecycle()
        val calendarStats by vm.historyMonthStats.collectAsStateWithLifecycle()
        val calendarSelectedDate by vm.calendarSelectedDate.collectAsStateWithLifecycle()
        val calendarSelectedEntries by vm.calendarSelectedEntries.collectAsStateWithLifecycle()
        val capMsg = stringResource(R.string.cap_reached, "%s")
        LaunchedEffect(vm, unit, capMsg) {
            vm.capReached.collect { cap ->
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(capMsg.replace("%s", fmtCap(cap, unit)))
            }
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                if (showProfile) {
                    ProfileScreen(t.settings, onSave = vm::saveSettings, onBack = { showProfile = false })
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = false,
                    ) { page ->
                        when (page) {
                            0 -> HomeScreen(
                            t, nowMin, onAdd = { ml, beverage -> vm.add(ml, beverage) }, vm::undo,
                            onDelete = vm::delete, onRestore = vm::restore, onEdit = vm::edit,
                            onSetCup = { vm.saveSettings(t.settings.copy(cupMl = it)) },
                            onSetPresets = { vm.saveSettings(t.settings.copy(cupPresets = it)) },
                            openCustom = openCustom,
                            onCustomConsumed = onCustomConsumed,
                            streak = vm.streak.collectAsStateWithLifecycle().value,
                            onOpenSettings = { tab = 3 },
                            onOpenProfile = { showProfile = true },
                            hintsShown = t.settings.longPressHints,
                            onHintCount = vm::setHintCount,
                            calendarStats = calendarStats,
                            calendarMonth = calendarMonth,
                            calendarSelectedDate = calendarSelectedDate,
                            calendarSelectedEntries = calendarSelectedEntries,
                            onCalendarMonthChange = vm::setHistoryMonth,
                            onCalendarDaySelect = vm::selectCalendarDay,
                        )
                            1 -> {
                                val stats by vm.stats.collectAsStateWithLifecycle()
                                val days by vm.periodDays.collectAsStateWithLifecycle()
                                StatsScreen(stats, days, vm::setPeriod, onBack = { tab = 0 }, unit = t.settings.unit)
                            }
                            2 -> HistoryScreen(
                                stats = vm.history.collectAsStateWithLifecycle().value,
                                calendarStats = vm.historyMonthStats.collectAsStateWithLifecycle().value,
                                calendarMonth = vm.historyMonth.collectAsStateWithLifecycle().value,
                                onCalendarMonthChange = vm::setHistoryMonth,
                                onBack = { tab = 0 },
                                defaultCupMl = t.settings.cupMl,
                                unit = t.settings.unit,
                                onAddForDay = vm::addForDay,
                            )
                            else -> SettingsScreen(
                                t.settings,
                                onSave = vm::saveSettings,
                                onReset = vm::resetSettings,
                                onOpenProfile = { showProfile = true },
                                capMl = t.capMl,
                                onBack = { tab = 0 },
                            )
                        }
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
            }
            BottomBar(tab) {
                showProfile = false
                tab = it
            }
        }
    }
}
