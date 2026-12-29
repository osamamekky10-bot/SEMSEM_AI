package com.semsem.ai.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Brand {
    val Navy = Color(0xFF0B1020)
    val NavyDeep = Color(0xFF070B16)
    val NavySoft = Color(0xFF121B36)
    val Surface = Color(0xFF151D33)
    val SurfaceHigh = Color(0xFF1E2946)
    val Primary = Color(0xFF9AA7FF)
    val PrimaryDeep = Color(0xFF5A6BE0)
    val Mint = Color(0xFF6EE7B7)
    val Text = Color(0xFFE9EDF9)
    val Muted = Color(0xFFA3B0CE)
    val Danger = Color(0xFFFF8A8A)
    val OnPrimary = Color(0xFF0B1020)
}

@Composable
fun SemsemTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Brand.Primary,
            onPrimary = Brand.OnPrimary,
            secondary = Brand.Mint,
            onSecondary = Brand.OnPrimary,
            background = Brand.Navy,
            onBackground = Brand.Text,
            surface = Brand.Surface,
            onSurface = Brand.Text,
            surfaceVariant = Brand.SurfaceHigh,
            onSurfaceVariant = Brand.Muted,
            error = Brand.Danger
        ),
        content = content
    )
}
