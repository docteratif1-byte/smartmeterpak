@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.kodawick.smartmeterpak.core.BillCalculator
import com.kodawick.smartmeterpak.core.CategoryRules
import com.kodawick.smartmeterpak.core.PitcBill
import com.kodawick.smartmeterpak.core.Tier
import com.kodawick.smartmeterpak.core.Usage
import com.kodawick.smartmeterpak.data.BillEntity
import com.kodawick.smartmeterpak.domain.MeterState
import com.kodawick.smartmeterpak.notify.BillAlerts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

private enum class BillSort { NEWEST, OLDEST, HIGHEST, LOWEST }

/** A saved bill with what it is compared against. */
private data class BillRow(val bill: BillEntity, val meter: MeterState, val change: Double?)

private fun rowsOf(states: List<MeterState>): List<BillRow> = states.flatMap { s ->
    val sorted = s.bills.sortedByDescending { it.billMonth }
    sorted.mapIndexed { i, b -> BillRow(b, s, percentChange(b.amount, sorted.getOrNull(i + 1)?.amount)) }
}

@Composable
fun SavedBillsScreen(nav: NavController, states: List<MeterState>?, meterFilter: Long) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    val scope = rememberCoroutineScope()
    val locale = currentLocale()
    var query by rememberSaveable { mutableStateOf("") }
    var meter by rememberSaveable { mutableLongStateOf(meterFilter) }
    var sort by rememberSaveable { mutableStateOf(BillSort.NEWEST.name) }
    var showSort by remember { mutableStateOf(false) }
    val all = rowsOf(states.orEmpty())
    val shown = all
        .filter { meter <= 0 || it.meter.meter.id == meter }
        .filter { r ->
            val q = query.trim()
            q.isEmpty() || r.meter.meter.name.contains(q, true) || r.meter.meter.company.contains(q, true) ||
                r.bill.billMonth.contains(q) || Fmt.month(YearMonth.parse(r.bill.billMonth), locale).contains(q, true) ||
                Fmt.rupees(r.bill.amount).replace(",", "").contains(q.replace(",", ""))
        }
        .let { l ->
            when (BillSort.valueOf(sort)) {
                BillSort.NEWEST -> l.sortedWith(compareByDescending<BillRow> { it.bill.billMonth }.thenBy { it.meter.meter.name })
                BillSort.OLDEST -> l.sortedWith(compareBy<BillRow> { it.bill.billMonth }.thenBy { it.meter.meter.name })
                BillSort.HIGHEST -> l.sortedByDescending { it.bill.amount }
                BillSort.LOWEST -> l.sortedBy { it.bill.amount }
            }
        }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(BillCsv.build(shown.map { r -> r.meter to r.bill }).toByteArray()) } }.isSuccess
            }
            Toast.makeText(ctx, ctx.getString(if (ok) R.string.export_done else R.string.export_failed), Toast.LENGTH_SHORT).show()
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.saved_bills),
        nav = nav,
        back = true,
        actions = {
            IconButton(onClick = { nav.navigate(Routes.CHECK) }) { Icon(Icons.Filled.CloudDownload, stringResource(R.string.check_online_bill)) }
            IconButton(onClick = { showSort = true }) { Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.sort)) }
            DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                for ((s, label) in listOf(BillSort.NEWEST to R.string.sort_newest, BillSort.OLDEST to R.string.sort_oldest, BillSort.HIGHEST to R.string.sort_highest, BillSort.LOWEST to R.string.sort_lowest)) {
                    DropdownMenuItem(text = { Text(stringResource(label), fontWeight = if (sort == s.name) FontWeight.Bold else null) }, onClick = { sort = s.name; showSort = false })
                }
            }
            IconButton(enabled = shown.isNotEmpty(), onClick = { export.launch("smart-meter-pak-bills.csv") }) { Icon(Icons.Filled.FileDownload, stringResource(R.string.export_csv)) }
        },
        fab = {
            if (!states.isNullOrEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate(Routes.billNew(if (meter > 0) meter else -1L)) },
                    icon = { Icon(Icons.Filled.Add, null) },
                    text = { Text(stringResource(R.string.add_bill)) },
                )
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(30) },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(stringResource(R.string.search_bills)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (states.orEmpty().size > 1) item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = meter <= 0, onClick = { meter = -1L }, label = { Text(stringResource(R.string.all_connections)) })
                    for (s in states.orEmpty()) FilterChip(selected = meter == s.meter.id, onClick = { meter = s.meter.id }, label = { Text(s.meter.name) })
                }
            }
            if (shown.isNotEmpty()) item {
                Text(
                    stringResource(R.string.bills_summary, shown.size, money(shown.sumOf { it.bill.amount }), money(shown.map { it.bill.amount }.average())),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (all.isEmpty()) item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.no_saved_bills), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.no_saved_bills_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { nav.navigate(Routes.CHECK) }) {
                            Icon(Icons.Filled.CloudDownload, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.check_online_bill))
                        }
                    }
                }
            }
            items(shown, key = { it.bill.id }) { r -> BillRowCard(r) { nav.navigate(Routes.billDetail(r.bill.id)) } }
            item { Disclaimer() }
        }
    }
}

@Composable
private fun BillRowCard(r: BillRow, onClick: () -> Unit) = GasScope(r.meter.isGas) {
    val locale = currentLocale()
    val b = r.bill
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CompanyBadge(r.meter.meter.company, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(Fmt.month(YearMonth.parse(b.billMonth), locale), fontWeight = FontWeight.SemiBold)
                Text(
                    r.meter.meter.name + (b.units?.let { " · " + str(R.string.units_short, Fmt.units(it)) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                val extra = listOfNotNull(
                    b.dueDay?.let { stringResource(R.string.due_on, Fmt.shortDate(it, locale)) },
                    stringResource(sourceLabel(b.source)),
                    if (b.paidAmount != null && b.source != "HISTORY") stringResource(R.string.paid) else null,
                ).joinToString("  ·  ")
                Text(extra, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(b.amount), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                r.change?.let { ChangeBadge(it) }
            }
        }
    }
}

@Composable
fun ChangeBadge(change: Double) {
    val up = change >= 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (up) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, tint = if (up) Brand.Danger else Brand.Success, modifier = Modifier.size(14.dp))
        Text(Fmt.pct0(kotlin.math.abs(change)), style = MaterialTheme.typography.labelSmall, color = if (up) Brand.Danger else Brand.Success)
    }
}

fun sourceLabel(source: String): Int = when (source) {
    "PITC" -> R.string.source_online
    "HISTORY" -> R.string.source_history
    else -> R.string.source_manual
}

@Composable
fun BillDetailScreen(nav: NavController, states: List<MeterState>?, billId: Long, openPay: Boolean = false) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    val scope = rememberCoroutineScope()
    val locale = currentLocale()
    val s = states?.firstOrNull { st -> st.bills.any { it.id == billId } }
    val b = s?.bills?.firstOrNull { it.id == billId }
    var confirmDelete by remember { mutableStateOf(false) }
    var showPay by remember { mutableStateOf(openPay) }

    ScreenScaffold(
        title = stringResource(R.string.bill_title),
        nav = nav,
        back = true,
        actions = {
            if (b != null && s != null) {
                IconButton(onClick = { shareText(ctx, BillCsv.shareText(ctx, s, b, locale)) }) { Icon(Icons.Filled.Share, stringResource(R.string.share)) }
                IconButton(onClick = { nav.navigate(Routes.billNew(s.meter.id, b.id)) }) { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) }
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
            }
        },
    ) { pad ->
        if (b == null || s == null) return@ScreenScaffold
        val ym = YearMonth.parse(b.billMonth)
        GasScope(s.isGas) {
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.meter.name + " · " + s.meter.company, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(Fmt.month(ym, locale), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(money(b.amount), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(stringResource(R.string.payable_within_due), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.height(6.dp))
                    Pill(stringResource(sourceLabel(b.source)))
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp)) {
                    b.dueDay?.let { KeyValue(stringResource(R.string.due_date), Fmt.date(it, locale)) }
                    b.payableAfterDue?.let { KeyValue(stringResource(R.string.payable_after_due), money(it)) }
                    b.units?.let { KeyValue(str(R.string.units_consumed), Fmt.units(it)) }
                    b.previousReading?.let { KeyValue(stringResource(R.string.previous_reading), Fmt.units(it)) }
                    b.presentReading?.let { KeyValue(stringResource(R.string.present_reading), Fmt.units(it)) }
                    b.readingDay?.let { KeyValue(stringResource(R.string.reading_date_label), Fmt.date(it, locale)) }
                    b.issueDay?.let { KeyValue(stringResource(R.string.issue_date), Fmt.date(it, locale)) }
                    b.currentBill?.let { KeyValue(stringResource(R.string.current_bill), money(it)) }
                    b.arrears?.let { if (it != 0.0) KeyValue(stringResource(R.string.arrears), money(it)) }
                    b.taxes?.let { KeyValue(stringResource(R.string.taxes_total), money(it)) }
                    b.fpa?.let { KeyValue(stringResource(R.string.line_fpa), money(it)) }
                    if (b.consumerName.isNotBlank()) KeyValue(stringResource(R.string.consumer_name), b.consumerName)
                    if (s.meter.referenceNo.isNotBlank()) KeyValue(stringResource(R.string.reference_no), s.meter.referenceNo)
                    b.paidAmount?.let { KeyValue(stringResource(R.string.paid), money(it)) }
                }
            }
            // How the app's estimate compares, so the user can spot an odd bill.
            val units = b.units
            if (units != null && units > 0 && !s.connection.timeOfUse) {
                val history = s.months.filter { it.yearMonth < b.billMonth }.sortedByDescending { it.yearMonth }.map { it.units }
                val tier = if (s.isGas) {
                    if (s.meter.printedStatus == "PROTECTED") Tier.GAS_PROTECTED else Tier.GAS_NON_PROTECTED
                } else CategoryRules.resolve(app.tariff.residential, s.printed, history, units, s.connection.loadKw).tier
                val est = remember(b.id, units) { BillCalculator(app.tariff).estimate(s.connection, Usage(units), tier, app.prefs.adjustments(app.tariff)) }
                val base = b.currentBill ?: b.amount
                Text(
                    str(R.string.estimate_compare, Fmt.units(units), money(est.exactTotal), money(base)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(stringResource(R.string.estimate_compare_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (b.paidAmount == null && b.source != "HISTORY") {
                Button(onClick = { showPay = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.AccountBalanceWallet, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.pay_bill_amount, money(Payments.amountToday(b))))
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (b.paidAmount == null) {
                    OutlinedButton(onClick = { scope.launch { app.repo.saveBill(b.copy(paidAmount = b.amount)); BillAlerts.scheduleAll(ctx) } }) { Text(stringResource(R.string.mark_paid)) }
                } else {
                    OutlinedButton(onClick = { scope.launch { app.repo.saveBill(b.copy(paidAmount = null)); BillAlerts.scheduleAll(ctx) } }) { Text(stringResource(R.string.mark_unpaid)) }
                }
                if (s.meter.referenceNo.isNotBlank() && (PitcBill.pagePath(s.meter.company) != null || com.kodawick.smartmeterpak.core.GasBill.pageUrl(s.meter.company, "") != null)) {
                    OutlinedButton(onClick = { nav.navigate(Routes.fetch(s.meter.company, "refno", s.meter.referenceNo, "", s.meter.id)) }) {
                        Icon(Icons.Filled.CloudDownload, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.check_online_short))
                    }
                }
            }
            Disclaimer()
        }
        }
    }

    if (showPay && b != null && s != null) {
        GasScope(s.isGas) { PayBillDialog(s, b) { showPay = false } }
    }
    if (confirmDelete && b != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_bill_q)) },
            text = { Text(stringResource(R.string.delete_bill_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { app.repo.deleteBill(b); BillAlerts.scheduleAll(ctx); nav.popBackStack() }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Type a bill from paper (or edit a saved one). */
@Composable
fun ManualBillScreen(nav: NavController, states: List<MeterState>?, meterId: Long, editId: Long) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    val scope = rememberCoroutineScope()
    val locale = currentLocale()
    val list = states.orEmpty()
    var meter by rememberSaveable { mutableLongStateOf(if (meterId > 0) meterId else list.firstOrNull()?.meter?.id ?: -1L) }
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var units by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var after by rememberSaveable { mutableStateOf("") }
    var arrears by rememberSaveable { mutableStateOf("") }
    var dueDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf<BillEntity?>(null) }
    var loaded by remember { mutableStateOf(editId <= 0) }

    LaunchedEffect(editId) {
        if (editId > 0) {
            app.repo.bill(editId)?.let { b ->
                existing = b; meter = b.meterId; month = b.billMonth
                units = b.units?.toString() ?: ""; amount = Fmt.rupees(b.amount).replace(",", "")
                after = b.payableAfterDue?.let { Fmt.rupees(it).replace(",", "") } ?: ""
                arrears = b.arrears?.let { Fmt.rupees(it).replace(",", "") } ?: ""
                dueDay = b.dueDay
            }
            loaded = true
        }
    }

    ScreenScaffold(title = stringResource(if (editId > 0) R.string.edit_bill else R.string.add_bill), nav = nav, back = true) { pad ->
        if (!loaded) return@ScreenScaffold
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (list.isEmpty()) {
                Text(stringResource(R.string.add_connection_first))
                Button(onClick = { nav.navigate(Routes.METER_NEW) }) { Text(stringResource(R.string.add_meter)) }
                return@Column
            }
            SectionTitle(stringResource(R.string.connection))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in list) FilterChip(selected = meter == s.meter.id, onClick = { meter = s.meter.id }, label = { Text(s.meter.name + " · " + s.meter.company) })
            }
            SectionTitle(stringResource(R.string.bill_month))
            val ym = YearMonth.parse(month)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = ym.minusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.previous_month)) }
                Text(Fmt.month(ym, locale), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(enabled = ym < YearMonth.now().plusMonths(1), onClick = { month = ym.plusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.next_month)) }
            }
            GasScope(list.firstOrNull { it.meter.id == meter }?.isGas == true) { NumField(units, { units = it }, str(R.string.units_consumed)) }
            MoneyField(amount, { amount = it }, stringResource(R.string.payable_within_due))
            MoneyField(after, { after = it }, stringResource(R.string.payable_after_due))
            MoneyField(arrears, { arrears = it }, stringResource(R.string.arrears))
            OutlinedButton(onClick = { showDate = true }) {
                Icon(Icons.Filled.CalendarMonth, null)
                Spacer(Modifier.width(8.dp))
                Text(dueDay?.let { stringResource(R.string.due_date_value, Fmt.date(it, locale)) } ?: stringResource(R.string.set_due_date))
            }
            HorizontalDivider()
            val amt = amount.toDoubleOrNull()
            Button(
                enabled = meter > 0 && amt != null,
                onClick = {
                    val base = existing ?: BillEntity(meterId = meter, billMonth = month, amount = amt!!)
                    val b = base.copy(
                        meterId = meter, billMonth = month, amount = amt!!, units = units.toIntOrNull(),
                        payableAfterDue = after.toDoubleOrNull(), arrears = arrears.toDoubleOrNull(), dueDay = dueDay,
                        source = if (existing?.source == "PITC") "PITC" else "MANUAL",
                    )
                    scope.launch {
                        val id = app.repo.saveBill(b)
                        BillAlerts.afterSave(ctx, meter, id)
                        nav.popBackStack()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(stringResource(R.string.save)) }
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (dueDay ?: LocalDate.now().plusDays(7).toEpochDay()) * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dueDay = it / 86_400_000L }
                    showDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
fun MoneyField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.asciiDigits(".").take(10)) },
        label = { Text(label, maxLines = 1) },
        prefix = { Text("Rs ") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier,
    )
}
