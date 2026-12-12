package com.vault.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object V {
    val Bg = Color(0xFF15171B)
    val Card = Color(0xFF24262C)
    val Sec = Color(0xFF30323B)
    val Gold = Color(0xFFD9BC83)
    val Txt = Color(0xFFF3F0E9)
    val Txt2 = Color(0xFF999DA7)
}

@Composable
fun VaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = V.Gold,
            onPrimary = V.Bg,
            secondary = V.Gold,
            background = V.Bg,
            onBackground = V.Txt,
            surface = V.Bg,
            onSurface = V.Txt,
            surfaceVariant = V.Card,
            onSurfaceVariant = V.Txt2,
            secondaryContainer = V.Sec,
            onSecondaryContainer = V.Gold,
            outline = V.Sec,
            surfaceContainerLowest = V.Bg,
            surfaceContainerLow = V.Card,
            surfaceContainer = V.Card,
            surfaceContainerHigh = V.Sec,
            surfaceContainerHighest = V.Sec
        ),
        content = content
    )
}
