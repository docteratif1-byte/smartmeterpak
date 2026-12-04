package com.kodawick.smartmeterpak

import android.app.Application
import com.kodawick.smartmeterpak.core.Tariff
import com.kodawick.smartmeterpak.data.AppDatabase
import com.kodawick.smartmeterpak.data.Prefs
import com.kodawick.smartmeterpak.data.Repository
import com.kodawick.smartmeterpak.notify.Notifier
import com.kodawick.smartmeterpak.notify.Reminders

class SmartMeterApp : Application() {
    val tariff: Tariff by lazy { Tariff.bundled() }
    val db: AppDatabase by lazy { AppDatabase.build(this) }
    val prefs: Prefs by lazy { Prefs(this) }
    val repo: Repository by lazy { Repository(db, prefs, tariff) }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        Reminders.schedule(this)
    }
}
