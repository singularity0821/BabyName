/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatabaseUpgradeTest {
    private val original = "Anna;Germany:F;\r\nEmil;Germany:M;\r\n"
    private val supplement = "# supplement-birth-names\nBella;Italy:F;\n"

    @Test
    fun onlyBuiltInDatabasesAreExtendedOnce() {
        val installed = original.replace("\r\n", "\n") + "\nZoe;France:F;\n"
        val merged = DatabaseUpgrade.mergedDatabase(installed, original, supplement)!!
        assertEquals(listOf("Anna", "Emil", "Zoe", "Bella"), BabyNameDatabase.deserializeNames(merged).map { it.name })
        assertNull(DatabaseUpgrade.mergedDatabase(merged, original, supplement))
        assertNull(DatabaseUpgrade.mergedDatabase("Anna;Germany:F;\n", original, supplement))
    }

    @Test
    fun savedRunsKeepTheirNamesWhenIdsShift() {
        // Old IDs: Anna 0, Emil 1, custom Bella 2 and Carl 3. Bella is now also in the database.
        val project = BabyNameProject().apply {
            iD = "run"
            nexts = listOf(1, 2, 3)
            nextsIndex = 1
            scores[1] = 4f
            scores[2] = 2f
        }
        val current = BackupSnapshot(
            original.toByteArray(), true, "test", listOf(project), customNames = listOf("Bella", "Carl")
        )

        val upgraded = DatabaseUpgrade.upgradeSnapshot(current, (original + supplement).toByteArray())

        // New IDs: Anna 0, Bella 1, Emil 2, custom Carl 3.
        val run = upgraded.projects.single()
        assertEquals(listOf(2, 1, 3), run.nexts)
        assertEquals(1, run.nextsIndex)
        assertEquals(mapOf(2 to 4f, 1 to 2f), run.scores)
        assertEquals(listOf(1, 2, 3), project.nexts)
        BackupArchive.validate(upgraded)
    }

    @Test
    fun ambiguousLegacyRunsAreLeftForTheRecoveryDialog() {
        val project = BabyNameProject().apply {
            iD = "legacy"
            nexts = listOf(1)
            nameIdLayoutVersion = 0
        }
        val current = BackupSnapshot(
            original.toByteArray(), true, "test", listOf(project), customNames = listOf("Carl")
        )

        val upgraded = DatabaseUpgrade.upgradeSnapshot(current, (original + supplement).toByteArray())

        assertEquals(listOf(1), upgraded.projects.single().nexts)
        assertEquals(listOf("Anna", "Emil", "Carl"), upgraded.pending.single().before)
        assertEquals(listOf("Anna", "Carl", "Emil"), upgraded.pending.single().after)
    }
}
