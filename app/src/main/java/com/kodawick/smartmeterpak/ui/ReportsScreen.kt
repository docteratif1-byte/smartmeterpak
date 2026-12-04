@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.domain.MeterState
import java.time.YearMonth

/** 3, 6 or 12 months back from this month; 0 = this calendar year. */
private val RANGES = listOf(3 to R.string.range_3m, 6 to R.string.range_6m, 12 to R.string.range_12m, 0 to R.string.range_year)

@Composable
fun ReportsScreen(nav: NavController, states: List<MeterState>?) {
    val locale = currentLocale()
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.kodawick.smartmeterpak.SmartMeterApp
    var range by rememberSaveable { mutableIntStateOf(6) }
    var meter by rememberSaveable { mutableLongStateOf(-1L) }
    val all = states.orEmpty()
    val chosen = if (meter > 0) all.filter { it.meter.id == meter } else all
    val now = YearMonth.now()
    val months = if (range == 0) (1..now.monthValue).map { YearMonth.of(now.year, it) } else (range - 1 downTo 0).map { now.minusMonths(it.toLong()) }
    val keys = months.map { it.toString() }.toSet()
    val bills = chosen.flatMap { it.bills }.filter { it.billMonth in keys }
    fun amountIn(ym: YearMonth) = bills.filter { it.billMonth == ym.toString() }.sumOf { it.amount }
    // Units and m³ are never added together: gas only when every chosen connection is gas.
    val gasOnly = chosen.isNotEmpty() && chosen.all { it.isGas }
    val unitMeters = if (gasOnly) chosen else chosen.filter { !it.isGas }
    val unitBills = unitMeters.flatMap { it.bills }.filter { it.billMonth in keys }
    fun unitsIn(ym: YearMonth): Int = unitMeters.sumOf { s ->
        s.months.firstOrNull { it.yearMonth == ym.toString() }?.units ?: s.bills.firstOrNull { it.billMonth == ym.toString() }?.units ?: 0
    }

    ScreenScaffold(
        title = stringResource(R.string.nav_reports),
        nav = nav,
        bottomBar = true,
        actions = { IconButton(onClick = { nav.navigate(Routes.bills()) }) { Icon(Icons.AutoMirrored.Filled.ReceiptLong, stringResource(R.string.saved_bills)) } },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((r, label) in RANGES) FilterChip(selected = range == r, onClick = { range = r }, label = { Text(stringResource(label)) })
            }
            if (all.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = meter <= 0, onClick = { meter = -1L }, label = { Text(stringResource(R.string.all_connections)) })
                    for (s in all) FilterChip(selected = meter == s.meter.id, onClick = { meter = s.meter.id }, label = { Text(s.meter.name) })
                }
            }
            if (all.isEmpty()) {
                Text(stringResource(R.string.reports_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }

            val total = bills.sumOf { it.amount }
            val billMonths = months.filter { amountIn(it) > 0 }
            val unitsTotal = months.sumOf { unitsIn(it) }
            val highest = billMonths.maxByOrNull { amountIn(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(stringResource(R.string.rep_total), money(total), stringResource(R.string.rep_bills_count, bills.size), Modifier.weight(1f), accent = true)
                StatTile(stringResource(R.string.rep_average), if (billMonths.isEmpty()) "—" else money(total / billMonths.size), stringResource(R.string.rep_per_month), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(if (gasOnly) stringResource(R.string.stat_gas) else stringResource(R.string.rep_units), if (gasOnly) stringResource(R.string.m3_value, Fmt.units(unitsTotal)) else Fmt.units(unitsTotal), stringResource(R.string.rep_units_sub), Modifier.weight(1f))
                StatTile(
                    stringResource(R.string.rep_highest),
                    highest?.let { money(amountIn(it)) } ?: "—",
                    highest?.let { Fmt.month(it, locale) } ?: "",
                    Modifier.weight(1f),
                )
            }

            ReportCard(stringResource(R.string.chart_bill_amounts)) {
                if (billMonths.isEmpty()) Text(stringResource(R.string.reports_no_bills), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else SimpleBarChart(months.map { ym -> amountIn(ym).let { v -> ChartBar(Fmt.monthShort(ym, locale), v, if (v > 0) Fmt.compact(v) else "") } })
            }
            GasScope(gasOnly) { ReportCard(str(R.string.chart_units)) {
                val limitLine = when {
                    chosen.size == 1 && chosen[0].isGas -> app.tariff.gas?.protectedMaxM3
                    chosen.size == 1 && chosen[0].isHome && !chosen[0].connection.timeOfUse -> 200
                    else -> null
                }
                val bars = months.map { ym -> unitsIn(ym).let { u -> ChartBar(Fmt.monthShort(ym, locale), u.toDouble(), if (u > 0) Fmt.units(u) else "", warn = limitLine != null && u > limitLine) } }
                if (bars.all { it.value <= 0 }) Text(stringResource(R.string.no_months), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else {
                    SimpleBarChart(bars, refLine = limitLine?.toDouble(), refLabel = limitLine?.let { str(R.string.protected_line, it) })
                }
            } }
            val perUnit = months.mapNotNull { ym ->
                val a = unitBills.filter { it.billMonth == ym.toString() }.sumOf { it.amount }; val u = unitsIn(ym)
                if (a > 0 && u > 0) ChartBar(Fmt.monthShort(ym, locale), a / u, Fmt.decimal1(a / u)) else null
            }
            if (perUnit.size >= 2) {
                GasScope(gasOnly) { ReportCard(str(R.string.chart_cost_per_unit)) {
                    SimpleLineChart(perUnit)
                    Text(str(R.string.cost_per_unit_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
            }

            // This month against last month and the same month last year.
            val latest = chosen.flatMap { it.bills }.maxByOrNull { it.billMonth }?.let { YearMonth.parse(it.billMonth) }
            if (latest != null) {
                val allBills = chosen.flatMap { it.bills }
                fun amt(ym: YearMonth) = allBills.filter { it.billMonth == ym.toString() }.sumOf { it.amount }.takeIf { it > 0 }
                ReportCard(stringResource(R.string.monthly_comparison)) {
                    CompareRow(Fmt.month(latest, locale), amt(latest), null)
                    CompareRow(Fmt.month(latest.minusMonths(1), locale), amt(latest.minusMonths(1)), amt(latest))
                    CompareRow(Fmt.month(latest.minusYears(1), locale), amt(latest.minusYears(1)), amt(latest))
                    Text(stringResource(R.string.comparison_note, Fmt.month(latest, locale)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            val years = chosen.flatMap { it.bills }.groupBy { it.billMonth.take(4) }.toSortedMap(compareByDescending<String> { it })
            if (years.isNotEmpty()) {
                ReportCard(stringResource(R.string.yearly_spend)) {
                    for ((y, list) in years) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(y, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.rep_bills_count, list.size), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(money(list.sumOf { it.amount }), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (all.size > 1 && meter <= 0) {
                ReportCard(stringResource(R.string.per_connection)) {
                    for (s in all) {
                        val list = s.bills.filter { it.billMonth in keys }
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            CompanyBadge(s.meter.company, 32.dp)
                            Text(s.meter.name, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1)
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money(list.sumOf { it.amount }), fontWeight = FontWeight.Bold)
                                if (list.isNotEmpty()) Text(stringResource(R.string.rep_avg_short, money(list.sumOf { it.amount } / list.size)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
            for (s in chosen) TextButton(onClick = { nav.navigate(Routes.history(s.meter.id)) }) { Text(stringResource(R.string.edit_months_of, s.meter.name)) }
            Disclaimer()
        }
    }
}

@Composable
private fun ReportCard(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle(title)
            content()
        }
    }
}

@Composable
private fun CompareRow(label: String, amount: Double?, latest: Double?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Text(amount?.let { money(it) } ?: "—", fontWeight = FontWeight.SemiBold)
        if (latest != null && amount != null) {
            percentChange(latest, amount)?.let { Row(Modifier.padding(start = 8.dp)) { ChangeBadge(it) } }
        }
    }
}
