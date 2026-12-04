@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.BuildConfig
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.core.TariffSource
import com.kodawick.smartmeterpak.data.Backup
import com.kodawick.smartmeterpak.data.ReminderMode
import com.kodawick.smartmeterpak.notify.BillAlerts
import com.kodawick.smartmeterpak.notify.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.format.TextStyle

const val CONTACT_EMAIL = "kodawick4+smartmeterpak@gmail.com"
const val PRIVACY_URL = "https://smartmeterpak.onrender.com/privacy.html"

@Composable
fun SettingsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    val prefs = app.prefs
    prefs.version.collectAsState().value
    val locale = currentLocale()
    var showTime by remember { mutableStateOf(false) }
    var showDay by remember { mutableStateOf(false) }
    var showAdj by remember { mutableStateOf(false) }

    fun setMode(m: ReminderMode) { prefs.reminderMode = m; Reminders.schedule(ctx) }

    var showName by remember { mutableStateOf(false) }
    var showCompanies by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val scope = rememberCoroutineScope()
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(Backup.export(app.db).toByteArray()) } }.isSuccess
            }
            Toast.makeText(ctx, ctx.getString(if (ok) R.string.backup_done else R.string.backup_failed), Toast.LENGTH_SHORT).show()
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }

    ScreenScaffold(title = stringResource(R.string.nav_settings), nav = nav, bottomBar = true) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            SectionTitle(stringResource(R.string.profile))
            ListItem(
                headlineContent = { Text(stringResource(R.string.your_name)) },
                supportingContent = { Text(prefs.userName.ifBlank { stringResource(R.string.your_name_help) }) },
                leadingContent = { Icon(Icons.Filled.Person, null) },
                modifier = Modifier.clickable { showName = true },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.default_company)) },
                supportingContent = { Text(prefs.defaultCompany + " · " + companyName(app.tariff.company(prefs.defaultCompany))) },
                leadingContent = { CompanyBadge(prefs.defaultCompany, 32.dp) },
                modifier = Modifier.clickable { showCompanies = true },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.theme))
            for ((t, label) in listOf("SYSTEM" to R.string.theme_system, "LIGHT" to R.string.theme_light, "DARK" to R.string.theme_dark)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { prefs.theme = t }) {
                    RadioButton(selected = prefs.theme == t, onClick = { prefs.theme = t })
                    Text(stringResource(label))
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.language))
            val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            val langs = listOf("" to R.string.lang_system, "en" to R.string.lang_english, "ur" to R.string.lang_urdu)
            for ((tag, label) in langs) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                }) {
                    RadioButton(selected = current.startsWith(tag) && (tag.isNotEmpty() || current.isEmpty()), onClick = {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                    })
                    Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(label))
                }
            }

            SectionTitle(stringResource(R.string.urdu_font))
            for ((f, label) in listOf("NASTALEEQ" to R.string.urdu_font_nastaleeq, "SIMPLE" to R.string.urdu_font_simple)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { prefs.urduFont = f }) {
                    RadioButton(selected = prefs.urduFont == f, onClick = { prefs.urduFont = f })
                    Text(stringResource(label))
                }
            }
            Text(stringResource(R.string.urdu_font_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp))

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.reminders))
            for ((m, label) in listOf(ReminderMode.OFF to R.string.rem_off, ReminderMode.DAILY to R.string.rem_daily, ReminderMode.WEEKLY to R.string.rem_weekly)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { setMode(m) }) {
                    RadioButton(selected = prefs.reminderMode == m, onClick = { setMode(m) })
                    Text(stringResource(label))
                }
            }
            if (prefs.reminderMode != ReminderMode.OFF) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 12.dp)) {
                    if (prefs.reminderMode == ReminderMode.WEEKLY) {
                        OutlinedButton(onClick = { showDay = true }) {
                            Text(DayOfWeek.of(prefs.reminderWeekday).getDisplayName(TextStyle.FULL, locale))
                        }
                    }
                    OutlinedButton(onClick = { showTime = true }) { Text(timeLabel(prefs.reminderHour)) }
                }
            }
            SwitchRow(stringResource(R.string.slab_alerts), stringResource(R.string.slab_alerts_help), prefs.slabAlerts) { prefs.slabAlerts = it }
            SwitchRow(stringResource(R.string.due_reminders), stringResource(R.string.due_reminders_help), prefs.dueReminders) {
                prefs.dueReminders = it; scope.launch { BillAlerts.scheduleAll(ctx) }
            }
            SwitchRow(stringResource(R.string.increase_alerts), stringResource(R.string.increase_alerts_help), prefs.increaseAlerts) { prefs.increaseAlerts = it }
            ListItem(
                headlineContent = { Text(stringResource(R.string.system_notification_settings)) },
                leadingContent = { Icon(Icons.Filled.Notifications, null) },
                modifier = Modifier.clickable {
                    val i = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    runCatching { ctx.startActivity(i) }
                },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.rates))
            val adj = prefs.adjustments(app.tariff)
            ListItem(
                headlineContent = { Text(stringResource(R.string.monthly_adjustments)) },
                supportingContent = {
                    Text(stringResource(R.string.adjustments_value, Fmt.rate(adj.fpaPerUnit), Fmt.rate(adj.qtaPerUnit)) +
                        if (prefs.fpaOverride != null || prefs.qtaOverride != null) "\n" + stringResource(R.string.custom_values) else "")
                },
                leadingContent = { Icon(Icons.Filled.Speed, null) },
                modifier = Modifier.clickable { showAdj = true },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.rates_and_sources)) },
                supportingContent = { Text(stringResource(R.string.tariff_version, Fmt.isoDate(app.tariff.checkedOn, locale))) },
                leadingContent = { Icon(Icons.Filled.Info, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clickable { nav.navigate(Routes.SOURCES) },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.your_data))
            ListItem(
                headlineContent = { Text(stringResource(R.string.backup)) },
                supportingContent = { Text(stringResource(R.string.backup_help)) },
                leadingContent = { Icon(Icons.Filled.Backup, null) },
                modifier = Modifier.clickable { backup.launch("smart-meter-pak-backup-${java.time.LocalDate.now()}.json") },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.restore)) },
                supportingContent = { Text(stringResource(R.string.restore_help)) },
                leadingContent = { Icon(Icons.Filled.Restore, null) },
                modifier = Modifier.clickable { restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.delete_all), color = MaterialTheme.colorScheme.error) },
                supportingContent = { Text(stringResource(R.string.delete_all_help)) },
                leadingContent = { Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                modifier = Modifier.clickable { confirmWipe = true },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            ListItem(
                headlineContent = { Text(stringResource(R.string.about)) },
                supportingContent = { Text(stringResource(R.string.about_short)) },
                leadingContent = { Icon(painterResource(R.drawable.ic_bolt), null, tint = Color.Unspecified, modifier = Modifier.size(24.dp)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clickable { nav.navigate(Routes.ABOUT) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.privacy_policy)) },
                leadingContent = { Icon(Icons.Filled.Lock, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clickable { nav.navigate(Routes.PRIVACY) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.terms)) },
                leadingContent = { Icon(Icons.Filled.Gavel, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clickable { nav.navigate(Routes.TERMS) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.contact_us)) },
                supportingContent = { Text(CONTACT_EMAIL) },
                leadingContent = { Icon(Icons.Filled.Email, null) },
                modifier = Modifier.clickable {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$CONTACT_EMAIL")).putExtra(Intent.EXTRA_SUBJECT, "Smart Meter Pak")) }
                },
            )
            Disclaimer(Modifier.padding(top = 8.dp))
        }
    }

    if (showName) {
        var name by remember { mutableStateOf(prefs.userName) }
        AlertDialog(
            onDismissRequest = { showName = false },
            title = { Text(stringResource(R.string.your_name)) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, singleLine = true, label = { Text(stringResource(R.string.your_name_help)) }) },
            confirmButton = { TextButton(onClick = { prefs.userName = name; showName = false }) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton(onClick = { showName = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showCompanies) {
        CompanyPicker(prefs.defaultCompany, { prefs.defaultCompany = it; showCompanies = false }, { showCompanies = false })
    }
    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text(stringResource(R.string.restore_q)) },
            text = { Text(stringResource(R.string.restore_text)) },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri = null
                    scope.launch {
                        val n = withContext(Dispatchers.IO) {
                            runCatching {
                                val json = ctx.contentResolver.openInputStream(uri)?.use { input ->
                                    // Read at most MAX_BYTES + 1 so a huge file is refused without filling memory.
                                    val bytes = input.readNBytesCompat(Backup.MAX_BYTES + 1)
                                    require(bytes.size <= Backup.MAX_BYTES) { "Backup too large" }
                                    bytes.toString(Charsets.UTF_8)
                                } ?: error("empty")
                                val codes = (app.tariff.companies + app.tariff.gasCompanies).map { it.code }.toSet()
                                Backup.restore(app.db, json, codes)
                            }.getOrNull()
                        }
                        if (n != null) BillAlerts.scheduleAll(ctx)
                        Toast.makeText(ctx, if (n != null) ctx.getString(R.string.restore_done, n) else ctx.getString(R.string.restore_failed), Toast.LENGTH_LONG).show()
                    }
                }) { Text(stringResource(R.string.restore)) }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text(stringResource(R.string.delete_all_q)) },
            text = { Text(stringResource(R.string.delete_all_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmWipe = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            app.repo.deleteEverything()
                            java.io.File(ctx.cacheDir, "shared").deleteRecursively()
                        }
                        prefs.clearAll()
                        clearWebData(ctx)
                        Reminders.schedule(ctx)
                        BillAlerts.scheduleAll(ctx)
                        Toast.makeText(ctx, ctx.getString(R.string.delete_all_done), Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showTime) {
        AlertDialog(
            onDismissRequest = { showTime = false },
            title = { Text(stringResource(R.string.reminder_time)) },
            text = {
                LazyColumn {
                    items((6..23).toList()) { h ->
                        ListItem(
                            headlineContent = { Text(timeLabel(h)) },
                            leadingContent = { RadioButton(selected = prefs.reminderHour == h, onClick = null) },
                            modifier = Modifier.clickable {
                                prefs.reminderHour = h; prefs.reminderMinute = 0; Reminders.schedule(ctx); showTime = false
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showDay) {
        AlertDialog(
            onDismissRequest = { showDay = false },
            title = { Text(stringResource(R.string.reminder_day)) },
            text = {
                Column {
                    for (d in DayOfWeek.values()) {
                        ListItem(
                            headlineContent = { Text(d.getDisplayName(TextStyle.FULL, locale)) },
                            leadingContent = { RadioButton(selected = prefs.reminderWeekday == d.value, onClick = null) },
                            modifier = Modifier.clickable { prefs.reminderWeekday = d.value; Reminders.schedule(ctx); showDay = false },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDay = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showAdj) {
        var fpa by remember { mutableStateOf(prefs.fpaOverride?.let { Fmt.rate(it) } ?: Fmt.rate(app.tariff.fpa.perUnit)) }
        var qta by remember { mutableStateOf(prefs.qtaOverride?.let { Fmt.rate(it) } ?: Fmt.rate(app.tariff.qta.perUnit)) }
        AlertDialog(
            onDismissRequest = { showAdj = false },
            title = { Text(stringResource(R.string.monthly_adjustments)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.adjustments_help), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = fpa,
                        onValueChange = { v -> fpa = v.asciiDigits(".-").take(8) },
                        label = { Text(stringResource(R.string.line_fpa)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = qta,
                        onValueChange = { v -> qta = v.asciiDigits(".-").take(8) },
                        label = { Text(stringResource(R.string.line_qta)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                    TextButton(onClick = {
                        prefs.fpaOverride = null; prefs.qtaOverride = null; showAdj = false
                    }) { Text(stringResource(R.string.reset_to_nepra, Fmt.rate(app.tariff.fpa.perUnit), Fmt.rate(app.tariff.qta.perUnit))) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val f = fpa.toDoubleOrNull()
                    val q = qta.toDoubleOrNull()
                    prefs.fpaOverride = if (f == null || f == app.tariff.fpa.perUnit) null else f
                    prefs.qtaOverride = if (q == null || q == app.tariff.qta.perUnit) null else q
                    showAdj = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showAdj = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun timeLabel(hour: Int): String {
    val h12 = if (hour % 12 == 0) 12 else hour % 12
    return stringResource(if (hour < 12) R.string.time_am else R.string.time_pm, h12)
}

@Composable
fun SourcesScreen(nav: NavController) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val t = app.tariff
    val locale = currentLocale()
    ScreenScaffold(title = stringResource(R.string.rates_and_sources), nav = nav, back = true) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(stringResource(R.string.sources_intro, Fmt.isoDate(t.checkedOn, locale)), style = MaterialTheme.typography.bodyMedium)
            }
            item {
                RateCard(stringResource(R.string.rc_residential), listOf(
                    stringResource(R.string.rc_lifeline) to t.residential.lifelineSlabs.joinToString("  ·  ") { "≤${it.upTo}: ${Fmt.rate(it.rate)}" },
                    stringResource(R.string.rc_protected) to t.residential.protectedSlabs.joinToString("  ·  ") { "≤${it.upTo}: ${Fmt.rate(it.rate)} (+${Fmt.rupees(it.fixedPerKw)}/kW)" },
                    stringResource(R.string.rc_unprotected) to t.residential.unprotectedSlabs.joinToString("\n") { (if (it.upTo == null) ">700" else "≤${it.upTo}") + ": ${Fmt.rate(it.rate)} (+${Fmt.rupees(it.fixedPerKw)}/kW)" },
                    stringResource(R.string.rc_tou) to "${Fmt.rate(t.residential.tou.peakRate)} / ${Fmt.rate(t.residential.tou.offPeakRate)} (+${Fmt.rupees(t.residential.tou.fixedPerKw)}/kW × 50%)",
                ), t.source("sro279"))
            }
            item {
                RateCard(stringResource(R.string.rc_commercial), listOf(
                    stringResource(R.string.rc_shop_small) to "${Fmt.rate(t.commercial.smallRate)} + Rs ${Fmt.rupees(t.commercial.smallFixedPerConnection)}",
                    stringResource(R.string.rc_shop_large) to "${Fmt.rate(t.commercial.largeRate)} (+${Fmt.rupees(t.commercial.largeFixedPerKw)}/kW × 25%)",
                    stringResource(R.string.rc_tou) to "${Fmt.rate(t.commercial.tou.peakRate)} / ${Fmt.rate(t.commercial.tou.offPeakRate)}",
                ), t.source("iesco-guide"))
            }
            item {
                RateCard(stringResource(R.string.line_fcs), listOf(
                    stringResource(R.string.rc_unprotected) to Fmt.rate(t.fcs.unprotected),
                    stringResource(R.string.rc_protected) to Fmt.rate(t.fcs.protectedRate),
                    stringResource(R.string.rc_lifeline) to Fmt.rate(t.fcs.lifeline),
                ), t.source("fcs-2023"))
            }
            item { RateCard(stringResource(R.string.line_fpa), listOf(stringResource(R.string.rc_per_unit) to Fmt.rate(t.fpa.perUnit)), t.source(t.fpa.sourceId)) }
            item { RateCard(stringResource(R.string.line_qta), listOf(stringResource(R.string.rc_per_unit) to Fmt.rate(t.qta.perUnit)), t.source(t.qta.sourceId)) }
            item { RateCard(stringResource(R.string.line_gst), listOf(stringResource(R.string.rc_rate) to Fmt.percent(t.taxes.gst)), t.source("sales-tax-act")) }
            item { RateCard(stringResource(R.string.line_ed), listOf(stringResource(R.string.rc_rate) to Fmt.percent(t.taxes.electricityDuty)), t.source("ed-punjab-2026")) }
            item {
                RateCard(stringResource(R.string.line_income_tax), listOf(
                    stringResource(R.string.type_home) to stringResource(R.string.rc_it_home, Fmt.percent(t.taxes.incomeTaxDomesticRate), Fmt.rupees(t.taxes.incomeTaxDomesticThreshold)),
                    stringResource(R.string.type_shop) to stringResource(R.string.rc_it_shop),
                ), t.source("itax-235"))
            }
            item {
                RateCard(stringResource(R.string.line_extra_tax), listOf(
                    stringResource(R.string.line_further_tax) to Fmt.percent(t.taxes.furtherTax),
                    stringResource(R.string.line_extra_tax) to t.taxes.extraTaxBands.joinToString("  ·  ") { (if (it.upTo == null) ">" else "≤") + Fmt.rupees(it.upTo ?: 50000.0) + ": " + Fmt.percent(it.rate) },
                ), t.source("sro1222"))
            }
            item { SectionTitle(stringResource(R.string.coming_changes)) }
            items(t.upcoming) { id -> t.source(id)?.let { SourceLink(it) } }
            item { SectionTitle(stringResource(R.string.all_sources)) }
            items(t.sources, key = { it.id }) { SourceLink(it) }
            item { Disclaimer() }
        }
    }
}

@Composable
private fun RateCard(title: String, rows: List<Pair<String, String>>, source: TariffSource?) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            for ((k, v) in rows) {
                Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
            }
            if (source != null) {
                Spacer(Modifier.height(4.dp))
                SourceLink(source)
            }
        }
    }
}

@Composable
private fun SourceLink(s: TariffSource) {
    val ctx = LocalContext.current
    val locale = currentLocale()
    Column(Modifier.fillMaxWidth().clickable {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url))) }
    }.padding(vertical = 4.dp)) {
        Text(s.title, style = MaterialTheme.typography.bodySmall)
        Text(
            s.publisher + " · " + Fmt.isoDate(s.date, locale),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
fun AboutScreen(nav: NavController) {
    val ctx = LocalContext.current
    var showLicence by remember { mutableStateOf(false) }
    ScreenScaffold(title = stringResource(R.string.about), nav = nav, back = true) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(72.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.version_fmt, BuildConfig.VERSION_NAME), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.about_text), textAlign = TextAlign.Center)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.made_by), style = MaterialTheme.typography.labelLarge)
                    Text("KodaWick", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
            OutlinedButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$CONTACT_EMAIL")).putExtra(Intent.EXTRA_SUBJECT, "Smart Meter Pak")) }
            }) {
                Icon(Icons.Filled.Email, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(CONTACT_EMAIL)
            }
            Text(stringResource(R.string.not_affiliated), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.font_licence), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { showLicence = true }) { Text(stringResource(R.string.view_licence)) }
        }
    }
    if (showLicence) {
        val text = remember { runCatching { ctx.resources.openRawResource(R.raw.ofl_noto_nastaliq_urdu).bufferedReader().use { it.readText() } }.getOrDefault("") }
        AlertDialog(
            onDismissRequest = { showLicence = false },
            title = { Text("SIL Open Font License 1.1") },
            text = {
                // Licence text is English and laid out left to right in every language.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(text, style = androidx.compose.ui.text.TextStyle(fontSize = 12.sp), modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
                }
            },
            confirmButton = { TextButton(onClick = { showLicence = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
fun TermsScreen(nav: NavController) {
    ScreenScaffold(title = stringResource(R.string.terms), nav = nav, back = true) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.terms_text), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.not_affiliated), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun PrivacyScreen(nav: NavController) {
    val ctx = LocalContext.current
    ScreenScaffold(title = stringResource(R.string.privacy_policy), nav = nav, back = true) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.privacy_text), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) } }) {
                Text(PRIVACY_URL)
            }
        }
    }
}

/** Reads up to [limit] bytes (InputStream.readNBytes needs Android 13). */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

/** Removes what the official bill pages left in the in-app browser: cookies, site storage, cache, form data. */
fun clearWebData(ctx: android.content.Context) {
    runCatching {
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
        android.webkit.CookieManager.getInstance().flush()
        android.webkit.WebStorage.getInstance().deleteAllData()
        android.webkit.WebView(ctx).apply { clearCache(true); clearFormData(); clearHistory(); destroy() }
    }
}
