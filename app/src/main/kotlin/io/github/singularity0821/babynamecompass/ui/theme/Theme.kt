package io.github.singularity0821.babynamecompass.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

private val BabyNameLightColors = lightColorScheme(
    primary = Color(0xFF514B8A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E4FF),
    onPrimaryContainer = Color(0xFF302B60),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1B20),
    surfaceVariant = Color(0xFFF7F6FA),
    onSurfaceVariant = Color(0xFF666471),
    outline = Color(0xFFC8C5D1),
    outlineVariant = Color(0xFFE5E2EB),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1C1B20)
)

private val BabyNameDarkColors = darkColorScheme(
    primary = Color(0xFFC8C1FF),
    onPrimary = Color(0xFF2A245D),
    primaryContainer = Color(0xFF3D376E),
    onPrimaryContainer = Color(0xFFE8E4FF),
    surface = Color(0xFF1C1B20),
    onSurface = Color(0xFFE6E1E9),
    surfaceVariant = Color(0xFF2D2B33),
    onSurfaceVariant = Color(0xFFC8C5D1),
    outline = Color(0xFF918E9A),
    outlineVariant = Color(0xFF4B4852),
    background = Color(0xFF1C1B20),
    onBackground = Color(0xFFE6E1E9)
)

private fun ColorScheme.withBabyNameDarkNeutrals(): ColorScheme = copy(
    background = BabyNameDarkColors.background,
    onBackground = BabyNameDarkColors.onBackground,
    surface = BabyNameDarkColors.surface,
    onSurface = BabyNameDarkColors.onSurface,
    surfaceVariant = BabyNameDarkColors.surfaceVariant,
    onSurfaceVariant = BabyNameDarkColors.onSurfaceVariant,
    inverseSurface = BabyNameDarkColors.inverseSurface,
    inverseOnSurface = BabyNameDarkColors.inverseOnSurface,
    outline = BabyNameDarkColors.outline,
    outlineVariant = BabyNameDarkColors.outlineVariant,
    scrim = BabyNameDarkColors.scrim,
    surfaceBright = BabyNameDarkColors.surfaceBright,
    surfaceDim = BabyNameDarkColors.surfaceDim,
    surfaceContainer = BabyNameDarkColors.surfaceContainer,
    surfaceContainerHigh = BabyNameDarkColors.surfaceContainerHigh,
    surfaceContainerHighest = BabyNameDarkColors.surfaceContainerHighest,
    surfaceContainerLow = BabyNameDarkColors.surfaceContainerLow,
    surfaceContainerLowest = BabyNameDarkColors.surfaceContainerLowest
)

internal fun babyNameColorScheme(
    darkTheme: Boolean,
    dynamicColorSupported: Boolean = false,
    dynamicLightColors: ColorScheme? = null,
    dynamicDarkColors: ColorScheme? = null
): ColorScheme = when {
    dynamicColorSupported && darkTheme ->
        dynamicDarkColors?.withBabyNameDarkNeutrals() ?: BabyNameDarkColors
    dynamicColorSupported -> dynamicLightColors ?: BabyNameLightColors
    darkTheme -> BabyNameDarkColors
    else -> BabyNameLightColors
}

@Composable
fun BabyNameTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dynamicLightColors = if (dynamicColorSupported) {
        remember(context, configuration) { dynamicLightColorScheme(context) }
    } else {
        null
    }
    val dynamicDarkColors = if (dynamicColorSupported) {
        remember(context, configuration) { dynamicDarkColorScheme(context) }
    } else {
        null
    }

    MaterialTheme(
        colorScheme = babyNameColorScheme(
            darkTheme = darkTheme,
            dynamicColorSupported = dynamicColorSupported,
            dynamicLightColors = dynamicLightColors,
            dynamicDarkColors = dynamicDarkColors
        ),
        content = content,
    )
}
