package ru.consumo.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ConsumoColors {
    val Canvas = Color(0xFF121518)
    val Panel = Color(0xFF1B2026)
    val Elevated = Color(0xFF242B33)
    val Border = Color(0xFF39434F)
    val BorderBright = Color(0xFF526070)
    val TextPrimary = Color(0xFFE8ECEF)
    val TextSecondary = Color(0xFF9AA5B1)
    val Nixie = Color(0xFFFF9E3D)
    val Signal = Color(0xFFE85D2A)
    val Expense = Color(0xFFD94E3A)
    val Income = Color(0xFF4FA37A)
    val ReadoutBackground = Color(0xFF0D1013)
    val ExpenseBg = Color(0x2ED94E3A)
    val IncomeBg = Color(0x2E4FA37A)
    val DropdownBg = Color(0xF230241D)
}

val Mono = FontFamily.Monospace
val Sans = FontFamily.SansSerif

private val DarkColors = darkColorScheme(
    primary = ConsumoColors.Nixie,
    onPrimary = Color(0xFF1A1205),
    secondary = ConsumoColors.Signal,
    onSecondary = Color.White,
    background = ConsumoColors.Canvas,
    onBackground = ConsumoColors.TextPrimary,
    surface = ConsumoColors.Panel,
    onSurface = ConsumoColors.TextPrimary,
    surfaceVariant = ConsumoColors.Elevated,
    onSurfaceVariant = ConsumoColors.TextSecondary,
    outline = ConsumoColors.Border,
    error = ConsumoColors.Expense
)

private val ConsumoType = Typography(
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 15.sp, color = ConsumoColors.TextPrimary),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 13.sp, color = ConsumoColors.TextPrimary),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 11.sp, color = ConsumoColors.TextSecondary),
    titleMedium = TextStyle(fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = ConsumoColors.TextPrimary),
    titleSmall = TextStyle(fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = ConsumoColors.TextSecondary),
    labelMedium = TextStyle(fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
)

@Composable
fun ConsumoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = ConsumoType,
        content = content
    )
}