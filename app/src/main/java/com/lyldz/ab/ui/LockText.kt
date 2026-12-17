package com.lyldz.ab.ui

import android.content.Context
import com.lyldz.ab.R

/** "3 saattir su içmedin" metni; bugün hiç kayıt yoksa ([lastIntakeMs] null) ilgili düz metin. */
fun lockSinceText(ctx: Context, lastIntakeMs: Long?, nowMs: Long): String {
    if (lastIntakeMs == null) return ctx.getString(R.string.lock_none_today)
    val minutes = ((nowMs - lastIntakeMs) / 60_000L).coerceAtLeast(1L).toInt()
    return if (minutes >= 60) {
        ctx.resources.getQuantityString(R.plurals.lock_since_hours, minutes / 60, minutes / 60)
    } else {
        ctx.resources.getQuantityString(R.plurals.lock_since_minutes, minutes, minutes)
    }
}
