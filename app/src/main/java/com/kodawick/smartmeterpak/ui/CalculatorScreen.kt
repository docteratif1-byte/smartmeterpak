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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Card
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.core.BillCalculator
import com.kodawick.smartmeterpak.core.Connection
import com.kodawick.smartmeterpak.core.ConsumerType
import com.kodawick.smartmeterpak.core.Tier
import com.kodawick.smartmeterpak.core.GasCalculator
import com.kodawick.smartmeterpak.core.Usage
import com.kodawick.smartmeterpak.core.Utility

/** Bill for any number of units or two readings, without saving anything. */
@Composable
fun CalculatorScreen(nav: NavController) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val tariff = app.tariff
    var type by rememberSaveable { mutableStateOf(ConsumerType.HOME.name) }
    var company by rememberSaveable { mutableStateOf(app.prefs.defaultCompany) }
    var load by rememberSaveable { mutableStateOf("2") }
    var threePhase by rememberSaveable { mutableStateOf(false) }
    var touOn by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf(Tier.UNPROTECTED.name) }
    /** UNITS, READINGS or DAILY. */
    var mode by rememberSaveable { mutableStateOf("UNITS") }
    val byReadings = mode == "READINGS"
    var perDay by rememberSaveable { mutableStateOf("") }
    var perDayPeak by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf("30") }
    var units by rememberSaveable { mutableStateOf("") }
    var peakUnits by rememberSaveable { mutableStateOf("") }
    var prev by rememberSaveable { mutableStateOf("") }
    var pres by rememberSaveable { mutableStateOf("") }
    var prevPeak by rememberSaveable { mutableStateOf("") }
    var presPeak by rememberSaveable { mutableStateOf("") }
    var filer by rememberSaveable { mutableStateOf(false) }
    var stRegistered by rememberSaveable { mutableStateOf(false) }
    var duty by rememberSaveable { mutableStateOf(false) }
    var dutyTouched by rememberSaveable { mutableStateOf(false) }
    var showCompanies by remember { mutableStateOf(false) }
    var gas by rememberSaveable { mutableStateOf(false) }
    var gasCompany by rememberSaveable { mutableStateOf("SNGPL") }
    var gasProtected by rememberSaveable { mutableStateOf(true) }
    var gcv by rememberSaveable { mutableStateOf("") }

    val ct = ConsumerType.valueOf(type)
    val tou = touOn && !gas
    LaunchedEffect(company) { if (!dutyTouched) duty = tariff.company(company).electricityDuty() }

    val dayCount = days.toIntOrNull()?.takeIf { it in 1..62 }
    val off: Int? = when (mode) {
        "READINGS" -> {
            val a = prev.toLongOrNull(); val b = pres.toLongOrNull()
            if (a != null && b != null && b >= a) (b - a).toInt() else null
        }
        "DAILY" -> perDay.toDoubleOrNull()?.let { d -> dayCount?.let { Math.round(d * it).toInt() } }
        else -> units.toIntOrNull()
    }
    val peak: Int = if (!tou) 0 else when (mode) {
        "READINGS" -> {
            val a = prevPeak.toLongOrNull(); val b = presPeak.toLongOrNull()
            if (a != null && b != null && b >= a) (b - a).toInt() else 0
        }
        "DAILY" -> perDayPeak.toDoubleOrNull()?.let { d -> dayCount?.let { Math.round(d * it).toInt() } } ?: 0
        else -> peakUnits.toIntOrNull() ?: 0
    }
    val kw = if (gas) 1.0 else load.toDoubleOrNull()?.takeIf { it > 0 && it <= 5000 }

    ScreenScaffold(title = str(R.string.calculator_title), nav = nav, bottomBar = true) { pad ->
        GasScope(gas) {
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !gas, onClick = { gas = false }, shape = SegmentedButtonDefaults.itemShape(0, 2), icon = { Icon(Icons.Filled.Bolt, null) }) {
                    Text(str(R.string.utility_electricity))
                }
                SegmentedButton(selected = gas, onClick = { gas = true }, shape = SegmentedButtonDefaults.itemShape(1, 2), icon = { Icon(Icons.Filled.LocalFireDepartment, null) }) {
                    Text(str(R.string.utility_gas))
                }
            }
            if (gas) {
                ListItem(
                    headlineContent = { Text(gasCompany, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(companyName(tariff.company(gasCompany))) },
                    leadingContent = { CompanyBadge(gasCompany) },
                    modifier = Modifier.clickable { showCompanies = true },
                )
                SectionTitle(str(R.string.calc_category))
                for ((p, label) in listOf(true to R.string.gas_protected, false to R.string.gas_non_protected)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { gasProtected = p }) {
                        RadioButton(selected = gasProtected == p, onClick = { gasProtected = p })
                        Text(str(label))
                    }
                }
                Text(str(R.string.gas_status_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                NumField(gcv, { gcv = it.take(4) }, str(R.string.gcv_label))
            }
            if (!gas) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ConsumerType.entries.forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = ct == t,
                        onClick = { type = t.name },
                        shape = SegmentedButtonDefaults.itemShape(i, 3),
                        icon = { Icon(typeIcon(t), null) },
                    ) { Text(typeLabel(t), maxLines = 1) }
                }
            }
            if (!gas) ListItem(
                headlineContent = { Text(company, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text(companyName(tariff.company(company))) },
                leadingContent = { CompanyBadge(company) },
                modifier = Modifier.clickable { showCompanies = true },
            )
            if (!gas) OutlinedTextField(
                value = load,
                onValueChange = { v -> load = v.asciiDigits(".").take(7) },
                label = { Text(str(R.string.sanctioned_load)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!gas) SwitchRow(str(R.string.three_phase), null, threePhase) { threePhase = it }
            if (!gas) SwitchRow(str(R.string.tou_meter), str(R.string.tou_meter_help), touOn) { touOn = it }

            if (!gas && ct == ConsumerType.HOME && !tou) {
                SectionTitle(str(R.string.calc_category))
                for ((t, label) in listOf(Tier.PROTECTED to R.string.tier_protected, Tier.UNPROTECTED to R.string.tier_unprotected, Tier.LIFELINE to R.string.tier_lifeline)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { category = t.name }) {
                        RadioButton(selected = category == t.name, onClick = { category = t.name })
                        Text(str(label))
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("UNITS" to R.string.calc_by_units, "READINGS" to R.string.calc_by_readings, "DAILY" to R.string.calc_by_daily).forEachIndexed { i, (m, label) ->
                    SegmentedButton(selected = mode == m, onClick = { mode = m }, shape = SegmentedButtonDefaults.itemShape(i, 3)) {
                        Text(if (gas && m == "UNITS") stringResource(R.string.m3_value, "").trim() else str(label), maxLines = 1)
                    }
                }
            }
            if (mode == "DAILY") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalField(perDay, { perDay = it }, str(if (tou) R.string.calc_daily_units_off else R.string.calc_daily_units), Modifier.weight(1.4f))
                    NumField(days, { days = it.take(2) }, str(R.string.calc_days), Modifier.weight(1f))
                }
                if (tou) DecimalField(perDayPeak, { perDayPeak = it }, str(R.string.calc_daily_units_peak))
                val d = perDay.toDoubleOrNull()
                if (d != null && dayCount != null && off != null) {
                    Text(
                        str(R.string.calc_daily_line, Fmt.decimal1(d + if (tou) (perDayPeak.toDoubleOrNull() ?: 0.0) else 0.0), dayCount, Fmt.units(off + peak)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(str(R.string.calc_daily_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (!byReadings) {
                NumField(units, { units = it }, str(if (tou) R.string.calc_units_off else R.string.units_consumed))
                if (tou) NumField(peakUnits, { peakUnits = it }, str(R.string.calc_units_peak))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(prev, { prev = it }, str(if (tou) R.string.previous_reading_off else R.string.previous_reading), Modifier.weight(1f))
                    NumField(pres, { pres = it }, str(if (tou) R.string.present_reading_off else R.string.present_reading), Modifier.weight(1f))
                }
                if (tou) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(prevPeak, { prevPeak = it }, str(R.string.previous_reading_peak), Modifier.weight(1f))
                    NumField(presPeak, { presPeak = it }, str(R.string.present_reading_peak), Modifier.weight(1f))
                }
                if (pres.isNotEmpty() && prev.isNotEmpty() && off == null) {
                    Text(str(R.string.err_present_lower), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }

            if (!gas) {
                SectionTitle(str(R.string.taxes_section))
                SwitchRow(str(R.string.filer), str(R.string.filer_help), filer) { filer = it }
                if (ct != ConsumerType.HOME) SwitchRow(str(R.string.st_registered), str(R.string.st_registered_help), stRegistered) { stRegistered = it }
                SwitchRow(str(R.string.electricity_duty), str(R.string.electricity_duty_help), duty) { duty = it; dutyTouched = true }
            }

            if (off != null && kw != null && off + peak > 0) {
                val total = off + peak
                val res = tariff.residential
                var tier = if (gas) (if (gasProtected) Tier.GAS_PROTECTED else Tier.GAS_NON_PROTECTED) else Tier.valueOf(category)
                var note: Int? = null
                if (tier == Tier.LIFELINE && (total > res.lifelineMaxUnits || kw > res.lifelineMaxLoadKw)) { tier = Tier.PROTECTED; note = R.string.calc_lifeline_note }
                if (tier == Tier.PROTECTED && total > res.protectedMaxUnits) { tier = Tier.UNPROTECTED; note = R.string.calc_protected_note }
                if (tier == Tier.GAS_PROTECTED && total > (tariff.gas?.protectedMaxM3 ?: 90)) note = R.string.gas_calc_protected_note
                val conn = if (gas) Connection(utility = Utility.GAS, gcv = gcv.toDoubleOrNull()?.takeIf { it in 500.0..1500.0 } ?: tariff.company(gasCompany).gcv) else Connection(
                    type = ct, loadKw = kw, threePhase = threePhase, timeOfUse = tou, filer = filer,
                    salesTaxRegistered = ct != ConsumerType.HOME && stRegistered, electricityDuty = duty,
                )
                val bill = remember(conn, off, peak, tier) { BillCalculator(tariff).estimate(conn, Usage(off, peak), tier, app.prefs.adjustments(tariff)) }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(str(R.string.calc_result, Fmt.units(total)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(money(bill.exactTotal), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(tierLabel(bill.tier))
                            slabText(bill)?.let { Pill(it) }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(str(R.string.avg_per_unit, Fmt.amount(bill.averagePerUnit)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        val lps = tariff.lateSurcharge
                        Text(
                            if (gas) str(R.string.gas_after_due_line, money(GasCalculator(tariff).afterDueDate(bill)))
                            else str(R.string.after_due_line, money(bill.afterDueDate(lps, 1)), money(bill.afterDueDate(lps))),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                note?.let { Text(str(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                BreakdownCard(bill)
                Text(str(if (gas) R.string.gas_estimate_note else R.string.estimate_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(str(R.string.calc_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Disclaimer()
        }
        }
    }
    if (showCompanies) {
        if (gas) CompanyPicker(gasCompany, { gasCompany = it; showCompanies = false }, { showCompanies = false }, gas = true)
        else CompanyPicker(company, { company = it; showCompanies = false }, { showCompanies = false })
    }
}

private fun com.kodawick.smartmeterpak.core.Company.electricityDuty() = electricityDutyDefault

@Composable
fun DecimalField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.asciiDigits(".").take(7)) },
        label = { Text(label, maxLines = 1) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier,
    )
}

@Composable
fun NumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.asciiDigits().take(8)) },
        label = { Text(label, maxLines = 1) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier,
    )
}
