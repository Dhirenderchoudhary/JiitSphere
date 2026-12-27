package com.jiitsphere.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Amber = Color(0xFFE8B00D)

private val Light = lightColorScheme(
    primary = Color(0xFF111111), onPrimary = Color.White,
    background = Color(0xFFF6F6F4), onBackground = Color(0xFF111111),
    surface = Color(0xFFF6F6F4), onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFFFFFFF), onSurfaceVariant = Color(0xFF5E5E5A),
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFEAEAE6),
    outlineVariant = Color(0xFFDADAD5),
)

private val Dark = darkColorScheme(
    primary = Amber, onPrimary = Color.Black,
    background = Color.Black, onBackground = Color(0xFFF2F2F2),
    surface = Color.Black, onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF121212), onSurfaceVariant = Color(0xFFA6A6A6),
    surfaceContainer = Color(0xFF121212), surfaceContainerHigh = Color(0xFF242424),
    outlineVariant = Color(0xFF2E2E2E),
)

val Positive = Color(0xFF1F9D55)
val Negative = Color(0xFFD64545)
val Caution = Color(0xFFD9822B)

@Composable
fun JiitTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
