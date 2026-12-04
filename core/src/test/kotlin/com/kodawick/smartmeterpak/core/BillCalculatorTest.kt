package com.kodawick.smartmeterpak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BillCalculatorTest {
    private val tariff = Tariff.bundled()
    private val calc = BillCalculator(tariff)

    private fun close(expected: Double, actual: Double, tol: Double = 0.011) = assertEquals(expected, actual, tol)

    /**
     * Real LESCO bill, April 2026, published by Pakistan Observer (18 May 2026):
     * un-protected, 2 kW, 228 units, FPA 0.6993, QTA 0.3504, meter rent 7.50, 1.5% duty.
     * Printed: cost of electricity 7,546.95 (prorated by reading days), F.C. surcharge 736.44, QTA 79.89,
     * FPA 159.43, fixed 700, duty 114.40, GST 1,653, duty on FPA 2.39, GST on FPA 29; total 9,230.21 + 1,798.79 = 11,029.
     */
    @Test
    fun realLescoBillApril2026() {
        val conn = Connection(ConsumerType.HOME, loadKw = 2.0, electricityDuty = true, meterRent = 7.5, filer = true)
        val est = calc.estimate(conn, Usage(228), Tier.UNPROTECTED, Adjustments(0.6993, 0.3504))
        close(7546.80, est.amount(LineCode.ENERGY))
        close(700.0, est.amount(LineCode.FIXED))
        close(736.44, est.amount(LineCode.FC_SURCHARGE))
        close(79.89, est.amount(LineCode.QTA))
        close(159.44, est.amount(LineCode.FPA))
        close(114.40, est.amount(LineCode.ELECTRICITY_DUTY))
        close(1653.0, est.amount(LineCode.GST))
        close(2.39, est.amount(LineCode.ED_ON_FPA))
        close(29.0, est.amount(LineCode.GST_ON_FPA))
        assertEquals(11029L, est.total)
        // Government charges printed as 1,798.79
        close(1798.79, est.governmentCharges, 0.02)
    }

    @Test
    fun protectedGetsOnePreviousSlab() {
        val est = calc.estimate(Connection(loadKw = 1.0), Usage(150), Tier.PROTECTED, Adjustments(0.0, 0.0))
        close(1704.50, est.energyLines.sumOf { it.amount })
        close(300.0, est.amount(LineCode.FIXED))
        assertEquals(2, est.energyLines.size)
        close(150 * 1.43, est.amount(LineCode.FC_SURCHARGE))
    }

    @Test
    fun protectedFirstSlabOnly() {
        val est = calc.estimate(Connection(loadKw = 2.0), Usage(100), Tier.PROTECTED, Adjustments(0.0, 0.0))
        close(1054.0, est.amount(LineCode.ENERGY))
        close(400.0, est.amount(LineCode.FIXED))
    }

    @Test
    fun unprotectedWholeBillAtLandingSlab() {
        val a = calc.estimate(Connection(loadKw = 2.0), Usage(250), Tier.UNPROTECTED, Adjustments(0.0, 0.0))
        close(8275.0, a.amount(LineCode.ENERGY))
        close(700.0, a.amount(LineCode.FIXED))
        val b = calc.estimate(Connection(loadKw = 3.0), Usage(450), Tier.UNPROTECTED, Adjustments(0.0, 0.0))
        close(17527.50, b.amount(LineCode.ENERGY))
        close(1500.0, b.amount(LineCode.FIXED))
        val c = calc.estimate(Connection(loadKw = 1.0), Usage(701), Tier.UNPROTECTED, Adjustments(0.0, 0.0))
        close(701 * 47.20, c.amount(LineCode.ENERGY))
        close(675.0, c.amount(LineCode.FIXED))
    }

    @Test
    fun lifelineHasNoFixedOrSurcharges() {
        val est = calc.estimate(Connection(loadKw = 1.0), Usage(40), Tier.LIFELINE, Adjustments(2.3673, 0.5194))
        close(158.0, est.amount(LineCode.ENERGY))
        close(0.0, est.amount(LineCode.FIXED))
        close(0.0, est.amount(LineCode.FC_SURCHARGE))
        close(0.0, est.amount(LineCode.FPA))
        close(0.0, est.amount(LineCode.QTA))
        close(Math.round(158.0 * 0.18).toDouble(), est.amount(LineCode.GST))
        val small = calc.estimate(Connection(loadKw = 1.0), Usage(10), Tier.LIFELINE, Adjustments(0.0, 0.0))
        close(75.0 - 39.5, small.amount(LineCode.MINIMUM_CHARGE))
        val over50 = calc.estimate(Connection(loadKw = 1.0), Usage(80), Tier.LIFELINE, Adjustments(0.0, 0.0))
        close(80 * 7.74, over50.amount(LineCode.ENERGY))
    }

    @Test
    fun negativeFuelAdjustmentNotGivenToProtected() {
        val est = calc.estimate(Connection(loadKw = 1.0), Usage(150), Tier.PROTECTED, Adjustments(-1.0, 0.0))
        close(0.0, est.amount(LineCode.FPA))
        val un = calc.estimate(Connection(loadKw = 1.0), Usage(250), Tier.UNPROTECTED, Adjustments(-1.0, 0.0))
        close(-250.0, un.amount(LineCode.FPA))
    }

    @Test
    fun domesticIncomeTaxOnlyForNonFilersFrom25000() {
        val adj = Adjustments(2.3673, 0.5194)
        val big = Usage(650)
        val nonFiler = calc.estimate(Connection(loadKw = 4.0, filer = false), big, Tier.UNPROTECTED, adj)
        val filer = calc.estimate(Connection(loadKw = 4.0, filer = true), big, Tier.UNPROTECTED, adj)
        assertTrue(filer.exactTotal >= 25000)
        close(filer.exactTotal * 0.075, nonFiler.amount(LineCode.INCOME_TAX), 0.02)
        close(0.0, filer.amount(LineCode.INCOME_TAX))
        val small = calc.estimate(Connection(loadKw = 1.0, filer = false), Usage(150), Tier.PROTECTED, adj)
        close(0.0, small.amount(LineCode.INCOME_TAX))
    }

    @Test
    fun smallShopUnregisteredNonFiler() {
        val adj = Adjustments(2.3673, 0.5194)
        val est = calc.estimate(Connection(ConsumerType.SHOP, loadKw = 3.0), Usage(300), Tier.UNPROTECTED, adj)
        assertEquals(Tier.SHOP_SMALL, est.tier)
        assertNull(est.chargeLines.first { it.code == LineCode.FIXED }.units) // flat Rs 1,000 per connection
        val energy = 300 * 37.44
        val fixed = 1000.0
        val fcs = 300 * 3.23
        val qta = 300 * 0.5194
        val fpa = 300 * 2.3673
        val gst = Math.round(0.18 * (energy + fixed + fcs + qta)).toDouble()
        val gstFpa = Math.round(0.18 * fpa).toDouble()
        val supply = energy + fixed + fcs + qta + fpa
        val further = 0.04 * supply
        val extra = 0.07 * supply // bill between 10,001 and 20,000
        val gross = supply + gst + gstFpa + further + extra
        val incomeTax = 0.10 * gross * 2 // non-filer pays double
        close(energy, est.amount(LineCode.ENERGY))
        close(further, est.amount(LineCode.FURTHER_TAX))
        close(extra, est.amount(LineCode.EXTRA_TAX))
        close(incomeTax, est.amount(LineCode.INCOME_TAX), 0.02)
        close(gross + incomeTax, est.exactTotal, 0.05)
    }

    @Test
    fun registeredShopPaysNoFurtherOrExtraTax() {
        val est = calc.estimate(
            Connection(ConsumerType.SHOP, loadKw = 8.0, salesTaxRegistered = true, filer = true),
            Usage(1000), Tier.UNPROTECTED, Adjustments(0.0, 0.0),
        )
        assertEquals(Tier.SHOP_LARGE, est.tier)
        close(1000 * 39.76, est.amount(LineCode.ENERGY))
        close(1250 * 8.0 * 0.25, est.amount(LineCode.FIXED))
        close(0.0, est.amount(LineCode.FURTHER_TAX))
        close(0.0, est.amount(LineCode.EXTRA_TAX))
        val gross = est.exactTotal - est.amount(LineCode.INCOME_TAX)
        close(1950 + 0.12 * (gross - 20000), est.amount(LineCode.INCOME_TAX), 0.02)
    }

    @Test
    fun timeOfUseHome() {
        val est = calc.estimate(Connection(loadKw = 6.0, timeOfUse = true, filer = true), Usage(offPeak = 500, peak = 100), Tier.UNPROTECTED, Adjustments(0.0, 0.0))
        assertEquals(Tier.HOME_TOU, est.tier)
        close(100 * 46.85, est.amount(LineCode.ENERGY_PEAK))
        close(500 * 34.53, est.amount(LineCode.ENERGY_OFF_PEAK))
        close(675 * 6.0 * 0.5, est.amount(LineCode.FIXED))
        val fixedLine = est.chargeLines.first { it.code == LineCode.FIXED }
        assertEquals(3.0, fixedLine.units!!, 1e-9)
        assertEquals(675.0, fixedLine.rate!!, 1e-9)
        close(600 * 3.23, est.amount(LineCode.FC_SURCHARGE))
    }

    @Test
    fun fuelAdjustmentUsesReferenceMonthUnits() {
        val est = calc.estimate(Connection(loadKw = 2.0), Usage(250), Tier.UNPROTECTED, Adjustments(2.0, 0.0, fpaUnits = 180))
        close(360.0, est.amount(LineCode.FPA))
    }

    @Test
    fun noElectricityDutyWhenSwitchedOff() {
        val est = calc.estimate(Connection(loadKw = 2.0, electricityDuty = false), Usage(228), Tier.UNPROTECTED, Adjustments(1.0, 1.0))
        close(0.0, est.amount(LineCode.ELECTRICITY_DUTY))
        close(0.0, est.amount(LineCode.ED_ON_FPA))
    }
}

class CategoryRulesTest {
    private val res = Tariff.bundled().residential

    @Test
    fun sixMonthsWithinLimitIsProtected() {
        val d = CategoryRules.resolve(res, PrintedStatus.NOT_SURE, listOf(180, 150, 199, 200, 120, 90), 170, 2.0)
        assertEquals(Tier.PROTECTED, d.tier)
        assertEquals(CategoryReason.SIX_MONTHS_WITHIN_LIMIT, d.reason)
    }

    @Test
    fun oneMonthOverLimitMeansSixUnprotectedBills() {
        val d = CategoryRules.resolve(res, PrintedStatus.PROTECTED, listOf(201, 150, 150, 150, 150, 150), 150, 2.0)
        assertEquals(Tier.UNPROTECTED, d.tier)
        assertEquals(CategoryReason.OVER_LIMIT_RECENTLY, d.reason)
        assertEquals(6, d.monthsUntilProtected)
        val older = CategoryRules.resolve(res, PrintedStatus.PROTECTED, listOf(150, 150, 150, 150, 150, 250, 300), 150, 2.0)
        assertEquals(Tier.UNPROTECTED, older.tier)
        assertEquals(1, older.monthsUntilProtected)
        val outOfWindow = CategoryRules.resolve(res, PrintedStatus.PROTECTED, listOf(150, 150, 150, 150, 150, 150, 300), 150, 2.0)
        assertEquals(Tier.PROTECTED, outOfWindow.tier)
    }

    @Test
    fun thisMonthOverLimit() {
        val d = CategoryRules.resolve(res, PrintedStatus.PROTECTED, listOf(100, 100), 201, 1.0)
        assertEquals(Tier.UNPROTECTED, d.tier)
        assertEquals(CategoryReason.OVER_LIMIT_THIS_MONTH, d.reason)
        assertEquals(7, d.monthsUntilProtected)
    }

    @Test
    fun shortHistoryFallsBackToPrintedStatus() {
        assertEquals(Tier.PROTECTED, CategoryRules.resolve(res, PrintedStatus.PROTECTED, listOf(120), 150, 1.0).tier)
        val un = CategoryRules.resolve(res, PrintedStatus.UNPROTECTED, listOf(120, 110), 150, 1.0)
        assertEquals(Tier.UNPROTECTED, un.tier)
        assertEquals(4, un.monthsUntilProtected)
        assertEquals(Tier.UNPROTECTED, CategoryRules.resolve(res, PrintedStatus.NOT_SURE, emptyList(), 150, 1.0).tier)
    }

    @Test
    fun lifelineOnlyWithinLimits() {
        assertEquals(Tier.LIFELINE, CategoryRules.resolve(res, PrintedStatus.LIFELINE, emptyList(), 90, 1.0).tier)
        assertEquals(Tier.PROTECTED, CategoryRules.resolve(res, PrintedStatus.LIFELINE, emptyList(), 120, 1.0).tier)
        assertEquals(Tier.PROTECTED, CategoryRules.resolve(res, PrintedStatus.LIFELINE, emptyList(), 90, 2.0).tier)
    }
}

class ForecastTest {
    private val tariff = Tariff.bundled()
    private val f = Forecaster(tariff)
    private val adj = Adjustments.bundled(tariff)

    @Test
    fun straightLineProjection() {
        assertEquals(300, Projection.project(120, 12.0, 30.0))
        assertEquals(120, Projection.project(120, 0.0, 30.0))
        assertEquals(120, Projection.project(120, 31.0, 30.0))
        assertEquals(0, Projection.project(0, 10.0, 30.0))
    }

    @Test
    fun protectedHomeWarnedBeforeCrossing200() {
        val input = ForecastInput(
            conn = Connection(loadKw = 2.0), printed = PrintedStatus.PROTECTED,
            history = listOf(180, 170, 160, 190, 150, 140), offPeakSoFar = 130, daysElapsed = 18.0, adjustments = adj,
        )
        val fc = f.forecast(input)
        assertEquals(217, fc.projectedUnits)
        assertEquals(Tier.PROTECTED, fc.categoryNow.tier) // the units so far are still protected...
        assertEquals(CategoryReason.OVER_LIMIT_THIS_MONTH, fc.category.reason)
        val jump = fc.alert.jump
        assertNotNull(jump)
        assertEquals(201, jump!!.atUnits)
        assertTrue(jump.losesProtected)
        assertEquals(AlertLevel.WILL_CROSS, fc.alert.level)
        assertEquals(70, fc.alert.unitsLeft)
        assertEquals(70 / 12.0, fc.alert.dailyBudget!!, 0.001)
        // ...but the projected bill is un-protected and costs far more than a 200-unit bill.
        assertEquals(Tier.UNPROTECTED, fc.projectedBill.tier)
        assertTrue(jump.extraCost > 4000)
    }

    @Test
    fun unprotectedSlabJump() {
        val input = ForecastInput(
            conn = Connection(loadKw = 2.0), printed = PrintedStatus.UNPROTECTED,
            history = listOf(320, 280), offPeakSoFar = 240, daysElapsed = 27.0, adjustments = adj,
        )
        val fc = f.forecast(input)
        assertEquals(267, fc.projectedUnits)
        assertEquals(301, fc.alert.jump!!.atUnits)
        assertEquals(AlertLevel.NONE, fc.alert.level)
        val near = f.forecast(input.copy(offPeakSoFar = 265))
        assertEquals(295, near.projectedUnits)
        assertEquals(AlertLevel.NEAR, near.alert.level)
    }

    @Test
    fun lifelineJumpAt51() {
        val input = ForecastInput(
            conn = Connection(loadKw = 1.0), printed = PrintedStatus.LIFELINE,
            history = listOf(40, 45), offPeakSoFar = 30, daysElapsed = 15.0, adjustments = adj,
        )
        val fc = f.forecast(input)
        assertEquals(60, fc.projectedUnits)
        assertEquals(51, fc.alert.jump!!.atUnits)
        assertEquals(AlertLevel.WILL_CROSS, fc.alert.level)
    }

    @Test
    fun timeOfUseHasNoSlabJumps() {
        val input = ForecastInput(
            conn = Connection(loadKw = 6.0, timeOfUse = true, filer = true), printed = PrintedStatus.UNPROTECTED,
            history = emptyList(), offPeakSoFar = 300, peakSoFar = 60, daysElapsed = 15.0, adjustments = adj,
        )
        val fc = f.forecast(input)
        assertEquals(720, fc.projectedUnits)
        assertEquals(120, fc.projectedBill.amount(LineCode.ENERGY_PEAK).div(46.85).let { Math.round(it).toInt() })
        assertNull(fc.alert.jump)
    }
}

class TariffFileTest {
    private val raw = Tariff::class.java.getResourceAsStream(Tariff.RESOURCE)!!.bufferedReader().readText()
    private val tariff = Tariff.parse(raw)

    @Test
    fun schedulesLoad() {
        assertEquals(12, tariff.companies.size)
        assertEquals(8, tariff.residential.unprotectedSlabs.size)
        assertEquals(2, tariff.residential.protectedSlabs.size)
        assertEquals(47.20, tariff.residential.unprotectedSlabs.last().rate, 1e-9)
        assertNull(tariff.residential.unprotectedSlabs.last().upTo)
        assertEquals(0.18, tariff.taxes.gst, 1e-9)
        assertEquals(2.3673, tariff.fpa.perUnit, 1e-9)
        assertEquals(0.5194, tariff.qta.perUnit, 1e-9)
    }

    @Test
    fun everyRateNamesAKnownSource() {
        val ids = tariff.sources.map { it.id }.toSet()
        val refs = Regex("\"source\"\\s*:\\s*\"([^\"]+)\"").findAll(raw).map { it.groupValues[1] }.toList()
        assertTrue(refs.size >= 10)
        for (r in refs) assertTrue("Unknown source $r", r in ids)
        for (u in tariff.upcoming) assertTrue("Unknown source $u", u in ids)
        for (s in tariff.sources) {
            assertTrue(s.url.startsWith("https://"))
            assertTrue(Regex("\\d{4}-\\d{2}-\\d{2}").matches(s.date))
        }
    }

    @Test
    fun slabsAscend() {
        for (list in listOf(tariff.residential.unprotectedSlabs, tariff.residential.protectedSlabs, tariff.residential.lifelineSlabs)) {
            val ups = list.mapNotNull { it.upTo }
            assertEquals(ups.sorted(), ups)
            val rates = list.map { it.rate }
            assertEquals(rates.sorted(), rates)
        }
        assertFalse(tariff.companies.map { it.code }.toSet().size != tariff.companies.size)
    }
}
