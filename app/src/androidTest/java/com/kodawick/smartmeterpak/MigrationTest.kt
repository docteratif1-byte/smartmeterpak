package com.kodawick.smartmeterpak

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kodawick.smartmeterpak.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A phone that had an older test build installed must open its old database after updating.
 * (4 Dec 2026: the gas build crashed on start for exactly this reason.)
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    /** Builds a version-1 database: today's tables, minus the columns added since, with one saved connection. */
    private fun makeVersion1(name: String) {
        // Today's CREATE statements, taken from a fresh database Room makes itself.
        val fresh = "migration-template.db"
        ctx.deleteDatabase(fresh)
        AppDatabase.build(ctx, fresh).apply { openHelper.writableDatabase; close() }
        val statements = SQLiteDatabase.openDatabase(ctx.getDatabasePath(fresh).path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery(
                "SELECT sql FROM sqlite_master WHERE sql IS NOT NULL AND name NOT LIKE 'sqlite_%' " +
                    "AND name NOT IN ('android_metadata', 'room_master_table') ORDER BY type DESC",
                null,
            ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        }
        ctx.deleteDatabase(fresh)

        // Version 1 had no gas columns on meters.
        val v1 = statements.map { it.replace(", `utility` TEXT NOT NULL", "").replace(", `gcv` REAL NOT NULL", "") }
        ctx.deleteDatabase(name)
        SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name), null).use { db ->
            v1.forEach { db.execSQL(it) }
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'version-1')")
            db.execSQL(
                "INSERT INTO meters (id, name, company, type, loadKw, threePhase, timeOfUse, printedStatus, filer, " +
                    "salesTaxRegistered, electricityDuty, meterRent, cycleDays, createdAt, referenceNo, customerId, meterNo, budgetUnits, sortOrder) " +
                    "VALUES (1, 'Home', 'LESCO', 'HOME', 2.0, 0, 0, 'PROTECTED', 1, 0, 1, 0.0, 30, 1763700000000, '04111112222222', '', '', 0, 0)",
            )
            db.version = 1
        }
    }

    @Test
    fun oldDatabaseOpensAfterUpdate() = runBlocking {
        val name = "migration-test.db"
        makeVersion1(name)
        val db = AppDatabase.build(ctx, name)
        try {
            val meters = db.meters().all()
            assertEquals(1, meters.size)
            val m = meters.single()
            assertEquals("Home", m.name)
            assertEquals("04111112222222", m.referenceNo)
            assertEquals("ELECTRICITY", m.utility)
            assertEquals(0.0, m.gcv, 0.0)
            assertEquals(2, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
            ctx.deleteDatabase(name)
        }
    }
}
