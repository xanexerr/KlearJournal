package com.klearjournal.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val WarmLightColors = lightColorScheme(
    primary = Color(0xFF7C4D2B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC4),
    onPrimaryContainer = Color(0xFF2D1605),
    secondary = Color(0xFF5D5F49),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E5C7),
    onSecondaryContainer = Color(0xFF1A1D0B),
    background = Color(0xFFFFFBF7),
    surface = Color(0xFFFFFBF7),
)

private val WarmDarkColors = darkColorScheme(
    primary = Color(0xFFF3BA90),
    onPrimary = Color(0xFF47270D),
    primaryContainer = Color(0xFF613B1E),
    onPrimaryContainer = Color(0xFFFFDCC4),
    secondary = Color(0xFFC6C9AC),
    onSecondary = Color(0xFF2F311E),
    secondaryContainer = Color(0xFF454833),
    onSecondaryContainer = Color(0xFFE3E5C7),
    background = Color(0xFF16120F),
    surface = Color(0xFF16120F),
)

@Composable
fun KlearJournalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> WarmDarkColors
        else -> WarmLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
