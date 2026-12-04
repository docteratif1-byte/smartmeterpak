package com.kodawick.smartmeterpak.ui

import android.content.Context
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.data.BillEntity
import com.kodawick.smartmeterpak.domain.MeterState
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** CSV export and share text for saved bills. CSV headers stay in English so spreadsheets read them the same everywhere. */
object BillCsv {
    /**
     * One CSV cell. A text starting with = + - @ or a tab is prefixed with ' so Excel and Google Sheets
     * show it as text instead of running it as a formula (CSV injection).
     */
    private fun esc(raw: String): String {
        val s = if (raw.isNotEmpty() && raw[0] in "=+-@\t\r") "'$raw" else raw
        return if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }
    private fun num(v: Double?): String = v?.let { String.format(Locale.US, "%.2f", it) } ?: ""
    private fun day(d: Long?): String = d?.let { LocalDate.ofEpochDay(it).toString() } ?: ""

    fun build(rows: List<Pair<MeterState, BillEntity>>): String {
        val sb = StringBuilder()
        // Byte-order mark so Excel opens Urdu names correctly.
        sb.append('﻿')
        sb.append("Connection,Company,Reference no,Bill month,Units,Payable within due date,Payable after due date,Due date,Arrears,Current bill,Taxes,FPA,Paid,Source\n")
        for ((s, b) in rows) {
            sb.append(
                listOf(
                    esc(s.meter.name), esc(s.meter.company), esc(s.meter.referenceNo), esc(b.billMonth), b.units?.toString() ?: "",
                    num(b.amount), num(b.payableAfterDue), day(b.dueDay), num(b.arrears), num(b.currentBill), num(b.taxes), num(b.fpa),
                    num(b.paidAmount), esc(b.source),
                ).joinToString(","),
            ).append('\n')
        }
        return sb.toString()
    }

    fun shareText(ctx: Context, s: MeterState, b: BillEntity, locale: Locale): String {
        val lines = mutableListOf(
            ctx.getString(R.string.share_bill_title, s.meter.name, s.meter.company, Fmt.month(YearMonth.parse(b.billMonth), locale)),
            ctx.getString(R.string.share_bill_amount, Fmt.rupees(b.amount)),
        )
        b.dueDay?.let { lines += ctx.getString(R.string.share_bill_due, Fmt.date(it, locale)) }
        b.payableAfterDue?.let { lines += ctx.getString(R.string.share_bill_after, Fmt.rupees(it)) }
        b.units?.let { lines += ctx.getString(R.string.share_bill_units, Fmt.units(it)) }
        if (s.meter.referenceNo.isNotBlank()) lines += ctx.getString(R.string.share_bill_ref, s.meter.referenceNo)
        lines += ""
        lines += ctx.getString(R.string.share_footer)
        return lines.joinToString("\n")
    }
}
