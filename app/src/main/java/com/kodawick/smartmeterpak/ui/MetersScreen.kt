@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.core.AlertLevel
import com.kodawick.smartmeterpak.core.GasBill
import com.kodawick.smartmeterpak.core.PitcBill
import com.kodawick.smartmeterpak.domain.MeterState
import com.kodawick.smartmeterpak.notify.Notifier

/** Connections tab: one card per meter with its running estimate. */
@Composable
fun MetersScreen(nav: NavController, states: List<MeterState>?) {
    ScreenScaffold(
        title = str(R.string.nav_meters),
        nav = nav,
        bottomBar = true,
        fab = {
            if (!states.isNullOrEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate(Routes.METER_NEW) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(str(R.string.add_meter)) },
                )
            }
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                states == null -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                states.isEmpty() -> item { EmptyHome { nav.navigate(Routes.METER_NEW) } }
                else -> items(states, key = { it.meter.id }) { s -> MeterCard(s, nav) }
            }
            item { Disclaimer() }
        }
    }
}

@Composable
fun NotificationCard() {
    if (Build.VERSION.SDK_INT < 33) return
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    var allowed by remember { mutableStateOf(Notifier.canNotify(ctx)) }
    var dismissed by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        app.prefs.askedNotifications = true
    }
    if (allowed || dismissed) return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(str(R.string.notif_card_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Text(str(R.string.notif_card_text), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Row {
                Button(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text(str(R.string.turn_on)) }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { dismissed = true }) { Text(str(R.string.not_now)) }
            }
        }
    }
}

@Composable
fun EmptyHome(onAdd: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(12.dp))
            Text(str(R.string.empty_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(str(R.string.empty_text), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(str(R.string.add_first_meter))
            }
        }
    }
}

@Composable
private fun MeterCard(s: MeterState, nav: NavController) {
    GasScope(s.isGas) { MeterCardBody(s, nav) }
}

@Composable
private fun MeterCardBody(s: MeterState, nav: NavController) {
    var showPay by remember { mutableStateOf(false) }
    if (showPay) PayBillDialog(s, s.latestBill?.takeIf { it.paidAmount == null && it.source != "HISTORY" }) { showPay = false }
    val locale = currentLocale()
    val f = s.forecast
    Card(
        onClick = { nav.navigate(Routes.bill(s.meter.id)) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(meterIcon(s), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(s.meter.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                Pill(s.company.code, latin = true)
            }
            Spacer(Modifier.height(6.dp))
            if (f != null) {
                val pillTier = if (!s.isHome || s.connection.timeOfUse) f.projectedBill.tier else f.categoryNow.tier
                Pill(
                    tierLabel(pillTier),
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                    content = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Spacer(Modifier.height(12.dp))
            if (f == null) {
                Text(str(R.string.no_readings), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(str(R.string.units_so_far), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Fmt.units(f.unitsSoFar), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(str(R.string.in_days, f.daysElapsed.toInt()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(str(R.string.estimated_bill), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(money(f.projectedBill.exactTotal), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        val by = s.nextReadingDay?.let { Fmt.shortDate(it, locale) } ?: ""
                        Text(str(R.string.projected_units_by, Fmt.units(f.projectedUnits), by), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                    }
                }
                val m = s.monthAtAverage
                if (m != null) {
                    Spacer(Modifier.height(8.dp))
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            str(R.string.daily_card_line, Fmt.decimal1(m.dailyUnits), m.days, money(m.bill.exactTotal)),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                val jump = f.alert.jump
                if (jump != null) {
                    Spacer(Modifier.height(12.dp))
                    val limit = (jump.atUnits - 1).coerceAtLeast(1)
                    val color = when (f.alert.level) {
                        AlertLevel.WILL_CROSS -> Brand.Danger
                        AlertLevel.NEAR -> Brand.Amber
                        AlertLevel.NONE -> MaterialTheme.colorScheme.primary
                    }
                    LinearProgressIndicator(
                        progress = { (f.unitsSoFar.toFloat() / limit).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        str(R.string.next_slab_line, Fmt.units(jump.atUnits), Fmt.units(f.alert.unitsLeft ?: 0)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AlertBanner(s)
            }
            s.latestBill?.let { b ->
                Spacer(Modifier.height(10.dp))
                if (b.paidAmount == null && b.source != "HISTORY") {
                    FilledTonalButton(onClick = { showPay = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.pay_bill_amount, money(Payments.amountToday(b))))
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    str(R.string.last_bill_line, Fmt.month(java.time.YearMonth.parse(b.billMonth), locale), money(b.amount)) +
                        (b.dueDay?.let { "  ·  " + str(R.string.due_on, Fmt.shortDate(it, locale)) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (s.meter.budgetUnits > 0 && f != null) {
                val over = f.projectedUnits > s.meter.budgetUnits
                Text(
                    str(if (over) R.string.budget_over_line else R.string.budget_line, Fmt.units(f.projectedUnits), Fmt.units(s.meter.budgetUnits)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (over) Brand.Danger else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { nav.navigate(Routes.reading(s.meter.id)) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.add_reading), maxLines = 1)
                }
                OutlinedButton(onClick = { nav.navigate(Routes.bill(s.meter.id)) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.bill_details), maxLines = 1)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.meter.referenceNo.isNotBlank() && (PitcBill.pagePath(s.meter.company) != null || GasBill.pageUrl(s.meter.company, "") != null)) {
                    TextButton(onClick = { nav.navigate(Routes.checkOnline(s.meter.company, s.isGas, s.meter.referenceNo, s.meter.id)) }) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.check_online_short))
                    }
                }
                TextButton(onClick = { nav.navigate(Routes.bills(s.meter.id)) }) { Text(str(R.string.saved_bills)) }
                TextButton(onClick = { nav.navigate(Routes.history(s.meter.id)) }) { Text(str(R.string.months)) }
            }
        }
    }
}

/** Slab warning shown on the meter card and the bill screen. */
@Composable
fun AlertBanner(s: MeterState) {
    val f = s.forecast ?: return
    val jump = f.alert.jump ?: return
    if (f.alert.level == AlertLevel.NONE) return
    val danger = f.alert.level == AlertLevel.WILL_CROSS
    val (bg, accent) = warnColors(danger)
    Spacer(Modifier.height(12.dp))
    Surface(color = bg, shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            Icon(if (danger) Icons.Filled.Warning else Icons.Filled.Info, contentDescription = null, tint = accent)
            Spacer(Modifier.width(10.dp))
            Column {
                val title = when {
                    danger && jump.losesGasProtected -> str(R.string.warn_gas_protected_title)
                    danger && s.isGas -> str(R.string.warn_cross_title)
                    danger && jump.losesProtected -> str(R.string.warn_protected_title)
                    danger && jump.losesLifeline -> str(R.string.warn_lifeline_title)
                    danger && !s.isHome -> str(R.string.warn_tax_title)
                    danger -> str(R.string.warn_cross_title)
                    else -> str(R.string.warn_near_title)
                }
                Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                val body = when {
                    danger && jump.losesGasProtected -> str(R.string.warn_gas_protected_text, Fmt.units(f.projectedUnits), Fmt.units(jump.atUnits - 1), money(jump.extraCost))
                    danger && s.isGas -> str(R.string.warn_gas_cross_text, Fmt.units(f.projectedUnits), Fmt.units(jump.atUnits), money(jump.extraCost))
                    danger && jump.losesProtected -> str(R.string.warn_protected_text, Fmt.units(f.projectedUnits), Fmt.units(jump.atUnits - 1), money(jump.extraCost))
                    danger && !s.isHome -> str(R.string.warn_tax_text, Fmt.units(f.projectedUnits), Fmt.units(jump.atUnits), money(jump.extraCost))
                    danger -> str(R.string.warn_cross_text, Fmt.units(f.projectedUnits), Fmt.units(jump.atUnits), money(jump.extraCost))
                    else -> str(R.string.warn_near_text, Fmt.units(f.alert.unitsLeft ?: 0), Fmt.units(jump.atUnits))
                }
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                val budget = f.alert.dailyBudget
                if (budget != null && budget > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        str(R.string.warn_budget, Fmt.decimal1(budget), f.daysLeft.toInt(), Fmt.units(jump.atUnits - 1)),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
