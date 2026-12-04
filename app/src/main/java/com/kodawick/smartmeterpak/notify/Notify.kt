package com.kodawick.smartmeterpak.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kodawick.smartmeterpak.MainActivity
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.core.AlertLevel
import com.kodawick.smartmeterpak.data.ReminderMode
import com.kodawick.smartmeterpak.domain.MeterState
import com.kodawick.smartmeterpak.ui.Fmt
import com.kodawick.smartmeterpak.ui.gasify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object Notifier {
    const val CH_REMINDERS = "reminders"
    const val CH_ALERTS = "slab_alerts"
    const val CH_BILLS = "bills"
    private const val ID_REMINDER = 1000

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDERS, ctx.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_DEFAULT),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERTS, ctx.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_BILLS, ctx.getString(R.string.channel_bills), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    /** Plain notification with a title, text and the screen it opens. */
    @Suppress("MissingPermission")
    fun simple(ctx: Context, channel: String, id: Int, title: String, text: String, route: String?) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(ctx, R.color.deep_sea_green))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(ctx, route, id))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun openApp(ctx: Context, route: String?, requestCode: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (route != null) {
                putExtra(MainActivity.EXTRA_START, route)
                putExtra(MainActivity.EXTRA_TOKEN, (ctx.applicationContext as SmartMeterApp).prefs.launchToken)
            }
        }
        return PendingIntent.getActivity(ctx, requestCode, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    @Suppress("MissingPermission")
    fun reminder(ctx: Context) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(ctx, R.color.deep_sea_green))
            .setContentTitle(ctx.getString(R.string.reminder_title))
            .setContentText(ctx.getString(R.string.reminder_text))
            .setContentIntent(openApp(ctx, null, ID_REMINDER))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_REMINDER, n)
    }

    @Suppress("MissingPermission")
    fun slabWarning(ctx: Context, s: MeterState) {
        if (!canNotify(ctx)) return
        val f = s.forecast ?: return
        val jump = f.alert.jump ?: return
        val title = ctx.getString(R.string.alert_title, s.meter.name)
        val raw = when {
            f.alert.level == AlertLevel.WILL_CROSS && jump.losesGasProtected ->
                ctx.getString(R.string.alert_text_gas_protected, f.projectedUnits, jump.atUnits - 1, Fmt.rupees(jump.extraCost))
            f.alert.level == AlertLevel.WILL_CROSS && s.isGas ->
                ctx.getString(R.string.alert_text_cross, f.projectedUnits, jump.atUnits, Fmt.rupees(jump.extraCost))
            f.alert.level == AlertLevel.WILL_CROSS && jump.losesProtected ->
                ctx.getString(R.string.alert_text_protected, f.projectedUnits, jump.atUnits - 1)
            f.alert.level == AlertLevel.WILL_CROSS && !s.isHome ->
                ctx.getString(R.string.alert_text_tax, f.projectedUnits, jump.atUnits, Fmt.rupees(jump.extraCost))
            f.alert.level == AlertLevel.WILL_CROSS ->
                ctx.getString(R.string.alert_text_cross, f.projectedUnits, jump.atUnits, Fmt.rupees(jump.extraCost))
            else -> ctx.getString(R.string.alert_text_near, f.projectedUnits, f.alert.unitsLeft ?: 0, jump.atUnits)
        }
        val text = if (s.isGas) gasify(raw) else raw
        val budget = f.alert.dailyBudget
        val more = if (budget != null && budget > 0) "\n" + ctx.getString(R.string.alert_text_budget, Fmt.decimal1(budget)).let { if (s.isGas) gasify(it) else it } else ""
        val n = NotificationCompat.Builder(ctx, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(ctx, R.color.deep_sea_green))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + more))
            .setContentIntent(openApp(ctx, "bill/${s.meter.id}", (2000 + s.meter.id).toInt()))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify((2000 + s.meter.id).toInt(), n)
    }
}

/** Sends a slab warning once per meter, month, slab and level, and a unit-target warning once per month. */
object Alerts {
    suspend fun check(ctx: Context, meterId: Long) {
        val app = ctx.applicationContext as SmartMeterApp
        val s = app.repo.state(meterId) ?: return
        budget(ctx, s)
        if (!app.prefs.slabAlerts) return
        val f = s.forecast ?: return
        val jump = f.alert.jump ?: return
        if (f.alert.level == AlertLevel.NONE) return
        val key = "${s.cycleStart?.id}:${jump.atUnits}:${f.alert.level}"
        if (app.prefs.lastWarning(meterId) == key) return
        app.prefs.setLastWarning(meterId, key)
        Notifier.slabWarning(ctx, s)
    }

    private fun budget(ctx: Context, s: MeterState) {
        val app = ctx.applicationContext as SmartMeterApp
        val target = s.meter.budgetUnits
        val f = s.forecast ?: return
        if (target <= 0 || f.projectedUnits <= target) return
        val key = "budget_${s.meter.id}_${s.cycleStart?.id}"
        if (app.prefs.sent(key)) return
        app.prefs.markSent(key)
        Notifier.simple(
            ctx, Notifier.CH_ALERTS, (3000 + s.meter.id).toInt(),
            ctx.getString(R.string.budget_alert_title, s.meter.name).let { if (s.isGas) gasify(it) else it },
            ctx.getString(R.string.budget_alert_text, Fmt.units(f.projectedUnits), Fmt.units(target), Fmt.units(f.unitsSoFar)).let { if (s.isGas) gasify(it) else it },
            "bill/${s.meter.id}",
        )
    }
}

/** Due-date reminders and the unusual-bill warning for saved bills. */
object BillAlerts {
    private const val RC = 78
    private const val REMIND_DAYS = 2L

    private fun intent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, RC, Intent(ctx, DueReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** After a bill is saved: warn if it is much higher than usual, then plan due reminders. */
    suspend fun afterSave(ctx: Context, meterId: Long, billId: Long) {
        val app = ctx.applicationContext as SmartMeterApp
        val b = app.repo.bill(billId)
        if (b != null && app.prefs.increaseAlerts) {
            val avg = app.repo.previousAverage(meterId, b.billMonth)
            val key = "increase_${b.id}_${b.billMonth}"
            if (avg != null && avg > 0 && b.amount >= avg * 1.3 && b.amount - avg >= 500 && !app.prefs.sent(key)) {
                app.prefs.markSent(key)
                val name = app.repo.state(meterId)?.meter?.name ?: ""
                val pct = Math.round((b.amount - avg) / avg * 100)
                Notifier.simple(
                    ctx, Notifier.CH_BILLS, (4000 + b.id).toInt(),
                    ctx.getString(R.string.increase_title, name),
                    ctx.getString(R.string.increase_text, Fmt.rupees(b.amount), pct.toInt(), Fmt.rupees(avg)),
                    "savedbill/${b.id}",
                )
            }
        }
        scheduleAll(ctx)
    }

    /** Sets one alarm for the next reminder moment (2 days before a due date at 10:00, and the due day at 09:00). */
    suspend fun scheduleAll(ctx: Context) {
        val app = ctx.applicationContext as SmartMeterApp
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = intent(ctx)
        am.cancel(pi)
        if (!app.prefs.dueReminders) return
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = java.time.LocalDate.now().toEpochDay()
        val next = app.repo.allStates().flatMap { it.bills }
            .filter { it.paidAmount == null && it.source != "HISTORY" && (it.dueDay ?: -1) >= today }
            .flatMap { b ->
                val due = java.time.LocalDate.ofEpochDay(b.dueDay!!)
                listOf(due.minusDays(REMIND_DAYS).atTime(10, 0), due.atTime(9, 0))
            }
            .map { it.atZone(zone).toInstant().toEpochMilli() }
            .filter { it > now + 60_000 }
            .minOrNull() ?: return
        am.set(AlarmManager.RTC_WAKEUP, next, pi)
    }

    /** Shows reminders for unpaid bills due within two days, once per bill and day. */
    suspend fun remind(ctx: Context) {
        val app = ctx.applicationContext as SmartMeterApp
        if (!app.prefs.dueReminders) return
        val today = java.time.LocalDate.now().toEpochDay()
        for (s in app.repo.allStates()) {
            for (b in s.bills) {
                val due = b.dueDay ?: continue
                if (b.paidAmount != null || b.source == "HISTORY") continue
                val left = due - today
                if (left < 0 || left > REMIND_DAYS) continue
                val key = "due_${b.id}_$today"
                if (app.prefs.sent(key)) continue
                app.prefs.markSent(key)
                val title = ctx.getString(if (left == 0L) R.string.due_today_title else R.string.due_soon_title, s.meter.name)
                val text = ctx.getString(R.string.due_text, Fmt.rupees(b.amount), b.payableAfterDue?.let { Fmt.rupees(it) } ?: "—")
                Notifier.simple(ctx, Notifier.CH_BILLS, (5000 + b.id).toInt(), title, text, "savedbill/${b.id}?pay=true")
            }
        }
        scheduleAll(ctx)
    }
}

class DueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { BillAlerts.remind(context) } finally { pending.finish() }
        }
    }
}

object Reminders {
    private const val RC = 77

    private fun intent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, RC, Intent(ctx, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(ctx: Context) {
        val app = ctx.applicationContext as SmartMeterApp
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = intent(ctx)
        am.cancel(pi)
        val mode = app.prefs.reminderMode
        if (mode == ReminderMode.OFF) return
        val now = LocalDateTime.now()
        var next = now.withHour(app.prefs.reminderHour).withMinute(app.prefs.reminderMinute).withSecond(0).withNano(0)
        val interval: Long
        if (mode == ReminderMode.DAILY) {
            if (!next.isAfter(now)) next = next.plusDays(1)
            interval = AlarmManager.INTERVAL_DAY
        } else {
            next = next.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(app.prefs.reminderWeekday)))
            if (!next.isAfter(now)) next = next.plusWeeks(1)
            interval = AlarmManager.INTERVAL_DAY * 7
        }
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, at, interval, pi)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Notifier.reminder(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Reminders.schedule(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { BillAlerts.scheduleAll(context) } finally { pending.finish() }
        }
    }
}
