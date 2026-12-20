package com.pulsechat.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** ثلاث لوحات ألوان مأخوذة من الصور المرفقة. */
enum class PulsePalette(
    val labelAr: String,
    val bgStart: Color,
    val bgEnd: Color,
    val accent: Color,
    val onAccent: Color,
    val card: Color,
    val dialog: Color
) {
    // Amber Blaze: #660000 → #E48200
    AMBER(
        "عنبري", Color(0xFF660000), Color(0xFFE48200),
        Color(0xFFFFD9A0), Color(0xFF4A0000), Color(0x59000000), Color(0xFF4A0000)
    ),

    // الأزرق: #021024 · #052659 · #5483B3 · #7DA0CA · #C1E8FF
    BLUE(
        "أزرق", Color(0xFF021024), Color(0xFF052659),
        Color(0xFFC1E8FF), Color(0xFF021024), Color(0x665483B3), Color(0xFF052659)
    ),

    // Royal Ember: #013F4A → #068562
    GREEN(
        "أخضر ملكي", Color(0xFF013F4A), Color(0xFF068562),
        Color(0xFFB8F2DE), Color(0xFF013F4A), Color(0x4D000000), Color(0xFF013F4A)
    )
}

val LocalPalette = staticCompositionLocalOf { PulsePalette.AMBER }

@Composable
fun PulseTheme(palette: PulsePalette, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accent,
        onPrimaryContainer = palette.onAccent,
        secondary = palette.accent,
        onSecondary = palette.onAccent,
        background = Color.Transparent,
        onBackground = Color.White,
        surface = palette.dialog,
        onSurface = Color.White,
        surfaceVariant = palette.card,
        onSurfaceVariant = Color.White,
        surfaceContainer = palette.dialog,
        surfaceContainerHigh = palette.dialog,
        outline = Color.White.copy(alpha = 0.6f),
        error = Color(0xFFFF6B6B)
    )
    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(colorScheme = scheme) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(palette.bgStart, palette.bgEnd)))
            ) {
                content()
            }
        }
    }
}
