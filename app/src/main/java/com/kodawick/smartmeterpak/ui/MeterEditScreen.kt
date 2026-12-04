@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.core.ConsumerType
import com.kodawick.smartmeterpak.core.PrintedStatus
import com.kodawick.smartmeterpak.data.MeterEntity
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@Composable
fun MeterEditScreen(nav: NavController, meterId: Long?) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val tariff = app.tariff
    val scope = rememberCoroutineScope()
    val locale = currentLocale()
    val isNew = meterId == null

    var loaded by remember { mutableStateOf(isNew) }
    var existing by remember { mutableStateOf<MeterEntity?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var company by rememberSaveable { mutableStateOf(app.prefs.defaultCompany) }
    var utility by rememberSaveable { mutableStateOf("ELECTRICITY") }
    val isGas = utility == "GAS"
    var gcv by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("HOME") }
    val shop = type != "HOME" && !isGas
    var referenceNo by rememberSaveable { mutableStateOf("") }
    var customerId by rememberSaveable { mutableStateOf("") }
    var meterNo by rememberSaveable { mutableStateOf("") }
    var budget by rememberSaveable { mutableStateOf("") }
    var load by rememberSaveable { mutableStateOf("2") }
    var threePhase by rememberSaveable { mutableStateOf(false) }
    var tou by rememberSaveable { mutableStateOf(false) }
    var printed by rememberSaveable { mutableStateOf(PrintedStatus.NOT_SURE.name) }
    var filer by rememberSaveable { mutableStateOf(false) }
    var stRegistered by rememberSaveable { mutableStateOf(false) }
    var duty by rememberSaveable { mutableStateOf(false) }
    var dutyTouched by rememberSaveable { mutableStateOf(false) }
    var meterRent by rememberSaveable { mutableStateOf("") }
    var billReading by rememberSaveable { mutableStateOf("") }
    var billPeak by rememberSaveable { mutableStateOf("") }
    var billDay by rememberSaveable { mutableStateOf(LocalDate.now().minusDays(10).toEpochDay()) }
    val past = remember { mutableStateListOf("", "", "", "", "", "") }
    var showCompanies by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val errName = stringResource(R.string.err_name)
    val errReading = stringResource(R.string.err_reading)
    val errLoad = stringResource(R.string.err_load)

    // The six bill months whose units are asked for: the last bill and the five before it.
    var anchorMonth by remember { mutableStateOf(YearMonth.from(LocalDate.ofEpochDay(billDay))) }
    LaunchedEffect(billDay, isNew) { if (isNew) anchorMonth = YearMonth.from(LocalDate.ofEpochDay(billDay)) }

    LaunchedEffect(meterId) {
        if (meterId != null) {
            val st = app.repo.state(meterId)
            if (st != null) {
                val m = st.meter
                existing = m
                name = m.name; company = m.company; type = m.type; load = Fmt.kw(m.loadKw)
                utility = m.utility; gcv = if (m.gcv > 0) Math.round(m.gcv).toString() else ""
                referenceNo = m.referenceNo; customerId = m.customerId; meterNo = m.meterNo
                budget = if (m.budgetUnits > 0) m.budgetUnits.toString() else ""
                threePhase = m.threePhase; tou = m.timeOfUse; printed = m.printedStatus; filer = m.filer
                stRegistered = m.salesTaxRegistered; duty = m.electricityDuty; dutyTouched = true
                meterRent = if (m.meterRent > 0) Fmt.rate(m.meterRent) else ""
                val start = st.cycleStart?.let { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) } ?: YearMonth.now()
                anchorMonth = start
                for (i in 0 until 6) past[i] = st.months.firstOrNull { it.yearMonth == start.minusMonths(i.toLong()).toString() }?.units?.toString() ?: ""
            }
            loaded = true
        }
    }

    // Default electricity duty follows the company's province until the user changes it.
    LaunchedEffect(company, shop) {
        if (!dutyTouched) duty = tariff.company(company).electricityDutyDefault
    }

    ScreenScaffold(
        title = stringResource(if (isNew) R.string.add_meter else R.string.edit_meter),
        nav = nav,
        back = true,
        actions = {
            if (!isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_meter)) }
        },
    ) { pad ->
        if (!loaded) return@ScreenScaffold
        GasScope(isGas) {
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isNew) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isGas,
                        onClick = { if (isGas) { utility = "ELECTRICITY"; company = app.prefs.defaultCompany.takeIf { !tariff.isGas(it) } ?: "LESCO" } },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.Filled.Bolt, null) },
                    ) { Text(stringResource(R.string.utility_electricity)) }
                    SegmentedButton(
                        selected = isGas,
                        onClick = { if (!isGas) { utility = "GAS"; company = "SNGPL"; tou = false; if (printed == PrintedStatus.LIFELINE.name) printed = PrintedStatus.NOT_SURE.name } },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Filled.LocalFireDepartment, null) },
                    ) { Text(stringResource(R.string.utility_gas)) }
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                label = { Text(stringResource(R.string.meter_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (sug in if (isGas) listOf(R.string.sug_gas, R.string.sug_home, R.string.sug_upper) else listOf(R.string.sug_home, R.string.sug_shop, R.string.sug_upper)) {
                    val t = stringResource(sug)
                    FilterChip(selected = name == t, onClick = { name = t; if (sug == R.string.sug_shop) type = "SHOP" }, label = { Text(t) })
                }
            }

            if (!isGas) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ConsumerType.entries.forEachIndexed { i, t ->
                    SegmentedButton(selected = type == t.name, onClick = { type = t.name }, shape = SegmentedButtonDefaults.itemShape(i, 3), icon = { Icon(typeIcon(t), null) }) {
                        Text(typeLabel(t), maxLines = 1)
                    }
                }
            }

            ListItem(
                headlineContent = { Text(stringResource(if (isGas) R.string.gas_company else R.string.company)) },
                supportingContent = { Text(tariff.company(company).code + " · " + companyName(tariff.company(company))) },
                leadingContent = { CompanyBadge(company, 36.dp) },
                modifier = Modifier.clickable { showCompanies = true },
            )
            OutlinedTextField(
                value = referenceNo,
                onValueChange = { v -> referenceNo = v.asciiDigits().take(14) },
                label = { Text(stringResource(if (!isGas) R.string.reference_no else if (company == "SSGC") R.string.gas_customer_no else R.string.gas_consumer_no)) },
                supportingText = { Text(stringResource(if (!isGas) R.string.reference_no_edit_help else if (company == "SSGC") R.string.gas_number_help_ssgc else R.string.gas_number_help_sngpl)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (isGas) {
                OutlinedTextField(
                    value = meterNo,
                    onValueChange = { meterNo = it.take(16) },
                    label = { Text(stringResource(R.string.meter_no), maxLines = 1) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customerId,
                    onValueChange = { v -> customerId = v.asciiDigits().take(11) },
                    label = { Text(stringResource(R.string.customer_id), maxLines = 1) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = meterNo,
                    onValueChange = { meterNo = it.take(16) },
                    label = { Text(stringResource(R.string.meter_no), maxLines = 1) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            if (!isGas) OutlinedTextField(
                value = load,
                onValueChange = { v -> load = v.asciiDigits(".").take(6) },
                label = { Text(stringResource(R.string.sanctioned_load)) },
                supportingText = { Text(stringResource(R.string.sanctioned_load_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!isGas) {
                SwitchRow(stringResource(R.string.three_phase), null, threePhase) { threePhase = it }
                SwitchRow(stringResource(R.string.tou_meter), stringResource(R.string.tou_meter_help), tou) { tou = it }
            }

            if (isGas) {
                SectionTitle(stringResource(R.string.bill_status_q))
                Text(stringResource(R.string.gas_status_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for ((p, label) in listOf(PrintedStatus.PROTECTED to R.string.gas_protected, PrintedStatus.UNPROTECTED to R.string.gas_non_protected)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { printed = p.name }) {
                        RadioButton(selected = printed == p.name, onClick = { printed = p.name })
                        Text(stringResource(label))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { printed = PrintedStatus.NOT_SURE.name }) {
                    RadioButton(selected = printed == PrintedStatus.NOT_SURE.name, onClick = { printed = PrintedStatus.NOT_SURE.name })
                    Text(printedLabel(PrintedStatus.NOT_SURE))
                }
            } else if (!shop && !tou) {
                SectionTitle(stringResource(R.string.bill_status_q))
                Text(stringResource(R.string.bill_status_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (p in PrintedStatus.entries) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { printed = p.name }) {
                        RadioButton(selected = printed == p.name, onClick = { printed = p.name })
                        Text(printedLabel(p))
                    }
                }
            }

            if (isNew) {
                SectionTitle(stringResource(R.string.last_bill_section))
                OutlinedTextField(
                    value = billReading,
                    onValueChange = { v -> billReading = v.asciiDigits().take(8) },
                    label = { Text(stringResource(if (tou) R.string.last_bill_reading_off else R.string.last_bill_reading)) },
                    supportingText = { Text(if (isGas) stringResource(R.string.gas_reading_help) else str(R.string.last_bill_reading_help)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tou) {
                    OutlinedTextField(
                        value = billPeak,
                        onValueChange = { v -> billPeak = v.asciiDigits().take(8) },
                        label = { Text(stringResource(R.string.last_bill_reading_peak)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedButton(onClick = { showDate = true }) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.reading_date, Fmt.date(billDay, locale)))
                }
            }

            SectionTitle(str(R.string.past_units_section))
            Text(str(R.string.past_units_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (row in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0 until 2) {
                        val i = row * 2 + col
                        OutlinedTextField(
                            value = past[i],
                            onValueChange = { v -> past[i] = v.asciiDigits().take(6) },
                            label = { Text(Fmt.month(anchorMonth.minusMonths(i.toLong()), locale)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (isGas) {
                OutlinedTextField(
                    value = gcv,
                    onValueChange = { v -> gcv = v.asciiDigits().take(4) },
                    label = { Text(stringResource(R.string.gcv_label)) },
                    supportingText = { Text(stringResource(R.string.gcv_help, Math.round(tariff.company(company).gcv).toInt())) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!isGas) SectionTitle(stringResource(R.string.taxes_section))
            if (!isGas) SwitchRow(stringResource(R.string.filer), stringResource(R.string.filer_help), filer) { filer = it }
            if (shop) SwitchRow(stringResource(R.string.st_registered), stringResource(R.string.st_registered_help), stRegistered) { stRegistered = it }
            if (!isGas) SwitchRow(stringResource(R.string.electricity_duty), stringResource(R.string.electricity_duty_help), duty) { duty = it; dutyTouched = true }
            if (!isGas) OutlinedTextField(
                value = meterRent,
                onValueChange = { v -> meterRent = v.asciiDigits(".").take(7) },
                label = { Text(stringResource(R.string.meter_rent)) },
                supportingText = { Text(stringResource(R.string.meter_rent_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle(str(R.string.unit_budget))
            OutlinedTextField(
                value = budget,
                onValueChange = { v -> budget = v.asciiDigits().take(6) },
                label = { Text(str(R.string.unit_budget_label)) },
                supportingText = { Text(str(R.string.unit_budget_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                onClick = {
                    val kw = if (isGas) 1.0 else load.toDoubleOrNull()
                    val reading = billReading.toLongOrNull()
                    val peakReading = billPeak.toLongOrNull()
                    when {
                        name.isBlank() -> error = errName
                        kw == null || kw <= 0 || kw > 5000 -> error = errLoad
                        isNew && (reading == null || (tou && peakReading == null)) -> error = errReading
                        else -> {
                            val pastMap = (0 until 6).mapNotNull { i -> past[i].toIntOrNull()?.let { anchorMonth.minusMonths(i.toLong()) to it } }.toMap()
                            val base = existing ?: MeterEntity(name = name, company = company)
                            val m = base.copy(
                                name = name.trim(),
                                company = company,
                                type = if (isGas) "HOME" else type,
                                utility = utility,
                                gcv = if (isGas) gcv.toDoubleOrNull() ?: 0.0 else 0.0,
                                referenceNo = referenceNo,
                                customerId = customerId,
                                meterNo = meterNo.trim(),
                                budgetUnits = budget.toIntOrNull() ?: 0,
                                loadKw = kw,
                                threePhase = threePhase,
                                timeOfUse = tou && !isGas,
                                printedStatus = if (isGas) printed.takeIf { it != PrintedStatus.LIFELINE.name } ?: PrintedStatus.NOT_SURE.name
                                    else if (shop || tou) PrintedStatus.UNPROTECTED.name else printed,
                                filer = filer,
                                salesTaxRegistered = shop && stRegistered,
                                electricityDuty = duty && !isGas,
                                meterRent = meterRent.toDoubleOrNull() ?: 0.0,
                            )
                            scope.launch {
                                if (isNew) {
                                    app.repo.addMeter(m, reading!!, if (tou) peakReading else null, LocalDate.ofEpochDay(billDay), pastMap)
                                } else {
                                    app.repo.updateMeter(m, pastMap)
                                }
                                nav.popBackStack()
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(stringResource(R.string.save)) }
            Spacer(Modifier.height(24.dp))
        }
        }
    }

    if (showCompanies) {
        CompanyPicker(company, { company = it; showCompanies = false }, { showCompanies = false }, gas = isGas)
    }

    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = LocalDate.ofEpochDay(billDay).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { billDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    showDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = st) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_meter_q)) },
            text = { Text(stringResource(R.string.delete_meter_text)) },
            confirmButton = {
                TextButton(onClick = {
                    val m = existing
                    confirmDelete = false
                    if (m != null) scope.launch {
                        app.repo.deleteMeter(m)
                        nav.popBackStack(Routes.HOME, inclusive = false)
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun SwitchRow(title: String, help: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (help != null) Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
