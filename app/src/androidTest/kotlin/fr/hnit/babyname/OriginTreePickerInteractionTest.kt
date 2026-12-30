/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OriginTreePickerInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun groupAndLeafSelectionKeepTheIndividualOriginsInSync() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val selectedOrigins = mutableStateOf(setOf("France"))
        val europeLabel = context.getString(R.string.origin_group_europe)

        compose.setContent {
            MaterialTheme {
                OriginTreePicker(
                    origins = listOf("France", "Germany", "India"),
                    selectedOrigins = selectedOrigins.value,
                    onSelectedOriginsChange = { selectedOrigins.value = it }
                )
            }
        }

        compose.onNodeWithContentDescription(
            context.getString(R.string.origin_group_expand, europeLabel)
        ).performClick()
        compose.onNodeWithText(Origins.getLocaleOriginName(context, "Germany")).assertIsDisplayed()

        val europe = compose.onNodeWithContentDescription(europeLabel)
        europe.assertIsIndeterminate()
        europe.performClick()
        compose.runOnIdle {
            assertEquals(setOf("France", "Germany"), selectedOrigins.value)
        }
        europe.assertIsOn()

        compose.onNodeWithText(Origins.getLocaleOriginName(context, "Germany")).performClick()
        compose.runOnIdle {
            assertEquals(setOf("France"), selectedOrigins.value)
        }
        europe.assertIsIndeterminate()

        europe.performClick()
        compose.runOnIdle {
            assertEquals(setOf("France", "Germany"), selectedOrigins.value)
        }
        europe.assertIsOn()

        europe.performClick()
        compose.runOnIdle {
            assertEquals(emptySet<String>(), selectedOrigins.value)
        }
    }

    @Test
    fun northAmericanGroupShowsItsHeaderAndUsaOrigin() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val selectedOrigins = mutableStateOf(emptySet<String>())
        val groupLabel = context.getString(R.string.origin_group_north_america)
        val originLabel = Origins.getLocaleOriginName(context, "U.S.A.")

        compose.setContent {
            MaterialTheme {
                OriginTreePicker(
                    origins = listOf("U.S.A.", "France", "Germany"),
                    selectedOrigins = selectedOrigins.value,
                    onSelectedOriginsChange = { selectedOrigins.value = it }
                )
            }
        }

        compose.onNodeWithText(groupLabel).assertIsDisplayed()
        compose.onNodeWithText(originLabel).assertDoesNotExist()
        compose.onNodeWithContentDescription(
            context.getString(R.string.origin_group_expand, groupLabel)
        ).performClick()
        compose.onNodeWithText(originLabel).assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(setOf("U.S.A."), selectedOrigins.value)
        }
        compose.onNodeWithContentDescription(groupLabel).assertIsOn().performClick()
        compose.runOnIdle {
            assertEquals(emptySet<String>(), selectedOrigins.value)
        }
    }

    private fun SemanticsNodeInteraction.assertIsIndeterminate() {
        assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ToggleableState,
                ToggleableState.Indeterminate
            )
        )
    }
}
