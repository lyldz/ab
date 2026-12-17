package com.lyldz.ab.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Su Kilidi modu; bu aşamada yalnızca saklanır, ekran gösterimi sonraki parçalarda eklenir. */
enum class LockMode { OFF, FULLSCREEN, OVERLAY }

data class LockPolicy(
    val firstMin: Int = 180,
    val secondMin: Int = 120,
    val repeatMin: Int = 60,
    val maxPerDay: Int = 6,
    val snoozeMin: Int = 10,
    val maxSnoozePerDay: Int = 2,
    val autoReleaseMin: Int = 5,
)

/**
 * Yedeğe girmeyen çalışma durumu. [shown] günlük kota sayacıdır; [tier] yalnızca son su kaydından beri
 * ilerleyen kademedir ([tierRefMs] hangi kayda göre sayıldığını tutar). Gün değişince hepsi sıfırlanır.
 */
data class LockState(
    val day: String = "",
    val shown: Int = 0,
    val tier: Int = 0,
    val tierRefMs: Long? = null,
    val snoozeCount: Int = 0,
    val snoozeUntilMs: Long? = null,
)

/** Geçerli bir tetikte sunucuya iletilen sonuç ([LockPresenter] kancası için). */
data class LockFire(val mode: LockMode, val tier: Int, val shownToday: Int, val policy: LockPolicy)

/** Alarmın erken/geç denk gelmesine karşı: bu kadar erken gelen tetik de geçerlidir. */
const val LOCK_DUE_TOLERANCE_MS = 60_000L

/**
 * Durumu [day] gününe getirir: gün değiştiyse her şeyi sıfırlar; son su kaydı ([lastIntakeMs]) değiştiyse
 * (yeni kayıt, silme, düzenleme) yalnızca kademeyi sıfırlar, günlük kotaya dokunmaz.
 */
fun LockState.normalized(day: LocalDate, lastIntakeMs: Long?): LockState {
    val base = if (this.day == day.toString()) this else LockState(day = day.toString())
    return if (base.tierRefMs != lastIntakeMs) base.copy(tier = 0, tierRefMs = lastIntakeMs) else base
}

/** [tier]. kilidin referansa uzaklığı (dk): 1. = first, 2. = first+second, sonrası her repeat. */
fun lockOffsetMin(tier: Int, p: LockPolicy): Long = when {
    tier <= 0 -> p.firstMin.toLong()
    else -> p.firstMin.toLong() + p.secondMin + (tier - 1).toLong() * p.repeatMin
}

/** Referanstan [elapsedMs] sonra zamanı gelmiş (geçmiş) kademe sayısı. */
fun lockTiersElapsed(elapsedMs: Long, p: LockPolicy): Int {
    var n = 0
    while (n < 10_000 && lockOffsetMin(n, p) * 60_000L <= elapsedMs) n++
    return n
}

/** Bugünkü referans an: bugünkü son su kaydı, yoksa gün aralığı başlangıcı. */
fun lockReferenceMs(nowMs: Long, zone: ZoneId, startMin: Int, lastIntakeMs: Long?): Long {
    val day = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val (from, to) = dayBoundsMs(day, zone)
    return lastIntakeMs?.takeIf { it in from until to } ?: withMinuteOfDay(from, startMin, zone)
}

/**
 * Sıradaki kilit zamanı ya da null (hedef doldu, aralık bitti, günlük sınıra ulaşıldı). Geçmiş bir an döner
 * ise kilit zamanı gelmiş demektir. [tierShown]: son kayıttan beri ilerleyen kademe; verilmezse [locksShownToday].
 */
fun nextLockAtMs(
    nowMs: Long,
    zone: ZoneId,
    startMin: Int,
    endMin: Int,
    lastIntakeMs: Long?,
    locksShownToday: Int,
    snoozeUntilMs: Long?,
    goalReached: Boolean,
    policy: LockPolicy,
    tierShown: Int = locksShownToday,
): Long? {
    if (goalReached || locksShownToday >= policy.maxPerDay) return null
    val day = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val dayStart = dayBoundsMs(day, zone).first
    val startMs = withMinuteOfDay(dayStart, startMin, zone)
    val endMs = withMinuteOfDay(dayStart, endMin, zone)
    if (nowMs > endMs) return null
    val ref = lockReferenceMs(nowMs, zone, startMin, lastIntakeMs)
    var at = maxOf(ref + lockOffsetMin(tierShown, policy) * 60_000L, startMs)
    if (snoozeUntilMs != null) at = maxOf(at, snoozeUntilMs)
    return at.takeIf { it <= endMs }
}

fun canSnooze(snoozesToday: Int, policy: LockPolicy): Boolean = snoozesToday < policy.maxSnoozePerDay

/**
 * Geçerli bir tetiği duruma işler; zamanı gelmemişse (yinelenen/erken alarm) null. Kota 1 artar; kademe en az 1
 * ilerler, geç gelen tetikte kaçırılmış kademeler de geçilir ki ardışık kilit yağmuru olmasın.
 */
fun applyLockFire(state: LockState, dueAtMs: Long?, nowMs: Long, refMs: Long, policy: LockPolicy): LockState? {
    if (dueAtMs == null || dueAtMs > nowMs + LOCK_DUE_TOLERANCE_MS) return null
    val tier = maxOf(state.tier + 1, lockTiersElapsed(nowMs - refMs, policy))
    return state.copy(shown = state.shown + 1, tier = tier, snoozeUntilMs = null)
}

/** Ertelemeyi işler: aynı kilit [LockPolicy.snoozeMin] sonra yeniden planlanır; hak yoksa null. */
fun applyLockSnooze(state: LockState, nowMs: Long, policy: LockPolicy): LockState? {
    if (!canSnooze(state.snoozeCount, policy)) return null
    return state.copy(
        snoozeCount = state.snoozeCount + 1,
        snoozeUntilMs = nowMs + policy.snoozeMin * 60_000L,
        tier = (state.tier - 1).coerceAtLeast(0),
    )
}
