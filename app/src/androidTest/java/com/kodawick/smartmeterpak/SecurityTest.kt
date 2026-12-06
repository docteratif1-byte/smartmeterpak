package com.kodawick.smartmeterpak

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kodawick.smartmeterpak.data.Backup
import com.kodawick.smartmeterpak.ui.BillCsv
import com.kodawick.smartmeterpak.ui.FetchArgs
import com.kodawick.smartmeterpak.ui.StartRoute
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Security checks from the 24 Nov 2026 audit, so the fixed holes stay closed. */
@RunWith(AndroidJUnit4::class)
class SecurityTest {
    private val app = ApplicationProvider.getApplicationContext<SmartMeterApp>()

    @Test
    fun billPageArgumentsMustBePlainNumbers() {
        val t = app.tariff
        assertTrue(FetchArgs.valid(t, "LESCO", "refno", "04111112222222", ""))
        assertTrue(FetchArgs.valid(t, "LESCO", "refno", "04111112222222", "R"))
        assertTrue(FetchArgs.valid(t, "SNGPL", "gas", "12345678901", ""))
        // Script injection, wrong mode, wrong rural code, wrong company kind, unknown company.
        assertFalse(FetchArgs.valid(t, "SSGC", "gas", "1234';alert(1)//", ""))
        assertFalse(FetchArgs.valid(t, "LESCO", "x\" onclick", "04111112222222", ""))
        assertFalse(FetchArgs.valid(t, "LESCO", "refno", "04111112222222", "R';x"))
        assertFalse(FetchArgs.valid(t, "LESCO", "gas", "04111112222222", ""))
        assertFalse(FetchArgs.valid(t, "SNGPL", "refno", "12345678901", ""))
        assertFalse(FetchArgs.valid(t, "../../x", "refno", "04111112222222", ""))
        assertFalse(FetchArgs.valid(t, "LESCO", "refno", "", ""))
    }

    /** The meter card's and saved bill's "Check online" must pass the same checks (4 Dec: gas was refused). */
    @Test
    fun checkOnlineRoutesPassTheChecks() {
        val t = app.tariff
        for ((company, gas, number) in listOf(Triple("SNGPL", true, "92226914130"), Triple("SSGC", true, "1234567890"), Triple("LESCO", false, "04111112222222"))) {
            val route = com.kodawick.smartmeterpak.ui.Routes.checkOnline(company, gas, number, 1)
            val parts = route.substringBefore('?').split('/') // fetch / company / mode / value
            assertTrue(route, FetchArgs.valid(t, parts[1], parts[2], parts[3], ""))
        }
    }

    @Test
    fun scriptValuesAreQuoted() {
        assertEquals("\"a'b\\\"c\"", FetchArgs.js("a'b\"c"))
    }

    @Test
    fun onlyOfficialHttpsPagesStayInTheApp() {
        assertTrue(FetchArgs.isOfficialPage(Uri.parse("https://bill.pitc.com.pk/lescobill")))
        assertTrue(FetchArgs.isOfficialPage(Uri.parse("https://www.sngpl.com.pk/viewbill?x=1")))
        assertTrue(FetchArgs.isOfficialPage(Uri.parse("https://viewbill.ssgc.com.pk/web/")))
        assertFalse(FetchArgs.isOfficialPage(Uri.parse("http://bill.pitc.com.pk/lescobill")))
        assertFalse(FetchArgs.isOfficialPage(Uri.parse("https://fakepitc.com.pk/")))
        assertFalse(FetchArgs.isOfficialPage(Uri.parse("https://pitc.com.pk.example.com/")))
        assertFalse(FetchArgs.isOfficialPage(Uri.parse("file:///data/data/com.kodawick.smartmeterpak/databases/smartmeter.db")))
        assertFalse(FetchArgs.isOfficialPage(Uri.parse("javascript:alert(1)")))
        assertTrue(FetchArgs.mayLoad(Uri.parse("about:blank")))
        assertFalse(FetchArgs.mayLoad(Uri.parse("about:srcdoc")))
        assertFalse(FetchArgs.mayLoad(Uri.parse("data:text/html,<b>x</b>")))
        assertFalse(FetchArgs.isOfficialPage(Uri.parse("content://com.kodawick.smartmeterpak.files/shared/x.png")))
    }

    @Test
    fun startScreensNeedTheInstallToken() {
        val token = app.prefs.launchToken
        assertEquals("savedbill/3?pay=true", StartRoute.accept("savedbill/3?pay=true", token, token))
        assertNull(StartRoute.accept("savedbill/3", "guess", token))
        assertNull(StartRoute.accept("savedbill/3", null, token))
        // Online bill pages are never opened from outside, even with the token.
        assertNull(StartRoute.accept("fetch/SSGC/gas/1234567890?ru=&meter=-1", token, token))
        assertNull(StartRoute.accept("no/such/screen", token, token))
    }

    @Test
    fun damagedBackupLeavesCurrentDataAlone() = runBlocking {
        Demo.seed(app)
        val before = app.repo.allStates().map { it.meter.name }
        val root = JSONObject(Backup.export(app.db))
        val bills = root.getJSONArray("bills")
        bills.getJSONObject(bills.length() - 1).put("amount", "not a number")
        try {
            Backup.restore(app.db, root.toString())
            fail("a damaged backup must be refused")
        } catch (_: Exception) {
        }
        assertEquals(before, app.repo.allStates().map { it.meter.name })
    }

    @Test
    fun hostileBackupValuesAreCleaned() = runBlocking {
        val meter = JSONObject().put("id", 7).put("name", "=HYPERLINK(\"http://x\")").put("company", "LESCO")
            .put("referenceNo", "0411';alert(1)//1111").put("utility", "WATER").put("type", "ADMIN").put("loadKw", -5)
        val goodBill = JSONObject().put("meterId", 7).put("billMonth", "2026-10").put("amount", 2500.0)
        val badMonth = JSONObject().put("meterId", 7).put("billMonth", "../../x").put("amount", 10.0)
        val negative = JSONObject().put("meterId", 7).put("billMonth", "2026-09").put("amount", -99.0)
        val strayMeter = JSONObject().put("meterId", 999).put("billMonth", "2026-08").put("amount", 1.0)
        val unknownCompany = JSONObject().put("id", 8).put("name", "X").put("company", "EVILCO")
        val json = JSONObject().put("format", Backup.FORMAT).put("version", 1)
            .put("meters", JSONArray().put(meter).put(unknownCompany))
            .put("bills", JSONArray().put(goodBill).put(badMonth).put(negative).put(strayMeter))
            .toString()
        val codes = (app.tariff.companies + app.tariff.gasCompanies).map { it.code }.toSet()
        assertEquals(1, Backup.restore(app.db, json, codes))
        val s = app.repo.allStates().single()
        assertEquals("041111111", s.meter.referenceNo)
        assertEquals("ELECTRICITY", s.meter.utility)
        assertEquals("HOME", s.meter.type)
        assertEquals(1.0, s.meter.loadKw, 0.0)
        assertEquals(listOf("2026-10"), s.bills.map { it.billMonth })
        // CSV export keeps the name as text, not a formula.
        val csv = BillCsv.build(s.bills.map { s to it })
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"http://x\"\")\""))
    }
}
