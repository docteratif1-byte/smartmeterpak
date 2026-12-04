@file:OptIn(ExperimentalMaterial3Api::class)

package com.kodawick.smartmeterpak.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.core.CategoryReason
import com.kodawick.smartmeterpak.core.Company
import com.kodawick.smartmeterpak.core.ConsumerType
import com.kodawick.smartmeterpak.core.LineCode
import com.kodawick.smartmeterpak.core.PrintedStatus
import com.kodawick.smartmeterpak.core.Tier
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role

/** Number and date formatting. Digits stay Western, as on Pakistani bills. */
object Fmt {
    private val us = Locale.US
    fun rupees(v: Double): String = NumberFormat.getIntegerInstance(us).format(Math.round(v))
    fun amount(v: Double): String = String.format(us, "%,.2f", v)
    fun units(v: Int): String = NumberFormat.getIntegerInstance(us).format(v)
    fun units(v: Long): String = NumberFormat.getIntegerInstance(us).format(v)
    fun decimal1(v: Double): String = String.format(us, "%.1f", v)
    fun rate(v: Double): String {
        val s = String.format(us, "%.4f", v).trimEnd('0')
        val t = if (s.endsWith(".")) s.dropLast(1) else s
        return if (t.contains('.') && t.substringAfter('.').length == 1) t + "0" else t
    }
    fun kw(v: Double): String = rate(v)
    fun percent(v: Double): String = rate(v * 100) + "%"
    /** Short amount for chart labels: 950, 12.3k, 1.2M. */
    fun compact(v: Double): String = when {
        v >= 1_000_000 -> String.format(us, "%.1fM", v / 1_000_000)
        v >= 10_000 -> String.format(us, "%.0fk", v / 1_000)
        v >= 1_000 -> String.format(us, "%.1fk", v / 1_000)
        else -> NumberFormat.getIntegerInstance(us).format(Math.round(v))
    }
    /** MMBTU with three decimals, as gas bills print it. */
    fun mmbtu(v: Double): String = String.format(us, "%.3f", v)
    /** Whole percent, e.g. 0.237 -> "24%". */
    fun pct0(v: Double): String = Math.round(v * 100).toString() + "%"
    fun date(epochDay: Long, locale: Locale): String = LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
    fun shortDate(epochDay: Long, locale: Locale): String = LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMM", locale))
    fun month(ym: YearMonth, locale: Locale): String = ym.format(DateTimeFormatter.ofPattern("MMM yyyy", locale))
    fun monthShort(ym: YearMonth, locale: Locale): String = ym.format(DateTimeFormatter.ofPattern("MMM", locale))
    fun isoDate(s: String, locale: Locale): String = runCatching { date(LocalDate.parse(s).toEpochDay(), locale) }.getOrDefault(s)
}

/** For Latin-only labels (company codes, the app name): the phone's sans-serif even when Urdu uses Nastaleeq. */
fun TextStyle.latin(): TextStyle = copy(fontFamily = FontFamily.SansSerif, lineHeight = TextUnit.Unspecified, lineHeightStyle = null)

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun isUrdu(): Boolean = currentLocale().language == "ur"

@Composable
fun money(v: Double): String = stringResource(R.string.money_fmt, Fmt.rupees(v))

@Composable
fun companyName(c: Company): String = if (isUrdu()) c.nameUr else c.name

@Composable
fun tierLabel(t: Tier): String = stringResource(
    when (t) {
        Tier.LIFELINE -> R.string.tier_lifeline
        Tier.PROTECTED -> R.string.tier_protected
        Tier.UNPROTECTED -> R.string.tier_unprotected
        Tier.HOME_TOU -> R.string.tier_home_tou
        Tier.SHOP_SMALL -> R.string.tier_shop_small
        Tier.SHOP_LARGE -> R.string.tier_shop_large
        Tier.SHOP_TOU -> R.string.tier_shop_tou
        Tier.IND_B1 -> R.string.tier_ind_b1
        Tier.IND_B1_TOU -> R.string.tier_ind_b1_tou
        Tier.IND_B2 -> R.string.tier_ind_b2
        Tier.IND_B2_TOU -> R.string.tier_ind_b2_tou
        Tier.IND_B3_TOU -> R.string.tier_ind_b3_tou
        Tier.GAS_PROTECTED -> R.string.tier_gas_protected
        Tier.GAS_NON_PROTECTED -> R.string.tier_gas_non_protected
    },
)

fun typeIcon(t: ConsumerType): ImageVector = when (t) {
    ConsumerType.HOME -> Icons.Filled.Home
    ConsumerType.SHOP -> Icons.Filled.Storefront
    ConsumerType.INDUSTRY -> Icons.Filled.Factory
}

@Composable
fun typeLabel(t: ConsumerType): String = stringResource(
    when (t) {
        ConsumerType.HOME -> R.string.type_home
        ConsumerType.SHOP -> R.string.type_shop
        ConsumerType.INDUSTRY -> R.string.type_industry
    },
)

/** Percent change from [old] to [new], or null when there is nothing to compare. */
fun percentChange(new: Double, old: Double?): Double? = if (old == null || old <= 0.0) null else (new - old) / old

@Composable
fun printedLabel(p: PrintedStatus): String = stringResource(
    when (p) {
        PrintedStatus.PROTECTED -> R.string.printed_protected
        PrintedStatus.UNPROTECTED -> R.string.printed_unprotected
        PrintedStatus.LIFELINE -> R.string.printed_lifeline
        PrintedStatus.NOT_SURE -> R.string.printed_not_sure
    },
)

@Composable
fun lineLabel(c: LineCode): String = stringResource(
    when (c) {
        LineCode.ENERGY -> R.string.line_energy
        LineCode.ENERGY_OFF_PEAK -> R.string.line_energy_off_peak
        LineCode.ENERGY_PEAK -> R.string.line_energy_peak
        LineCode.MINIMUM_CHARGE -> R.string.line_minimum
        LineCode.FIXED -> R.string.line_fixed
        LineCode.FC_SURCHARGE -> R.string.line_fcs
        LineCode.QTA -> R.string.line_qta
        LineCode.FPA -> R.string.line_fpa
        LineCode.METER_RENT -> R.string.line_meter_rent
        LineCode.ELECTRICITY_DUTY -> R.string.line_ed
        LineCode.GST -> R.string.line_gst
        LineCode.ED_ON_FPA -> R.string.line_ed_fpa
        LineCode.GST_ON_FPA -> R.string.line_gst_fpa
        LineCode.FURTHER_TAX -> R.string.line_further_tax
        LineCode.EXTRA_TAX -> R.string.line_extra_tax
        LineCode.INCOME_TAX -> R.string.line_income_tax
        LineCode.GAS -> R.string.line_gas
        LineCode.GAS_FIXED -> R.string.line_gas_fixed
    },
)

@Composable
fun reasonText(r: CategoryReason, months: Int): String = when (r) {
    CategoryReason.OVER_LIMIT_THIS_MONTH -> stringResource(R.string.reason_over_this_month)
    CategoryReason.OVER_LIMIT_RECENTLY -> stringResource(R.string.reason_over_recently, months)
    CategoryReason.SIX_MONTHS_WITHIN_LIMIT -> stringResource(R.string.reason_six_months)
    CategoryReason.FROM_BILL -> stringResource(R.string.reason_from_bill)
    CategoryReason.ASSUMED -> stringResource(R.string.reason_assumed)
    CategoryReason.LIFELINE_LIMITS -> stringResource(R.string.reason_lifeline)
    CategoryReason.GAS_WINTER_WITHIN -> stringResource(R.string.reason_gas_winter_within)
    CategoryReason.GAS_WINTER_ABOVE -> stringResource(R.string.reason_gas_winter_above)
    CategoryReason.GAS_OVER_LIMIT_THIS_MONTH -> stringResource(R.string.reason_gas_over_this_month)
}

/** True inside a gas meter's card or screen: [str] then says m³ instead of units. */
val LocalGas = staticCompositionLocalOf { false }

/** Turns an electricity sentence into the gas one: units become m³ (مکعب میٹر in Urdu). */
fun gasify(s: String): String = s
    .replace(Regex("\\bUnits\\b"), "Gas")
    .replace(Regex("\\bunits\\b"), "m³")
    .replace(Regex("\\bunit\\b"), "m³")
    .replace("یونٹ", "مکعب میٹر")

/** [stringResource] that follows [LocalGas]. */
@Composable
fun str(@StringRes id: Int, vararg args: Any): String {
    val s = if (args.isEmpty()) stringResource(id) else stringResource(id, *args)
    return if (LocalGas.current) gasify(s) else s
}

@Composable
fun GasScope(gas: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalGas provides gas, content = content)
}

/** Meter icon: a flame for gas, otherwise the connection type. */
fun meterIcon(s: com.kodawick.smartmeterpak.domain.MeterState): ImageVector =
    if (s.isGas) Icons.Filled.LocalFireDepartment else typeIcon(s.connection.type)

@Composable
fun warnColors(danger: Boolean): Pair<Color, Color> {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (danger) {
        (if (dark) Brand.DangerContainerDark else Brand.DangerContainer) to Brand.Danger
    } else {
        (if (dark) Brand.AmberContainerDark else Brand.AmberContainer) to Brand.Amber
    }
}

/** Screen frame: top bar, optional back arrow, optional bottom navigation. */
@Composable
fun ScreenScaffold(
    title: String,
    nav: NavController,
    back: Boolean = false,
    bottomBar: Boolean = false,
    brandTitle: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            val barColors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background,
            )
            val backButton: @Composable () -> Unit = {
                if (back) {
                    FilledTonalIconButton(
                        onClick = { nav.popBackStack() },
                        modifier = Modifier.padding(start = 8.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            }
            if (brandTitle || !back) {
                TopAppBar(
                    title = {
                        if (brandTitle) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(title, fontWeight = FontWeight.Bold, style = LocalTextStyle.current.latin())
                            }
                        } else {
                            Text(title, maxLines = 1, fontWeight = FontWeight.SemiBold)
                        }
                    },
                    navigationIcon = backButton,
                    actions = actions,
                    colors = barColors,
                )
            } else {
                CenterAlignedTopAppBar(
                    title = { Text(title, maxLines = 1, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = backButton,
                    actions = actions,
                    colors = barColors,
                )
            }
        },
        bottomBar = { if (bottomBar) BottomNav(nav) },
        floatingActionButton = fab,
        content = content,
    )
}

@Composable
private fun BottomNav(nav: NavController) {
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Routes.HOME
    val items = listOf(
        Triple(Routes.HOME, Icons.Filled.Home, R.string.nav_home),
        Triple(Routes.METERS, Icons.Filled.Speed, R.string.nav_meters),
        Triple(Routes.CALC, Icons.Filled.Calculate, R.string.nav_calculate),
        Triple(Routes.REPORTS, Icons.Filled.Insights, R.string.nav_reports),
        Triple(Routes.SETTINGS, Icons.Filled.Settings, R.string.nav_settings),
    )
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((r, icon, label) in items) {
                    val here = route == r || route.startsWith("$r?")
                    val text = stringResource(label)
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .selectable(selected = here, role = Role.Tab) {
                                if (!here) {
                                    nav.navigate(r) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(if (here) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, contentDescription = null, tint = if (here) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (here) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (here) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** The bright blue card for the main number on a screen (bill estimate, calculator result, saved bill). */
@Composable
fun HighlightCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent, contentColor = Color.White),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(Brand.HighlightGradient)), content = content)
    }
}

/** Small rounded label. */
@Composable
fun Pill(text: String, container: Color = MaterialTheme.colorScheme.secondaryContainer, content: Color = MaterialTheme.colorScheme.onSecondaryContainer, latin: Boolean = false) {
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(50)) {
        val st = MaterialTheme.typography.labelMedium
        Text(text, style = if (latin) st.latin() else st, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
fun Disclaimer(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.disclaimer_short),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    )
}

/** Phone-style number pad for meter readings. */
@Composable
fun NumberPad(onDigit: (Char) -> Unit, onBackspace: () -> Unit, modifier: Modifier = Modifier) {
    val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'), listOf('C', '0', '<'))
    // A keypad keeps 1-2-3 order in Urdu too.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in row) {
                    FilledTonalButton(
                        onClick = { if (k == '<') onBackspace() else onDigit(k) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.weight(1f).aspectRatio(2.1f),
                    ) {
                        when (k) {
                            '<' -> Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = stringResource(R.string.delete_digit))
                            'C' -> Text(stringResource(R.string.clear), fontSize = 18.sp)
                            else -> Text(k.toString(), fontSize = 26.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
fun BoxedValue(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth()) { content() }
}
