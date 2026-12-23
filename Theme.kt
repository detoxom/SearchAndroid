package com.searchbrowser.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SearchDarkColors = darkColorScheme(
    primary = Color(0xFFF4F4F6),
    onPrimary = Color(0xFF111113),
    secondary = Color(0xFFA1A1AA),
    onSecondary = Color(0xFF111113),
    background = Color(0xFF0E0E10),
    onBackground = Color(0xFFF4F4F6),
    surface = Color(0xFF18181B),
    onSurface = Color(0xFFF4F4F6),
    surfaceVariant = Color(0xFF242429),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF323238),
    error = Color(0xFFEF4444)
)

private val SearchLightColors = lightColorScheme(
    primary = Color(0xFF111113),
    onPrimary = Color(0xFFFAFAFA),
    secondary = Color(0xFF52525B),
    onSecondary = Color(0xFFFAFAFA),
    background = Color(0xFFFAF9F6),
    onBackground = Color(0xFF111113),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111113),
    surfaceVariant = Color(0xFFF1F1F4),
    onSurfaceVariant = Color(0xFF52525B),
    outline = Color(0xFFE2E2E8),
    error = Color(0xFFDC2626)
)

@Composable
fun SearchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) SearchDarkColors else SearchLightColors,
        content = content
    )
}
