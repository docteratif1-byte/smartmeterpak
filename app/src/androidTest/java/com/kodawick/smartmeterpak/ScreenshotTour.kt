package com.kodawick.smartmeterpak

import android.content.Intent
import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Opens every screen in English and Urdu and saves screenshots (also used for the Play listing). */
@RunWith(AndroidJUnit4::class)
class ScreenshotTour {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = ApplicationProvider.getApplicationContext<SmartMeterApp>()
    private val dir = File(app.getExternalFilesDir(null), "screens").apply { mkdirs() }

    @Test
    fun tour() {
        for (lang in listOf("en", "ur")) {
            val ids = runBlocking { Demo.seed(app, urdu = lang == "ur") }
            setLanguage(lang)
            shot("home", "01-dashboard-$lang")
            shot("meters", "02-meters-$lang")
            shot("bill/${ids.home}", "03-estimate-$lang")
            shot("savedbill/${ids.homeBill}", "04-saved-bill-$lang")
            shot("bills?meter=-1", "05-bills-$lang")
            shot("reports", "06-reports-$lang")
            shot("check", "07-check-$lang")
            shot("calc", "08-calculator-$lang")
            shot("reading/${ids.home}", "09-reading-$lang")
            shot("history?meter=${ids.home}", "10-history-$lang")
            shot("bill/${ids.shop}", "11-shop-$lang")
            shot("meter/new", "12-meter-$lang")
            shot("settings", "13-settings-$lang")
            shot("sources", "14-sources-$lang")
            shot("bill/${ids.gas}", "15-gas-estimate-$lang")
            shot("savedbill/${ids.gasBill}", "16-gas-bill-$lang")
            shot("meter/new", "17-meter-new-$lang")
            shot("savedbill/${ids.homeBill}?pay=true", "18-pay-bill-$lang")
        }
        setLanguage("")
    }

    /** Same per-app language setting the in-app switch uses (Android 13+), set through the system. */
    private fun setLanguage(lang: String) {
        val cmd = "cmd locale set-app-locales ${app.packageName}" + if (lang.isEmpty()) "" else " --locales $lang"
        inst.uiAutomation.executeShellCommand(cmd).close()
        Thread.sleep(2500)
    }

    private fun shot(route: String, name: String) {
        val intent = Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_START, route)
            .putExtra(MainActivity.EXTRA_TOKEN, app.prefs.launchToken)
        val scenario = ActivityScenario.launch<MainActivity>(intent)
        Thread.sleep(3500)
        inst.waitForIdleSync()
        val bmp = inst.uiAutomation.takeScreenshot()
        if (bmp != null) {
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        scenario.close()
    }
}
