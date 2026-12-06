package com.kodawick.smartmeterpak.core

import java.time.YearMonth
import kotlin.math.roundToInt

enum class Utility { ELECTRICITY, GAS }

/** One domestic gas slab: up to [upToHm3] hm³ a month (null = no upper limit), [rate] in Rs per MMBTU. */
data class GasSlab(val upToHm3: Double?, val rate: Double)

/**
 * OGRA domestic gas tariff (same for SNGPL and SSGC).
 * Meter volume is in m³; slabs are in hm³ (100 m³); the price is per MMBTU, which the company works out
 * from the volume and the gas's calorific value: MMBTU = hm³ × GCV ÷ [mmbtuDivisor].
 */
data class GasTariff(
    val source: String,
    val effective: String,
    val mmbtuDivisor: Double,
    /** Protected when last winter's (Nov–Feb) monthly average is at or below this. */
    val protectedWinterMaxHm3: Double,
    val protectedSlabs: List<GasSlab>,
    val nonProtectedSlabs: List<GasSlab>,
    /** Above this, the whole month is billed at the top rate (no preceding-slab benefit). */
    val noPrecedingAboveHm3: Double,
    val fixedProtected: Double,
    val fixedNonProtected: Double,
    val fixedNonProtectedHigh: Double,
    val fixedHighAboveHm3: Double,
    val meterRent: Double,
    val gst: Double,
    val lateSurcharge: Double,
    val defaultGcv: Double,
) {
    fun mmbtu(m3: Double, gcv: Double): Double = m3 / 100.0 * gcv / mmbtuDivisor

    /** Highest monthly use (m³) that can still be billed at protected rates. */
    val protectedMaxM3: Int get() = ((protectedSlabs.last().upToHm3 ?: protectedWinterMaxHm3) * 100).roundToInt()
}

/** Domestic gas bill: slab rate with the benefit of one preceding slab, fixed charge, meter rent and GST. */
class GasCalculator(private val tariff: Tariff) {
    private val g: GasTariff = tariff.gas ?: error("tariff file has no gas section")

    fun gcvFor(conn: Connection, companyGcv: Double = 0.0): Double =
        conn.gcv.takeIf { it > 0 } ?: companyGcv.takeIf { it > 0 } ?: g.defaultGcv

    /**
     * @param m3 gas used this month in m³.
     * @param protectedConsumer protected by last winter's average; a month above 0.9 hm³ is still billed non-protected.
     */
    fun estimate(conn: Connection, m3: Int, protectedConsumer: Boolean): BillEstimate {
        val used = m3.coerceAtLeast(0)
        val hm3 = used / 100.0
        val gcv = gcvFor(conn)
        val isProtected = protectedConsumer && hm3 <= (g.protectedSlabs.last().upToHm3 ?: g.protectedWinterMaxHm3) + 1e-9
        val slabs = if (isProtected) g.protectedSlabs else g.nonProtectedSlabs
        var i = slabs.indexOfFirst { it.upToHm3 == null || hm3 <= it.upToHm3 + 1e-9 }
        if (i < 0) i = slabs.lastIndex

        val energy = ArrayList<BillLine>()
        val totalMm = g.mmbtu(used.toDouble(), gcv)
        if (used > 0) {
            val topNoBenefit = slabs[i].upToHm3 == null && hm3 > g.noPrecedingAboveHm3
            if (i == 0 || topNoBenefit) {
                energy += BillLine(LineCode.GAS, totalMm * slabs[i].rate, totalMm, slabs[i].rate)
            } else {
                // One preceding slab: the part up to the previous slab's limit is billed at that slab's rate.
                val lowMm = g.mmbtu((slabs[i - 1].upToHm3 ?: 0.0) * 100, gcv)
                val highMm = totalMm - lowMm
                energy += BillLine(LineCode.GAS, lowMm * slabs[i - 1].rate, lowMm, slabs[i - 1].rate)
                energy += BillLine(LineCode.GAS, highMm * slabs[i].rate, highMm, slabs[i].rate)
            }
        }
        val fixed = when {
            isProtected -> g.fixedProtected
            hm3 <= g.fixedHighAboveHm3 + 1e-9 -> g.fixedNonProtected
            else -> g.fixedNonProtectedHigh
        }
        val charges = listOf(BillLine(LineCode.GAS_FIXED, fixed), BillLine(LineCode.METER_RENT, g.meterRent))
        val subtotal = energy.sumOf { it.amount } + charges.sumOf { it.amount }
        val gst = subtotal * g.gst
        val taxes = listOf(BillLine(LineCode.GST, gst, rate = g.gst))
        val upper = slabs[i].upToHm3?.let { (it * 100).roundToInt() }
        val lower = if (i == 0) 0 else ((slabs[i - 1].upToHm3 ?: 0.0) * 100).roundToInt()
        return BillEstimate(
            tier = if (isProtected) Tier.GAS_PROTECTED else Tier.GAS_NON_PROTECTED,
            units = used,
            slab = Slab(upper, slabs[i].rate, 0.0),
            slabLower = lower,
            energyLines = energy,
            chargeLines = charges,
            taxLines = taxes,
            electricityCharges = subtotal,
            governmentCharges = gst,
            exactTotal = subtotal + gst,
        )
    }

    /** Payable after the due date, with the gas companies' late payment surcharge. */
    fun afterDueDate(est: BillEstimate): Double = est.exactTotal * (1 + g.lateSurcharge)
}

/** Protected status for gas: the average of the last complete winter (Nov–Feb). */
object GasRules {
    /** The winter months whose average sets the status for a bill in [month]. */
    fun winterFor(month: YearMonth): List<YearMonth> {
        val febYear = if (month.monthValue >= 3) month.year else month.year - 1
        return listOf(YearMonth.of(febYear - 1, 11), YearMonth.of(febYear - 1, 12), YearMonth.of(febYear, 1), YearMonth.of(febYear, 2))
    }

    /**
     * @param monthsM3 recorded months (m³ used).
     * @return true/false from at least two recorded winter months, or null when there are not enough.
     */
    fun isProtected(g: GasTariff, monthsM3: Map<YearMonth, Int>, current: YearMonth): Boolean? {
        val known = winterFor(current).mapNotNull { monthsM3[it] }
        if (known.size < 2) return null
        return known.average() / 100.0 <= g.protectedWinterMaxHm3 + 1e-9
    }

    /** True for bills in November to February, when this winter's use sets next year's status. */
    fun isWinter(month: YearMonth): Boolean = month.monthValue >= 11 || month.monthValue <= 2
}

/** Reads a gas bill from the official SNGPL or SSGC page, using the page's text in reading order. */
object GasBill {
    /** SNGPL shows the bill straight from this address; SSGC asks the user to tick a "not a robot" box first. */
    fun pageUrl(company: String, number: String): String? = when (company) {
        // SNGPL's bill form (consumer number + picture captcha). Since Dec 2026 its direct bill link answers
        // "Invalid Captcha", so the user types the captcha letters on SNGPL's own page and submits.
        "SNGPL" -> SNGPL_FORM
        "SSGC" -> "https://viewbill.ssgc.com.pk/web/"
        else -> null
    }

    const val SNGPL_FORM = "https://www.sngpl.com.pk/login.jsp?mdids=85"

    /** The page says the captcha letters were wrong. */
    fun captchaRejected(text: String): Boolean = Regex("invalid\\s*captcha|captcha\\s*(is\\s*)?(invalid|incorrect|wrong)", RegexOption.IGNORE_CASE).containsMatchIn(text)

    fun looksLikeBill(text: String): Boolean {
        val t = text.lowercase()
        return Regex("due\\s*date").containsMatchIn(t) && Regex("payable|amount").containsMatchIn(t) &&
            Regex("account|consumer|customer|billing\\s*month").containsMatchIn(t)
    }

    private val R = RegexOption.IGNORE_CASE

    private fun valueAfter(cells: List<String>, label: Regex, parse: (String) -> Any?): Any? {
        for ((i, c) in cells.withIndex()) {
            if (!label.containsMatchIn(c)) continue
            // Value in the same cell after a colon: "Due Date: 24-Nov-2026".
            val after = c.substringAfter(':', "").trim()
            if (after.isNotEmpty()) parse(after)?.let { return it }
            for (j in i + 1..minOf(i + 5, cells.lastIndex)) {
                val v = cells[j].trim()
                if (v.isEmpty() || v == ":") continue
                parse(v)?.let { return it }
            }
        }
        return null
    }

    private fun num(s: String): Double? = if (Regex("\\d").containsMatchIn(s) && !Regex("[A-Za-z]{4,}").containsMatchIn(s.replace("Rs", ""))) PitcBill.number(s) else null

    /** Up to [count] values after the label, skipping cells that do not parse (Urdu labels and the like). */
    private fun <T> valuesAfter(cells: List<String>, label: Regex, count: Int, parse: (String) -> T?): List<T> {
        val i = cells.indexOfFirst { label.matches(it.trim()) }
        if (i < 0) return emptyList()
        val out = mutableListOf<T>()
        for (j in i + 1..minOf(i + 8, cells.lastIndex)) {
            parse(cells[j])?.let { out += it }
            if (out.size == count) break
        }
        return out
    }

    /**
     * The payment history box: rows of month, HM3, current bill, amount due, payment
     * ("Sep 2026", "0.624", "1,603.71", "1,610", "0"). HM3 is hundreds of cubic metres.
     */
    private fun historyRows(c: List<String>, billMonth: YearMonth?): List<HistoryMonth> {
        val out = LinkedHashMap<YearMonth, HistoryMonth>()
        for (i in c.indices) {
            val m = c[i].takeIf { Regex("^[A-Za-z]{3,9}[\\s-]+\\d{2,4}$").matches(it) }?.let { PitcBill.month(it) } ?: continue
            if (m == billMonth || i + 1 > c.lastIndex) continue
            val hm3 = c[i + 1].takeIf { Regex("^\\d{1,2}\\.\\d{1,4}$").matches(it) }?.toDoubleOrNull() ?: continue
            if (hm3 > 20) continue
            val bill = c.getOrNull(i + 2)?.let(::num)
            val payment = c.getOrNull(i + 4)?.let(::num)
            out.putIfAbsent(m, HistoryMonth(m, (hm3 * 100).roundToInt(), bill, payment))
        }
        return out.values.toList()
    }

    fun parse(cells: List<String>, text: String): FetchedBill {
        val c = cells.map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
        val account = valueAfter(c, Regex("account\\s*id|consumer\\s*(no|number|#|id)|customer\\s*(no|number|id)", R)) { s ->
            PitcBill.digits(s)?.takeIf { it.length in 8..13 && s.count { ch -> ch.isLetter() } <= 2 }
        } as String?
        // Latin letters only: SNGPL prints the Urdu label (نام) between "Name:" and the name.
        val name = valueAfter(c, Regex("^name\\s*:?$", R)) { s -> s.takeIf { it.count { ch -> ch in 'A'..'Z' || ch in 'a'..'z' } >= 3 && it.count { ch -> ch.isDigit() } < 3 } } as String?
        val month = valueAfter(c, Regex("billing\\s*month|bill\\s*month", R)) { s -> PitcBill.month(s) ?: PitcBill.month(s.replace(",", " ")) } as YearMonth?
        val due = valueAfter(c, Regex("^due\\s*date", R)) { PitcBill.date(it) } as java.time.LocalDate?
        val issue = valueAfter(c, Regex("issue\\s*date", R)) { PitcBill.date(it) } as java.time.LocalDate?
        val reading = valueAfter(c, Regex("reading\\s*date", R)) { PitcBill.date(it) } as java.time.LocalDate?
        val within = valueAfter(c, Regex("payable\\s*within|within\\s*due|^amount\\s*payable(?!.*after)|total\\s*amount\\s*due", R), ::num) as Double?
        val after = valueAfter(c, Regex("after\\s*due", R), ::num) as Double?
        val lps = valueAfter(c, Regex("late\\s*payment\\s*surcharge|^l\\.?p\\.?s", R), ::num) as Double?
        val arrears = valueAfter(c, Regex("^arrears", R), ::num) as Double?
        val gasCharges = valueAfter(c, Regex("^gas\\s*charges", R), ::num) as Double?
        val gst = valueAfter(c, Regex("^(gst|g\\.s\\.t|sales\\s*tax)", R), ::num) as Double?
        val gcv = valueAfter(c, Regex("^gcv", R)) { s -> num(s)?.takeIf { it in 700.0..1300.0 } } as Double?
        val mmbtu = valueAfter(c, Regex("mmbtu", R)) { s -> num(s)?.takeIf { it in 0.0..500.0 } } as Double?
        val volume = valueAfter(c, Regex("^(gas\\s*consumed|consumption|units?\\s*consumed|volume|hm\\s*3|hm³)", R), ::num) as Double?
        val m3 = volume?.let { if (it <= 20.0) (it * 100).roundToInt() else it.roundToInt() }
        val currentBill = valueAfter(c, Regex("^current\\s*bill", R), ::num) as Double?
        // The fixed charge tells the category best: Rs 600 a month protected, Rs 1,500 or 3,000 non-protected
        // (both pro-rated by billing days, so 560-660 or 1,400 and up). The tariff box text is the same for everyone.
        val fixed = valueAfter(c, Regex("^fixed\\s*charges?", R), ::num) as Double?
        val low = text.lowercase()
        val status = when {
            fixed != null && fixed > 0 && fixed < 1100 -> "PROTECTED"
            fixed != null && fixed >= 1300 -> "NON-PROTECTED"
            Regex("non[\\s-]*protected").containsMatchIn(low) -> "NON-PROTECTED"
            low.contains("protected") -> "PROTECTED"
            else -> null
        }
        // Meter readings: SNGPL prints them in litres (00307000 = 307 m³ on the dial). Only whole cubic metres
        // are taken, so they line up with what the user reads off the meter.
        val dates = valuesAfter(c, Regex("^dates?\\s*:?$", R), 2) { PitcBill.date(it) }
        val reads = valuesAfter(c, Regex("^readings?\\s*:?$", R), 2) { s -> s.trim().takeIf { Regex("^\\d{5,10}$").matches(it) } }
        val (present, previous) = if (reads.size == 2 && reads.all { it.endsWith("000") }) {
            reads[0].toLong() / 1000 to reads[1].toLong() / 1000
        } else null to null
        val readingDay = reading ?: dates.firstOrNull()
        val history = historyRows(c, month)
        return FetchedBill(
            referenceNo = account,
            consumerName = name,
            tariff = status,
            billMonth = month,
            readingDate = readingDay,
            presentReading = present,
            previousReading = previous,
            currentBill = currentBill,
            history = history,
            issueDate = issue,
            dueDate = due,
            units = m3,
            electricityCharges = gasCharges,
            taxes = gst,
            arrears = arrears,
            payableWithinDueDate = within,
            lateSurcharge = lps,
            payableAfterDueDate = after,
            gcv = gcv,
            mmbtu = mmbtu,
        )
    }
}
