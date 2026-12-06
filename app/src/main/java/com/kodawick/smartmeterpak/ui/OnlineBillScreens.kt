@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.core.FetchedBill
import com.kodawick.smartmeterpak.core.GasBill
import com.kodawick.smartmeterpak.core.PitcBill
import com.kodawick.smartmeterpak.core.PitcPage
import com.kodawick.smartmeterpak.data.MeterEntity
import com.kodawick.smartmeterpak.domain.MeterState
import com.kodawick.smartmeterpak.notify.BillAlerts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.time.YearMonth

private const val KE_BILL_URL = "https://www.ke.com.pk/"
private const val PITC_SUBSIDY_URL = "https://css.pitc.com.pk/check-eligibility?refno="

fun openExternal(ctx: Context, url: String) {
    val uri = Uri.parse(url)
    if (uri.scheme != "https" && uri.scheme != "http") return
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Checks for what the bill page screen is given, and the only pages it may show. */
object FetchArgs {
    private val HOSTS = listOf("pitc.com.pk", "sngpl.com.pk", "ssgc.com.pk")
    private val MODES = setOf("refno", "appno", "gas")

    /** A JavaScript string literal, safely quoted. */
    fun js(v: String): String = JSONObject.quote(v)

    /** Official pages, plus the blank window an official page writes its bill into. */
    fun mayLoad(u: Uri): Boolean = isOfficialPage(u) || u.toString() == "about:blank"

    fun isOfficialPage(u: Uri): Boolean {
        if (u.scheme != "https") return false
        val h = (u.host ?: return false).lowercase()
        return HOSTS.any { h == it || h.endsWith(".$it") }
    }

    fun valid(tariff: com.kodawick.smartmeterpak.core.Tariff, company: String, mode: String, value: String, ru: String): Boolean {
        if (mode !in MODES) return false
        if (ru != "" && ru != "R") return false
        if (value.length !in 6..16 || !value.all { it in '0'..'9' }) return false
        val gas = tariff.isGas(company)
        if ((mode == "gas") != gas) return false
        return if (gas) com.kodawick.smartmeterpak.core.GasBill.pageUrl(company, value) != null
        else tariff.companies.any { it.code == company } && PitcBill.pagePath(company) != null
    }
}

/** Step 1: choose the connection or type a number. */
@Composable
fun CheckBillScreen(nav: NavController, states: List<MeterState>?) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    var company by rememberSaveable { mutableStateOf(app.prefs.defaultCompany) }
    var byRef by rememberSaveable { mutableStateOf(true) }
    var number by rememberSaveable { mutableStateOf("") }
    var meterId by rememberSaveable { mutableLongStateOf(-1L) }
    var rural by rememberSaveable { mutableStateOf(false) }
    var showCompanies by remember { mutableStateOf(false) }
    val tariff = app.tariff
    val saved = states.orEmpty().filter { it.meter.referenceNo.isNotBlank() || it.meter.customerId.isNotBlank() }
    val pitcPath = PitcBill.pagePath(company)
    val isGasCo = tariff.isGas(company)

    ScreenScaffold(title = stringResource(R.string.check_online_bill), nav = nav, back = true) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.check_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (saved.isNotEmpty()) {
                SectionTitle(stringResource(R.string.your_connections))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in saved) {
                        FilterChip(
                            selected = meterId == s.meter.id,
                            onClick = {
                                meterId = s.meter.id
                                company = s.meter.company
                                byRef = s.meter.referenceNo.isNotBlank() || s.isGas
                                number = if (byRef) s.meter.referenceNo else s.meter.customerId
                            },
                            label = { Text(s.meter.name + " · " + s.meter.company) },
                        )
                    }
                }
            }
            SectionTitle(stringResource(if (isGasCo) R.string.gas_company else R.string.company))
            ListItem(
                headlineContent = { Text(company, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text(companyName(tariff.company(company))) },
                leadingContent = { CompanyBadge(company) },
                modifier = Modifier.clickable { showCompanies = true },
            )
            if (isGasCo) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { v -> number = v.asciiDigits().take(13); meterId = -1L },
                    label = { Text(stringResource(if (company == "SSGC") R.string.gas_customer_no else R.string.gas_consumer_no)) },
                    supportingText = { Text(stringResource(if (company == "SSGC") R.string.gas_number_help_ssgc else R.string.gas_number_help_sngpl)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(if (company == "SSGC") R.string.ssgc_captcha_note else R.string.sngpl_captcha_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { nav.navigate(Routes.fetch(company, "gas", number, "", meterId)) },
                    enabled = number.length in 8..13,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Search, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.check_bill))
                }
                Text(stringResource(R.string.official_source_note_gas), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { nav.navigate(Routes.billNew(if (meterId > 0) meterId else -1L)) }) { Text(stringResource(R.string.enter_bill_manually)) }
                Disclaimer()
                return@Column
            }
            if (pitcPath == null) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.ke_not_on_pitc), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = { openExternal(ctx, KE_BILL_URL) }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.open_official_site))
                        }
                        TextButton(onClick = { nav.navigate(Routes.billNew(if (meterId > 0) meterId else -1L)) }) { Text(stringResource(R.string.enter_bill_manually)) }
                    }
                }
                return@Column
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = byRef, onClick = { byRef = true }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.reference_no)) }
                SegmentedButton(selected = !byRef, onClick = { byRef = false }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(stringResource(R.string.customer_id)) }
            }
            OutlinedTextField(
                value = number,
                onValueChange = { v -> number = v.asciiDigits().take(16); meterId = -1L },
                label = { Text(stringResource(if (byRef) R.string.reference_no_hint else R.string.customer_id_hint)) },
                supportingText = { Text(stringResource(if (byRef) R.string.reference_no_help else R.string.customer_id_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (company == "LESCO" && byRef) {
                SwitchRow(stringResource(R.string.rural_connection), stringResource(R.string.rural_connection_help), rural) { rural = it }
            }
            val valid = if (byRef) number.length in 10..14 else number.length in 5..11
            Button(
                onClick = {
                    if (!tariff.isGas(company)) app.prefs.defaultCompany = company
                    nav.navigate(Routes.fetch(company, if (byRef) "refno" else "appno", number, if (rural) "R" else "", meterId))
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Filled.Search, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.check_bill))
            }
            Text(stringResource(R.string.official_source_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (byRef && number.length >= 10) {
                TextButton(onClick = { openExternal(ctx, PITC_SUBSIDY_URL + number) }) { Text(stringResource(R.string.check_subsidy)) }
            }
            TextButton(onClick = { nav.navigate(Routes.billNew(if (meterId > 0) meterId else -1L)) }) { Text(stringResource(R.string.enter_bill_manually)) }
            Disclaimer()
        }
    }

    if (showCompanies) {
        CompanyPicker(current = company, onPick = { company = it; meterId = -1L; number = ""; showCompanies = false }, onDismiss = { showCompanies = false }, gas = null)
    }
}

/** Company list dialog shared by several screens. Company names only, no company logos. */
@Composable
fun CompanyPicker(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit, gas: Boolean? = false) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    // gas = null lists electricity and gas companies together.
    val list = when (gas) {
        true -> app.tariff.gasCompanies
        false -> app.tariff.companies
        null -> app.tariff.companies + app.tariff.gasCompanies
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (gas == true) R.string.gas_company else if (gas == null) R.string.company_any else R.string.company)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                for (c in list) {
                    if (gas == null && c == app.tariff.gasCompanies.firstOrNull()) {
                        SectionTitle(stringResource(R.string.utility_gas))
                    } else if (gas == null && c == list.first()) {
                        SectionTitle(stringResource(R.string.utility_electricity))
                    }
                    ListItem(
                        headlineContent = { Text(c.code, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(companyName(c) + "\n" + c.area) },
                        leadingContent = { CompanyBadge(c.code, 36.dp) },
                        trailingContent = { RadioButton(selected = current == c.code, onClick = null) },
                        modifier = Modifier.clickable { onPick(c.code) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** KodaWick-coloured monogram per company (deliberately not the company's own logo). */
private val badgeColors = listOf(
    0xFF0E6B5E, 0xFF2F3E4C, 0xFF2A8C7E, 0xFF3D5A80, 0xFF5B6C2E, 0xFF7A4E2D,
    0xFF6A4C93, 0xFF1F7A8C, 0xFF8C2F39, 0xFF44633F, 0xFF4F5D75, 0xFF9C6644,
).map { androidx.compose.ui.graphics.Color(it) }

@Composable
fun CompanyBadge(code: String, size: androidx.compose.ui.unit.Dp = 44.dp) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val i = app.tariff.companies.indexOfFirst { it.code == code }.coerceAtLeast(0)
    Surface(color = badgeColors[i % badgeColors.size], shape = MaterialTheme.shapes.medium) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Text(code.take(2), fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge.latin())
        }
    }
}

private enum class FetchPhase { LOADING, SUBMITTED, WAIT_USER, DONE, NOT_FOUND, ERROR }

/** Gas pages: every visible text in reading order (labels and values are separate texts on these pages). */
private const val GAS_EXTRACT_SCRIPT = """
(function(){
 var out=[]; if(!document.body) return JSON.stringify({cells:[],text:''});
 var w=document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null); var n;
 while((n=w.nextNode())){
   var p=n.parentElement; if(!p) continue; var tag=p.tagName;
   if(tag=='SCRIPT'||tag=='STYLE'||tag=='NOSCRIPT') continue;
   var t=(n.nodeValue||'').replace(/\s+/g,' ').trim(); if(t) out.push(t);
   if(out.length>4000) break;
 }
 return JSON.stringify({cells:out,text:(document.body.innerText||'').slice(0,30000)});
})()
"""

/** SSGC: puts the customer number in the page's form; the user ticks the robot check and submits. */
private fun ssgcFillScript(value: String) = """
(function(){
  var i=document.querySelector('input[name="b"]')||document.querySelector('input[type="text"],input[type="number"],input[type="tel"]');
  if(!i) return 'noform';
  i.value=${FetchArgs.js(value)}; i.dispatchEvent(new Event('input',{bubbles:true}));
  return 'ok';
})()
""".trimIndent()

/**
 * SNGPL: puts the consumer number in SNGPL's bill form and moves to the captcha box; the user types the
 * letters from the picture and taps Submit. The app never reads or fills the captcha.
 * Returns 'ok' (number filled, captcha box found), 'nocaptcha' (number filled) or 'noform'.
 */
private fun sngplFillScript(value: String) = """
(function(){
  function key(e){ return ((e.name||'')+' '+(e.id||'')+' '+(e.placeholder||'')+' '+(e.getAttribute('aria-label')||'')).toLowerCase(); }
  var inputs=[].slice.call(document.querySelectorAll('input')).filter(function(e){
    var t=(e.getAttribute('type')||'text').toLowerCase();
    return (t==='text'||t==='number'||t==='tel'||t==='search') && !e.disabled && e.offsetParent!==null;
  });
  var cap=inputs.filter(function(e){ return /captcha|answer|verif|security|code/.test(key(e)); })[0];
  var num=inputs.filter(function(e){ return e!==cap && /consum|account|acc|ref|customer|cons/.test(key(e)); })[0];
  if(!num && cap){ num=inputs.filter(function(e){ return e!==cap; })[0]; }
  if(!num) return 'noform';
  num.value=${FetchArgs.js(value)};
  num.dispatchEvent(new Event('input',{bubbles:true})); num.dispatchEvent(new Event('change',{bubbles:true}));
  if(cap){ cap.scrollIntoView({block:'center'}); cap.focus(); return 'ok'; }
  num.scrollIntoView({block:'center'});
  return 'nocaptcha';
})()
""".trimIndent()

/** Runs [GAS_EXTRACT_SCRIPT] and parses a gas bill. */
fun readGasBill(web: WebView, onResult: (FetchedBill?, String) -> Unit) {
    web.evaluateJavascript(GAS_EXTRACT_SCRIPT) { raw ->
        val json = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
        val o = json?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (o == null) { onResult(null, ""); return@evaluateJavascript }
        val arr = o.optJSONArray("cells")
        val cells = if (arr == null) emptyList() else (0 until arr.length()).map { arr.optString(it) }
        val text = o.optString("text")
        onResult(GasBill.parse(cells, text), text)
    }
}

/** Fills the official search form. Returns 'ok', 'noform' or 'nobutton'. */
private fun fillScript(mode: String, value: String, ru: String) = """
(function(){
  var m=${FetchArgs.js(mode)}, v=${FetchArgs.js(value)}, rc=${FetchArgs.js(ru)};
  var r=null; document.querySelectorAll('input[name="rbSearchByList"]').forEach(function(e){ if(e.value===m) r=e; }); if(r){r.checked=true;}
  var i=document.querySelector('input[name="searchTextBox"]'); if(!i) return 'noform';
  i.value=v;
  var ru=document.querySelector('[name="ruCodeTextBox"]'); if(ru && rc){ ru.value=rc; }
  var b=document.querySelector('input[name="btnSearch"], #btnSearch'); if(!b) return 'nobutton';
  b.click(); return 'ok';
})()
""".trimIndent()

/** Collects the bill's labelled values from the rendered page for [PitcBill.parse]. */
private const val EXTRACT_SCRIPT = """
(function(){
 function t(e){return e?(e.innerText||e.textContent||'').replace(/\s+/g,' ').trim():''}
 var pairs=[];
 document.querySelectorAll('.label-row, .right-panel-label-row').forEach(function(r){
   var l=r.querySelector('.en-lbl, .right-panel-en'); var n=r.nextElementSibling; if(l&&n) pairs.push([t(l),t(n)]);
 });
 document.querySelectorAll('table tr').forEach(function(tr){var c=tr.querySelectorAll('td,th'); if(c.length==2){pairs.push([t(c[0]),t(c[1])]);}});
 var charges=[]; document.querySelectorAll('.charges-bd-row').forEach(function(r){charges.push([t(r.querySelector('.charges-bd-en')),t(r.querySelector('.charges-bd-val'))])});
 var dates=[]; document.querySelectorAll('.right-grid-cell').forEach(function(c){dates.push([t(c.querySelector('.right-panel-en')),t(c.querySelector('.right-panel-date-val'))])});
 var hist=[]; document.querySelectorAll('.history-row').forEach(function(r){var a=[];r.querySelectorAll('.history-cell').forEach(function(c){a.push(t(c))});hist.push(a)});
 function first(s){var e=document.querySelector(s);return e?t(e):null}
 return JSON.stringify({pairs:pairs,charges:charges,dates:dates,payable:first('.payable-card-amount'),lps:first('.lp-surcharge-top-val'),after:first('.lp-surcharge-bottom-val'),name:first('.val-space--address'),history:hist,text:(document.body?document.body.innerText:'').slice(0,30000)});
})()
"""

/** Turns the script's JSON into the parser's input. Public for the on-device test. */
fun pitcPageFromJson(json: String): PitcPage {
    val o = JSONObject(json)
    fun pairs(k: String): List<Pair<String, String>> {
        val a = o.optJSONArray(k) ?: return emptyList()
        return (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { p -> p.optString(0) to p.optString(1) } }
    }
    fun rows(k: String): List<List<String>> {
        val a = o.optJSONArray(k) ?: return emptyList()
        return (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { r -> (0 until r.length()).map { j -> r.optString(j) } } }
    }
    fun str(k: String): String? = if (o.isNull(k)) null else o.optString(k).ifBlank { null }
    return PitcPage(
        pairs = pairs("pairs"), charges = pairs("charges"), dates = pairs("dates"),
        payable = str("payable"), lateSurcharge = str("lps"), afterDueDate = str("after"), nameAddress = str("name"),
        history = rows("history"), text = o.optString("text"),
    )
}

/** Runs [EXTRACT_SCRIPT] on a WebView and parses the bill. */
fun readBill(web: WebView, onResult: (FetchedBill?, String) -> Unit) {
    web.evaluateJavascript(EXTRACT_SCRIPT) { raw ->
        val json = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
        if (json == null) { onResult(null, ""); return@evaluateJavascript }
        val page = runCatching { pitcPageFromJson(json) }.getOrNull()
        if (page == null) { onResult(null, ""); return@evaluateJavascript }
        onResult(PitcBill.parse(page), page.text)
    }
}

/** Step 2: the official page inside the app; the bill is read from it and shown for review. */
@Composable
fun BillFetchScreen(nav: NavController, states: List<MeterState>?, company: String, mode: String, value: String, ru: String, meterId: Long) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    if (!FetchArgs.valid(app.tariff, company, mode, value, ru)) {
        // A bad or foreign request (for example from another app): show nothing from the web.
        LaunchedEffect(Unit) { Toast.makeText(ctx, ctx.getString(R.string.err_bad_number), Toast.LENGTH_LONG).show(); nav.popBackStack() }
        return
    }
    BillFetchContent(nav, states, company, mode, value, ru, meterId)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BillFetchContent(nav: NavController, states: List<MeterState>?, company: String, mode: String, value: String, ru: String, meterId: Long) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(FetchPhase.LOADING) }
    var bill by remember { mutableStateOf<FetchedBill?>(null) }
    var showReview by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var captchaWrong by remember { mutableStateOf(false) }
    var formMissing by remember { mutableStateOf(false) }
    val isGasCo = app.tariff.isGas(company)
    val path = PitcBill.pagePath(company) ?: "bill"
    val url = if (isGasCo) GasBill.pageUrl(company, value) ?: "https://www.sngpl.com.pk/" else "${PitcBill.ORIGIN}/$path"

    val web = remember {
        WebView.enableSlowWholeDocumentDraw()
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            // Only the official bill pages are shown: no local files, no content URIs, no location, no plain HTTP.
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setGeolocationEnabled(false)
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            // Pop-ups (SNGPL opens the bill in a blank window) load in this same view, still limited to the official pages.
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
        }
    }
    DisposableEffect(Unit) { onDispose { web.stopLoading(); web.destroy() } }

    fun fillGasForm(onDone: (String) -> Unit) {
        val script = if (company == "SSGC") ssgcFillScript(value) else sngplFillScript(value)
        web.evaluateJavascript(script) { r -> onDone(r ?: "") }
    }

    fun onGasPage() {
        // Every page: a bill is read; SNGPL's "Invalid Captcha" goes back to the form; a form is filled again.
        web.postDelayed({
            readGasBill(web) { b, text ->
                when {
                    b != null && b.isUsable && GasBill.looksLikeBill(text) -> {
                        bill = b; phase = FetchPhase.DONE; showReview = true
                    }
                    company == "SNGPL" && GasBill.captchaRejected(text) -> {
                        if (phase == FetchPhase.WAIT_USER) captchaWrong = true
                        phase = FetchPhase.LOADING
                        web.loadUrl(GasBill.SNGPL_FORM)
                    }
                    else -> fillGasForm { r ->
                        when {
                            r.contains("ok") || r.contains("nocaptcha") -> { formMissing = false; phase = FetchPhase.WAIT_USER }
                            phase == FetchPhase.LOADING -> {
                                // Not the form (SNGPL may have moved it): the user opens it on SNGPL's site and pastes the number.
                                Payments.copy(ctx, ctx.getString(R.string.gas_consumer_no), value)
                                formMissing = true; phase = FetchPhase.WAIT_USER
                            }
                        }
                    }
                }
            }
        }, 700)
    }

    fun onPage() {
        if (isGasCo) { onGasPage(); return }
        when (phase) {
            FetchPhase.LOADING -> web.evaluateJavascript(fillScript(mode, value, ru)) { r ->
                // 'noform' can be an in-between page; the timeout below catches a page that never shows the form.
                if (r?.contains("ok") == true) phase = FetchPhase.SUBMITTED
                else if (r?.contains("nobutton") == true) phase = FetchPhase.ERROR
            }
            FetchPhase.SUBMITTED -> web.postDelayed({
                readBill(web) { b, text ->
                    if (b != null && PitcBill.looksLikeBill(text)) {
                        bill = b; phase = FetchPhase.DONE; showReview = true
                    } else if (text.contains("Search Your Electricity Bill", ignoreCase = true) || text.contains("not found", ignoreCase = true) || text.contains("invalid", ignoreCase = true)) {
                        phase = FetchPhase.NOT_FOUND
                    }
                }
            }, 900)
            else -> Unit
        }
    }

    // While the user types the captcha (or a page writes the bill in place), look for the bill every 1.5 s:
    // some pages show it without a new page load.
    LaunchedEffect(phase) {
        while (isGasCo && phase == FetchPhase.WAIT_USER) {
            delay(1_500)
            readGasBill(web) { b, text ->
                if (phase == FetchPhase.WAIT_USER && b != null && b.isUsable && GasBill.looksLikeBill(text)) {
                    bill = b; phase = FetchPhase.DONE; showReview = true
                }
            }
        }
    }

    LaunchedEffect(attempt) {
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val u = request.url
                if (FetchArgs.mayLoad(u)) return false
                // Anything else never loads inside the app. Web links the user taps open in the browser.
                if (request.hasGesture() && (u.scheme == "https" || u.scheme == "http")) openExternal(ctx, u.toString())
                return true
            }
            override fun onPageFinished(view: WebView, u: String) { onPage() }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) phase = FetchPhase.ERROR
            }
        }
        phase = FetchPhase.LOADING
        web.loadUrl(url)
        delay(45_000)
        // The gas companies' robot checks wait for the user, so they have no time limit.
        if (phase == FetchPhase.LOADING || phase == FetchPhase.SUBMITTED) phase = FetchPhase.ERROR
    }

    ScreenScaffold(title = "$company · ${stringResource(R.string.official_bill)}", nav = nav, back = true) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val (bg, msg) = when (phase) {
                FetchPhase.LOADING, FetchPhase.SUBMITTED -> MaterialTheme.colorScheme.surfaceContainer to stringResource(R.string.fetching_bill)
                FetchPhase.WAIT_USER -> MaterialTheme.colorScheme.tertiaryContainer to stringResource(
                    when {
                        company == "SSGC" -> R.string.gas_tick_robot
                        formMissing -> R.string.sngpl_open_form
                        captchaWrong -> R.string.sngpl_captcha_wrong
                        else -> R.string.sngpl_type_captcha
                    },
                )
                FetchPhase.DONE -> MaterialTheme.colorScheme.secondaryContainer to stringResource(R.string.bill_found)
                FetchPhase.NOT_FOUND -> warnColors(false).first to stringResource(R.string.bill_not_found)
                FetchPhase.ERROR -> warnColors(true).first to stringResource(R.string.bill_fetch_error)
            }
            Surface(color = bg) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (phase) {
                            FetchPhase.LOADING, FetchPhase.SUBMITTED -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            FetchPhase.DONE -> Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                            else -> Icon(Icons.Filled.Warning, null, tint = Brand.Amber)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(msg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (phase == FetchPhase.DONE) {
                            AssistChip(onClick = { showReview = true }, label = { Text(stringResource(R.string.save_bill)) }, leadingIcon = { Icon(Icons.Filled.CheckCircle, null) })
                            AssistChip(onClick = { printPage(ctx, web, company) }, label = { Text(stringResource(R.string.pdf_print)) }, leadingIcon = { Icon(Icons.Filled.Print, null) })
                            AssistChip(onClick = { shareImage(ctx, web, company) }, label = { Text(stringResource(R.string.share_image)) }, leadingIcon = { Icon(Icons.Filled.Share, null) })
                            if (Build.VERSION.SDK_INT >= 29) {
                                AssistChip(onClick = { saveImage(ctx, web, company) }, label = { Text(stringResource(R.string.save_image)) }, leadingIcon = { Icon(Icons.Filled.Image, null) })
                            }
                        }
                        if (phase == FetchPhase.WAIT_USER) {
                            AssistChip(onClick = { nav.navigate(Routes.billNew(meterId)) }, label = { Text(stringResource(R.string.enter_bill_manually)) })
                        }
                        if (phase == FetchPhase.ERROR || phase == FetchPhase.NOT_FOUND) {
                            AssistChip(onClick = { attempt++ }, label = { Text(stringResource(R.string.try_again)) }, leadingIcon = { Icon(Icons.Filled.Refresh, null) })
                            AssistChip(onClick = { nav.navigate(Routes.billNew(meterId)) }, label = { Text(stringResource(R.string.enter_bill_manually)) })
                        }
                        AssistChip(onClick = { openExternal(ctx, url) }, label = { Text(stringResource(R.string.open_in_browser)) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) })
                    }
                }
            }
            // imePadding: the page shrinks above the keyboard, so the captcha box stays in view while typing.
            AndroidView(factory = { web }, modifier = Modifier.fillMaxWidth().weight(1f).imePadding())
        }
    }

    val b = bill
    if (showReview && b != null) {
        ReviewDialog(
            bill = b, states = states.orEmpty(), preferredMeter = meterId, company = company,
            onDismiss = { showReview = false },
            onSave = { target, fixed ->
                showReview = false
                scope.launch {
                    val id = if (target > 0) target else app.repo.addMeterFromBill(company, fixed, ctx.getString(if (isGasCo) R.string.sug_gas else R.string.sug_home))
                    val billId = app.repo.saveFetchedBill(id, fixed)
                    BillAlerts.afterSave(ctx, id, billId)
                    Toast.makeText(ctx, ctx.getString(R.string.bill_saved), Toast.LENGTH_SHORT).show()
                    nav.navigate(Routes.billDetail(billId)) { popUpTo(Routes.HOME) }
                }
            },
        )
    }
}

/** Shows what was read from the page; anything missing can be typed before saving. */
@Composable
private fun ReviewDialog(
    bill: FetchedBill,
    states: List<MeterState>,
    preferredMeter: Long,
    company: String,
    onDismiss: () -> Unit,
    onSave: (Long, FetchedBill) -> Unit,
) {
    val locale = currentLocale()
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val gas = app.tariff.isGas(company)
    @Suppress("NAME_SHADOWING") val states = states.filter { it.isGas == gas }
    val match = states.firstOrNull { it.meter.id == preferredMeter }
        ?: states.firstOrNull { bill.referenceNo != null && it.meter.referenceNo == bill.referenceNo }
        ?: states.firstOrNull { bill.customerId != null && it.meter.customerId == bill.customerId }
    var target by remember { mutableLongStateOf(match?.meter?.id ?: -1L) }
    var amount by remember { mutableStateOf(bill.payableWithinDueDate?.let { Fmt.rupees(it).replace(",", "") } ?: "") }
    var units by remember { mutableStateOf(bill.units?.toString() ?: "") }
    var monthText by remember { mutableStateOf((bill.billMonth ?: YearMonth.now()).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.review_bill)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.review_help), style = MaterialTheme.typography.bodySmall)
                bill.consumerName?.let { KeyValue(stringResource(R.string.consumer_name), it) }
                bill.referenceNo?.let { KeyValue(stringResource(R.string.reference_no), it) }
                bill.customerId?.let { KeyValue(stringResource(R.string.customer_id), it) }
                bill.dueDate?.let { KeyValue(stringResource(R.string.due_date), Fmt.date(it.toEpochDay(), locale)) }
                bill.previousReading?.let { KeyValue(stringResource(R.string.previous_reading), Fmt.units(it)) }
                bill.presentReading?.let { KeyValue(stringResource(R.string.present_reading), Fmt.units(it)) }
                bill.arrears?.let { KeyValue(stringResource(R.string.arrears), Fmt.amount(it)) }
                bill.payableAfterDueDate?.let { KeyValue(stringResource(R.string.payable_after_due), Fmt.amount(it)) }
                if (bill.history.isNotEmpty()) KeyValue(stringResource(R.string.history_months), bill.history.size.toString())
                HorizontalDivider()
                OutlinedTextField(monthText, { monthText = it.take(7) }, label = { Text(stringResource(R.string.bill_month_hint)) }, singleLine = true)
                OutlinedTextField(units, { v -> units = v.asciiDigits().take(7) }, label = { GasScope(gas) { Text(str(R.string.units_consumed)) } }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(amount, { v -> amount = v.asciiDigits(".").take(10) }, label = { Text(stringResource(R.string.payable_within_due)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                HorizontalDivider()
                Text(stringResource(R.string.save_to), fontWeight = FontWeight.SemiBold)
                for (s in states) {
                    Row(Modifier.fillMaxWidth().clickable { target = s.meter.id }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = target == s.meter.id, onClick = { target = s.meter.id })
                        Text(s.meter.name + " · " + s.meter.company)
                    }
                }
                Row(Modifier.fillMaxWidth().clickable { target = -1L }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = target == -1L, onClick = { target = -1L })
                    Text(stringResource(R.string.new_connection_from_bill, company))
                }
            }
        },
        confirmButton = {
            val ym = runCatching { YearMonth.parse(monthText) }.getOrNull()
            val amt = amount.toDoubleOrNull()
            TextButton(enabled = ym != null && amt != null, onClick = {
                onSave(target, bill.copy(billMonth = ym, payableWithinDueDate = amt, units = units.toIntOrNull() ?: bill.units))
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun KeyValue(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(v, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

private fun printPage(ctx: Context, web: WebView, company: String) {
    val pm = ctx.getSystemService(PrintManager::class.java) ?: return
    val name = "$company bill"
    runCatching { pm.print(name, web.createPrintDocumentAdapter(name), PrintAttributes.Builder().build()) }
}

private fun capture(web: WebView): Bitmap? = runCatching {
    val density = web.resources.displayMetrics.density
    val h = (web.contentHeight * density).toInt().coerceIn(1, 16000)
    val bmp = Bitmap.createBitmap(web.width.coerceAtLeast(1), h, Bitmap.Config.ARGB_8888)
    Canvas(bmp).also { c -> c.drawColor(android.graphics.Color.WHITE); web.draw(c) }
    bmp
}.getOrNull()

private fun shareImage(ctx: Context, web: WebView, company: String) {
    val bmp = capture(web) ?: return
    val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
    val f = File(dir, "${company.filter { it.isLetter() }.lowercase().ifBlank { "bill" }}-bill.png")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    shareFile(ctx, f, "image/png")
}

private fun saveImage(ctx: Context, web: WebView, company: String) {
    // Android 8 and 9 have no app-only Pictures folder without a storage permission: offer Share instead.
    if (Build.VERSION.SDK_INT < 29) { shareImage(ctx, web, company); return }
    val bmp = capture(web) ?: return
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "${company}-bill-${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Smart Meter Pak")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
    ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    Toast.makeText(ctx, ctx.getString(R.string.image_saved), Toast.LENGTH_SHORT).show()
}

fun shareFile(ctx: Context, f: File, mime: String) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun shareText(ctx: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
