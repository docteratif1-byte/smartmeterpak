package com.kodawick.smartmeterpak.ui

import androidx.compose.foundation.isSystemInDarkTheme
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

/** KodaWick palette. */
object Brand {
    val DeepSeaGreen = Color(0xFF0E6B5E)
    val CharcoalBlue = Color(0xFF2F3E4C)
    val LightTeal = Color(0xFF7FDCCF)
    val DarkCharcoal = Color(0xFF14181C)
    val Success = Color(0xFF1E9E62)
    val Amber = Color(0xFFE09B1A)
    val Danger = Color(0xFFD64545)
    val AmberContainer = Color(0xFFFFF1D6)
    val DangerContainer = Color(0xFFFDE3E3)
    val AmberContainerDark = Color(0xFF4A3712)
    val DangerContainerDark = Color(0xFF4F1E1E)
}

private val Light = lightColorScheme(
    primary = Brand.DeepSeaGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFE9),
    onPrimaryContainer = Color(0xFF00201B),
    secondary = Brand.CharcoalBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE4EC),
    onSecondaryContainer = Color(0xFF17232E),
    tertiary = Color(0xFF2A8C7E),
    tertiaryContainer = Color(0xFFD7F5F0),
    onTertiaryContainer = Color(0xFF00201B),
    background = Color.White,
    onBackground = Color(0xFF1A1F23),
    surface = Color.White,
    onSurface = Color(0xFF1A1F23),
    surfaceVariant = Color(0xFFEEF3F2),
    onSurfaceVariant = Color(0xFF55636A),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F9F8),
    surfaceContainer = Color(0xFFF1F5F4),
    surfaceContainerHigh = Color(0xFFEAF0EE),
    surfaceContainerHighest = Color(0xFFE3EAE8),
    outline = Color(0xFFB7C3C0),
    outlineVariant = Color(0xFFDDE5E3),
    error = Brand.Danger,
)

private val Dark = darkColorScheme(
    primary = Brand.LightTeal,
    onPrimary = Color(0xFF00201B),
    primaryContainer = Color(0xFF0A5249),
    onPrimaryContainer = Color(0xFFCDEFE9),
    secondary = Color(0xFFB7C8D8),
    onSecondary = Color(0xFF17232E),
    secondaryContainer = Brand.CharcoalBlue,
    onSecondaryContainer = Color(0xFFDCE4EC),
    tertiary = Color(0xFF7FDCCF),
    tertiaryContainer = Color(0xFF184840),
    onTertiaryContainer = Color(0xFFD7F5F0),
    background = Brand.DarkCharcoal,
    onBackground = Color(0xFFE3E8E7),
    surface = Brand.DarkCharcoal,
    onSurface = Color(0xFFE3E8E7),
    surfaceVariant = Color(0xFF2A3236),
    onSurfaceVariant = Color(0xFFB9C4C7),
    surfaceContainerLowest = Color(0xFF0F1215),
    surfaceContainerLow = Color(0xFF1A1F23),
    surfaceContainer = Color(0xFF1E2428),
    surfaceContainerHigh = Color(0xFF252C30),
    surfaceContainerHighest = Color(0xFF30383C),
    outline = Color(0xFF6E7B7F),
    outlineVariant = Color(0xFF3A4448),
    error = Color(0xFFFF8A80),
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
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = type, content = content)
}
