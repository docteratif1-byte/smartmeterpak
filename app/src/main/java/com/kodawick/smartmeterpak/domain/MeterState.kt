package com.kodawick.smartmeterpak.domain

import com.kodawick.smartmeterpak.core.Adjustments
import com.kodawick.smartmeterpak.core.BillEstimate
import com.kodawick.smartmeterpak.core.GasRules
import com.kodawick.smartmeterpak.core.Usage
import com.kodawick.smartmeterpak.core.Utility
import com.kodawick.smartmeterpak.core.Company
import com.kodawick.smartmeterpak.core.Connection
import com.kodawick.smartmeterpak.core.ConsumerType
import com.kodawick.smartmeterpak.core.Forecast
import com.kodawick.smartmeterpak.core.ForecastInput
import com.kodawick.smartmeterpak.core.Forecaster
import com.kodawick.smartmeterpak.core.PrintedStatus
import com.kodawick.smartmeterpak.core.Tariff
import com.kodawick.smartmeterpak.data.BillEntity
import com.kodawick.smartmeterpak.data.MeterEntity
import com.kodawick.smartmeterpak.data.MonthEntity
import com.kodawick.smartmeterpak.data.ReadingEntity
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/** Bill for a 30-day month if the current daily average carries on. */
data class MonthAtAverage(val dailyUnits: Double, val days: Int, val units: Int, val bill: BillEstimate)

/** Everything the screens need about one meter, worked out from its readings. */
data class MeterState(
    val meter: MeterEntity,
    val company: Company,
    val connection: Connection,
    val printed: PrintedStatus,
    /** Bill reading that started the current month. */
    val cycleStart: ReadingEntity?,
    val latest: ReadingEntity?,
    /** Readings in the current month, newest first. */
    val cycleReadings: List<ReadingEntity>,
    /** Completed months, most recent first. */
    val months: List<MonthEntity>,
    val cycleDays: Int,
    /** Expected date of the next meter reading (= next bill). */
    val nextReadingDay: Long?,
    val forecast: Forecast?,
    /** Month whose units the fuel adjustment was applied to, if known. */
    val fpaMonth: YearMonth?,
    val adjustments: Adjustments,
    /** Saved real bills, most recent first. */
    val bills: List<BillEntity> = emptyList(),
    /** Units a day since the bill reading (needs at least one full day). */
    val dailyAverage: Double? = null,
    val monthAtAverage: MonthAtAverage? = null,
) {
    /** Usual units a day from the last six completed months. */
    val usualDaily: Double? get() = months.take(6).map { it.units }.takeIf { it.isNotEmpty() }?.average()?.div(AVERAGE_MONTH_DAYS)
    val isShop: Boolean get() = connection.type == ConsumerType.SHOP
    val isIndustry: Boolean get() = connection.type == ConsumerType.INDUSTRY
    val isHome: Boolean get() = connection.type == ConsumerType.HOME && !isGas
    val isGas: Boolean get() = connection.utility == Utility.GAS
    val latestBill: BillEntity? get() = bills.firstOrNull()
    /** Average of the last six saved bill amounts. */
    val averageBill: Double? get() = bills.take(6).map { it.amount }.takeIf { it.isNotEmpty() }?.average()
    val averageUnits: Double? get() = months.take(6).map { it.units }.takeIf { it.isNotEmpty() }?.average()
    /** Next unpaid due date in the future, if a saved bill has one. */
    fun upcomingDue(today: Long): BillEntity? = bills.firstOrNull { (it.dueDay ?: -1) >= today }
}

/** Days in an average month, for turning monthly units into units a day. */
const val AVERAGE_MONTH_DAYS = 30.44

object MeterStates {
    /** A "month" in the daily-average estimate. */
    const val MONTH_DAYS = 30

    fun typeOf(m: MeterEntity): ConsumerType = when (m.type) {
        "SHOP" -> ConsumerType.SHOP
        "INDUSTRY" -> ConsumerType.INDUSTRY
        else -> ConsumerType.HOME
    }

    fun connectionOf(m: MeterEntity, tariff: Tariff? = null) = Connection(
        type = if (m.utility == "GAS") ConsumerType.HOME else typeOf(m),
        utility = if (m.utility == "GAS") Utility.GAS else Utility.ELECTRICITY,
        gcv = m.gcv.takeIf { it > 0 } ?: tariff?.company(m.company)?.gcv ?: 0.0,
        loadKw = m.loadKw,
        threePhase = m.threePhase,
        timeOfUse = m.timeOfUse,
        filer = m.filer,
        salesTaxRegistered = m.salesTaxRegistered,
        electricityDuty = m.electricityDuty,
        meterRent = m.meterRent,
    )

    fun printedOf(m: MeterEntity): PrintedStatus =
        runCatching { PrintedStatus.valueOf(m.printedStatus) }.getOrDefault(PrintedStatus.NOT_SURE)

    /** Average days between recent bill readings, or the meter's setting. */
    fun cycleDays(meter: MeterEntity, readings: List<ReadingEntity>): Int {
        val bills = readings.filter { it.isBill }.map { it.epochDay }.distinct().sorted()
        if (bills.size < 2) return meter.cycleDays
        val gaps = bills.zipWithNext { a, b -> (b - a).toInt() }.takeLast(3).filter { it in 20..40 }
        if (gaps.isEmpty()) return meter.cycleDays
        return gaps.average().roundToInt().coerceIn(26, 35)
    }

    /**
     * @param readings this meter's readings, oldest first.
     * @param months this meter's completed months, most recent first.
     */
    fun build(
        tariff: Tariff,
        meter: MeterEntity,
        readings: List<ReadingEntity>,
        months: List<MonthEntity>,
        adjustments: Adjustments,
        bills: List<BillEntity> = emptyList(),
    ): MeterState {
        val sorted = readings.sortedWith(compareBy({ it.epochDay }, { it.id }))
        val start = sorted.lastOrNull { it.isBill } ?: sorted.firstOrNull()
        val inCycle = if (start == null) emptyList() else sorted.filter { it.epochDay > start.epochDay || it.id >= start.id && it.epochDay == start.epochDay }
        val latest = inCycle.lastOrNull() ?: start
        val cycleDays = cycleDays(meter, sorted)
        val conn = connectionOf(meter, tariff)
        val printed = printedOf(meter)
        val monthsDesc = months.sortedByDescending { it.yearMonth }

        var forecast: Forecast? = null
        var daily: Double? = null
        var monthAtAvg: MonthAtAverage? = null
        var fpaMonth: YearMonth? = null
        var adj = adjustments
        val nextDay = start?.let { it.epochDay + cycleDays }
        if (start != null && latest != null) {
            val off = (latest.value - start.value).coerceAtLeast(0).toInt()
            val peak = if (meter.timeOfUse && conn.utility == Utility.ELECTRICITY) ((latest.peakValue ?: 0) - (start.peakValue ?: 0)).coerceAtLeast(0).toInt() else 0
            val days = (latest.epochDay - start.epochDay).toDouble()
            // The fuel adjustment on a bill is charged on the units of the bill two months earlier.
            val billMonth = YearMonth.from(LocalDate.ofEpochDay(nextDay!!))
            val ref = billMonth.minusMonths(2)
            val refUnits = monthsDesc.firstOrNull { it.yearMonth == ref.toString() }?.units
            if (refUnits != null) fpaMonth = ref
            adj = adjustments.copy(fpaUnits = refUnits)
            val input = ForecastInput(
                conn = conn,
                printed = printed,
                history = monthsDesc.map { it.units },
                offPeakSoFar = off,
                peakSoFar = peak,
                daysElapsed = days,
                cycleDays = cycleDays.toDouble(),
                adjustments = adj,
                gasProtected = if (conn.utility == Utility.GAS) tariff.gas?.let { g ->
                    GasRules.isProtected(g, months.associate { YearMonth.parse(it.yearMonth) to it.units }, billMonth)
                } else null,
            )
            val forecaster = Forecaster(tariff)
            forecast = forecaster.forecast(input)
            if (days >= 1.0) {
                val perDay = (off + peak) / days
                daily = perDay
                val units = (perDay * MONTH_DAYS).roundToInt()
                val p = if (off + peak > 0) (peak.toDouble() * units / (off + peak)).roundToInt() else 0
                monthAtAvg = MonthAtAverage(perDay, MONTH_DAYS, units, forecaster.billFor(input, Usage(units - p, p)).second)
            }
        }
        return MeterState(
            meter = meter,
            company = tariff.company(meter.company),
            connection = conn,
            printed = printed,
            cycleStart = start,
            latest = latest,
            cycleReadings = inCycle.reversed(),
            months = monthsDesc,
            cycleDays = cycleDays,
            nextReadingDay = nextDay,
            forecast = forecast,
            fpaMonth = fpaMonth,
            adjustments = adj,
            bills = bills.sortedByDescending { it.billMonth },
            dailyAverage = daily,
            monthAtAverage = monthAtAvg,
        )
    }
}
