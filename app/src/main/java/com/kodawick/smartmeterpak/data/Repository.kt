package com.kodawick.smartmeterpak.data

import androidx.room.withTransaction
import com.kodawick.smartmeterpak.core.FetchedBill
import com.kodawick.smartmeterpak.core.Tariff
import com.kodawick.smartmeterpak.domain.MeterState
import com.kodawick.smartmeterpak.domain.MeterStates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate
import java.time.YearMonth

class Repository(private val db: AppDatabase, private val prefs: Prefs, private val tariff: Tariff) {

    val states: Flow<List<MeterState>> = combine(
        db.meters().observeAll(),
        db.readings().observeAll(),
        db.months().observeAll(),
        db.bills().observeAll(),
        prefs.version,
    ) { meters, readings, months, bills, _ ->
        val adj = prefs.adjustments(tariff)
        meters.sortedWith(compareBy({ it.sortOrder }, { it.id })).map { m ->
            MeterStates.build(
                tariff, m, readings.filter { it.meterId == m.id }, months.filter { it.meterId == m.id }, adj,
                bills.filter { it.meterId == m.id },
            )
        }
    }.flowOn(Dispatchers.Default)

    suspend fun state(meterId: Long): MeterState? {
        val m = db.meters().get(meterId) ?: return null
        return MeterStates.build(
            tariff, m, db.readings().forMeter(meterId), db.months().forMeter(meterId), prefs.adjustments(tariff), db.bills().forMeter(meterId),
        )
    }

    suspend fun allStates(): List<MeterState> = db.meters().all().mapNotNull { state(it.id) }

    /**
     * Adds a meter with the reading printed on its last bill and, optionally, units from the bill's history box.
     * @param pastUnits bill month to units, for up to the last six bills.
     */
    suspend fun addMeter(
        meter: MeterEntity,
        billReading: Long,
        billPeakReading: Long?,
        billDay: LocalDate,
        pastUnits: Map<YearMonth, Int>,
    ): Long {
        val id = db.meters().insert(meter)
        db.readings().insert(
            ReadingEntity(meterId = id, epochDay = billDay.toEpochDay(), value = billReading, peakValue = billPeakReading, isBill = true, note = ""),
        )
        for ((ym, units) in pastUnits) db.months().upsert(MonthEntity(meterId = id, yearMonth = ym.toString(), units = units))
        return id
    }

    suspend fun updateMeter(meter: MeterEntity, pastUnits: Map<YearMonth, Int>?) {
        db.meters().update(meter)
        if (pastUnits != null) {
            val existing = db.months().forMeter(meter.id)
            for ((ym, units) in pastUnits) {
                val prev = existing.firstOrNull { it.yearMonth == ym.toString() }
                if (prev == null || prev.units != units) db.months().upsert(MonthEntity(meterId = meter.id, yearMonth = ym.toString(), units = units))
            }
        }
    }

    suspend fun deleteMeter(meter: MeterEntity) = db.meters().delete(meter)

    /** Saves a reading. A bill reading closes the month: its units go into the history. */
    suspend fun addReading(r: ReadingEntity) {
        if (r.isBill) {
            val previousBill = db.readings().forMeter(r.meterId).filter { it.isBill && it.epochDay <= r.epochDay }.maxWithOrNull(compareBy({ it.epochDay }, { it.id }))
            if (previousBill != null && previousBill.epochDay < r.epochDay) {
                val off = (r.value - previousBill.value).coerceAtLeast(0)
                val peak = ((r.peakValue ?: 0) - (previousBill.peakValue ?: 0)).coerceAtLeast(0)
                val ym = YearMonth.from(LocalDate.ofEpochDay(r.epochDay)).toString()
                db.months().upsert(MonthEntity(meterId = r.meterId, yearMonth = ym, units = (off + peak).toInt(), fromReadings = true))
            }
        }
        db.readings().insert(r)
    }

    suspend fun deleteReading(r: ReadingEntity) {
        if (r.isBill) {
            val ym = YearMonth.from(LocalDate.ofEpochDay(r.epochDay)).toString()
            val m = db.months().forMeter(r.meterId).firstOrNull { it.yearMonth == ym }
            if (m != null && m.fromReadings) db.months().delete(r.meterId, ym)
        }
        db.readings().delete(r)
    }

    suspend fun setMonth(meterId: Long, ym: YearMonth, units: Int?) {
        if (units == null) db.months().delete(meterId, ym.toString())
        else db.months().upsert(MonthEntity(meterId = meterId, yearMonth = ym.toString(), units = units))
    }

    /** Previous bills' average before this one, for the unusual-increase alert. */
    suspend fun previousAverage(meterId: Long, billMonth: String): Double? =
        db.bills().forMeter(meterId).filter { it.billMonth < billMonth }.take(3).map { it.amount }.takeIf { it.isNotEmpty() }?.average()

    /**
     * Saves a bill read from the official page: the bill itself, its units, the months in its history box,
     * and its present reading as the start of the new month when it is newer than what the app has.
     * @return the saved bill's id.
     */
    suspend fun saveFetchedBill(meterId: Long, b: FetchedBill): Long = db.withTransaction {
        val month = b.billMonth ?: YearMonth.now()
        val existingBills = db.bills().forMeter(meterId)
        val old = existingBills.firstOrNull { it.billMonth == month.toString() }
        val id = db.bills().upsert(
            BillEntity(
                id = old?.id ?: 0,
                meterId = meterId,
                billMonth = month.toString(),
                units = b.units,
                amount = b.payableWithinDueDate ?: b.currentBill ?: 0.0,
                payableAfterDue = b.payableAfterDueDate,
                dueDay = b.dueDate?.toEpochDay(),
                issueDay = b.issueDate?.toEpochDay(),
                readingDay = b.readingDate?.toEpochDay(),
                previousReading = b.previousReading,
                presentReading = b.presentReading,
                currentBill = b.currentBill,
                arrears = b.arrears,
                taxes = b.taxes,
                fpa = b.fpa,
                lateSurcharge = b.lateSurcharge,
                consumerName = b.consumerName ?: "",
                source = "PITC",
            ),
        )
        b.units?.let { db.months().upsert(MonthEntity(meterId = meterId, yearMonth = month.toString(), units = it)) }
        val known = db.months().forMeter(meterId).map { it.yearMonth }.toSet()
        for (h in b.history) {
            if (h.month == month) continue
            if (h.month.toString() !in known) db.months().upsert(MonthEntity(meterId = meterId, yearMonth = h.month.toString(), units = h.units))
            val hb = h.bill
            if (hb != null && existingBills.none { it.billMonth == h.month.toString() }) {
                db.bills().upsert(BillEntity(meterId = meterId, billMonth = h.month.toString(), units = h.units, amount = hb, paidAmount = h.payment, source = "HISTORY"))
            }
        }
        val meterNow = db.meters().get(meterId)
        val isGas = meterNow?.utility == "GAS"
        // The bill's present reading starts the next month, if it is newer than the current start.
        // (Gas: the reader gives whole cubic metres from the dial, or nothing when it is not sure of the unit.)
        val present = b.presentReading
        val readDay = b.readingDate?.toEpochDay()
        if (present != null && readDay != null) {
            val readings = db.readings().forMeter(meterId)
            val start = readings.filter { it.isBill }.maxWithOrNull(compareBy({ it.epochDay }, { it.id }))
            if (start == null || (readDay > start.epochDay && present >= start.value)) {
                db.readings().insert(ReadingEntity(meterId = meterId, epochDay = readDay, value = present, isBill = true, note = if (isGas) meterNow?.company ?: "GAS" else "PITC"))
            }
        }
        val meter = db.meters().get(meterId)
        if (meter != null) {
            val updated = meter.copy(
                referenceNo = meter.referenceNo.ifBlank { b.referenceNo ?: "" },
                customerId = meter.customerId.ifBlank { b.customerId ?: "" },
                // Gas: keep the latest bill's calorific value and printed status.
                gcv = if (isGas) b.gcv ?: meter.gcv else meter.gcv,
                printedStatus = if (isGas && b.tariff != null) (if (b.tariff == "PROTECTED") "PROTECTED" else "UNPROTECTED") else meter.printedStatus,
            )
            if (updated != meter) db.meters().update(updated)
        }
        if (old != null) old.id else id
    }

    /** New connection made from an official bill; the bill's own details fill it in. */
    suspend fun addMeterFromBill(company: String, b: FetchedBill, defaultName: String): Long {
        if (tariff.isGas(company)) {
            return db.meters().insert(
                MeterEntity(
                    name = defaultName, company = company, type = "HOME", utility = "GAS",
                    printedStatus = when (b.tariff) { "PROTECTED" -> "PROTECTED"; "NON-PROTECTED" -> "UNPROTECTED"; else -> "NOT_SURE" },
                    gcv = b.gcv ?: 0.0, referenceNo = b.referenceNo ?: "", sortOrder = db.meters().all().size,
                ),
            )
        }
        val t = (b.tariff ?: "").uppercase().replace(" ", "")
        val type = when {
            t.startsWith("A-2") || t.startsWith("A2") -> "SHOP"
            t.startsWith("B") -> "INDUSTRY"
            else -> "HOME"
        }
        val load = b.sanctionedLoadKw?.takeIf { it > 0 } ?: 1.0
        val count = db.meters().all().size
        return db.meters().insert(
            MeterEntity(
                name = defaultName,
                company = company,
                type = type,
                loadKw = load,
                timeOfUse = type == "INDUSTRY" && load > 25.0,
                electricityDuty = tariff.company(company).electricityDutyDefault,
                referenceNo = b.referenceNo ?: "",
                customerId = b.customerId ?: "",
                sortOrder = count,
            ),
        )
    }

    suspend fun saveBill(b: BillEntity): Long {
        val existing = db.bills().forMeter(b.meterId).firstOrNull { it.billMonth == b.billMonth }
        val id = db.bills().upsert(b.copy(id = existing?.id ?: b.id))
        b.units?.let { db.months().upsert(MonthEntity(meterId = b.meterId, yearMonth = b.billMonth, units = it)) }
        return existing?.id ?: id
    }

    suspend fun deleteBill(b: BillEntity) = db.bills().delete(b)

    suspend fun bill(id: Long): BillEntity? = db.bills().get(id)

    suspend fun deleteEverything() = db.clearAllTables()
}
