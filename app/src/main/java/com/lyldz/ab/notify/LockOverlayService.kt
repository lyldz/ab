package com.lyldz.ab.notify

import android.app.Notification
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import android.content.pm.ServiceInfo
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.lyldz.ab.AbApp
import com.lyldz.ab.R
import com.lyldz.ab.core.LOCK_DEFER_RETRY_MS
import com.lyldz.ab.core.LockCountdown
import com.lyldz.ab.core.lockDeferral
import com.lyldz.ab.core.canSnooze
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.SOURCE_LOCK
import com.lyldz.ab.ui.AppLocale
import com.lyldz.ab.ui.LockContent
import com.lyldz.ab.ui.dialEmergency
import com.lyldz.ab.ui.openMainApp
import com.lyldz.ab.ui.theme.AbTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

const val LOCK_SERVICE_CHANNEL_ID = "water_lock_service"
private const val LOCK_SERVICE_NOTIF_ID = 6
private const val EXTRA_AUTO_RELEASE_MIN = "auto_release_min"
private const val CALL_POLL_MS = 2_000L
private const val VALIDATE_EVERY_TICKS = 3

/**
 * Sert kilit: diğer uygulamaların üstünde tam ekran "Su zamanı" katmanı. Kısa ömürlü ön plan hizmeti (specialUse)
 * katmanı barındırır. Her çıkış yolu (içtim, ertele, kapat, acil arama, otomatik bırakma, arama, hizmetin ölmesi)
 * katmanı kaldırır ve hizmeti durdurur; ön plan hizmeti ya da katman başlatılamazsa tam ekran bildirime düşer.
 */
open class LockOverlayService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var root: View? = null
    private var owner: OverlayOwner? = null
    private var countdown: LockCountdown? = null
    private var data: OverlayData? = null
    private var started = false
    private var finished = false
    private var screenReceiver: BroadcastReceiver? = null

    private class OverlayData(val today: AbRepository.Today, val snoozesUsed: Int)

    private val autoRelease = Runnable { finishWith { it.reminders.reschedule() } }
    private val screenOffGiveUp = Runnable {
        // katman hiç görülmedi: kota ve kademe geri verilir, kilit ekran açılınca yeniden denenir
        val neverShown = !everShown
        finishWith { if (neverShown) it.repo.refundLockFire(); it.reminders.reschedule() }
    }
    private var everShown = false
    private var pollTicks = 0
    private var validating = false
    private var waitingToRestore = false
    private var restoring = false
    private val callPoll = object : Runnable {
        override fun run() {
            if (finished) return
            if (isCallActiveOrRinging()) {
                finishWith { it.reminders.reschedule() }
            } else {
                if (waitingToRestore) tryRestore() else if (++pollTicks % VALIDATE_EVERY_TICKS == 0) validateVisible()
                handler.postDelayed(this, CALL_POLL_MS)
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrapContext(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!promoteToForeground()) {
            fallbackToSoftLock()
            return START_NOT_STICKY
        }
        if (started) return START_NOT_STICKY
        started = true
        active = true
        val minutes = intent?.getIntExtra(EXTRA_AUTO_RELEASE_MIN, 5)?.coerceIn(1, 15) ?: 5
        countdown = LockCountdown(minutes * 60_000L, System.currentTimeMillis())
        scope.launch {
            try {
                val app = application as AbApp
                val today = app.repo.todayNow()
                data = OverlayData(today, app.repo.lockSnoozeCount())
                if (finished) return@launch
                registerScreenReceiver()
                handler.postDelayed(callPoll, CALL_POLL_MS)
                val env = SystemLockEnvironment(this@LockOverlayService)
                if (!env.isScreenOn() || env.isKeyguardLocked()) {
                    // tetikten sonra ekran kapandı/kilitlendi: katman eklenmez, kota geri verilmek üzere beklenir
                    countdown?.pause(System.currentTimeMillis())
                    waitingToRestore = true
                    handler.postDelayed(screenOffGiveUp, LOCK_DEFER_RETRY_MS)
                    return@launch
                }
                if (!showOverlay()) fallbackToSoftLock()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ab", "lock overlay failed", e)
                fallbackToSoftLock()
            }
        }
        return START_NOT_STICKY
    }

    /** Ön plana geçer; Android 12+ arka plan başlatma kısıtı ya da izin hatası çökmeye değil false'a döner. */
    private fun promoteToForeground(): Boolean = try {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(LOCK_SERVICE_CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(getString(R.string.lock_service_channel_name))
                .build(),
        )
        val notification: Notification = NotificationCompat.Builder(this, LOCK_SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ab)
            .setContentTitle(getString(R.string.lock_title))
            .setContentText(getString(R.string.lock_service_notif_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        enterForeground(notification)
        true
    } catch (e: Exception) {
        Log.e("ab", "lock overlay foreground start failed", e)
        false
    }

    internal open fun enterForeground(notification: Notification) {
        ServiceCompat.startForeground(this, LOCK_SERVICE_NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    private fun showOverlay(): Boolean {
        val d = data ?: return false
        if (!Settings.canDrawOverlays(this)) return false
        val wm = getSystemService(WindowManager::class.java) ?: return false
        val app = application as AbApp
        val o = owner ?: OverlayOwner().also { owner = it }
        val s = d.today.settings
        val policy = s.lockPolicy()
        val container = BackAwareLayout(this) { finishWith { it.reminders.reschedule() } }
        container.setViewTreeLifecycleOwner(o)
        container.setViewTreeSavedStateRegistryOwner(o)
        container.setViewTreeViewModelStoreOwner(o)
        val compose = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                AbTheme(s.themeMode) {
                    LockContent(
                        t = d.today,
                        canSnooze = canSnooze(d.snoozesUsed, policy),
                        snoozeMin = policy.snoozeMin,
                        autoReleaseMs = null,
                        onDrink = { finishWith { it.addWater(s.cupMl, SOURCE_LOCK) } },
                        onSnooze = { finishWith { a -> if (a.repo.snoozeLock()) a.reminders.reschedule() } },
                        onDismiss = { finishWith { it.reminders.reschedule() } },
                        onEmergency = {
                            dialEmergency(this@LockOverlayService)
                            finishWith { it.reminders.reschedule() }
                        },
                        onDisableToday = { finishWith { a -> a.repo.disableLockToday(); a.reminders.reschedule() } },
                        onOpenApp = {
                            openMainApp(this@LockOverlayService)
                            finishWith { it.reminders.reschedule() }
                        },
                    )
                }
            }
        }
        container.addView(compose, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        )
        return try {
            wm.addView(container, lp)
            everShown = true
            windowManager = wm
            root = container
            o.moveTo(Lifecycle.State.RESUMED)
            container.requestFocus()
            val cd = countdown
            cd?.resume(System.currentTimeMillis())
            handler.removeCallbacks(autoRelease)
            handler.postDelayed(autoRelease, cd?.remainingMs(System.currentTimeMillis()) ?: 0L)
            true
        } catch (e: Exception) {
            Log.e("ab", "lock overlay addView failed", e)
            false
        }
    }

    private fun removeOverlayView() {
        val v = root ?: return
        root = null
        owner?.moveTo(Lifecycle.State.CREATED)
        runCatching { windowManager?.removeViewImmediate(v) }
    }

    private fun registerScreenReceiver() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (finished) return
                val now = System.currentTimeMillis()
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        countdown?.pause(now)
                        handler.removeCallbacks(autoRelease)
                        removeOverlayView()
                        waitingToRestore = true
                        handler.removeCallbacks(screenOffGiveUp)
                        handler.postDelayed(screenOffGiveUp, LOCK_DEFER_RETRY_MS)
                    }
                    Intent.ACTION_SCREEN_ON -> if (root == null) tryRestore()
                }
            }
        }
        screenReceiver = r
        ContextCompat.registerReceiver(
            this, r,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /**
     * Ekran açılınca katmanı hemen geri kurmaz: kilit hâlâ geçerli mi (mod, hedef, aralık) ve cihaz uygun mu
     * (kilit ekranı, beyaz liste/navigasyon) yeniden denetlenir. Uygun değilse süre duraklatılmış kalır, 2 sn'de bir denenir.
     */
    private fun tryRestore() {
        if (finished || restoring || root != null) return
        restoring = true
        scope.launch {
            try {
                val app = application as AbApp
                val t = app.repo.todayNow()
                val s = t.settings
                val now = System.currentTimeMillis()
                val zoned = java.time.Instant.ofEpochMilli(now).atZone(app.repo.zoneNow())
                val minutes = zoned.hour * 60 + zoned.minute
                if (finished) return@launch
                if (!isStillValid(t, minutes) || countdown?.isExpired(now) == true) {
                    finishWith { it.reminders.reschedule() }
                    return@launch
                }
                val env = SystemLockEnvironment(this@LockOverlayService)
                val deferral = runCatching {
                    lockDeferral(
                        inCall = false,
                        overlay = true,
                        screenOn = env.isScreenOn(),
                        keyguardLocked = env.isKeyguardLocked(),
                        whitelist = s.lockWhitelist,
                        foregroundPkg = { env.foregroundPackage(now) },
                        protectedApps = env.protectedPackages(),
                    )
                }.getOrNull()
                if (deferral != null) {
                    waitingToRestore = true
                    return@launch
                }
                data = OverlayData(t, data?.snoozesUsed ?: 0)
                if (showOverlay()) {
                    waitingToRestore = false
                    handler.removeCallbacks(screenOffGiveUp)
                } else {
                    fallbackToSoftLock()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ab", "lock overlay restore failed", e)
                fallbackToSoftLock()
            } finally {
                restoring = false
            }
        }
    }

    private fun isStillValid(t: AbRepository.Today, minutes: Int): Boolean {
        val s = t.settings
        return s.lockMode == com.lyldz.ab.core.LockMode.OVERLAY && t.drankMl < t.goalMl &&
            minutes >= s.windowStartMin && minutes < s.windowEndMin
    }

    /** Görünen katman da ayar/hedef/aralık değişince (ör. aralık bitti, su içildi) kaldırılır. */
    private fun validateVisible() {
        if (finished || validating || root == null) return
        validating = true
        scope.launch {
            try {
                val app = application as AbApp
                val t = app.repo.todayNow()
                val zoned = java.time.Instant.now().atZone(app.repo.zoneNow())
                if (!finished && root != null && !isStillValid(t, zoned.hour * 60 + zoned.minute)) {
                    finishWith { it.reminders.reschedule() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ab", "lock overlay validation failed", e)
            } finally {
                validating = false
            }
        }
    }

    private fun isCallActiveOrRinging(): Boolean = runCatching {
        val mode = getSystemService(AudioManager::class.java)?.mode
        mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE
    }.getOrDefault(false)

    /** Eylem yalnızca ilk çağrıda çalışır; katman kaldırılır, hizmet durur, iş uygulama kapsamında sürer. */
    private fun finishWith(action: (suspend (AbApp) -> Unit)?) {
        if (finished) return
        finished = true
        Notifier.cancelLock(this)
        teardown()
        val app = application as AbApp
        if (action != null) {
            app.appScope.launch {
                try {
                    action(app)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("ab", "lock overlay action failed", e)
                }
            }
        }
        stopSelf()
    }

    /** Katman ya da ön plan hizmeti çalışmıyor: yumuşak kademeye (tam ekran bildirim) düşer ve hizmeti durdurur. */
    private fun fallbackToSoftLock() {
        if (finished) return
        finished = true
        teardown()
        val app = application as AbApp
        app.appScope.launch {
            try {
                app.lockPresenter.presentSoft(applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ab", "lock fallback failed", e)
            }
        }
        stopSelf()
    }

    private fun teardown() {
        handler.removeCallbacksAndMessages(null)
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
        removeOverlayView()
    }

    override fun onDestroy() {
        finished = true
        active = false
        teardown()
        owner?.moveTo(Lifecycle.State.DESTROYED)
        owner = null
        scope.cancel()
        super.onDestroy()
    }

    /** Geri tuşu katmanı kapatır; sayaç ve kota değişmez. */
    private class BackAwareLayout(context: Context, private val onBack: () -> Unit) : FrameLayout(context) {
        init {
            isFocusable = true
            isFocusableInTouchMode = true
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) onBack()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    /** Hizmet içindeki Compose için gereken yaşam döngüsü / durum kayıt / ViewModel sahibi. */
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        init {
            controller.performAttach()
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.CREATED
        }

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
        override val viewModelStore: ViewModelStore get() = store

        fun moveTo(state: Lifecycle.State) {
            registry.currentState = state
            if (state == Lifecycle.State.DESTROYED) store.clear()
        }
    }

    companion object {
        /** Katman hizmeti çalışırken gelen yeni tetikler kota harcamadan ertelenir. */
        @Volatile
        var active = false
            private set

        /**
         * Katmanı başlatır; izin yoksa ya da başlatma reddedilirse (ör. Android 12+ arka plan ön plan hizmeti kısıtı)
         * false döner ve çağıran yumuşak kademeye düşer.
         */
        fun start(context: Context, autoReleaseMin: Int): Boolean {
            if (!runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)) return false
            return try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, LockOverlayService::class.java).putExtra(EXTRA_AUTO_RELEASE_MIN, autoReleaseMin),
                )
                true
            } catch (e: Exception) {
                Log.e("ab", "lock overlay service start failed", e)
                false
            }
        }
    }
}
