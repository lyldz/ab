package com.lyldz.ab.notify

import android.content.Context
import com.lyldz.ab.core.LockFire

/** Geçerli bir kilit tetiğinde ekranı gösterecek kanca; gösterim sonraki parçada eklenir. */
interface LockPresenter {
    fun present(context: Context, fire: LockFire)
}

object NoopLockPresenter : LockPresenter {
    override fun present(context: Context, fire: LockFire) = Unit
}
