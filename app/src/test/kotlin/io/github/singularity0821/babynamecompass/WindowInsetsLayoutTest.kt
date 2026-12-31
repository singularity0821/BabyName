/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class WindowInsetsLayoutTest {
    @Test
    fun systemInsetsAreAppliedAtScreenRootsInsteadOfGlobally() {
        val appDirectory = findAppDirectory()
        val styles = parseXml(File(appDirectory, "src/main/res/values/styles.xml"))
        val appTheme = (0 until styles.getElementsByTagName("style").length)
            .map { styles.getElementsByTagName("style").item(it) as Element }
            .single { it.getAttribute("name") == "AppTheme" }
        val appThemeItems = (0 until appTheme.getElementsByTagName("item").length)
            .map { appTheme.getElementsByTagName("item").item(it) as Element }

        assertFalse(
            appThemeItems.any {
                it.getAttribute("name") in setOf(
                    "android:fitsSystemWindows",
                    "android:windowTranslucentStatus",
                    "android:windowTranslucentNavigation"
                )
            }
        )

        val edgeToEdgeActivities = listOf(
            "AboutActivity.kt",
            "DatabaseActivity.kt",
            "MainActivity.kt",
            "ReviewActivity.kt",
            "SettingsActivity.kt",
            "TopNamesActivity.kt"
        )
        for (activity in edgeToEdgeActivities) {
            val source = File(
                appDirectory,
                "src/main/kotlin/io/github/singularity0821/babynamecompass/$activity"
            ).readText()
            assertTrue(
                "$activity should enable edge-to-edge rendering",
                source.contains("enableEdgeToEdge()")
            )
        }
        val aboutScreen = File(
            appDirectory,
            "src/main/kotlin/io/github/singularity0821/babynamecompass/AboutActivity.kt"
        ).readText()
        assertTrue("AboutActivity should use Compose content", aboutScreen.contains("setContent {"))
        assertFalse("AboutActivity should not host legacy Android views", aboutScreen.contains("AndroidView"))
    }

    private fun findAppDirectory(): File =
        listOf(File("app"), File("."))
            .firstOrNull { File(it, "src/main/res/values/styles.xml").isFile }
            ?: error("Could not locate app/src/main/res/values/styles.xml")

    private fun parseXml(file: File) =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(file)

}
