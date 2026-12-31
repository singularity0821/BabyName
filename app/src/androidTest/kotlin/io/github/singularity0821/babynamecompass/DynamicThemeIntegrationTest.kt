/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme
import io.github.singularity0821.babynamecompass.ui.theme.babyNameColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class DynamicThemeIntegrationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun darkThemeUsesDeviceAccentAndKeepsItsNeutralSurfaces() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val expectedPrimary = dynamicDarkColorScheme(context).primary
        var actualPrimary = Color.Unspecified
        var actualSurface = Color.Unspecified

        compose.setContent {
            BabyNameTheme(darkTheme = true) {
                val colorScheme = MaterialTheme.colorScheme
                SideEffect {
                    actualPrimary = colorScheme.primary
                    actualSurface = colorScheme.surface
                }
            }
        }

        compose.runOnIdle {
            assertEquals(expectedPrimary, actualPrimary)
            assertEquals(babyNameColorScheme(darkTheme = true).surface, actualSurface)
        }
    }
}
