package com.lyldz.ab.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * v1 veritabanı elle kurulur (v1/v2 şema JSON'u hiç dışa aktarılmadı, MigrationTestHelper kullanılamaz);
 * Room açarken 1→2→3→4 migration'larını çalıştırır ve tabloları güncel varlıklarla doğrular.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class MigrationTest {
    @Test
    fun migratesFromVersion1KeepingIntakes() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        ctx.deleteDatabase(name)
        ctx.getDatabasePath(name).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name), null).use { db ->
            db.execSQL("CREATE TABLE intake (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, atMs INTEGER NOT NULL, ml INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX index_intake_atMs ON intake (atMs)")
            db.execSQL("INSERT INTO intake (id, atMs, ml) VALUES (7, 1000, 250)")
            db.version = 1
        }

        val room = Room.databaseBuilder(ctx, AbDb::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(listOf(Intake(id = 7, atMs = 1000, ml = 250, source = SOURCE_APP)), room.intake().all())
            room.intake().upsertGoal(DayGoal("2026-01-01", 2000))
            assertEquals(2000, room.intake().goalFor("2026-01-01"))
        } finally {
            room.close()
        }
    }
}
