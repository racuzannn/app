package com.venice.hackkit.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

val Matrix = Color(0xFF00FF66)
val MatrixDim = Color(0xFF00A843)
val Bg = Color(0xFF050806)
val Panel = Color(0xFF0A1410)
val Amber = Color(0xFFFFB000)
val Red = Color(0xFFFF3B3B)
val Cyan = Color(0xFF00E5FF)

val Mono = FontFamily.Monospace

private val scheme = darkColorScheme(
    primary = Matrix,
    onPrimary = Bg,
    secondary = Cyan,
    background = Bg,
    onBackground = Matrix,
    surface = Panel,
    onSurface = Matrix,
    error = Red
)

private val typo = Typography(
    bodySmall = TextStyle(fontFamily = Mono, fontSize = 11.sp, color = Matrix),
    bodyMedium = TextStyle(fontFamily = Mono, fontSize = 13.sp, color = Matrix),
    labelSmall = TextStyle(fontFamily = Mono, fontSize = 10.sp, color = MatrixDim),
    titleSmall = TextStyle(fontFamily = Mono, fontSize = 12.sp, color = Matrix)
)

@Composable
fun HackTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typo, content = content)
}
