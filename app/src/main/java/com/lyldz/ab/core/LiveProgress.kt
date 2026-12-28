package com.lyldz.ab.core

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Android 16 (API 36) Canlı Güncelleme / Xiaomi HyperIsland ilerleme bildirimi için
 * saf Kotlin ilerleme modeli ve kısa durum çipi biçimleyicisi.
 */
data class LiveWaterProgress(
    val segments: List<Int>,
    val progress: Int,
    val percent: Int,
) {
    val total: Int get() = segments.sum()
}

object LiveProgress {
    private const val MAX_CHIP_PERCENT = 999

    fun compute(drankMl: Int, goalMl: Int): LiveWaterProgress {
        val safeGoal = goalMl.coerceAtLeast(1)
        val safeDrank = drankMl.coerceAtLeast(0)
        val third = safeGoal / 3
        val segments = if (third == 0) listOf(safeGoal) else listOf(third, third, safeGoal - 2 * third)
        val progress = safeDrank.coerceIn(0, safeGoal)
        val percent = ((safeDrank.toDouble() / safeGoal.toDouble()) * 100.0).roundToInt().coerceAtLeast(0)
        return LiveWaterProgress(segments = segments, progress = progress, percent = percent)
    }

    /**
     * Durum çubuğu çipi / HyperIsland hapı için kısa metin (Android 16 önerisi <= 7 karakter).
     * Su tüketimi yalnızca kayıt anında değiştiği için sayaç gibi bayatlamaz.
     */
    fun shortChipText(drankMl: Int, goalMl: Int, locale: Locale = Locale.getDefault()): String {
        val pct = compute(drankMl, goalMl).percent.coerceAtMost(MAX_CHIP_PERCENT)
        return if (locale.language == "tr") "%$pct" else "$pct%"
    }
}
