package com.kodawick.smartmeterpak.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "meters")
data class MeterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Company code from the tariff file, e.g. LESCO. */
    val company: String,
    /** HOME, SHOP or INDUSTRY. */
    val type: String = "HOME",
    val loadKw: Double = 1.0,
    val threePhase: Boolean = false,
    val timeOfUse: Boolean = false,
    /** PrintedStatus name: what the last bill said (protected, un-protected, lifeline, not sure). */
    val printedStatus: String = "NOT_SURE",
    val filer: Boolean = false,
    val salesTaxRegistered: Boolean = false,
    val electricityDuty: Boolean = false,
    val meterRent: Double = 0.0,
    val cycleDays: Int = 30,
    val createdAt: Long = System.currentTimeMillis(),
    /** 14-digit reference number printed on the bill. */
    val referenceNo: String = "",
    val customerId: String = "",
    val meterNo: String = "",
    /** Monthly unit target; 0 = none. */
    val budgetUnits: Int = 0,
    val sortOrder: Int = 0,
    /** ELECTRICITY or GAS. Gas readings and units are in m³. */
    val utility: String = "ELECTRICITY",
    /** Gas: gross calorific value from the latest bill; 0 = the company's usual value. */
    val gcv: Double = 0.0,
)

@Entity(
    tableName = "readings",
    indices = [Index("meterId")],
    foreignKeys = [ForeignKey(entity = MeterEntity::class, parentColumns = ["id"], childColumns = ["meterId"], onDelete = ForeignKey.CASCADE)],
)
data class ReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meterId: Long,
    /** LocalDate.toEpochDay() */
    val epochDay: Long,
    /** Meter reading in kWh; for time-of-use meters the off-peak register. */
    val value: Long,
    /** Peak register for time-of-use meters. */
    val peakValue: Long? = null,
    /** The reading printed on a bill: it closes the previous month and starts a new one. */
    val isBill: Boolean = false,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "months",
    indices = [Index(value = ["meterId", "yearMonth"], unique = true)],
    foreignKeys = [ForeignKey(entity = MeterEntity::class, parentColumns = ["id"], childColumns = ["meterId"], onDelete = ForeignKey.CASCADE)],
)
data class MonthEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meterId: Long,
    /** Bill month, e.g. 2026-10. */
    val yearMonth: String,
    val units: Int,
    /** True when worked out from two bill readings, false when typed from the bill's history box. */
    val fromReadings: Boolean = false,
)

/** A real bill: read from the official PITC page, typed from a paper bill, or a month from a bill's history box. */
@Entity(
    tableName = "bills",
    indices = [Index(value = ["meterId", "billMonth"], unique = true)],
    foreignKeys = [ForeignKey(entity = MeterEntity::class, parentColumns = ["id"], childColumns = ["meterId"], onDelete = ForeignKey.CASCADE)],
)
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meterId: Long,
    /** Bill month, e.g. 2026-11. */
    val billMonth: String,
    val units: Int? = null,
    /** Payable within due date (or the bill amount for history months). */
    val amount: Double,
    val payableAfterDue: Double? = null,
    val dueDay: Long? = null,
    val issueDay: Long? = null,
    val readingDay: Long? = null,
    val previousReading: Long? = null,
    val presentReading: Long? = null,
    val currentBill: Double? = null,
    val arrears: Double? = null,
    val taxes: Double? = null,
    val fpa: Double? = null,
    val lateSurcharge: Double? = null,
    val consumerName: String = "",
    /** PITC, MANUAL or HISTORY. */
    val source: String = "MANUAL",
    val retrievedAt: Long = System.currentTimeMillis(),
    val paidAmount: Double? = null,
)

@Dao
interface BillDao {
    @Query("SELECT * FROM bills ORDER BY billMonth DESC, meterId")
    fun observeAll(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills ORDER BY billMonth DESC, meterId")
    suspend fun all(): List<BillEntity>

    @Query("SELECT * FROM bills WHERE meterId = :meterId ORDER BY billMonth DESC")
    suspend fun forMeter(meterId: Long): List<BillEntity>

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun get(id: Long): BillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(b: BillEntity): Long

    @Delete
    suspend fun delete(b: BillEntity)

    @Query("DELETE FROM bills")
    suspend fun deleteAll()
}

@Dao
interface MeterDao {
    @Query("SELECT * FROM meters ORDER BY id")
    fun observeAll(): Flow<List<MeterEntity>>

    @Query("SELECT * FROM meters ORDER BY id")
    suspend fun all(): List<MeterEntity>

    @Query("SELECT * FROM meters WHERE id = :id")
    suspend fun get(id: Long): MeterEntity?

    @Insert
    suspend fun insert(m: MeterEntity): Long

    @Update
    suspend fun update(m: MeterEntity)

    @Delete
    suspend fun delete(m: MeterEntity)

    @Query("DELETE FROM meters")
    suspend fun deleteAll()
}

@Dao
interface ReadingDao {
    @Query("SELECT * FROM readings ORDER BY meterId, epochDay, id")
    fun observeAll(): Flow<List<ReadingEntity>>

    @Query("SELECT * FROM readings WHERE meterId = :meterId ORDER BY epochDay, id")
    suspend fun forMeter(meterId: Long): List<ReadingEntity>

    @Insert
    suspend fun insert(r: ReadingEntity): Long

    @Query("SELECT * FROM readings ORDER BY meterId, epochDay, id")
    suspend fun all(): List<ReadingEntity>

    @Delete
    suspend fun delete(r: ReadingEntity)

    @Query("DELETE FROM readings")
    suspend fun deleteAll()
}

@Dao
interface MonthDao {
    @Query("SELECT * FROM months ORDER BY meterId, yearMonth DESC")
    fun observeAll(): Flow<List<MonthEntity>>

    @Query("SELECT * FROM months WHERE meterId = :meterId ORDER BY yearMonth DESC")
    suspend fun forMeter(meterId: Long): List<MonthEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(m: MonthEntity): Long

    @Query("SELECT * FROM months ORDER BY meterId, yearMonth DESC")
    suspend fun all(): List<MonthEntity>

    @Query("DELETE FROM months WHERE meterId = :meterId AND yearMonth = :yearMonth")
    suspend fun delete(meterId: Long, yearMonth: String)

    @Query("DELETE FROM months")
    suspend fun deleteAll()
}

/**
 * Version history (every schema change needs a new version and a migration, or phones that update crash):
 * 1 = up to the 21 Nov 2026 test build; 2 = gas (meters.utility, meters.gcv), 4 Dec 2026.
 */
@Database(entities = [MeterEntity::class, ReadingEntity::class, MonthEntity::class, BillEntity::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bills(): BillDao
    abstract fun meters(): MeterDao
    abstract fun readings(): ReadingDao
    abstract fun months(): MonthDao

    companion object {
        const val NAME = "smartmeterpak.db"

        /** Gas: every existing connection is electricity, with no calorific value of its own. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `meters` ADD COLUMN `utility` TEXT NOT NULL DEFAULT 'ELECTRICITY'")
                db.execSQL("ALTER TABLE `meters` ADD COLUMN `gcv` REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATIONS = arrayOf(MIGRATION_1_2)

        fun build(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(*MIGRATIONS).build()
    }
}
