package com.kodawick.smartmeterpak

import com.kodawick.smartmeterpak.core.Adjustments
import com.kodawick.smartmeterpak.core.AlertLevel
import com.kodawick.smartmeterpak.core.Tariff
import com.kodawick.smartmeterpak.core.Tier
import com.kodawick.smartmeterpak.data.MeterEntity
import com.kodawick.smartmeterpak.data.MonthEntity
import com.kodawick.smartmeterpak.data.ReadingEntity
import com.kodawick.smartmeterpak.domain.MeterStates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MeterStateTest {
    private val tariff = Tariff.bundled()
    private val adj = Adjustments.bundled(tariff)

    @Test
    fun cycleFromLastBillReading() {
        val start = LocalDate.of(2026, 11, 2)
        val meter = MeterEntity(id = 1, name = "Home", company = "LESCO", loadKw = 2.0, printedStatus = "PROTECTED")
        val readings = listOf(
            ReadingEntity(id = 1, meterId = 1, epochDay = start.minusDays(31).toEpochDay(), value = 23_900, isBill = true),
            ReadingEntity(id = 2, meterId = 1, epochDay = start.toEpochDay(), value = 24_080, isBill = true),
            ReadingEntity(id = 3, meterId = 1, epochDay = start.plusDays(9).toEpochDay(), value = 24_140),
            ReadingEntity(id = 4, meterId = 1, epochDay = start.plusDays(18).toEpochDay(), value = 24_210),
        )
        val months = listOf(
            MonthEntity(meterId = 1, yearMonth = "2026-11", units = 180, fromReadings = true),
            MonthEntity(meterId = 1, yearMonth = "2026-10", units = 170),
            MonthEntity(meterId = 1, yearMonth = "2026-09", units = 165),
        )
        val s = MeterStates.build(tariff, meter, readings, months, adj)
        assertEquals(2L, s.cycleStart!!.id)
        assertEquals(4L, s.latest!!.id)
        assertEquals(31, s.cycleDays)
        val f = assertNotNullAnd(s.forecast)
        assertEquals(130, f.unitsSoFar)
        assertEquals(224, f.projectedUnits) // 130 * 31 / 18
        assertEquals(Tier.PROTECTED, f.categoryNow.tier)
        assertEquals(AlertLevel.WILL_CROSS, f.alert.level)
        assertEquals(201, f.alert.jump!!.atUnits)
        // Next bill is in December: its fuel adjustment uses October's units.
        assertEquals(YearMonth.of(2026, 10), s.fpaMonth)
        assertEquals(170, s.adjustments.fpaUnits)
        assertEquals(3, s.cycleReadings.size)

        // 130 units in 18 days = 7.2 a day; a 30-day month at that pace is 217 units.
        assertEquals(130.0 / 18, s.dailyAverage!!, 1e-9)
        val m = s.monthAtAverage!!
        assertEquals(30, m.days)
        assertEquals(217, m.units)
        assertEquals(Tier.UNPROTECTED, m.bill.tier) // over 200 units in the month
        assertEquals(m.units, m.bill.units)
        // Usual: average of the three completed months over an average month.
        assertEquals((180 + 170 + 165) / 3.0 / 30.44, s.usualDaily!!, 1e-9)
    }

    @Test
    fun noDailyAverageOnBillDay() {
        val day = LocalDate.of(2026, 11, 2).toEpochDay()
        val meter = MeterEntity(id = 3, name = "New", company = "IESCO")
        val s = MeterStates.build(tariff, meter, listOf(ReadingEntity(id = 9, meterId = 3, epochDay = day, value = 100, isBill = true)), emptyList(), adj)
        assertEquals(null, s.dailyAverage)
        assertEquals(null, s.monthAtAverage)
    }

    @Test
    fun noReadingsNoForecast() {
        val meter = MeterEntity(id = 2, name = "Shop", company = "KE", type = "SHOP")
        val s = MeterStates.build(tariff, meter, emptyList(), emptyList(), adj)
        assertEquals(null, s.forecast)
        assertEquals("KE", s.company.code)
    }

    private fun <T> assertNotNullAnd(v: T?): T { assertNotNull(v); return v!! }

    @Test
    fun gasMeterUsesWinterAverage() {
        val start = LocalDate.of(2026, 11, 5)
        val meter = MeterEntity(id = 7, name = "Gas", company = "SNGPL", utility = "GAS", printedStatus = "UNPROTECTED")
        val readings = listOf(
            ReadingEntity(id = 1, meterId = 7, epochDay = start.toEpochDay(), value = 1_000, isBill = true),
            ReadingEntity(id = 2, meterId = 7, epochDay = start.plusDays(10).toEpochDay(), value = 1_020),
        )
        // Last winter: 80, 95, 100 and 70 m3 = 86 a month, so protected although the bill said non-protected.
        val months = listOf("2025-11" to 80, "2025-12" to 95, "2026-01" to 100, "2026-02" to 70)
            .map { (ym, u) -> MonthEntity(meterId = 7, yearMonth = ym, units = u) }
        val s = MeterStates.build(tariff, meter, readings, months, adj)
        val f = s.forecast!!
        assertEquals(true, s.isGas)
        assertEquals(20, f.unitsSoFar)
        assertEquals(Tier.GAS_PROTECTED, f.category.tier)
        assertEquals(950.0, s.connection.gcv, 1e-9) // SNGPL's usual value from the tariff file
        // 2 m3 a day: a 30-day month is 60 m3.
        assertEquals(2.0, s.dailyAverage!!, 1e-9)
        assertEquals(60, s.monthAtAverage!!.units)
        assertEquals(Tier.GAS_PROTECTED, s.monthAtAverage!!.bill.tier)
        // Without the winter months, the printed status is used.
        val s2 = MeterStates.build(tariff, meter, readings, emptyList(), adj)
        assertEquals(Tier.GAS_NON_PROTECTED, s2.forecast!!.category.tier)
    }
}
