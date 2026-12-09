package com.lyldz.ab.ui

/** Su efekti anahtarlarının saf mantığı (WaterOrb çiziminden ayrı, birim test edilebilir). */

/** Dalga genlik çarpanı hedefi: "Sürekli su dalgası" kapalıyken yüzey düz ve durgun (0). */
internal fun waveAmplitudeTarget(waveEnabled: Boolean): Float = if (waveEnabled) 1f else 0f

/** Taşma hedefi (0..1): "Taşma efekti" kapalıyken ya da hedef aşılmamışken 0 → halka ve zerrecik çizilmez. */
internal fun overflowTarget(showOverflow: Boolean, fraction: Float): Float =
    if (showOverflow) ((fraction - 1f) / 0.5f).coerceIn(0f, 1f) else 0f

/** Taşma halkası/zerrecikleri çizilsin mi? Kapalıyken hiçbir koşulda çizilmez. */
internal fun shouldDrawOverflow(showOverflow: Boolean, overflow: Float): Boolean = showOverflow && overflow > 0.01f
