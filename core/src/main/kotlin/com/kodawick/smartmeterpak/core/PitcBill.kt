package com.kodawick.smartmeterpak.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** One month from the 12-month history box on a bill. */
data class HistoryMonth(val month: YearMonth, val units: Int, val bill: Double?, val payment: Double?)

/** An actual bill read from the official PITC bill page. Fields stay null when the page did not show them. */
data class FetchedBill(
    val referenceNo: String? = null,
    val customerId: String? = null,
    val consumerName: String? = null,
    val address: String? = null,
    val tariff: String? = null,
    val sanctionedLoadKw: Double? = null,
    val billMonth: YearMonth? = null,
    val readingDate: LocalDate? = null,
    val issueDate: LocalDate? = null,
    val dueDate: LocalDate? = null,
    val previousReading: Long? = null,
    val presentReading: Long? = null,
    val units: Int? = null,
    val electricityCharges: Double? = null,
    val taxes: Double? = null,
    val currentBill: Double? = null,
    val arrears: Double? = null,
    val fpa: Double? = null,
    val payableWithinDueDate: Double? = null,
    val lateSurcharge: Double? = null,
    val payableAfterDueDate: Double? = null,
    val history: List<HistoryMonth> = emptyList(),
    /** Gas bills: gross calorific value and MMBTU printed on the bill. */
    val gcv: Double? = null,
    val mmbtu: Double? = null,
) {
    /** The minimum needed to save the bill. */
    val isUsable: Boolean get() = billMonth != null && (payableWithinDueDate != null || currentBill != null)
}

/**
 * What the page script collects from the rendered PITC bill page.
 * [pairs] are English label → value pairs, [charges] the charges breakdown, [history] the history rows' cells,
 * and [text] the page's visible text, used when the structured parts are missing.
 */
data class PitcPage(
    val pairs: List<Pair<String, String>> = emptyList(),
    val charges: List<Pair<String, String>> = emptyList(),
    val dates: List<Pair<String, String>> = emptyList(),
    val payable: String? = null,
    val lateSurcharge: String? = null,
    val afterDueDate: String? = null,
    val nameAddress: String? = null,
    val history: List<List<String>> = emptyList(),
    val text: String = "",
)

/** Reads the official PITC bill page (bill.pitc.com.pk/{company}bill). */
object PitcBill {

    /** PITC page path for each company; null where PITC does not host the company's bills. */
    fun pagePath(companyCode: String): String? = when (companyCode.uppercase(Locale.US)) {
        "IESCO", "LESCO", "FESCO", "GEPCO", "MEPCO", "PESCO", "HESCO", "SEPCO", "QESCO", "TESCO" -> companyCode.lowercase(Locale.US) + "bill"
        "HAZECO" -> "pescobill"
        else -> null
    }

    const val ORIGIN = "https://bill.pitc.com.pk"

    /** A page shows a bill (not the empty search form) when it carries the bill's grand total. */
    fun looksLikeBill(text: String): Boolean = Regex("GRAND\\s+TOTAL", RegexOption.IGNORE_CASE).containsMatchIn(text)

    fun parse(page: PitcPage): FetchedBill {
        var b = FetchedBill()
        for ((rawLabel, value) in page.pairs) {
            val l = rawLabel.uppercase(Locale.US).replace(Regex("\\s+"), " ").trim()
            val v = value.trim()
            if (v.isEmpty()) continue
            b = when {
                l.contains("REFERENCE") -> b.copy(referenceNo = b.referenceNo ?: digits(v))
                l.contains("CONSUMER ID") || l.contains("CUSTOMER ID") -> b.copy(customerId = b.customerId ?: digits(v))
                l.contains("TARIFF") && !l.contains("CATEGORY") -> b.copy(tariff = b.tariff ?: v)
                l.contains("SAN") && l.contains("LOAD") -> b.copy(sanctionedLoadKw = b.sanctionedLoadKw ?: number(v))
                l.contains("PREVIOUS") && l.contains("READING") -> b.copy(previousReading = b.previousReading ?: number(v)?.toLong())
                (l.contains("PRESENT") || l.contains("CURRENT")) && l.contains("READING") -> b.copy(presentReading = b.presentReading ?: number(v)?.toLong())
                l.contains("UNITS") -> b.copy(units = b.units ?: number(v)?.toInt())
                l.contains("BILL MONTH") -> b.copy(billMonth = b.billMonth ?: month(v))
                l.contains("DUE DATE") -> b.copy(dueDate = b.dueDate ?: date(v))
                l.contains("READING DATE") -> b.copy(readingDate = b.readingDate ?: date(v))
                l.contains("ISSUE DATE") -> b.copy(issueDate = b.issueDate ?: date(v))
                else -> b
            }
        }
        for ((rawLabel, value) in page.dates) {
            val l = rawLabel.uppercase(Locale.US)
            b = when {
                l.contains("READING") -> b.copy(readingDate = b.readingDate ?: date(value))
                l.contains("ISSUE") -> b.copy(issueDate = b.issueDate ?: date(value))
                l.contains("DUE") -> b.copy(dueDate = b.dueDate ?: date(value))
                else -> b
            }
        }
        for ((rawLabel, value) in page.charges) {
            val l = rawLabel.lowercase(Locale.US)
            val n = number(value) ?: continue
            b = when {
                l.contains("net electricity") -> b
                l.contains("electricity charges") -> b.copy(electricityCharges = b.electricityCharges ?: n)
                l.contains("taxes") -> b.copy(taxes = b.taxes ?: n)
                l.contains("current bill") -> b.copy(currentBill = b.currentBill ?: n)
                l.contains("arrear") -> b.copy(arrears = b.arrears ?: n)
                l.contains("fpa") -> b.copy(fpa = b.fpa ?: n)
                l.contains("grand total") -> b.copy(payableWithinDueDate = b.payableWithinDueDate ?: n)
                else -> b
            }
        }
        page.payable?.let { p -> number(p)?.let { b = b.copy(payableWithinDueDate = it) } }
        page.lateSurcharge?.let { p -> number(p)?.let { b = b.copy(lateSurcharge = it) } }
        page.afterDueDate?.let { p -> number(p)?.let { b = b.copy(payableAfterDueDate = it) } }
        page.nameAddress?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }?.let { na ->
            val parts = na.split(",")
            b = b.copy(consumerName = parts.first().trim(), address = parts.drop(1).joinToString(",").trim().ifEmpty { null })
        }
        val hist = page.history.mapNotNull { cells ->
            if (cells.size < 3) return@mapNotNull null
            val m = month(cells[0]) ?: return@mapNotNull null
            val u = number(cells[2])?.toInt() ?: return@mapNotNull null
            HistoryMonth(m, u, cells.getOrNull(3)?.let { number(it) }, cells.getOrNull(4)?.let { number(it) })
        }
        if (hist.isNotEmpty()) b = b.copy(history = hist.distinctBy { it.month }.sortedByDescending { it.month })

        return fillFromText(b, page.text)
    }

    /** Fallback: the visible text lists each English label with its value on the next lines. */
    private fun fillFromText(start: FetchedBill, text: String): FetchedBill {
        if (text.isBlank()) return start
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        fun after(label: Regex, pick: (String) -> Any?): Any? {
            val i = lines.indexOfFirst { label.matches(it.uppercase(Locale.US)) }
            if (i < 0) return null
            for (j in i + 1 until minOf(i + 4, lines.size)) pick(lines[j])?.let { return it }
            return null
        }
        var b = start
        if (b.billMonth == null) b = b.copy(billMonth = after(Regex("BILL MONTH")) { month(it) } as YearMonth?)
        if (b.dueDate == null) b = b.copy(dueDate = after(Regex("DUE DATE")) { date(it) } as LocalDate?)
        if (b.readingDate == null) b = b.copy(readingDate = after(Regex("READING DATE")) { date(it) } as LocalDate?)
        if (b.issueDate == null) b = b.copy(issueDate = after(Regex("ISSUE DATE")) { date(it) } as LocalDate?)
        if (b.referenceNo == null) b = b.copy(referenceNo = after(Regex("REFERENCE NO\\.?")) { s -> digits(s)?.takeIf { it.length >= 10 } } as String?)
        if (b.customerId == null) b = b.copy(customerId = after(Regex("(CONSUMER|CUSTOMER) ID")) { s -> digits(s)?.takeIf { it.length >= 5 } } as String?)
        if (b.units == null) b = b.copy(units = after(Regex("UNITS( CONSUMED)?")) { s -> number(s)?.toInt() } as Int?)
        if (b.payableWithinDueDate == null) {
            b = b.copy(payableWithinDueDate = after(Regex("(PAYABLE WITHIN DUE DATE|GRAND TOTAL)")) { number(it) } as Double?)
        }
        if (b.payableAfterDueDate == null) b = b.copy(payableAfterDueDate = after(Regex("PAYABLE AFTER DUE DATE")) { number(it) } as Double?)
        return b
    }

    fun digits(s: String): String? = s.filter { it.isDigit() }.ifEmpty { null }

    fun number(s: String): Double? {
        val m = Regex("-?\\d[\\d,]*(\\.\\d+)?").find(s) ?: return null
        return m.value.replace(",", "").toDoubleOrNull()
    }

    private val dateFormats: List<DateTimeFormatter> = listOf(
        "d MMM yy", "d-MMM-yy", "d MMM yyyy", "d-MMM-yyyy", "dd/MM/yyyy", "dd-MM-yyyy", "d/M/yyyy", "yyyy-MM-dd", "d MMM, yyyy",
    ).map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.US) }

    fun date(s: String): LocalDate? {
        val t = s.trim().replace(Regex("\\s+"), " ")
        for (f in dateFormats) runCatching { return LocalDate.parse(t, f) }
        return null
    }

    private val monthFormats: List<DateTimeFormatter> = listOf("MMM yy", "MMM-yy", "MMMyy", "MMM yyyy", "MMM-yyyy", "MMMM yyyy", "yyyy-MM", "MM/yyyy")
        .map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.US) }

    fun month(s: String): YearMonth? {
        val t = s.trim().replace(Regex("\\s+"), " ")
        if (t.length > 14) return null
        for (f in monthFormats) runCatching { return YearMonth.parse(t, f) }
        return null
    }
}
