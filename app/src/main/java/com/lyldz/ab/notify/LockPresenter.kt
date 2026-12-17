package com.lyldz.ab.notify

import android.content.Context
import com.lyldz.ab.core.LockFire
import com.lyldz.ab.core.LockMode
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.ui.AppLocale
import com.lyldz.ab.ui.lockSinceText

/** Geçerli bir kilit tetiğinde ekranı gösterecek kanca. */
interface LockPresenter {
    suspend fun present(context: Context, fire: LockFire)
}

object NoopLockPresenter : LockPresenter {
    override suspend fun present(context: Context, fire: LockFire) = Unit
}

/**
 * "Su zamanı" yumuşak kademesi: tam ekran bildirim (izin yoksa ya da uygulama ön plandaysa heads-up).
 * [com.lyldz.ab.core.LockMode.OVERLAY] önce sert kilit hizmetini dener; izin yoksa ya da hizmet başlatılamazsa
 * (ayrıca hizmet içinde ön plan/katman hatası olursa) bu yumuşak yola düşer.
 */
class FullScreenLockPresenter(
    private val repo: AbRepository,
    private val isForeground: () -> Boolean = { false },
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val startOverlay: (Context, Int) -> Boolean = LockOverlayService::start,
) : LockPresenter {
    override suspend fun present(context: Context, fire: LockFire) {
        if (fire.mode == LockMode.OVERLAY && startOverlay(context, fire.policy.autoReleaseMin)) return
        showSoft(context, fire.policy.autoReleaseMin)
    }

    /** Katman olmadan yumuşak kademe; hizmet kendi hatasında da bunu çağırır. */
    suspend fun presentSoft(context: Context) {
        showSoft(context, repo.settingsNow().lockAutoReleaseMin)
    }

    private suspend fun showSoft(context: Context, autoReleaseMin: Int) {
        val t = repo.todayNow()
        val now = nowMs()
        val text = lockSinceText(AppLocale.wrapContext(context), t.entries.maxOfOrNull { it.atMs }, now)
        Notifier.showLock(
            context, text, t.settings.cupMl, t.settings.unit,
            allowFullScreen = !isForeground(),
            timeoutMs = autoReleaseMin * 60_000L,
        )
    }
}
