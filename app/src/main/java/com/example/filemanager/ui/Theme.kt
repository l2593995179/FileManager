package com.example.filemanager.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// FV 实测配色
val Accent = Color(0xFF1E80EF)
val Indicator = Color(0xFF008AFF)
val FolderBlue = Color(0xFF4FA3F7)
val BgLight = Color(0xFFF0F0F0)
val BgDark = Color(0xFF000000)
val CardLight = Color(0xFFFFFFFF)
val CardDark = Color(0xFF2B2B2B)
val Divider = Color(0xFFF2F2F2)
val TextPrimaryLight = Color(0xFF1A1A1A)
val TextPrimaryDark = Color(0xFFF2F2F2)
val TextSecondary = Color(0xFF7A7F87)

val LightColors = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = Indicator,
    background = BgLight,
    onBackground = TextPrimaryLight,
    surface = CardLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = BgLight,
    onSurfaceVariant = TextSecondary
)

val DarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = Indicator,
    background = BgDark,
    onBackground = TextPrimaryDark,
    surface = CardDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = CardDark,
    onSurfaceVariant = Color(0xFF9AA0A8)
)

@Composable
fun FileManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
