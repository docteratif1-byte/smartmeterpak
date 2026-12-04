@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import com.kodawick.smartmeterpak.data.ReadingEntity
import com.kodawick.smartmeterpak.domain.MeterState
import com.kodawick.smartmeterpak.notify.Alerts
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun AddReadingScreen(nav: NavController, states: List<MeterState>?, meterId: Long) {
    val s = states?.firstOrNull { it.meter.id == meterId }
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SmartMeterApp
    val scope = rememberCoroutineScope()
    val locale = currentLocale()

    var off by rememberSaveable { mutableStateOf("") }
    var peak by rememberSaveable { mutableStateOf("") }
    var editingPeak by rememberSaveable { mutableStateOf(false) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var note by rememberSaveable { mutableStateOf("") }
    var isBill by rememberSaveable { mutableStateOf(false) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val tou = s?.meter?.timeOfUse == true
    val errLower = str(R.string.err_lower)
    val errEmpty = str(R.string.err_empty)
    val errDate = str(R.string.err_date)

    ScreenScaffold(title = str(R.string.add_reading), nav = nav, back = true) { pad ->
        if (s == null) return@ScreenScaffold
        GasScope(s.isGas) {
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(s.meter.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            s.latest?.let { last ->
                Text(
                    str(R.string.last_reading_line, Fmt.units(last.value), Fmt.date(last.epochDay, locale)) +
                        (last.peakValue?.let { "  ·  " + str(R.string.peak_short, Fmt.units(it)) } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (tou) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReadingBox(str(R.string.off_peak_reading), off, !editingPeak, Modifier.weight(1f)) { editingPeak = false }
                    ReadingBox(str(R.string.peak_reading), peak, editingPeak, Modifier.weight(1f)) { editingPeak = true }
                }
            } else {
                ReadingBox(str(R.string.meter_reading_kwh), off, true, Modifier.fillMaxWidth()) {}
            }

            OutlinedButton(onClick = { showDate = true }) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(str(R.string.reading_date, Fmt.date(day, locale)))
            }

            NumberPad(
                onDigit = { c ->
                    error = null
                    if (c == 'C') {
                        if (editingPeak) peak = "" else off = ""
                    } else if (editingPeak) {
                        if (peak.length < 8) peak = (peak + c).trimStart('0').ifEmpty { "0" }
                    } else {
                        if (off.length < 8) off = (off + c).trimStart('0').ifEmpty { "0" }
                    }
                },
                onBackspace = { if (editingPeak) peak = peak.dropLast(1) else off = off.dropLast(1) },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { isBill = !isBill }) {
                Checkbox(checked = isBill, onCheckedChange = { isBill = it })
                Column {
                    Text(str(R.string.is_bill_reading), style = MaterialTheme.typography.bodyLarge)
                    Text(str(R.string.is_bill_reading_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(80) },
                label = { Text(str(R.string.note_optional)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                onClick = {
                    val v = off.toLongOrNull()
                    val p = if (tou) peak.toLongOrNull() else null
                    val start = s.cycleStart
                    when {
                        v == null || (tou && p == null) -> error = errEmpty
                        start != null && day < start.epochDay -> error = errDate
                        start != null && (v < start.value || (p != null && p < (start.peakValue ?: 0))) -> error = errLower
                        else -> scope.launch {
                            app.repo.addReading(ReadingEntity(meterId = s.meter.id, epochDay = day, value = v, peakValue = p, isBill = isBill, note = note.trim()))
                            Alerts.check(ctx, s.meter.id)
                            nav.popBackStack()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(str(R.string.save_reading)) }
        }
        }
    }

    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = LocalDate.ofEpochDay(day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    showDate = false
                }) { Text(str(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(str(R.string.cancel)) } },
        ) { DatePicker(state = st) }
    }
}

@Composable
private fun ReadingBox(label: String, value: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (value.isEmpty()) "—" else Fmt.units(value.toLong()),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
