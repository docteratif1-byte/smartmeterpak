package com.kodawick.smartmeterpak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class PitcBillTest {

    /** Structured parts as the page script collects them from the modern PITC bill layout. */
    @Test
    fun structuredPage() {
        val page = PitcPage(
            pairs = listOf(
                "CONSUMER ID" to "1234567", "TARIFF" to "A-1a(01)", "SAN LOAD" to "2", "BILL MONTH" to "NOV 26",
                "PREVIOUS READING" to "24,080", "PRESENT READING" to "24,262", "UNITS CONSUMED" to "182", "DUE DATE" to "24 NOV 26",
            ),
            charges = listOf(
                "Total Electricity Charges" to "4,102", "Net Electricity Charges" to "4,000", "Taxes" to "812",
                "Current Bill" to "4,914", "Arrears" to "0", "Total FPA" to "431", "Grand Total" to "5,345",
            ),
            dates = listOf("READING DATE" to "12 NOV 26", "ISSUE DATE" to "14 NOV 26"),
            payable = "Rs 5,345",
            lateSurcharge = "535",
            afterDueDate = "5,880",
            nameAddress = "MUHAMMAD ALI ,  HOUSE 12 STREET 4, LAHORE",
            history = listOf(listOf("OCT26", "PAID", "170", "4800", "4800"), listOf("SEP 26", "PAID", "165", "4,650", "4,650"), listOf("bad", "x")),
            text = "LESCO BILL\nREFERENCE NO\n04 11111 2222222 U\nGRAND TOTAL\n5345",
        )
        val b = PitcBill.parse(page)
        assertEquals("04111112222222", b.referenceNo)
        assertEquals("1234567", b.customerId)
        assertEquals(YearMonth.of(2026, 11), b.billMonth)
        assertEquals(LocalDate.of(2026, 11, 24), b.dueDate)
        assertEquals(LocalDate.of(2026, 11, 12), b.readingDate)
        assertEquals(LocalDate.of(2026, 11, 14), b.issueDate)
        assertEquals(24080L, b.previousReading)
        assertEquals(24262L, b.presentReading)
        assertEquals(182, b.units)
        assertEquals(2.0, b.sanctionedLoadKw!!, 1e-9)
        assertEquals(4102.0, b.electricityCharges!!, 1e-9)
        assertEquals(4914.0, b.currentBill!!, 1e-9)
        assertEquals(431.0, b.fpa!!, 1e-9)
        assertEquals(5345.0, b.payableWithinDueDate!!, 1e-9)
        assertEquals(535.0, b.lateSurcharge!!, 1e-9)
        assertEquals(5880.0, b.payableAfterDueDate!!, 1e-9)
        assertEquals("MUHAMMAD ALI", b.consumerName)
        assertEquals("HOUSE 12 STREET 4, LAHORE", b.address)
        assertEquals(2, b.history.size)
        assertEquals(YearMonth.of(2026, 10), b.history[0].month)
        assertEquals(4650.0, b.history[1].bill!!, 1e-9)
        assertTrue(b.isUsable)
    }

    /** Older layouts: only the visible text is reliable. */
    @Test
    fun textOnlyPage() {
        val text = """
            MEPCO BILL
            REFERENCE NO
            15 15111 1234567
            BILL MONTH
            بل کا مہینہ
            OCT 26
            DUE DATE
            27-OCT-26
            UNITS CONSUMED
            233
            PAYABLE WITHIN DUE DATE
            11,029
            PAYABLE AFTER DUE DATE
            12,131
            GRAND TOTAL
        """.trimIndent()
        assertTrue(PitcBill.looksLikeBill(text))
        val b = PitcBill.parse(PitcPage(text = text))
        assertEquals("15151111234567", b.referenceNo)
        assertEquals(YearMonth.of(2026, 10), b.billMonth)
        assertEquals(LocalDate.of(2026, 10, 27), b.dueDate)
        assertEquals(233, b.units)
        assertEquals(11029.0, b.payableWithinDueDate!!, 1e-9)
        assertEquals(12131.0, b.payableAfterDueDate!!, 1e-9)
    }

    @Test
    fun searchFormIsNotABill() {
        assertFalse(PitcBill.looksLikeBill("LESCO BILL\nSearch Your Electricity Bill\nReference No\nCustomer ID"))
        val b = PitcBill.parse(PitcPage(text = "Search Your Electricity Bill\nReference No"))
        assertFalse(b.isUsable)
        assertNull(b.billMonth)
    }

    @Test
    fun companyPages() {
        assertEquals("lescobill", PitcBill.pagePath("LESCO"))
        assertEquals("tescobill", PitcBill.pagePath("tesco"))
        assertNull(PitcBill.pagePath("KE"))
    }
}

class IndustryAndLateSurchargeTest {
    private val tariff = Tariff.bundled()
    private val calc = BillCalculator(tariff)
    private val zero = Adjustments(0.0, 0.0)

    @Test
    fun industrialTiersByLoad() {
        val b1 = calc.estimate(Connection(ConsumerType.INDUSTRY, loadKw = 20.0, salesTaxRegistered = true, filer = true), Usage(1000), Tier.UNPROTECTED, zero)
        assertEquals(Tier.IND_B1, b1.tier)
        assertEquals(26230.0, b1.amount(LineCode.ENERGY), 0.01)
        assertEquals(1000.0, b1.amount(LineCode.FIXED), 0.01)
        val b2 = calc.estimate(Connection(ConsumerType.INDUSTRY, loadKw = 100.0, salesTaxRegistered = true, filer = true), Usage(10000), Tier.UNPROTECTED, zero)
        assertEquals(Tier.IND_B2, b2.tier)
        assertEquals(261600.0, b2.amount(LineCode.ENERGY), 0.01)
        assertEquals(1250 * 25.0, b2.amount(LineCode.FIXED), 0.01)
        val b3 = calc.estimate(Connection(ConsumerType.INDUSTRY, loadKw = 800.0, timeOfUse = true, salesTaxRegistered = true, filer = true), Usage(offPeak = 80000, peak = 20000), Tier.UNPROTECTED, zero)
        assertEquals(Tier.IND_B3_TOU, b3.tier)
        assertEquals(20000 * 35.68, b3.amount(LineCode.ENERGY_PEAK), 0.01)
        assertEquals(80000 * 23.67, b3.amount(LineCode.ENERGY_OFF_PEAK), 0.01)
        val b1tou = calc.estimate(Connection(ConsumerType.INDUSTRY, loadKw = 15.0, timeOfUse = true, salesTaxRegistered = true, filer = true), Usage(offPeak = 400, peak = 100), Tier.UNPROTECTED, zero)
        assertEquals(Tier.IND_B1_TOU, b1tou.tier)
        assertEquals(1000.0, b1tou.amount(LineCode.FIXED), 0.01)
    }

    @Test
    fun lateSurchargeSteps() {
        val est = calc.estimate(Connection(loadKw = 2.0), Usage(228), Tier.UNPROTECTED, Adjustments(0.6993, 0.3504))
        assertEquals(est.exactTotal, est.afterDueDate(tariff.lateSurcharge, 0), 1e-9)
        assertEquals(est.exactTotal * 1.05, est.afterDueDate(tariff.lateSurcharge, 2), 1e-6)
        assertEquals(est.exactTotal * 1.10, est.afterDueDate(tariff.lateSurcharge), 1e-6)
    }
}
