@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.core.AlertLevel
import com.kodawick.smartmeterpak.domain.MeterState
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun DashboardScreen(nav: NavController, states: List<MeterState>?) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    ScreenScaffold(title = stringResource(R.string.app_name), nav = nav, bottomBar = true, brandTitle = true) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Greeting(app.prefs.userName) }
            item { NotificationCard() }
            if (states == null) {
                item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                return@LazyColumn
            }
            item { ActionGrid(nav, states) }
            if (states.isEmpty()) {
                item { EmptyHome { nav.navigate(Routes.METER_NEW) } }
            } else {
                item { StatsGrid(states, nav) }
                val alerts = states.filter { (it.forecast?.alert?.level ?: AlertLevel.NONE) != AlertLevel.NONE }
                for (s in alerts) item(key = "alert${s.meter.id}") {
                    GasScope(s.isGas) {
                        Column(Modifier.clickable { nav.navigate(Routes.bill(s.meter.id)) }) {
                            Text(s.meter.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AlertBanner(s)
                        }
                    }
                }
                item { MonthlyChart(states, nav) }
                item { Connections(states, nav) }
                item { RecentActivity(states, nav) }
            }
            item { Disclaimer() }
        }
    }
}

@Composable
private fun Greeting(name: String) {
    val hour = LocalTime.now().hour
    val hello = stringResource(
        when (hour) {
            in 4..11 -> R.string.greet_morning
            in 12..16 -> R.string.greet_afternoon
            else -> R.string.greet_evening
        },
    )
    Surface(shape = RoundedCornerShape(24.dp), color = Color.Transparent) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(Brand.HighlightGradient), RoundedCornerShape(24.dp))
                .padding(20.dp),
        ) {
            Text(if (name.isBlank()) hello else stringResource(R.string.greet_named, hello, name), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.tagline), color = Brand.Frost, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(Fmt.date(LocalDate.now().toEpochDay(), currentLocale()), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private data class Action(val icon: ImageVector, val label: Int, val route: String)

@Composable
private fun ActionGrid(nav: NavController, states: List<MeterState>) {
    val one = states.singleOrNull()
    val actions = listOf(
        Action(Icons.Filled.CloudDownload, R.string.act_check_bill, Routes.CHECK),
        Action(Icons.Filled.AddCircle, R.string.act_add_reading, one?.let { Routes.reading(it.meter.id) } ?: if (states.isEmpty()) Routes.METER_NEW else Routes.METERS),
        Action(Icons.Filled.Calculate, R.string.act_calculator, Routes.CALC),
        Action(Icons.AutoMirrored.Filled.ReceiptLong, R.string.act_saved_bills, Routes.bills()),
        Action(Icons.AutoMirrored.Filled.TrendingUp, R.string.act_next_bill, one?.let { Routes.bill(it.meter.id) } ?: if (states.isEmpty()) Routes.METER_NEW else Routes.METERS),
        Action(Icons.Filled.Insights, R.string.act_reports, Routes.REPORTS),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in actions.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (a in row) {
                    Card(
                        onClick = { nav.navigate(a.route) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 92.dp).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = CircleShape) {
                                Icon(a.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp).size(24.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(a.label), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsGrid(states: List<MeterState>, nav: NavController) {
    val locale = currentLocale()
    val today = LocalDate.now().toEpochDay()
    val withForecast = states.mapNotNull { it.forecast }
    val est = withForecast.sumOf { it.projectedBill.exactTotal }
    // Units (kWh) and gas (m³) are never added together.
    val power = states.filter { !it.isGas }
    val gasMeters = states.filter { it.isGas }
    val units = power.mapNotNull { it.forecast }.sumOf { it.unitsSoFar }
    val projected = power.mapNotNull { it.forecast }.sumOf { it.projectedUnits }
    val lastBills = states.mapNotNull { it.latestBill }
    val due = states.mapNotNull { it.upcomingDue(today) }.minByOrNull { it.dueDay ?: Long.MAX_VALUE }
    val avg = states.mapNotNull { it.averageBill }.takeIf { it.isNotEmpty() }?.sum()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(stringResource(R.string.stat_estimate), if (withForecast.isEmpty()) "—" else money(est), stringResource(R.string.stat_connections, states.size), Modifier.weight(1f), accent = true)
            val daily = power.mapNotNull { it.dailyAverage }
            if (power.isNotEmpty() || gasMeters.isEmpty()) StatTile(
                stringResource(R.string.stat_units),
                Fmt.units(units),
                if (daily.isEmpty()) stringResource(R.string.stat_units_projected, Fmt.units(projected))
                else stringResource(R.string.stat_units_daily, Fmt.decimal1(daily.sum())),
                Modifier.weight(1f),
            ) else {
                val gasSoFar = gasMeters.mapNotNull { it.forecast }.sumOf { it.unitsSoFar }
                val gasDaily = gasMeters.mapNotNull { it.dailyAverage }.sum()
                StatTile(stringResource(R.string.stat_gas), stringResource(R.string.m3_value, Fmt.units(gasSoFar)), stringResource(R.string.stat_gas_daily, Fmt.decimal1(gasDaily)), Modifier.weight(1f), icon = Icons.Filled.LocalFireDepartment)
            }
        }
        if (power.isNotEmpty() && gasMeters.isNotEmpty()) {
            val gasSoFar = gasMeters.mapNotNull { it.forecast }.sumOf { it.unitsSoFar }
            val gasBill = gasMeters.mapNotNull { it.forecast }.sumOf { it.projectedBill.exactTotal }
            StatTile(
                stringResource(R.string.stat_gas),
                stringResource(R.string.m3_value, Fmt.units(gasSoFar)),
                stringResource(R.string.stat_gas_bill, money(gasBill)),
                Modifier.fillMaxWidth(),
                icon = Icons.Filled.LocalFireDepartment,
            )
        }
        val atAvg = states.mapNotNull { it.monthAtAverage }
        if (atAvg.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.stat_daily_month), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (gasMeters.isEmpty()) stringResource(R.string.stat_daily_month_sub, Fmt.decimal1(atAvg.sumOf { it.dailyUnits }), Fmt.units(atAvg.sumOf { it.units }))
                            else stringResource(R.string.stat_daily_month_all, atAvg.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(money(atAvg.sumOf { it.bill.exactTotal }), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                stringResource(R.string.stat_last_bills),
                if (lastBills.isEmpty()) "—" else money(lastBills.sumOf { it.amount }),
                avg?.let { stringResource(R.string.stat_average, money(it)) } ?: stringResource(R.string.stat_no_bills),
                Modifier.weight(1f),
            )
            StatTile(
                stringResource(R.string.stat_next_due),
                due?.dueDay?.let { Fmt.shortDate(it, locale) } ?: "—",
                due?.let { money(it.amount) } ?: stringResource(R.string.stat_no_due),
                Modifier.weight(1f),
                icon = Icons.Filled.Event,
                onClick = due?.let { d -> { nav.navigate(Routes.billDetail(d.id)) } },
            )
        }
    }
}

@Composable
fun StatTile(title: String, value: String, sub: String, modifier: Modifier = Modifier, accent: Boolean = false, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    // The accent tile is the bright blue highlight card; the others are plain cards.
    val colors = CardDefaults.cardColors(containerColor = if (accent) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow)
    val ink = if (accent) Color.White else MaterialTheme.colorScheme.onSurface
    val quiet = if (accent) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
    val content: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth()
                .then(if (accent) Modifier.background(Brush.linearGradient(Brand.HighlightGradient)) else Modifier)
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = quiet, modifier = Modifier.weight(1f), maxLines = 1)
                if (icon != null) Icon(icon, null, tint = if (accent) Color.White else MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, color = ink)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1)
        }
    }
    if (onClick != null) Card(onClick = onClick, colors = colors, modifier = modifier) { content() }
    else Card(colors = colors, modifier = modifier) { content() }
}

/** Last six months of real bills (all connections), or units when no bill is saved yet. */
@Composable
private fun MonthlyChart(states: List<MeterState>, nav: NavController) {
    val locale = currentLocale()
    val now = YearMonth.now()
    val months = (5 downTo 0).map { now.minusMonths(it.toLong()) }
    val bills = states.flatMap { it.bills }
    val useBills = bills.any { YearMonth.parse(it.billMonth) >= months.first() }
    val bars = months.map { ym ->
        val v = if (useBills) bills.filter { it.billMonth == ym.toString() }.sumOf { it.amount }
        else states.filter { !it.isGas }.sumOf { s -> s.months.firstOrNull { it.yearMonth == ym.toString() }?.units ?: 0 }.toDouble()
        ChartBar(Fmt.monthShort(ym, locale), v, if (v <= 0) "" else if (useBills) Fmt.compact(v) else Fmt.units(v.toInt()))
    }
    if (bars.all { it.value <= 0 }) return
    Card(onClick = { nav.navigate(Routes.REPORTS) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp)) {
            SectionTitle(stringResource(if (useBills) R.string.chart_bills_6 else R.string.chart_units_6))
            SimpleBarChart(bars, height = 150.dp)
        }
    }
}

@Composable
private fun Connections(states: List<MeterState>, nav: NavController) {
    Column {
        SectionTitle(stringResource(R.string.your_connections))
        for (s in states) {
            val f = s.forecast
            ListItem(
                leadingContent = { Icon(meterIcon(s), null, tint = MaterialTheme.colorScheme.primary) },
                headlineContent = { Text(s.meter.name, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                supportingContent = {
                    Text(s.company.code + (f?.let { " · " + stringResource(if (s.isGas) R.string.m3_value else R.string.units_short, Fmt.units(it.unitsSoFar)) } ?: ""), maxLines = 1)
                },
                trailingContent = { Text(f?.let { money(it.projectedBill.exactTotal) } ?: "—", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { nav.navigate(Routes.bill(s.meter.id)) },
            )
        }
    }
}

private data class Activity(val day: Long, val text: String, val route: String, val bill: Boolean)

@Composable
private fun RecentActivity(states: List<MeterState>, nav: NavController) {
    val locale = currentLocale()
    val zone = ZoneId.systemDefault()
    val readingFmt = stringResource(R.string.activity_reading)
    val billFmt = stringResource(R.string.activity_bill)
    val items = buildList {
        for (s in states) {
            for (r in s.cycleReadings.take(5)) add(Activity(r.epochDay, String.format(locale, readingFmt, s.meter.name, Fmt.units(r.value + (r.peakValue ?: 0))), Routes.bill(s.meter.id), false))
            for (b in s.bills.filter { it.source != "HISTORY" }.take(5)) {
                val day = java.time.Instant.ofEpochMilli(b.retrievedAt).atZone(zone).toLocalDate().toEpochDay()
                add(Activity(day, String.format(locale, billFmt, s.meter.name, Fmt.month(YearMonth.parse(b.billMonth), locale), Fmt.rupees(b.amount)), Routes.billDetail(b.id), true))
            }
        }
    }.sortedByDescending { it.day }.take(5)
    if (items.isEmpty()) return
    Column {
        SectionTitle(stringResource(R.string.recent_activity))
        for (a in items) {
            ListItem(
                leadingContent = { Icon(if (a.bill) Icons.AutoMirrored.Filled.ReceiptLong else Icons.Filled.Speed, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                headlineContent = { Text(a.text, style = MaterialTheme.typography.bodyMedium) },
                supportingContent = { Text(Fmt.date(a.day, locale)) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { nav.navigate(a.route) },
            )
        }
    }
}
