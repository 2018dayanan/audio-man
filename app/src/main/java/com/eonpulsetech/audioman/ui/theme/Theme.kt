package com.eonpulsetech.audioman.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.eonpulsetech.audioman.ui.theme.BrandAccent
import com.eonpulsetech.audioman.ui.theme.BrandAccentSoft
import com.eonpulsetech.audioman.ui.theme.BrandPrimary
import com.eonpulsetech.audioman.ui.theme.BrandPrimaryDark

private val DarkColorScheme = darkColorScheme(
    primary = BrandAccent,
    secondary = BrandAccentSoft,
    tertiary = Color(0xFFCF97A6),
    background = BrandPrimaryDark,
    surface = BrandPrimaryDark,
    surfaceVariant = Color(0xFF273354),
    onPrimary = Color.White,
    onSecondary = BrandPrimaryDark,
    onTertiary = BrandPrimaryDark,
    onBackground = Color(0xFFE8EAF0),
    onSurface = Color(0xFFE8EAF0),
    onSurfaceVariant = Color(0xFFB7BDD8)
)

private val LightColorScheme = lightColorScheme(
    primary = BrandPrimary,
    secondary = Color(0xFF6B7C9E),
    tertiary = BrandAccent,
    background = Color(0xFFF5F7FB),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEEF1F6),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1F2636),
    onSurface = Color(0xFF1F2636),
    onSurfaceVariant = Color(0xFF5E6B85)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}