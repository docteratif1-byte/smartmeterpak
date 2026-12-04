package com.kodawick.smartmeterpak

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kodawick.smartmeterpak.core.FetchedBill
import com.kodawick.smartmeterpak.core.PitcBill
import com.kodawick.smartmeterpak.ui.readBill
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Runs the in-app bill reader on a page laid out like the official PITC bill (same CSS classes),
 * in a real WebView, and saves the result. The live site cannot be reached from the test machine.
 */
@RunWith(AndroidJUnit4::class)
class OnlineBillTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = ApplicationProvider.getApplicationContext<SmartMeterApp>()

    private val html = """
        <html><body>
        <div class="bill">
          <div class="label-row"><span class="en-lbl">REFERENCE NO</span></div><div class="val">04 11111 2222222 U</div>
          <div class="label-row"><span class="en-lbl">CONSUMER ID</span></div><div class="val">1234567</div>
          <div class="label-row"><span class="en-lbl">TARIFF</span></div><div class="val">A-1a(01)</div>
          <div class="label-row"><span class="en-lbl">SAN LOAD</span></div><div class="val">2</div>
          <div class="right-panel-label-row"><span class="right-panel-en">BILL MONTH</span></div><div class="val">NOV 26</div>
          <div class="right-panel-label-row"><span class="right-panel-en">DUE DATE</span></div><div class="val">24 NOV 26</div>
          <div class="label-row"><span class="en-lbl">PREVIOUS READING</span></div><div class="val">24,080</div>
          <div class="label-row"><span class="en-lbl">PRESENT READING</span></div><div class="val">24,262</div>
          <div class="label-row"><span class="en-lbl">UNITS CONSUMED</span></div><div class="val">182</div>
          <div class="right-grid-cell"><span class="right-panel-en">READING DATE</span><span class="right-panel-date-val">12 NOV 26</span></div>
          <div class="right-grid-cell"><span class="right-panel-en">ISSUE DATE</span><span class="right-panel-date-val">14 NOV 26</span></div>
          <div class="val-space--address">MUHAMMAD ALI , HOUSE 12 STREET 4, LAHORE</div>
          <div class="charges-bd-row"><span class="charges-bd-en">Current Bill</span><span class="charges-bd-val">4,914</span></div>
          <div class="charges-bd-row"><span class="charges-bd-en">Arrears</span><span class="charges-bd-val">0</span></div>
          <div class="charges-bd-row"><span class="charges-bd-en">Total FPA</span><span class="charges-bd-val">431</span></div>
          <div class="charges-bd-row"><span class="charges-bd-en">Grand Total</span><span class="charges-bd-val">5,345</span></div>
          <div class="payable-card-amount">Rs 5,345</div>
          <div class="lp-surcharge-top-val">535</div>
          <div class="lp-surcharge-bottom-val">5,880</div>
          <div class="history-row"><span class="history-cell">OCT26</span><span class="history-cell">PAID</span><span class="history-cell">170</span><span class="history-cell">4800</span><span class="history-cell">4800</span></div>
          <div class="history-row"><span class="history-cell">SEP 26</span><span class="history-cell">PAID</span><span class="history-cell">165</span><span class="history-cell">4,650</span><span class="history-cell">4,650</span></div>
          <p>GRAND TOTAL</p>
        </div>
        </body></html>
    """.trimIndent()

    @Test
    fun readsBillFromPageAndSavesIt() {
        val latch = CountDownLatch(1)
        var bill: FetchedBill? = null
        var text = ""
        var web: WebView? = null
        inst.runOnMainSync {
            val w = WebView(app)
            web = w
            w.settings.javaScriptEnabled = true
            w.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    readBill(view) { b, t -> bill = b; text = t; latch.countDown() }
                }
            }
            w.loadDataWithBaseURL("${PitcBill.ORIGIN}/lescobill/general", html, "text/html", "utf-8", null)
        }
        assertTrue("page script did not answer", latch.await(30, TimeUnit.SECONDS))
        inst.runOnMainSync { web?.destroy() }

        val b = bill
        assertNotNull(b)
        b!!
        assertTrue(PitcBill.looksLikeBill(text))
        assertEquals("04111112222222", b.referenceNo)
        assertEquals(YearMonth.of(2026, 11), b.billMonth)
        assertEquals(LocalDate.of(2026, 11, 24), b.dueDate)
        assertEquals(182, b.units)
        assertEquals(5345.0, b.payableWithinDueDate!!, 1e-9)
        assertEquals(5880.0, b.payableAfterDueDate!!, 1e-9)
        assertEquals(2, b.history.size)

        runBlocking {
            app.db.clearAllTables()
            val id = app.repo.addMeterFromBill("LESCO", b, "Home")
            val billId = app.repo.saveFetchedBill(id, b)
            val s = app.repo.state(id)!!
            assertEquals("04111112222222", s.meter.referenceNo)
            assertEquals(billId, s.latestBill!!.id)
            assertEquals(3, s.bills.size) // this bill + two history months with amounts
            assertEquals(182, s.months.first { it.yearMonth == "2026-11" }.units)
            assertEquals(24262L, s.cycleStart!!.value)
            // Saving the same bill again replaces it instead of adding a copy.
            app.repo.saveFetchedBill(id, b)
            assertEquals(3, app.repo.state(id)!!.bills.size)
        }
    }

    @Test
    fun backupRoundTrip() = runBlocking {
        val ids = Demo.seed(app)
        val before = app.repo.allStates()
        val json = com.kodawick.smartmeterpak.data.Backup.export(app.db)
        app.db.clearAllTables()
        val n = com.kodawick.smartmeterpak.data.Backup.restore(app.db, json)
        val after = app.repo.allStates()
        assertEquals(4, n)
        assertEquals(before.map { it.meter.name }, after.map { it.meter.name })
        assertEquals(before.sumOf { it.bills.size }, after.sumOf { it.bills.size })
        assertEquals(before.map { it.forecast?.projectedUnits }, after.map { it.forecast?.projectedUnits })
        assertEquals(before.first { it.meter.id == ids.home }.meter.referenceNo, after.first { it.meter.name == "Home" }.meter.referenceNo)
    }

    private val sngplHtml = """
        <html><body><table>
          <tr><td>Account ID</td><td class="txt-bld">12345678901</td></tr>
          <tr><td>Name:</td><td class="data-td-en bdr-bt">MUHAMMAD ALI</td></tr>
          <tr><td>Billing Month</td><td class="txt-ct">NOV-26</td><td>Due Date</td><td class="txt-ct txt-bld">24-NOV-26</td></tr>
          <tr><td>Gas Consumed (HM3)</td><td>0.50</td><td>GCV</td><td>950</td><td>MMBTU</td><td>1.686</td></tr>
          <tr><td>Gas Charges</td><td>379.34</td><td>Meter Rent</td><td>40.00</td><td>GST</td><td>183.48</td></tr>
          <tr><td>Payable within due date(Rs.)</td><td class="txt-ct txt-bld">1,203</td></tr>
          <tr><td>Amount after due date(Rs.)</td><td class="txt-ct txt-bld">1,323</td></tr>
          <tr><td>Protected</td></tr>
        </table><script>var junk = "Due Date 01-JAN-99";</script></body></html>
    """.trimIndent()

    @Test
    fun readsGasBillFromPage() {
        val latch = CountDownLatch(1)
        var bill: FetchedBill? = null
        var text = ""
        var web: WebView? = null
        inst.runOnMainSync {
            val w = WebView(app)
            web = w
            w.settings.javaScriptEnabled = true
            w.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    com.kodawick.smartmeterpak.ui.readGasBill(view) { b, t -> bill = b; text = t; latch.countDown() }
                }
            }
            w.loadDataWithBaseURL("https://www.sngpl.com.pk/viewbill", sngplHtml, "text/html", "utf-8", null)
        }
        assertTrue("page script did not answer", latch.await(30, TimeUnit.SECONDS))
        inst.runOnMainSync { web?.destroy() }
        val b = bill!!
        assertTrue(com.kodawick.smartmeterpak.core.GasBill.looksLikeBill(text))
        assertEquals("12345678901", b.referenceNo)
        assertEquals(YearMonth.of(2026, 11), b.billMonth)
        assertEquals(LocalDate.of(2026, 11, 24), b.dueDate)
        assertEquals(50, b.units)
        assertEquals(1203.0, b.payableWithinDueDate!!, 1e-9)

        runBlocking {
            app.db.clearAllTables()
            val id = app.repo.addMeterFromBill("SNGPL", b, "Gas")
            app.repo.saveFetchedBill(id, b)
            val s = app.repo.state(id)!!
            assertTrue(s.isGas)
            assertEquals("PROTECTED", s.meter.printedStatus)
            assertEquals(950.0, s.meter.gcv, 1e-9)
            assertEquals(50, s.months.first { it.yearMonth == "2026-11" }.units)
            // Gas bill readings are not imported as meter readings.
            assertEquals(null, s.cycleStart)
        }
    }
}
