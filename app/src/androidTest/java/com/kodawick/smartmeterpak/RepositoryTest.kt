package com.kodawick.smartmeterpak

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kodawick.smartmeterpak.core.AlertLevel
import com.kodawick.smartmeterpak.core.Tier
import com.kodawick.smartmeterpak.data.MeterEntity
import com.kodawick.smartmeterpak.data.ReadingEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private val app = ApplicationProvider.getApplicationContext<SmartMeterApp>()

    @Test
    fun demoForecasts() = runBlocking {
        val ids = Demo.seed(app)
        val home = app.repo.state(ids.home)!!
        val f = home.forecast!!
        assertEquals(130, f.unitsSoFar)
        assertEquals(Tier.PROTECTED, f.categoryNow.tier)
        assertEquals(AlertLevel.WILL_CROSS, f.alert.level)
        assertTrue(f.alert.jump!!.losesProtected)
        val shop = app.repo.state(ids.shop)!!
        assertEquals(Tier.SHOP_SMALL, shop.forecast!!.projectedBill.tier)
        assertEquals(300, shop.forecast!!.projectedUnits)
        val upper = app.repo.state(ids.upper)!!
        assertEquals(Tier.UNPROTECTED, upper.forecast!!.categoryNow.tier)
    }

    @Test
    fun billReadingClosesMonth() = runBlocking {
        app.db.clearAllTables()
        val start = LocalDate.now().minusDays(31)
        val id = app.repo.addMeter(MeterEntity(name = "Test", company = "FESCO", loadKw = 1.0, printedStatus = "PROTECTED"), 1000, null, start, emptyMap())
        val newBill = ReadingEntity(meterId = id, epochDay = LocalDate.now().toEpochDay(), value = 1185, isBill = true)
        app.repo.addReading(newBill)
        val s = app.repo.state(id)!!
        val ym = YearMonth.now().toString()
        assertEquals(185, s.months.first { it.yearMonth == ym }.units)
        assertNotNull(s.forecast)
        assertEquals(0, s.forecast!!.unitsSoFar)
        val saved = app.db.readings().forMeter(id).last()
        app.repo.deleteReading(saved)
        assertTrue(app.repo.state(id)!!.months.none { it.yearMonth == ym })
    }
}
