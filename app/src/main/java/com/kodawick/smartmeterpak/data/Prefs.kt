package com.kodawick.smartmeterpak.data

import android.content.Context
import com.kodawick.smartmeterpak.core.Adjustments
import com.kodawick.smartmeterpak.core.Tariff
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ReminderMode { OFF, DAILY, WEEKLY }

/** Small settings store. [version] ticks on every change so screens can refresh. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("smartmeterpak", Context.MODE_PRIVATE)
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private fun changed() { _version.value = _version.value + 1 }

    var reminderMode: ReminderMode
        get() = runCatching { ReminderMode.valueOf(sp.getString("reminderMode", ReminderMode.WEEKLY.name)!!) }.getOrDefault(ReminderMode.WEEKLY)
        set(v) { sp.edit().putString("reminderMode", v.name).apply(); changed() }

    var reminderHour: Int
        get() = sp.getInt("reminderHour", 19)
        set(v) { sp.edit().putInt("reminderHour", v).apply(); changed() }

    var reminderMinute: Int
        get() = sp.getInt("reminderMinute", 0)
        set(v) { sp.edit().putInt("reminderMinute", v).apply(); changed() }

    /** java.time.DayOfWeek value, 1 = Monday ... 7 = Sunday. */
    var reminderWeekday: Int
        get() = sp.getInt("reminderWeekday", 7)
        set(v) { sp.edit().putInt("reminderWeekday", v).apply(); changed() }

    var slabAlerts: Boolean
        get() = sp.getBoolean("slabAlerts", true)
        set(v) { sp.edit().putBoolean("slabAlerts", v).apply(); changed() }

    var fpaOverride: Double?
        get() = if (sp.contains("fpa")) sp.getFloat("fpa", 0f).toDouble() else null
        set(v) { sp.edit().apply { if (v == null) remove("fpa") else putFloat("fpa", v.toFloat()) }.apply(); changed() }

    var qtaOverride: Double?
        get() = if (sp.contains("qta")) sp.getFloat("qta", 0f).toDouble() else null
        set(v) { sp.edit().apply { if (v == null) remove("qta") else putFloat("qta", v.toFloat()) }.apply(); changed() }

    var askedNotifications: Boolean
        get() = sp.getBoolean("askedNotifications", false)
        set(v) { sp.edit().putBoolean("askedNotifications", v).apply(); changed() }

    var userName: String
        get() = sp.getString("userName", "") ?: ""
        set(v) { sp.edit().putString("userName", v.trim()).apply(); changed() }

    /** SYSTEM, LIGHT or DARK. */
    var theme: String
        get() = sp.getString("theme", "SYSTEM") ?: "SYSTEM"
        set(v) { sp.edit().putString("theme", v).apply(); changed() }

    /** NASTALEEQ (bundled Noto Nastaliq Urdu) or SIMPLE (the phone's own Urdu font). */
    var urduFont: String
        get() = sp.getString("urduFont", "NASTALEEQ") ?: "NASTALEEQ"
        set(v) { sp.edit().putString("urduFont", v).apply(); changed() }

    var defaultCompany: String
        get() = sp.getString("defaultCompany", "LESCO") ?: "LESCO"
        set(v) { sp.edit().putString("defaultCompany", v).apply(); changed() }

    var dueReminders: Boolean
        get() = sp.getBoolean("dueReminders", true)
        set(v) { sp.edit().putBoolean("dueReminders", v).apply(); changed() }

    var increaseAlerts: Boolean
        get() = sp.getBoolean("increaseAlerts", true)
        set(v) { sp.edit().putBoolean("increaseAlerts", v).apply(); changed() }

    /** One-off notification keys, so the same alert is not sent twice. */
    fun sent(key: String): Boolean = sp.getBoolean("sent_$key", false)
    fun markSent(key: String) { sp.edit().putBoolean("sent_$key", true).apply() }

    /** Clears everything except the language (which Android stores itself). */
    /**
     * Random per-install secret. Only the app's own notifications carry it, so another app
     * cannot open an inner screen of Smart Meter Pak directly.
     */
    val launchToken: String
        get() = sp.getString("launchToken", null)
            ?: java.util.UUID.randomUUID().toString().also { sp.edit().putString("launchToken", it).apply() }

    fun clearAll() { sp.edit().clear().apply(); changed() }

    fun lastWarning(meterId: Long): String? = sp.getString("warn_$meterId", null)
    fun setLastWarning(meterId: Long, key: String) { sp.edit().putString("warn_$meterId", key).apply() }

    fun adjustments(t: Tariff): Adjustments = Adjustments(fpaOverride ?: t.fpa.perUnit, qtaOverride ?: t.qta.perUnit)
}
