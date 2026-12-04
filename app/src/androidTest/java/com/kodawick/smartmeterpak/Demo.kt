package com.kodawick.smartmeterpak

import com.kodawick.smartmeterpak.core.BillCalculator
import com.kodawick.smartmeterpak.core.Tier
import com.kodawick.smartmeterpak.core.Usage
import com.kodawick.smartmeterpak.data.BillEntity
import com.kodawick.smartmeterpak.data.MeterEntity
import com.kodawick.smartmeterpak.data.ReadingEntity
import java.time.LocalDate
import java.time.YearMonth

/** Demo data used by the on-device tests and the store screenshots. */
object Demo {
    data class Ids(val home: Long, val shop: Long, val upper: Long, val homeBill: Long, val gas: Long = 0, val gasBill: Long = 0)

    suspend fun seed(app: SmartMeterApp, urdu: Boolean = false): Ids {
        app.db.clearAllTables()
        app.prefs.userName = if (urdu) "احمد" else "Ahmed"
        val repo = app.repo
        val today = LocalDate.now()

        val homeStart = today.minusDays(18)
        val home = repo.addMeter(
            MeterEntity(name = if (urdu) "گھر" else "Home", company = "LESCO", type = "HOME", loadKw = 2.0, printedStatus = "PROTECTED", referenceNo = "04111112222222", budgetUnits = 190),
            billReading = 24_310, billPeakReading = null, billDay = homeStart,
            pastUnits = past(homeStart, listOf(182, 175, 160, 190, 168, 150)),
        )
        repo.addReading(ReadingEntity(meterId = home, epochDay = today.minusDays(12).toEpochDay(), value = 24_360))
        repo.addReading(ReadingEntity(meterId = home, epochDay = today.minusDays(6).toEpochDay(), value = 24_402))
        repo.addReading(ReadingEntity(meterId = home, epochDay = today.toEpochDay(), value = 24_440, note = if (urdu) "شام" else "Evening"))

        val shopStart = today.minusDays(15)
        val shop = repo.addMeter(
            MeterEntity(name = if (urdu) "دکان" else "Shop", company = "MEPCO", type = "SHOP", loadKw = 3.0),
            billReading = 8_120, billPeakReading = null, billDay = shopStart,
            pastUnits = past(shopStart, listOf(290, 310, 275, 260, 240, 255)),
        )
        repo.addReading(ReadingEntity(meterId = shop, epochDay = today.toEpochDay(), value = 8_270))

        val upperStart = today.minusDays(20)
        val upper = repo.addMeter(
            MeterEntity(name = if (urdu) "اوپر والا پورشن" else "Upper portion", company = "IESCO", type = "HOME", loadKw = 1.0, printedStatus = "UNPROTECTED"),
            billReading = 5_500, billPeakReading = null, billDay = upperStart,
            pastUnits = past(upperStart, listOf(240, 262, 231, 205, 188, 214)),
        )
        repo.addReading(ReadingEntity(meterId = upper, epochDay = today.toEpochDay(), value = 5_660))

        // Saved bills: the latest one as read from the official page, older ones from the bill's history box.
        // Amounts are the app's own estimate for those units plus a few rupees, so the demo looks like real bills.
        val calc = BillCalculator(app.tariff)
        val adj = app.prefs.adjustments(app.tariff)
        suspend fun amount(id: Long, units: Int, tier: Tier): Double {
            val conn = app.repo.state(id)!!.connection
            return Math.round(calc.estimate(conn, Usage(units), tier, adj).exactTotal).toDouble()
        }
        val homeUnits = listOf(182, 175, 160, 190, 168, 150)
        val homeAmounts = ArrayList<Double>()
        for (u in homeUnits) homeAmounts += amount(home, u, Tier.PROTECTED)
        var homeBill = 0L
        val hm = YearMonth.from(homeStart)
        for (i in homeAmounts.indices) {
            val id = repo.saveBill(
                BillEntity(
                    meterId = home, billMonth = hm.minusMonths(i.toLong()).toString(), units = homeUnits[i], amount = homeAmounts[i],
                    payableAfterDue = if (i == 0) Math.round(homeAmounts[0] * 1.1).toDouble() else null,
                    dueDay = if (i == 0) today.plusDays(4).toEpochDay() else null,
                    readingDay = if (i == 0) homeStart.toEpochDay() else null,
                    previousReading = if (i == 0) 24_128L else null, presentReading = if (i == 0) 24_310L else null,
                    currentBill = if (i == 0) homeAmounts[0] else null, arrears = if (i == 0) 0.0 else null,
                    source = if (i == 0) "PITC" else "HISTORY",
                    paidAmount = if (i == 0) null else homeAmounts[i],
                ),
            )
            if (i == 0) homeBill = id
        }
        val sm = YearMonth.from(shopStart)
        listOf(290, 310, 275, 260).forEachIndexed { i, u ->
            val a = amount(shop, u, Tier.UNPROTECTED)
            repo.saveBill(BillEntity(meterId = shop, billMonth = sm.minusMonths(i.toLong()).toString(), units = u, amount = a, source = "MANUAL", paidAmount = a))
        }
        val um = YearMonth.from(upperStart)
        listOf(240, 262, 231).forEachIndexed { i, u ->
            val a = amount(upper, u, Tier.UNPROTECTED)
            repo.saveBill(BillEntity(meterId = upper, billMonth = um.minusMonths(i.toLong()).toString(), units = u, amount = a, source = "MANUAL", paidAmount = a))
        }
        // A gas connection: protected by last winter's average, heading for the 90 m3 limit this month.
        val gasStart = today.minusDays(14)
        val gas = repo.addMeter(
            MeterEntity(name = if (urdu) "گیس" else "Gas", company = "SNGPL", utility = "GAS", printedStatus = "PROTECTED", referenceNo = "12345678901", gcv = 950.0, sortOrder = 3),
            billReading = 3_412, billPeakReading = null, billDay = gasStart,
            pastUnits = mapOf(
                YearMonth.from(gasStart) to 48,
                YearMonth.from(gasStart).minusMonths(1) to 31,
                YearMonth.from(gasStart).minusMonths(2) to 22,
            ),
        )
        for ((ym, u) in listOf("2025-11" to 70, "2025-12" to 96, "2026-01" to 104, "2026-02" to 82)) repo.setMonth(gas, YearMonth.parse(ym), u)
        repo.addReading(ReadingEntity(meterId = gas, epochDay = today.minusDays(7).toEpochDay(), value = 3_436))
        repo.addReading(ReadingEntity(meterId = gas, epochDay = today.toEpochDay(), value = 3_454))
        val gm = YearMonth.from(gasStart)
        var gasBill = 0L
        listOf(48, 31, 22).forEachIndexed { i, u ->
            val a = amount(gas, u, Tier.GAS_PROTECTED)
            val id = repo.saveBill(
                BillEntity(
                    meterId = gas, billMonth = gm.minusMonths(i.toLong()).toString(), units = u, amount = a,
                    payableAfterDue = if (i == 0) Math.round(a * 1.1).toDouble() else null,
                    dueDay = if (i == 0) today.plusDays(6).toEpochDay() else null,
                    source = if (i == 0) "PITC" else "MANUAL", paidAmount = if (i == 0) null else a,
                ),
            )
            if (i == 0) gasBill = id
        }
        return Ids(home, shop, upper, homeBill, gas, gasBill)
    }

    private fun past(start: LocalDate, units: List<Int>): Map<YearMonth, Int> {
        val m = YearMonth.from(start)
        return units.mapIndexed { i, u -> m.minusMonths(i.toLong()) to u }.toMap()
    }
}
