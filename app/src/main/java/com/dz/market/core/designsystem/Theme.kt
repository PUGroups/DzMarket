package com.dz.market.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private val Dark = darkColorScheme(
    primary = Color(0xFF4FD1C5), onPrimary = Color(0xFF00201D),
    secondary = Color(0xFF8AB4F8), tertiary = Color(0xFFF2B84B),
    background = Color(0xFF0B1220), surface = Color(0xFF0F1A2E),
    surfaceVariant = Color(0xFF16243D), onBackground = Color(0xFFE6EDF7), onSurface = Color(0xFFE6EDF7),
    primaryContainer = Color(0xFF0B4F49), onPrimaryContainer = Color(0xFFC9F5EF),
    secondaryContainer = Color(0xFF17443F), onSecondaryContainer = Color(0xFFD5F2EE), onSurfaceVariant = Color(0xFFB4C2D6),
    surfaceContainerLowest = Color(0xFF0A111E), surfaceContainerLow = Color(0xFF111D33), surfaceContainer = Color(0xFF13203A),
    surfaceContainerHigh = Color(0xFF182844), surfaceContainerHighest = Color(0xFF1D3050), outline = Color(0xFF6F819B), outlineVariant = Color(0xFF2B3B55),
    error = Color(0xFFFF6B6B), errorContainer = Color(0xFF4A1F25)
)
private val Light = lightColorScheme(
    primary = Color(0xFF00796B), secondary = Color(0xFF1A56C4), tertiary = Color(0xFF9A6A00),
    background = Color(0xFFF5F8FC), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFE6EDF7),
    onPrimary = Color.White, primaryContainer = Color(0xFFBFEBE4), onPrimaryContainer = Color(0xFF00201C),
    secondaryContainer = Color(0xFFD3EFEA), onSecondaryContainer = Color(0xFF06302B), onSurfaceVariant = Color(0xFF46566B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7FAFB), surfaceContainer = Color(0xFFF1F6F8),
    surfaceContainerHigh = Color(0xFFEAF1F4), surfaceContainerHighest = Color(0xFFE4EDF1), outline = Color(0xFF74859A), outlineVariant = Color(0xFFCBD6E0),
    error = Color(0xFFC62828), errorContainer = Color(0xFFFFDAD6)
)

@Composable
fun DzTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (darkTheme) Dark else Light, content = content)

private val isDark @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f
/** ألوان الحالة بتباين كافٍ في الوضعين. */
val okColor: Color @Composable get() = if (isDark) Color(0xFF7BD88F) else Color(0xFF2E7D32)
val warnColor: Color @Composable get() = if (isDark) Color(0xFFF9C74F) else Color(0xFF9A6A00)
@Composable fun healthColor(h: Int): Color = when { h >= 80 -> okColor; h >= 40 -> warnColor; else -> MaterialTheme.colorScheme.error }
