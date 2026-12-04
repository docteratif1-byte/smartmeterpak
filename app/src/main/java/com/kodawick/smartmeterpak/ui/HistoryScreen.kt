@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.data.ReadingEntity
import com.kodawick.smartmeterpak.domain.MeterState
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HistoryScreen(nav: NavController, states: List<MeterState>?, initialMeter: Long) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val scope = rememberCoroutineScope()
    val locale = currentLocale()
    var selected by rememberSaveable { mutableLongStateOf(initialMeter) }
    val s = states?.firstOrNull { it.meter.id == selected } ?: states?.firstOrNull()
    var editMonth by remember { mutableStateOf<YearMonth?>(null) }
    var deleteReading by remember { mutableStateOf<ReadingEntity?>(null) }

    ScreenScaffold(title = str(R.string.nav_history), nav = nav, bottomBar = true) { pad ->
        GasScope(s?.isGas == true) {
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (states.isNullOrEmpty() || s == null) {
                item { Text(str(R.string.history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                return@LazyColumn
            }
            if (states.size > 1) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (st in states) {
                            FilterChip(selected = st.meter.id == s.meter.id, onClick = { selected = st.meter.id }, label = { Text(st.meter.name) })
                        }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(str(R.string.units_by_month), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        UnitsChart(s)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(str(R.string.past_months), Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        val start = s.cycleStart?.let { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) } ?: YearMonth.now()
                        val known = s.months.map { it.yearMonth }.toSet()
                        editMonth = generateSequence(start) { it.minusMonths(1) }.take(24).firstOrNull { it.toString() !in known } ?: start
                    }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(str(R.string.add_month))
                    }
                }
            }
            if (s.months.isEmpty()) {
                item { Text(str(R.string.no_months), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(s.months, key = { "m" + it.id }) { m ->
                val ym = YearMonth.parse(m.yearMonth)
                ListItem(
                    headlineContent = { Text(Fmt.month(ym, locale)) },
                    supportingContent = {
                        Text(str(if (m.fromReadings) R.string.from_readings else R.string.from_bill_history))
                    },
                    trailingContent = { Text(str(R.string.units_fmt, Fmt.units(m.units)), fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.padding(0.dp),
                )
                HorizontalDivider()
            }
            item { SectionTitle(str(R.string.readings_this_month)) }
            items(s.cycleReadings, key = { "r" + it.id }) { r ->
                ListItem(
                    headlineContent = {
                        Text(Fmt.units(r.value) + (r.peakValue?.let { "  ·  " + str(R.string.peak_short, Fmt.units(it)) } ?: ""))
                    },
                    supportingContent = {
                        val parts = listOfNotNull(
                            Fmt.date(r.epochDay, locale),
                            if (r.isBill) str(R.string.bill_reading_tag) else null,
                            r.note.ifBlank { null },
                        )
                        Text(parts.joinToString("  ·  "))
                    },
                    trailingContent = {
                        IconButton(onClick = { deleteReading = r }) {
                            Icon(Icons.Filled.Delete, contentDescription = str(R.string.delete))
                        }
                    },
                )
                HorizontalDivider()
            }
        }
        }
    }

    val ym = editMonth
    if (ym != null && s != null) {
        var month by remember(ym) { mutableStateOf(ym) }
        var text by remember(ym) { mutableStateOf(s.months.firstOrNull { it.yearMonth == ym.toString() }?.units?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { editMonth = null },
            title = { Text(str(R.string.add_month)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { month = month.minusMonths(1) }) { Text("‹") }
                        Text(Fmt.month(month, locale), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { if (month < YearMonth.now()) month = month.plusMonths(1) }) { Text("›") }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { v -> text = v.asciiDigits().take(6) },
                        label = { Text(str(R.string.units_on_bill)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val u = text.toIntOrNull()
                    scope.launch { app.repo.setMonth(s.meter.id, month, u) }
                    editMonth = null
                }) { Text(str(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editMonth = null }) { Text(str(R.string.cancel)) } },
        )
    }

    val del = deleteReading
    if (del != null) {
        AlertDialog(
            onDismissRequest = { deleteReading = null },
            title = { Text(str(R.string.delete_reading_q)) },
            text = { Text(Fmt.units(del.value) + "  ·  " + Fmt.date(del.epochDay, locale)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { app.repo.deleteReading(del) }
                    deleteReading = null
                }) { Text(str(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleteReading = null }) { Text(str(R.string.cancel)) } },
        )
    }
}

/** Bar chart of completed months plus this month's projection. Rows follow the reading direction (RTL in Urdu). */
@Composable
private fun UnitsChart(s: MeterState) {
    val locale = currentLocale()
    val f = s.forecast
    val past = s.months.take(11).reversed().map { YearMonth.parse(it.yearMonth) to it.units }
    val currentYm = s.nextReadingDay?.let { YearMonth.from(LocalDate.ofEpochDay(it)) }
    val bars = past + if (f != null && currentYm != null) listOf(currentYm to f.projectedUnits) else emptyList()
    if (bars.isEmpty()) {
        Text(str(R.string.no_months), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.kodawick.smartmeterpak.SmartMeterApp
    val limit = when {
        s.isGas -> app.tariff.gas?.protectedMaxM3
        s.isHome && !s.connection.timeOfUse -> 200
        else -> null
    }
    val max = (bars.maxOf { it.second }.coerceAtLeast(1)).let { m -> if (limit != null) maxOf(m, limit + 40) else m } * 1.1f
    val primary = MaterialTheme.colorScheme.primary
    val projectedColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
    val over = Brand.Danger
    BoxWithConstraints(Modifier.fillMaxWidth().height(180.dp)) {
        val h = maxHeight
        Row(Modifier.fillMaxWidth().fillMaxHeight(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            bars.forEachIndexed { i, (_, u) ->
                val isProjected = f != null && i == bars.lastIndex
                val c = when {
                    isProjected -> projectedColor
                    limit != null && u > limit -> over
                    else -> primary
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text(Fmt.units(u), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Box(
                        Modifier.fillMaxWidth().height(h * (u / max).coerceIn(0.01f, 1f) * 0.85f)
                            .background(c, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                    )
                }
            }
        }
        if (limit != null) {
            val y = h - h * (limit / max) * 0.85f
            Box(Modifier.fillMaxWidth().offset(y = y).height(1.5.dp).background(Brand.Amber))
            Text(
                str(R.string.protected_line, limit),
                style = MaterialTheme.typography.labelSmall,
                color = Brand.Amber,
                modifier = Modifier.offset(y = y - 16.dp),
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        bars.forEachIndexed { i, (ym, _) ->
            Text(
                if (f != null && i == bars.lastIndex) "•" + Fmt.monthShort(ym, locale) else Fmt.monthShort(ym, locale),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                color = if (f != null && i == bars.lastIndex) MaterialTheme.colorScheme.tertiary else Color.Unspecified,
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (f != null) {
        Spacer(Modifier.height(6.dp))
        Text(str(R.string.chart_projected_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
