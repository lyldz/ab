package com.lyldz.ab

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.room.Room
import com.lyldz.ab.data.AbDb
import com.lyldz.ab.data.BackupData
import com.lyldz.ab.data.Intake
import com.lyldz.ab.data.MIGRATION_1_2
import com.lyldz.ab.data.MIGRATION_2_3
import com.lyldz.ab.data.MIGRATION_3_4
import com.lyldz.ab.data.SOURCE_APP
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.ADD_OVER_CAP
import com.lyldz.ab.data.WriteResult
import com.lyldz.ab.data.SettingsStore
import com.lyldz.ab.notify.FullScreenLockPresenter
import com.lyldz.ab.notify.Notifier
import com.lyldz.ab.notify.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import android.widget.Toast
import com.lyldz.ab.ui.AppLocale
import com.lyldz.ab.ui.fmtCap
import java.time.LocalDate
import com.lyldz.ab.core.AppZone

class AbApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repo: AbRepository by lazy {
        val db = Room.databaseBuilder(this, AbDb::class.java, "ab.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()
        AbRepository(db.intake(), SettingsStore(this), { AppZone.current() })
    }
    val lockPresenter: FullScreenLockPresenter by lazy { FullScreenLockPresenter(repo, ::isForeground) }
    val reminders: Reminders by lazy { Reminders(this, repo, lockPresenter) }

    private var startedActivities = 0

    /** Ön planda görünür bir Activity var mı; Su Kilidi bu durumda tam ekran yerine heads-up kullanır. */
    fun isForeground(): Boolean = startedActivities > 0

    /**
     * Uygulama, bildirim, widget ve Tile aynı yolu kullanır: değişiklikten sonra alarmı ve widget'ı tazele,
     * bildirim duruyorsa güncelle. Günlük üst sınır aşılacaksa kayıt yapılmaz ([ADD_OVER_CAP] döner);
     * uygulama dışı kaynaklar (widget, Tile, bildirim) için kısa uyarı (Toast) burada gösterilir.
     */
    suspend fun addWater(ml: Int, source: Int = SOURCE_APP, beverage: Int = 0): Long {
        val id = repo.addIntake(ml, source, beverage = beverage)
        if (id > 0L) {
            afterChange()
        } else if (id == ADD_OVER_CAP && source != SOURCE_APP) {
            toastCapReached(LocalDate.now())
        }
        return id
    }

    /** Geçmiş (veya bugünkü) bir güne kayıt ekler; yalnızca bugünse bildirim/alarmı tazeler. Dönüş: [AbRepository.addIntakeForDay]. */
    suspend fun addWaterForDay(day: LocalDate, ml: Int, minuteOfDay: Int = 12 * 60, source: Int = SOURCE_APP, beverage: Int = 0): Long {
        val id = repo.addIntakeForDay(day, ml, minuteOfDay, source, beverage = beverage)
        if (id > 0L && day == LocalDate.now()) {
            afterChange()
        }
        return id
    }

    /** "Günlük sınıra ulaştın (X)" uyarısını, uygulama dışı yüzeylerde (widget, Tile, bildirim) kısa Toast olarak gösterir. */
    suspend fun toastCapReached(day: LocalDate) {
        val cap = repo.capMlForDay(day)
        val unit = repo.settingsNow().unit
        withContext(Dispatchers.Main) {
            val lctx = AppLocale.wrapContext(applicationContext)
            Toast.makeText(applicationContext, lctx.getString(R.string.cap_reached, fmtCap(cap, unit)), Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun undoWater(): Intake? {
        val removed = repo.undoLast()
        if (removed != null) afterChange()
        return removed
    }

    suspend fun deleteEntry(e: Intake) {
        repo.deleteIntake(e.id)
        afterChange()
    }

    suspend fun restoreEntry(e: Intake) {
        repo.restoreIntake(e)
        afterChange()
    }

    suspend fun editEntry(e: Intake, ml: Int, atMs: Long, beverage: Int = 0): WriteResult {
        val r = repo.updateIntake(e.id, ml, atMs, beverage)
        if (r == WriteResult.OK) afterChange()
        return r
    }

    suspend fun importBackup(d: BackupData): Int {
        val n = repo.importData(d)
        afterChange()
        return n
    }

    private suspend fun afterChange() {
        reminders.reschedule()
        reminders.refreshNotification()
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this) // izinden önce oluşturulur
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { startedActivities++ }
            override fun onActivityStopped(activity: Activity) { startedActivities = (startedActivities - 1).coerceAtLeast(0) }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
