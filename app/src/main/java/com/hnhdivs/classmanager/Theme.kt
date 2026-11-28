package com.hnhdivs.classmanager

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val Bg = Color(0xFF0D1117)
    val Card = Color(0xFF171B26)
    val Card2 = Color(0xFF232838)
    val Text = Color(0xFFF2F4F8)
    val Sub = Color(0xFF8B93A7)
    val Blue = Color(0xFF4C8DFF)
    val Green = Color(0xFF1E9E63)
    val Red = Color(0xFFF0576B)
    val Amber = Color(0xFFE8A33D)

    val Avatars = listOf(
        Color(0xFF4C8DFF), Color(0xFFF0576B), Color(0xFF1E9E63), Color(0xFFA66BF0),
        Color(0xFFE8A33D), Color(0xFF2CB6B0), Color(0xFFE0609A),
    )
}

@Composable
fun ClassManagerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Blue,
            onPrimary = Color.White,
            background = Palette.Bg,
            onBackground = Palette.Text,
            surface = Palette.Card,
            onSurface = Palette.Text,
            surfaceVariant = Palette.Card2,
            onSurfaceVariant = Palette.Sub,
        ),
        content = content,
    )
}
