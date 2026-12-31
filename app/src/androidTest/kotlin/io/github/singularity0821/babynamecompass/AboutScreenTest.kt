/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AboutScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showsAboutAndNotesWithWorkingBack() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var wentBack = false
        val openedUris = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUris += uri
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                MaterialTheme { AboutScreen { wentBack = true } }
            }
        }
        compose.onNodeWithText(context.getString(R.string.menu_about)).assertIsDisplayed()
        val heading = compose.onNodeWithText(context.getString(R.string.about_app_title))
        heading.assertIsDisplayed()
        heading.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText(
            context.getString(R.string.about_app_version, BuildConfig.VERSION_NAME)
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription(
            context.getString(R.string.about_app_icon_description)
        ).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.about_app_summary)).assertIsDisplayed()
        val aboutText = compose.onNodeWithText(
            context.getString(R.string.about_app).substringBefore("\n\n")
        )
        aboutText.assertIsDisplayed()
        compose.onNodeWithText("https://github.com/mdecorde/BABYNAME", substring = true).assertIsDisplayed()
        val annotatedText = aboutText.fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val urlAnnotation = annotatedText.getLinkAnnotations(0, annotatedText.length).single {
            (it.item as LinkAnnotation.Url).url == "https://github.com/singularity0821/BabyName"
        }
        val textLayouts = mutableListOf<TextLayoutResult>()
        aboutText.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(textLayouts)
        val linkBounds = textLayouts.single().getBoundingBox(urlAnnotation.start)
        aboutText.performTouchInput {
            click(Offset(linkBounds.center.x, linkBounds.center.y))
        }
        compose.runOnIdle {
            assertTrue(openedUris.contains("https://github.com/singularity0821/BabyName"))
        }
        compose.onNodeWithText(context.getString(R.string.about_notes_title)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.navigate_back)).performClick()
        compose.runOnIdle { assertTrue(wentBack) }
    }
}
