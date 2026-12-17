package com.lyldz.ab.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "intake", indices = [Index("atMs")])
data class Intake(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val atMs: Long,
    val ml: Int,
    @ColumnInfo(defaultValue = "0") val source: Int = SOURCE_APP,
    @ColumnInfo(defaultValue = "0") val beverage: Int = BEVERAGE_WATER,
)

/** O günün hedefinin anlık görüntüsü: istatistikte "hedefe ulaşıldı mı" geçmiş hedefe göre hesaplanır. */
@Entity(tableName = "day_goal")
data class DayGoal(@PrimaryKey val day: String, val goalMl: Int)

const val SOURCE_APP = 0
const val SOURCE_NOTIFICATION = 1
const val SOURCE_WIDGET = 2
const val SOURCE_TILE = 3
const val SOURCE_LOCK = 4

const val BEVERAGE_WATER = 0
const val BEVERAGE_TEA = 1
const val BEVERAGE_COFFEE = 2
const val BEVERAGE_SPARKLING = 3

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE intake ADD COLUMN beverage INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS day_goal (day TEXT NOT NULL, goalMl INTEGER NOT NULL, PRIMARY KEY(day))")
    }
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE intake ADD COLUMN source INTEGER NOT NULL DEFAULT 0")
    }
}

@Dao
interface IntakeDao {
    @Insert
    suspend fun insert(i: Intake): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(g: DayGoal)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGoalIfAbsent(g: DayGoal)

    @Query("SELECT * FROM day_goal WHERE day >= :from")
    fun observeGoals(from: String): Flow<List<DayGoal>>

    @Query("UPDATE intake SET ml = :ml, atMs = :atMs, beverage = :beverage WHERE id = :id")
    suspend fun update(id: Long, ml: Int, atMs: Long, beverage: Int)

    @Query("SELECT * FROM intake WHERE id = :id")
    suspend fun byId(id: Long): Intake?

    @Query("SELECT COALESCE(SUM(ml), 0) FROM intake WHERE atMs >= :from AND atMs < :to")
    suspend fun sumInRange(from: Long, to: Long): Int

    @Query("SELECT goalMl FROM day_goal WHERE day = :day")
    suspend fun goalFor(day: String): Int?

    @Query("DELETE FROM intake WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM intake WHERE atMs >= :from AND atMs < :to ORDER BY atMs DESC")
    fun observeRange(from: Long, to: Long): Flow<List<Intake>>

    @Query("SELECT * FROM intake ORDER BY atMs")
    suspend fun all(): List<Intake>

    @Query("SELECT * FROM day_goal")
    suspend fun allGoals(): List<DayGoal>

    /** Belirli gün aralığındaki en son eklenen kayıt (gece yarısı sonrası dünün kaydını silmez). */
    @Query("SELECT * FROM intake WHERE atMs >= :from AND atMs < :to ORDER BY id DESC LIMIT 1")
    suspend fun lastInRange(from: Long, to: Long): Intake?
}

// Şema app/schemas altına dışa aktarılır; sürüm artınca yeni JSON da commit edilir.
@Database(entities = [Intake::class, DayGoal::class], version = 4, exportSchema = true)
abstract class AbDb : RoomDatabase() {
    abstract fun intake(): IntakeDao
}
