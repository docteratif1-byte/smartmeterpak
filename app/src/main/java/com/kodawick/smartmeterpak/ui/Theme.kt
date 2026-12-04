package com.kodawick.smartmeterpak.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import com.kodawick.smartmeterpak.R
import com.kodawick.smartmeterpak.SmartMeterApp
import androidx.compose.ui.graphics.Color

/** KodaWick palette (brand kit): midnight and navy grounds, KodaWick blue, sky blue and ribbon cyan accents. */
object Brand {
    val Midnight = Color(0xFF050C2D)
    val Navy = Color(0xFF0A1E52)
    val KodaWickBlue = Color(0xFF0062F5)
    val SkyBlue = Color(0xFF0084FD)
    val RoyalBlue = Color(0xFF0033C6)
    val RibbonCyan = Color(0xFF00E8FF)
    val Frost = Color(0xFFBFE9FF)
    val Cloud = Color(0xFFF3F6FB)
    val Mist = Color(0xFFDCE4F2)
    val Slate = Color(0xFF5B6780)

    /** The bright blue used for highlight cards and the main button, as in the brand's gradient. */
    val HighlightGradient = listOf(Color(0xFF1E7BFF), RoyalBlue)

    val Success = Color(0xFF1FB37A)
    val Amber = Color(0xFFF2A43A)
    val Danger = Color(0xFFF0545C)
    val AmberContainer = Color(0xFFFFF1D9)
    val DangerContainer = Color(0xFFFDE4E6)
    val AmberContainerDark = Color(0xFF3D2E14)
    val DangerContainerDark = Color(0xFF451C27)
}

/** Light: cloud ground, white cards, midnight ink, KodaWick blue. */
private val Light = lightColorScheme(
    primary = Brand.KodaWickBlue,
    onPrimary = Color.White,
    primaryContainer = Brand.KodaWickBlue,
    onPrimaryContainer = Color.White,
    inversePrimary = Brand.SkyBlue,
    secondary = Color(0xFF0089B8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDEBFF),
    onSecondaryContainer = Brand.Navy,
    tertiary = Color(0xFF0089B8),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6F6FF),
    onTertiaryContainer = Color(0xFF00344A),
    background = Brand.Cloud,
    onBackground = Brand.Midnight,
    surface = Brand.Cloud,
    onSurface = Brand.Midnight,
    surfaceVariant = Color(0xFFE6EDF8),
    onSurfaceVariant = Brand.Slate,
    surfaceTint = Brand.KodaWickBlue,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE3E9F3),
    outline = Color(0xFFAEBBD3),
    outlineVariant = Brand.Mist,
    inverseSurface = Brand.Navy,
    inverseOnSurface = Color.White,
    error = Color(0xFFD63A45),
    errorContainer = Brand.DangerContainer,
    onErrorContainer = Color(0xFF5C0A12),
)

/** Dark: midnight ground, navy cards, bright blue highlights and cyan accents. */
private val Dark = darkColorScheme(
    primary = Color(0xFF2E8BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1268F0),
    onPrimaryContainer = Color.White,
    inversePrimary = Brand.KodaWickBlue,
    secondary = Brand.RibbonCyan,
    onSecondary = Color(0xFF00242E),
    secondaryContainer = Color(0xFF1A2C66),
    onSecondaryContainer = Brand.Frost,
    tertiary = Color(0xFF5CC8FF),
    onTertiary = Color(0xFF00273D),
    tertiaryContainer = Color(0xFF133A6B),
    onTertiaryContainer = Brand.Frost,
    background = Color(0xFF070F33),
    onBackground = Color(0xFFF2F5FF),
    surface = Color(0xFF070F33),
    onSurface = Color(0xFFF2F5FF),
    surfaceVariant = Color(0xFF16245A),
    onSurfaceVariant = Color(0xFF9AA8CC),
    surfaceTint = Color(0xFF2E8BFF),
    surfaceContainerLowest = Color(0xFF050B28),
    surfaceContainerLow = Color(0xFF111D4D),
    surfaceContainer = Color(0xFF132154),
    surfaceContainerHigh = Color(0xFF17265C),
    surfaceContainerHighest = Color(0xFF142257),
    surfaceBright = Color(0xFF22346F),
    surfaceDim = Color(0xFF070F33),
    outline = Color(0xFF3C4F8A),
    outlineVariant = Color(0xFF1F3170),
    inverseSurface = Color(0xFFE6ECFA),
    inverseOnSurface = Brand.Midnight,
    error = Color(0xFFFF7A84),
    onError = Color(0xFF4A0010),
    errorContainer = Brand.DangerContainerDark,
    onErrorContainer = Color(0xFFFFDADD),
)

/** Rounded, soft shapes like the brand's cards: 20 dp cards, 28 dp sheets and dialogs. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Noto Nastaliq Urdu (SIL Open Font License 1.1), one variable font file for all weights. */
private val Nastaliq = FontFamily(
    Font(R.font.noto_nastaliq_urdu, FontWeight.Normal),
    Font(R.font.noto_nastaliq_urdu, FontWeight.Medium),
    Font(R.font.noto_nastaliq_urdu, FontWeight.SemiBold),
    Font(R.font.noto_nastaliq_urdu, FontWeight.Bold),
)

/** Nastaleeq needs much taller lines than Latin text; the line box is centred so nothing is cut off. */
private fun TextStyle.nastaliq() = copy(
    fontFamily = Nastaliq,
    lineHeight = 1.9.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

private val Base = Typography()

private val UrduTypography = Typography(
    displayLarge = Base.displayLarge.nastaliq(),
    displayMedium = Base.displayMedium.nastaliq(),
    displaySmall = Base.displaySmall.nastaliq(),
    headlineLarge = Base.headlineLarge.nastaliq(),
    headlineMedium = Base.headlineMedium.nastaliq(),
    headlineSmall = Base.headlineSmall.nastaliq(),
    titleLarge = Base.titleLarge.nastaliq(),
    titleMedium = Base.titleMedium.nastaliq(),
    titleSmall = Base.titleSmall.nastaliq(),
    bodyLarge = Base.bodyLarge.nastaliq(),
    bodyMedium = Base.bodyMedium.nastaliq(),
    bodySmall = Base.bodySmall.nastaliq(),
    labelLarge = Base.labelLarge.nastaliq(),
    labelMedium = Base.labelMedium.nastaliq(),
    labelSmall = Base.labelSmall.nastaliq(),
)

@Composable
fun SmartMeterTheme(content: @Composable () -> Unit) {
    val app = LocalContext.current.applicationContext as SmartMeterApp
    app.prefs.version.collectAsState().value
    val dark = when (app.prefs.theme) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemInDarkTheme()
    }
    val urdu = LocalConfiguration.current.locales[0].language == "ur"
    val type = if (urdu && app.prefs.urduFont == "NASTALEEQ") UrduTypography else Base
    // Status and navigation bar icons follow the app's theme, not only the phone's.
    val activity = LocalContext.current.findActivity()
    LaunchedEffect(dark, activity) {
        activity?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = type, shapes = AppShapes, content = content)
}

private tailrec fun android.content.Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
