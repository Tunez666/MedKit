package com.tunez.medkit

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun MedTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors =
        if (dark)
            darkColorScheme(
                primary = Color(0xff9ad6bb),
                primaryContainer = Color(0xff214f40),
                onPrimaryContainer = Color(0xffc7f5de),
                surface = Color(0xff17211e),
                background = Color(0xff101815),
            )
        else
            lightColorScheme(
                primary = Color(0xff23634f),
                primaryContainer = Color(0xffd5efe1),
                onPrimaryContainer = Color(0xff133f31),
                background = Color(0xfff3f7f4),
                surface = Color.White,
                secondaryContainer = Color(0xffd5efe1),
            )
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(medium = RoundedCornerShape(20.dp)),
        content = content,
    )
}
