package com.phantomvault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Navy = Color(0xFF050A14)
val NavySurface = Color(0xFF0B1426)
val Cyan = Color(0xFF00E5FF)
val ElectricBlue = Color(0xFF2979FF)
val TextPrimary = Color(0xFFE6F1FF)
val TextMuted = Color(0xFF8FA3BF)
val Danger = Color(0xFFFF5370)
val Good = Color(0xFF00E676)

private val Scheme = darkColorScheme(
    primary = Cyan,
    onPrimary = Color.Black,
    secondary = ElectricBlue,
    background = Navy,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF12203A),
    onSurfaceVariant = TextMuted,
    primaryContainer = Color(0xFF0A3A4A),
    onPrimaryContainer = Cyan,
    error = Danger,
    outline = Color(0xFF2A3B5A)
)

private val PvTypography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, letterSpacing = 0.8.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp, letterSpacing = 0.4.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.6.sp)
)

@Composable
fun PhantomTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = PvTypography, content = content)
}

/** Glass-like translucent card surface with a thin cyan edge. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(20.dp)): Modifier = this
    .clip(shape)
    .background(Brush.linearGradient(listOf(Color(0x2200E5FF), Color(0x142979FF), Color(0x0A000000))))
    .border(1.dp, Color(0x3300E5FF), shape)

@Composable
fun CyberBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF08142E), Navy, Color.Black))),
        content = content
    )
}
