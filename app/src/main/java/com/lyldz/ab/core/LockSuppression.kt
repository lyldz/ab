package com.lyldz.ab.core

/** Sert kilit beyaz listesindeki en çok uygulama sayısı. */
const val MAX_LOCK_WHITELIST = 50

/** Ekran kapalı, cihaz kilitli ya da bastırılmış uygulama öndeyken kilidin yeniden deneneceği süre (deneme sayılmaz). */
const val LOCK_DEFER_RETRY_MS = 5 * 60_000L

/** Varsayılan navigasyon uygulamaları: öndeyken sert kilit gösterilmez. */
val DEFAULT_NAV_APPS: Set<String> = linkedSetOf(
    "com.google.android.apps.maps",
    "ru.yandex.yandexnavi",
    "ru.yandex.yandexmaps",
    "com.waze",
)

/** Acil durum / çağrı ekranları: kullanım erişimi varsa öndeyken kilit hiçbir zaman gösterilmez. */
val PROTECTED_PACKAGES: Set<String> = linkedSetOf(
    "com.android.dialer",
    "com.google.android.dialer",
    "com.samsung.android.dialer",
    "com.android.incallui",
    "com.android.emergency",
    "com.google.android.apps.safetyhub",
    "com.android.server.telecom",
)

private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

/** Beyaz liste girdilerini paket adı biçimine ve [MAX_LOCK_WHITELIST] sınırına getirir (sıra: alfabetik). */
fun sanitizeWhitelist(raw: Iterable<String>): Set<String> =
    raw.map { it.trim() }
        .filter { it.length <= 255 && PACKAGE_NAME.matches(it) }
        .toSortedSet()
        .take(MAX_LOCK_WHITELIST)
        .toCollection(LinkedHashSet())

/** Ön plandaki [pkg] beyaz listede ya da navigasyon/korumalı uygulamalardaysa true; [pkg] null ise (izin yok) false. */
fun shouldSuppress(
    pkg: String?,
    whitelist: Set<String>,
    navApps: Set<String> = DEFAULT_NAV_APPS,
    protectedApps: Set<String> = PROTECTED_PACKAGES,
): Boolean = pkg != null && (pkg in whitelist || pkg in navApps || pkg in protectedApps)

/** Kilit bu an gösterilmemeli: neden, deneme harcanmadan [LOCK_DEFER_RETRY_MS] sonra yeniden denenir. */
enum class LockDeferral { CALL, SCREEN_OFF, KEYGUARD, SUPPRESSED_APP }

/**
 * Tetik anında ertelenmeli mi? Görüşme her modda ertelenir; ekran, kilit ekranı ve ön plan uygulaması yalnızca
 * [overlay] (sert kilit) için denetlenir. [foregroundPkg] yalnızca gerekirse (en son) çağrılır; null = kullanım erişimi yok.
 */
fun lockDeferral(
    inCall: Boolean,
    overlay: Boolean,
    screenOn: Boolean,
    keyguardLocked: Boolean,
    whitelist: Set<String>,
    foregroundPkg: () -> String?,
    navApps: Set<String> = DEFAULT_NAV_APPS,
    protectedApps: Set<String> = PROTECTED_PACKAGES,
): LockDeferral? = when {
    inCall -> LockDeferral.CALL
    !overlay -> null
    !screenOn -> LockDeferral.SCREEN_OFF
    keyguardLocked -> LockDeferral.KEYGUARD
    shouldSuppress(foregroundPkg(), whitelist, navApps, protectedApps) -> LockDeferral.SUPPRESSED_APP
    else -> null
}

/**
 * Katman geri sayımı: ekran kapanınca durur, açılınca kalan süreden devam eder. Zaman dışarıdan verilir (test edilebilir).
 */
class LockCountdown(totalMs: Long, startMs: Long) {
    private var remaining = totalMs.coerceAtLeast(0L)
    private var runningSince: Long? = startMs

    fun remainingMs(nowMs: Long): Long {
        val since = runningSince ?: return remaining
        return (remaining - (nowMs - since).coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun pause(nowMs: Long) {
        remaining = remainingMs(nowMs)
        runningSince = null
    }

    fun resume(nowMs: Long) {
        if (runningSince == null) runningSince = nowMs
    }

    fun isExpired(nowMs: Long): Boolean = remainingMs(nowMs) <= 0L
}
