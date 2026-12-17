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
                primary = Color(0xff91D7B9),
                onPrimary = Color(0xff00382A),
                primaryContainer = Color(0xff104E3C),
                onPrimaryContainer = Color(0xffC2F6DD),
                secondary = Color(0xffAECFC0),
                onSecondary = Color(0xff19372D),
                secondaryContainer = Color(0xff29473C),
                onSecondaryContainer = Color(0xffD2EDE0),
                tertiary = Color(0xffFFC477),
                onTertiary = Color(0xff452900),
                tertiaryContainer = Color(0xff603B00),
                onTertiaryContainer = Color(0xffFFDFB1),
                background = Color(0xff0E1714),
                onBackground = Color(0xffE0ECE5),
                surface = Color(0xff16211D),
                onSurface = Color(0xffE0ECE5),
                surfaceVariant = Color(0xff34463E),
                onSurfaceVariant = Color(0xffB7CBC1),
                surfaceContainer = Color(0xff202F29),
                surfaceContainerLow = Color(0xff192620),
                surfaceContainerLowest = Color(0xff09110E),
                surfaceContainerHigh = Color(0xff293A32),
                surfaceContainerHighest = Color(0xff34463E),
                surfaceBright = Color(0xff384B42),
                surfaceDim = Color(0xff0E1714),
                surfaceTint = Color(0xff91D7B9),
                inverseSurface = Color(0xffE0ECE5),
                inverseOnSurface = Color(0xff263C33),
                inversePrimary = Color(0xff14664F),
                outline = Color(0xff91A99D),
                outlineVariant = Color(0xff3D5249),
                error = Color(0xffFFADB2),
                onError = Color(0xff600F1D),
                errorContainer = Color(0xff802331),
                onErrorContainer = Color(0xffFFDBDB),
            )
        else
            lightColorScheme(
                primary = Color(0xff14664F),
                onPrimary = Color(0xffFFFFFF),
                primaryContainer = Color(0xffD1F3E2),
                onPrimaryContainer = Color(0xff083F30),
                secondary = Color(0xff48645A),
                onSecondary = Color(0xffFFFFFF),
                secondaryContainer = Color(0xffE0EFE8),
                onSecondaryContainer = Color(0xff1D4033),
                tertiary = Color(0xff885300),
                onTertiary = Color(0xffFFFFFF),
                tertiaryContainer = Color(0xffFFEBCD),
                onTertiaryContainer = Color(0xff553200),
                background = Color(0xffF3F7F5),
                onBackground = Color(0xff162820),
                surface = Color(0xffFFFFFF),
                onSurface = Color(0xff162820),
                surfaceVariant = Color(0xffE5EEE9),
                onSurfaceVariant = Color(0xff486056),
                surfaceContainer = Color(0xffEAF2ED),
                surfaceContainerLow = Color(0xffF1F7F4),
                surfaceContainerLowest = Color(0xffFFFFFF),
                surfaceContainerHigh = Color(0xffE3EEE7),
                surfaceContainerHighest = Color(0xffDAE8DF),
                surfaceBright = Color(0xffFFFFFF),
                surfaceDim = Color(0xffD5E2DB),
                surfaceTint = Color(0xff14664F),
                inverseSurface = Color(0xff263C33),
                inverseOnSurface = Color(0xffF0FAF5),
                inversePrimary = Color(0xff91D7B9),
                outline = Color(0xff687F74),
                outlineVariant = Color(0xffD2E2D9),
                error = Color(0xffB32632),
                onError = Color(0xffFFFFFF),
                errorContainer = Color(0xffFFE1E1),
                onErrorContainer = Color(0xff791323),
            )
    MaterialTheme(
        colorScheme = colors,
        shapes =
            Shapes(
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp),
            ),
        content = content,
    )
}

object Gap {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val base = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}
