package com.kodawick.smartmeterpak.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.data.BillEntity
import com.kodawick.smartmeterpak.domain.MeterState
import com.kodawick.smartmeterpak.notify.BillAlerts
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * A payment app the user may have. Smart Meter Pak only opens it; the payment happens inside that app.
 * [packages] lists only package names checked against the app's Google Play listing (24 Nov 2026).
 * An app whose package name is not confirmed has none, so it is never "found" on the phone and its
 * button opens a Play Store search instead. A guessed name could belong to a look-alike app.
 */
data class PayApp(val name: String, val packages: List<String>, val bank: Boolean)

val PAY_APPS = listOf(
    PayApp("JazzCash", listOf("com.techlogix.mobilinkcustomer"), false),
    PayApp("easypaisa", listOf("pk.com.telenor.phoenix"), false),
    PayApp("SadaPay", listOf("com.sadapay.app"), false),
    PayApp("NayaPay", listOf("com.nayapay.app"), false),
    PayApp("UBL Digital", listOf("app.com.brd"), true),
    PayApp("Meezan Mobile", listOf("invo8.meezan.mb"), true),
    PayApp("Alfa (Bank Alfalah)", listOf("com.base.bankalfalah"), true),
    PayApp("HBL Mobile", emptyList(), true),
    PayApp("MCB Live", emptyList(), true),
    PayApp("myABL", emptyList(), true),
)

/** App stores a genuine wallet or bank app is installed from. A copy side-loaded from elsewhere is not opened. */
private val TRUSTED_INSTALLERS = setOf(
    "com.android.vending", // Google Play
    "com.huawei.appmarket", // Huawei AppGallery
    "com.sec.android.app.samsungapps", // Samsung Galaxy Store
    "com.xiaomi.mipicks", // Xiaomi GetApps
)

object Payments {
    fun installed(ctx: Context, app: PayApp): String? =
        app.packages.firstOrNull { pkg ->
            runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() != null && fromTrustedStore(ctx, pkg)
        }

    private fun fromTrustedStore(ctx: Context, pkg: String): Boolean = runCatching {
        val installer = if (android.os.Build.VERSION.SDK_INT >= 30) {
            ctx.packageManager.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION") ctx.packageManager.getInstallerPackageName(pkg)
        }
        installer in TRUSTED_INSTALLERS
    }.getOrDefault(false)

    fun copy(ctx: Context, label: String, text: String) {
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /** Opens the app, or its Play Store search when it is not on the phone. Returns true if the app itself opened. */
    fun open(ctx: Context, app: PayApp): Boolean {
        val pkg = installed(ctx, app)
        if (pkg != null) {
            val launch = ctx.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null && runCatching { ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return true
        }
        val q = Uri.encode(app.name)
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$q&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(market) }.isFailure) {
            openExternal(ctx, "https://play.google.com/store/search?q=$q&c=apps")
        }
        return false
    }

    /** What is owed today: the after-due amount once the due date has passed, if the bill shows it. */
    fun amountToday(b: BillEntity, today: Long = LocalDate.now().toEpochDay()): Double {
        val due = b.dueDay
        val after = b.payableAfterDue
        return if (due != null && today > due && after != null) after else b.amount
    }
}

/**
 * Pay bill: copies the bill's number, then opens the wallet or bank app the user picks.
 * When the user comes back, asks whether the bill was paid and marks it.
 */
@Composable
fun PayBillDialog(s: MeterState, bill: BillEntity?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    val scope = rememberCoroutineScope()
    val locale = currentLocale()
    val number = s.meter.referenceNo.ifBlank { s.meter.customerId }
    val numberLabel = stringResource(
        when {
            !s.isGas -> R.string.reference_no
            s.meter.company == "SSGC" -> R.string.gas_customer_no
            else -> R.string.gas_consumer_no
        },
    )
    var launched by remember { mutableStateOf(false) }
    var askPaid by remember { mutableStateOf(false) }

    // Back from the wallet: ask once whether the bill was paid.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && launched) { launched = false; askPaid = bill != null } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    if (askPaid && bill != null) {
        val amount = Payments.amountToday(bill)
        AlertDialog(
            onDismissRequest = { askPaid = false },
            title = { Text(stringResource(R.string.pay_did_you)) },
            text = { Text(stringResource(R.string.pay_did_you_text, money(amount), s.meter.name)) },
            confirmButton = {
                TextButton(onClick = {
                    askPaid = false
                    scope.launch {
                        app.repo.saveBill(bill.copy(paidAmount = amount))
                        BillAlerts.scheduleAll(ctx)
                        Toast.makeText(ctx, ctx.getString(R.string.pay_marked), Toast.LENGTH_SHORT).show()
                    }
                    onDismiss()
                }) { Text(stringResource(R.string.pay_yes)) }
            },
            dismissButton = { TextButton(onClick = { askPaid = false }) { Text(stringResource(R.string.pay_not_yet)) } },
        )
        return
    }

    val installed = PAY_APPS.filter { Payments.installed(ctx, it) != null }
    val others = PAY_APPS - installed.toSet()
    fun go(p: PayApp) {
        if (number.isNotBlank()) {
            Payments.copy(ctx, numberLabel, number)
            Toast.makeText(ctx, ctx.getString(R.string.pay_copied, numberLabel), Toast.LENGTH_SHORT).show()
        }
        launched = Payments.open(ctx, p)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pay_title, s.meter.name)) },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bill != null) {
                    val amount = Payments.amountToday(bill)
                    val due = bill.dueDay
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(money(amount), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                when {
                                    due == null -> stringResource(R.string.payable_within_due)
                                    LocalDate.now().toEpochDay() > due -> stringResource(R.string.pay_after_due_now, Fmt.date(due, locale))
                                    else -> stringResource(R.string.pay_by, Fmt.date(due, locale))
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                if (number.isBlank()) {
                    Text(stringResource(R.string.pay_no_number), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(numberLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(number, style = MaterialTheme.typography.titleMedium.latin(), fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(onClick = {
                            Payments.copy(ctx, numberLabel, number)
                            Toast.makeText(ctx, ctx.getString(R.string.pay_copied, numberLabel), Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.pay_copy))
                        }
                    }
                }
                Text(
                    stringResource(if (s.isGas) R.string.pay_steps_gas else R.string.pay_steps_electricity, s.meter.company),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (installed.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.pay_on_phone))
                    for (p in installed) PayAppRow(p, true) { go(p) }
                }
                if (others.isNotEmpty()) {
                    HorizontalDivider()
                    SectionTitle(stringResource(R.string.pay_get_app))
                    for (p in others) PayAppRow(p, false) { go(p) }
                }
                Text(stringResource(R.string.pay_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            if (bill != null && bill.paidAmount == null) {
                TextButton(onClick = { askPaid = true }) { Text(stringResource(R.string.mark_paid)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PayAppRow(p: PayApp, installed: Boolean, onClick: () -> Unit) {
    ListItem(
        leadingContent = {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp)) {
                Icon(
                    if (p.bank) Icons.Filled.AccountBalance else Icons.Filled.AccountBalanceWallet,
                    null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(8.dp).size(22.dp),
                )
            }
        },
        headlineContent = { Text(p.name, style = MaterialTheme.typography.bodyLarge.latin(), fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(stringResource(if (p.bank) R.string.pay_kind_bank else R.string.pay_kind_wallet)) },
        trailingContent = { if (!installed) Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
