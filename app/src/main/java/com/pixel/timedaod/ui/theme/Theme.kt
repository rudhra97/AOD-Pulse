package com.pixel.timedaod.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val PixelDarkColors = darkColorScheme(
    primary = Color(0xFF9AC0FF),
    onPrimary = Color(0xFF002D63),
    primaryContainer = Color(0xFF1A3A68),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFF9CD4B8),
    onSecondary = Color(0xFF003824),
    secondaryContainer = Color(0xFF174E38),
    onSecondaryContainer = Color(0xFFB7F0D3),
    tertiary = Color(0xFFFFCF86),
    onTertiary = Color(0xFF432C00),
    background = Color(0xFF0D1016),
    onBackground = Color(0xFFE4E7EE),
    surface = Color(0xFF141821),
    onSurface = Color(0xFFE4E7EE),
    surfaceVariant = Color(0xFF1E2430),
    onSurfaceVariant = Color(0xFFB5BECE),
    outline = Color(0xFF394153),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val PixelLightColors = lightColorScheme(
    primary = Color(0xFF1B5BB5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF001B3E),
    secondary = Color(0xFF1E6B4B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB7F0D3),
    onSecondaryContainer = Color(0xFF002113),
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF181C23),
    surface = Color.White,
    onSurface = Color(0xFF181C23),
    surfaceVariant = Color(0xFFE8EDF5),
    onSurfaceVariant = Color(0xFF475062),
    outline = Color(0xFFC6CFDD)
)

private val AodTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun AodPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> PixelDarkColors
        else -> PixelLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AodTypography,
        content = content
    )
}
