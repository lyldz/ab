package com.lyldz.ab.notify

import android.content.Context
import com.lyldz.ab.core.LockFire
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
 * Kaplama modu ([com.lyldz.ab.core.LockMode.OVERLAY]) sonraki parçada eklenene kadar aynı yolu izler.
 */
class FullScreenLockPresenter(
    private val repo: AbRepository,
    private val isForeground: () -> Boolean = { false },
    private val nowMs: () -> Long = System::currentTimeMillis,
) : LockPresenter {
    override suspend fun present(context: Context, fire: LockFire) {
        val t = repo.todayNow()
        val now = nowMs()
        val text = lockSinceText(AppLocale.wrapContext(context), t.entries.maxOfOrNull { it.atMs }, now)
        Notifier.showLock(
            context, text, t.settings.cupMl, t.settings.unit,
            allowFullScreen = !isForeground(),
            timeoutMs = fire.policy.autoReleaseMin * 60_000L,
        )
    }
}
