package com.dz.market.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFF4FD1C5), onPrimary = Color(0xFF00201D),
    secondary = Color(0xFF8AB4F8), tertiary = Color(0xFFF2B84B),
    background = Color(0xFF0B1220), surface = Color(0xFF0F1A2E),
    surfaceVariant = Color(0xFF16243D), onBackground = Color(0xFFE6EDF7), onSurface = Color(0xFFE6EDF7),
    error = Color(0xFFFF6B6B), errorContainer = Color(0xFF4A1F25)
)
private val Light = lightColorScheme(
    primary = Color(0xFF00796B), secondary = Color(0xFF1A56C4), tertiary = Color(0xFF9A6A00),
    background = Color(0xFFF5F8FC), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFE6EDF7),
    error = Color(0xFFC62828), errorContainer = Color(0xFFFFDAD6)
)

@Composable
fun DzTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (darkTheme) Dark else Light, content = content)
