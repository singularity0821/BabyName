/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import io.github.singularity0821.babynamecompass.ui.theme.babyNameColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ThemeColorSchemeTest {
    private val dynamicLightColors = lightColorScheme(primary = Color(0xFF006A60))
    private val dynamicDarkColors = darkColorScheme(primary = Color(0xFF4CD9C6))

    @Test
    fun usesDynamicSchemeForSelectedLightOrDarkModeWhenSupported() {
        assertSame(
            dynamicLightColors,
            babyNameColorScheme(
                darkTheme = false,
                dynamicColorSupported = true,
                dynamicLightColors = dynamicLightColors,
                dynamicDarkColors = dynamicDarkColors
            )
        )
        val selectedDarkColors = babyNameColorScheme(
            darkTheme = true,
            dynamicColorSupported = true,
            dynamicLightColors = dynamicLightColors,
            dynamicDarkColors = dynamicDarkColors
        )
        assertEquals(dynamicDarkColors.primary, selectedDarkColors.primary)
        assertEquals(
            babyNameColorScheme(darkTheme = true).surface,
            selectedDarkColors.surface
        )
        assertEquals(
            babyNameColorScheme(darkTheme = true).surfaceContainer,
            selectedDarkColors.surfaceContainer
        )
    }

    @Test
    fun retainsStaticSchemesWhenDynamicColorIsNotSupported() {
        assertEquals(
            babyNameColorScheme(darkTheme = false),
            babyNameColorScheme(
                darkTheme = false,
                dynamicColorSupported = false,
                dynamicLightColors = dynamicLightColors,
                dynamicDarkColors = dynamicDarkColors
            )
        )
        assertEquals(
            babyNameColorScheme(darkTheme = true),
            babyNameColorScheme(
                darkTheme = true,
                dynamicColorSupported = false,
                dynamicLightColors = dynamicLightColors,
                dynamicDarkColors = dynamicDarkColors
            )
        )
    }
}
