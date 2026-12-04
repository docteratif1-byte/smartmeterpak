package com.kodawick.smartmeterpak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class GasTest {
    private val tariff = Tariff.bundled()
    private val calc = BillCalculator(tariff)
    private val gas = Connection(utility = Utility.GAS, gcv = 950.0)
    private val adj = Adjustments(0.0, 0.0)
    private fun mm(m3: Double) = m3 / 100 * 950 / 281.7358

    private fun bill(m3: Int, protectedConsumer: Boolean) =
        calc.estimate(gas, Usage(m3), if (protectedConsumer) Tier.GAS_PROTECTED else Tier.GAS_NON_PROTECTED, adj)

    @Test
    fun tariffLoads() {
        val g = tariff.gas!!
        assertEquals(4, g.protectedSlabs.size)
        assertEquals(8, g.nonProtectedSlabs.size)
        assertNull(g.nonProtectedSlabs.last().upToHm3)
        assertEquals(4200.0, g.nonProtectedSlabs.last().rate, 1e-9)
        assertEquals(listOf("SNGPL", "SSGC"), tariff.gasCompanies.map { it.code })
        assertTrue(tariff.isGas("SNGPL"))
        assertFalse(tariff.isGas("LESCO"))
        assertEquals(Utility.GAS, tariff.company("SSGC").utility)
        assertEquals(90, g.protectedMaxM3)
    }

    @Test
    fun protectedWithPrecedingSlab() {
        // 50 m3 = 0.5 hm3: first 0.25 hm3 at Rs 200, the rest at Rs 250 per MMBTU.
        val b = bill(50, true)
        assertEquals(Tier.GAS_PROTECTED, b.tier)
        val gasCharge = mm(25.0) * 200 + mm(25.0) * 250
        assertEquals(gasCharge, b.amount(LineCode.GAS), 1e-6)
        assertEquals(600.0, b.amount(LineCode.GAS_FIXED), 1e-9)
        assertEquals(40.0, b.amount(LineCode.METER_RENT), 1e-9)
        assertEquals((gasCharge + 640) * 1.18, b.exactTotal, 1e-6)
        assertEquals(25, b.slabLower)
        assertEquals(50, b.slab!!.upTo)
    }

    @Test
    fun nonProtectedBandsAndFixedCharge() {
        // 150 m3: first 1.0 hm3 at Rs 1,250, the rest at Rs 1,450; fixed Rs 1,500.
        val b = bill(150, false)
        val gasCharge = mm(100.0) * 1250 + mm(50.0) * 1450
        assertEquals(gasCharge, b.amount(LineCode.GAS), 1e-6)
        assertEquals(1500.0, b.amount(LineCode.GAS_FIXED), 1e-9)
        // One more m3 doubles the fixed charge.
        assertEquals(3000.0, bill(151, false).amount(LineCode.GAS_FIXED), 1e-9)
        assertTrue(bill(151, false).exactTotal - b.exactTotal > 1500)
        // First slab: no preceding slab to share.
        assertEquals(mm(20.0) * 500, bill(20, false).amount(LineCode.GAS), 1e-6)
    }

    @Test
    fun aboveFourHm3IsAllAtTopRate() {
        val b = bill(450, false)
        assertEquals(1, b.energyLines.size)
        assertEquals(mm(450.0) * 4200, b.amount(LineCode.GAS), 1e-6)
        assertEquals(3000.0, b.amount(LineCode.GAS_FIXED), 1e-9)
        // 400 m3 still gets the preceding slab.
        assertEquals(mm(300.0) * 3300 + mm(100.0) * 3800, bill(400, false).amount(LineCode.GAS), 1e-6)
    }

    @Test
    fun protectedConsumerOverLimitPaysNonProtected() {
        val ok = bill(90, true)
        val over = bill(91, true)
        assertEquals(Tier.GAS_PROTECTED, ok.tier)
        assertEquals(Tier.GAS_NON_PROTECTED, over.tier)
        assertEquals(1500.0, over.amount(LineCode.GAS_FIXED), 1e-9)
        assertTrue(over.exactTotal > ok.exactTotal * 2)
        // Nothing used: fixed charge, meter rent and GST only.
        assertEquals(640 * 1.18, bill(0, true).exactTotal, 1e-9)
    }

    @Test
    fun winterRule() {
        val nov25 = listOf(YearMonth.of(2025, 11), YearMonth.of(2025, 12), YearMonth.of(2026, 1), YearMonth.of(2026, 2))
        assertEquals(nov25, GasRules.winterFor(YearMonth.of(2026, 11)))
        assertEquals(nov25, GasRules.winterFor(YearMonth.of(2026, 3)))
        assertEquals(GasRules.winterFor(YearMonth.of(2026, 2)), GasRules.winterFor(YearMonth.of(2025, 12)))
        assertEquals(YearMonth.of(2027, 2), GasRules.winterFor(YearMonth.of(2027, 3)).last())
        val g = tariff.gas!!
        val months = mapOf(YearMonth.of(2025, 12) to 110, YearMonth.of(2026, 1) to 70, YearMonth.of(2026, 7) to 20)
        assertEquals(true, GasRules.isProtected(g, months, YearMonth.of(2026, 11))) // (110 + 70) / 2 = 90
        assertEquals(false, GasRules.isProtected(g, months + (YearMonth.of(2026, 2) to 130), YearMonth.of(2026, 11)))
        assertNull(GasRules.isProtected(g, mapOf(YearMonth.of(2026, 1) to 50), YearMonth.of(2026, 11)))
        assertTrue(GasRules.isWinter(YearMonth.of(2026, 12)))
        assertFalse(GasRules.isWinter(YearMonth.of(2026, 3)))
    }

    @Test
    fun forecastWarnsBeforeLosingProtectedRates() {
        val input = ForecastInput(
            conn = gas, printed = PrintedStatus.NOT_SURE, history = emptyList(),
            offPeakSoFar = 60, daysElapsed = 20.0, cycleDays = 30.0, adjustments = adj, gasProtected = true,
        )
        val f = Forecaster(tariff).forecast(input)
        assertEquals(90, f.projectedUnits)
        assertEquals(Tier.GAS_PROTECTED, f.category.tier)
        // First step: crossing 0.6 hm3 moves the 0.5-0.6 part to the next rate (one preceding slab).
        val first = Forecaster(tariff).nextJump(input, 60)!!
        assertEquals(61, first.atUnits)
        assertFalse(first.losesGasProtected)
        // The alert picks the big one this month comes near: above 90 m3 it is billed at non-protected rates.
        val jump = f.alert.jump
        assertNotNull(jump)
        assertEquals(91, jump!!.atUnits)
        assertTrue(jump.losesGasProtected)
        assertTrue(jump.extraCost > 1000)
        assertEquals(AlertLevel.NEAR, f.alert.level)
        // Unknown winter and the bill says non-protected.
        val f2 = Forecaster(tariff).forecast(input.copy(gasProtected = null, printed = PrintedStatus.UNPROTECTED))
        assertEquals(Tier.GAS_NON_PROTECTED, f2.category.tier)
        assertEquals(CategoryReason.FROM_BILL, f2.category.reason)
    }

    @Test
    fun readsSngplPage() {
        val cells = listOf(
            "SUI NORTHERN GAS PIPELINES LIMITED", "Account ID", "12345678901", "Name:", "MUHAMMAD ALI", "Address",
            "Billing Month", "NOV-26", "Issue Date", "16-NOV-26", "Due Date", "24-NOV-26",
            "Gas Consumed (HM3)", "0.50", "GCV", "950", "MMBTU", "1.686", "Gas Charges", "379.34", "Meter Rent", "40.00",
            "GST", "183.48", "Arrears", "0", "Payable within due date(Rs.)", "1,203", "Amount after due date(Rs.)", "1,323",
            "Protected",
        )
        val text = cells.joinToString("\n")
        assertTrue(GasBill.looksLikeBill(text))
        val b = GasBill.parse(cells, text)
        assertEquals("12345678901", b.referenceNo)
        assertEquals("MUHAMMAD ALI", b.consumerName)
        assertEquals(YearMonth.of(2026, 11), b.billMonth)
        assertEquals(LocalDate.of(2026, 11, 24), b.dueDate)
        assertEquals(LocalDate.of(2026, 11, 16), b.issueDate)
        assertEquals(50, b.units)
        assertEquals(950.0, b.gcv!!, 1e-9)
        assertEquals(1203.0, b.payableWithinDueDate!!, 1e-9)
        assertEquals(1323.0, b.payableAfterDueDate!!, 1e-9)
        assertEquals(183.48, b.taxes!!, 1e-9)
        assertEquals("PROTECTED", b.tariff)
        assertTrue(b.isUsable)
    }

    @Test
    fun readsSsgcPage() {
        val cells = listOf(
            "Name", "ABDUL KARIM", "Customer Number", "1234567890", "Billing Month", "Nov 2026", "Due Date", "24/11/2026",
            "Amount Payable Within Due Date", "Rs. 2,345", "Late Payment Surcharge", "235", "Payable After Due Date", "2,580",
            "Non-Protected",
        )
        val b = GasBill.parse(cells, cells.joinToString("\n"))
        assertEquals("1234567890", b.referenceNo)
        assertEquals("ABDUL KARIM", b.consumerName)
        assertEquals(YearMonth.of(2026, 11), b.billMonth)
        assertEquals(LocalDate.of(2026, 11, 24), b.dueDate)
        assertEquals(2345.0, b.payableWithinDueDate!!, 1e-9)
        assertEquals(235.0, b.lateSurcharge!!, 1e-9)
        assertEquals(2580.0, b.payableAfterDueDate!!, 1e-9)
        assertEquals("NON-PROTECTED", b.tariff)
        assertNull(b.units)
        // The search form is not a bill.
        assertFalse(GasBill.looksLikeBill("View Bill Enter your customer number Submit"))
    }

    @Test
    fun pageAddresses() {
        assertEquals(GasBill.SNGPL_FORM, GasBill.pageUrl("SNGPL", "12345678901"))
        assertTrue(GasBill.captchaRejected("Invalid Captcha"))
        assertTrue(GasBill.captchaRejected("The captcha is incorrect"))
        assertTrue(!GasBill.captchaRejected("Payable within due date 3,530"))
        assertEquals("https://viewbill.ssgc.com.pk/web/", GasBill.pageUrl("SSGC", "1"))
        assertNull(GasBill.pageUrl("LESCO", "1"))
    }
}
