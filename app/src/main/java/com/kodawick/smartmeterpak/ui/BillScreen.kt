@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.core.GasRules
import com.kodawick.smartmeterpak.core.GasCalculator
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.core.BillEstimate
import com.kodawick.smartmeterpak.core.BillLine
import com.kodawick.smartmeterpak.core.LineCode
import com.kodawick.smartmeterpak.core.Tier
import com.kodawick.smartmeterpak.domain.MeterState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.rememberCoroutineScope
import com.kodawick.smartmeterpak.core.CategoryReason
import kotlinx.coroutines.launch

@Composable
fun BillScreen(nav: NavController, states: List<MeterState>?, meterId: Long) {
    val s = states?.firstOrNull { it.meter.id == meterId }
    var projected by rememberSaveable { mutableStateOf(true) }
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val locale = currentLocale()

    ScreenScaffold(
        title = s?.meter?.name?.let { str(R.string.next_bill_of, it) } ?: str(R.string.next_bill_estimate),
        nav = nav,
        back = true,
        actions = {
            if (s != null) {
                IconButton(onClick = { nav.navigate(Routes.meterEdit(s.meter.id)) }) {
                    Icon(Icons.Filled.Edit, contentDescription = str(R.string.edit_meter))
                }
            }
        },
    ) { pad ->
        val f = s?.forecast ?: return@ScreenScaffold
        val bill = if (projected) f.projectedBill else f.billSoFar
        GasScope(s.isGas) {
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = projected,
                    onClick = { projected = true },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text(str(R.string.tab_projected, Fmt.units(f.projectedUnits))) }
                SegmentedButton(
                    selected = !projected,
                    onClick = { projected = false },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text(str(R.string.tab_so_far, Fmt.units(f.unitsSoFar))) }
            }

            HighlightCard {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(str(R.string.estimate_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(money(bill.exactTotal), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    val next = s.nextReadingDay
                    if (projected && next != null) {
                        Text(
                            str(R.string.projected_explain, Fmt.units(f.projectedUnits), Fmt.date(next, locale)),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(tierLabel(bill.tier))
                        slabText(bill)?.let { Pill(it) }
                    }
                    if (bill.units > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            str(R.string.avg_per_unit, Fmt.amount(bill.averagePerUnit)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            DailyAverageCard(s)

            AlertBanner(s)

            if (bill.tier == Tier.PROTECTED || bill.tier == Tier.UNPROTECTED || bill.tier == Tier.LIFELINE || s.isGas) {
                val decision = if (projected) f.category else f.categoryNow
                Text(reasonText(decision.reason, decision.monthsUntilProtected), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (decision.reason == CategoryReason.ASSUMED) StatusQuickSet(s)
            }
            if (s.isGas) GasWinterNote(s)

            BreakdownCard(bill)
            if (s.isGas) {
                Text(
                    str(R.string.gas_after_due_line, money(GasCalculator(app.tariff).afterDueDate(bill))),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val lps = app.tariff.lateSurcharge
                Text(
                    str(R.string.after_due_line, money(bill.afterDueDate(lps, 1)), money(bill.afterDueDate(lps))),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val last = s.latestBill
            if (last != null && projected) {
                val ch = percentChange(bill.exactTotal, last.amount)
                if (ch != null) {
                    Text(
                        str(if (ch >= 0) R.string.vs_last_bill_up else R.string.vs_last_bill_down, Fmt.pct0(kotlin.math.abs(ch)), money(last.amount)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            val adj = s.adjustments
            if (!s.isGas) Text(
                str(
                    R.string.adjust_note,
                    Fmt.rate(adj.fpaPerUnit),
                    Fmt.rate(adj.qtaPerUnit),
                    app.tariff.fpa.billingMonths.lastOrNull()?.let { m -> runCatching { Fmt.month(java.time.YearMonth.parse(m), locale) }.getOrDefault(m) } ?: "",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!s.isGas) s.fpaMonth?.let {
                Text(str(R.string.fpa_month_note, Fmt.month(it, locale)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(str(if (s.isGas) R.string.gas_estimate_note else R.string.estimate_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Disclaimer()
        }
        }
    }
}

/** Gas: how protected status is set, and a reminder during the winter months that decide next year's status. */
@Composable
fun GasWinterNote(s: MeterState) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val g = app.tariff.gas ?: return
    if (!GasRules.isWinter(java.time.YearMonth.now())) return
    val (bg, accent) = warnColors(false)
    Surface(color = bg, shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            Icon(Icons.Filled.AcUnit, contentDescription = null, tint = accent)
            Spacer(Modifier.width(10.dp))
            Text(str(R.string.gas_winter_note, g.protectedMaxM3), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** Units a day so far, and the bill for a 30-day month at that rate. */
@Composable
fun DailyAverageCard(s: MeterState) {
    val f = s.forecast ?: return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle(str(R.string.daily_avg_title))
            val m = s.monthAtAverage
            val daily = s.dailyAverage
            if (m == null || daily == null) {
                Text(str(R.string.daily_need_days), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(str(R.string.daily_avg_value, Fmt.decimal1(daily)), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(str(R.string.daily_avg_since, f.daysElapsed.toInt()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(str(R.string.daily_month_label, m.days), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(str(R.string.units_short, Fmt.units(m.units)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(str(R.string.daily_month_bill), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(money(m.bill.exactTotal), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                str(R.string.daily_month_tier, tierLabel(m.bill.tier), Fmt.amount(m.bill.averagePerUnit)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            s.usualDaily?.let { usual ->
                Spacer(Modifier.height(6.dp))
                val ch = percentChange(daily, usual)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(str(R.string.daily_usual, Fmt.decimal1(usual), s.months.take(6).size), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    if (ch != null && kotlin.math.abs(ch) >= 0.05) ChangeBadge(ch)
                }
            }
        }
    }
}

/** Line-by-line estimate, as on the bill. */
@Composable
fun BreakdownCard(bill: BillEstimate) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp)) {
            val gasBill = bill.tier == Tier.GAS_PROTECTED || bill.tier == Tier.GAS_NON_PROTECTED
            SectionTitle(str(if (gasBill) R.string.gas_charges_title else R.string.electricity_charges))
            for (l in bill.energyLines + bill.chargeLines) LineRow(l)
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            TotalRow(str(R.string.subtotal), bill.electricityCharges)
            Spacer(Modifier.height(8.dp))
            SectionTitle(str(R.string.government_charges))
            for (l in bill.taxLines) LineRow(l)
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            TotalRow(str(R.string.subtotal), bill.governmentCharges)
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(str(R.string.total_estimate), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(money(bill.exactTotal), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun slabText(b: BillEstimate): String? {
    val slab = b.slab ?: return null
    return if (slab.upTo == null) str(R.string.slab_above, Fmt.units(b.slabLower))
    else str(R.string.slab_range, Fmt.units(b.slabLower + 1), Fmt.units(slab.upTo!!))
}

@Composable
private fun LineRow(l: BillLine) {
    val detail = when {
        l.code == LineCode.FIXED && l.units != null && l.rate != null -> str(R.string.detail_fixed, Fmt.kw(l.units!!), Fmt.rupees(l.rate!!))
        l.code == LineCode.GAS && l.units != null && l.rate != null -> str(R.string.detail_mmbtu, Fmt.mmbtu(l.units!!), Fmt.rupees(l.rate!!))
        l.units != null && l.rate != null -> str(R.string.detail_units, Fmt.units(l.units!!.toInt()), Fmt.rate(l.rate!!))
        l.rate != null && l.code != LineCode.INCOME_TAX -> Fmt.percent(l.rate!!)
        l.rate != null -> Fmt.percent(l.rate!!)
        else -> null
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(lineLabel(l.code), style = MaterialTheme.typography.bodyMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(Fmt.amount(l.amount), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TotalRow(label: String, v: Double) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(Fmt.amount(v), fontWeight = FontWeight.SemiBold)
    }
}

/** "Status not known": one tap sets what the last bill says (Protected or Non-protected). */
@Composable
private fun StatusQuickSet(s: MeterState) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    val scope = rememberCoroutineScope()
    fun set(status: String) = scope.launch { app.repo.updateMeter(s.meter.copy(printedStatus = status), null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(str(R.string.status_quick_title), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = false, onClick = { set("PROTECTED") }, label = { Text(str(if (s.isGas) R.string.gas_protected else R.string.printed_protected)) })
            FilterChip(selected = false, onClick = { set("UNPROTECTED") }, label = { Text(str(if (s.isGas) R.string.gas_non_protected else R.string.printed_unprotected)) })
        }
    }
}
