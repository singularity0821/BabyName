/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NameIdRecoveryTest {
    private val corrected = listOf("Alice", "Bob", "Zoë")
    private val faulty = listOf("Alice", "Zoë", "Bob")

    @Test
    fun recoveryMigratesLegacyRemovedNamesAndKeepsSelection() {
        val project = BabyNameProject().apply {
            nexts = listOf(1, 0)
            nextsIndex = 0
            scores[1] = 4f
            reactions[1] = Reaction.LOVE
            reactions[0] = Reaction.PASS
            removedNames[2] = RemovedName(3f, 1, Reaction.MAYBE)
            nameIdLayoutVersion = 0
        }
        remapRecoveredProject(project, faulty, corrected)
        assertEquals(listOf(2, 1, 0), project.nexts)
        assertEquals(0, project.nextsIndex)
        assertEquals(mapOf(2 to 4f, 0 to 1f, 1 to 3f), project.scores)
        assertTrue(project.reactions.isEmpty())
        assertTrue(project.removedNames.isEmpty())
        assertEquals(1, project.nameIdLayoutVersion)
    }

    @Test
    fun preRestartLayoutKeepsExistingIds() {
        val project = BabyNameProject().apply { nexts = listOf(2, 1) }
        remapRecoveredProject(project, corrected, corrected)
        assertEquals(listOf(2, 1), project.nexts)
    }

    @Test
    fun previewShowsMigratedRatingsForCandidatesAndLegacyJudgments() {
        val project = BabyNameProject().apply {
            nexts = listOf(1)
            reactions[1] = Reaction.LOVE
            reactions[0] = Reaction.PASS
            removedNames[2] = RemovedName(null, 0, Reaction.MAYBE)
        }
        val preview = previewNameIdRecovery(
            project, faulty, corrected,
            unknownName = { "unknown $it" },
            candidateRow = { _, name, rating -> "$name:$rating" }
        )
        assertEquals(listOf("Bob:4.0", "Zoë:7.0", "Alice:1.0"), preview.rows)
        assertTrue(project.reactions.isNotEmpty())
        assertEquals(true, preview.canRecover)
    }

    @Test
    fun ambiguousDuplicateOrMissingIdsDoNotMutateTheProject() {
        val project = BabyNameProject().apply {
            nexts = listOf(1, 2)
            scores[1] = 2f
            nameIdLayoutVersion = 0
        }
        assertThrows(IllegalArgumentException::class.java) {
            remapRecoveredProject(project, listOf("Alice", "Bob", "Bob"), corrected)
        }
        assertEquals(listOf(1, 2), project.nexts)
        assertEquals(mapOf(1 to 2f), project.scores)
        assertEquals(0, project.nameIdLayoutVersion)
        assertThrows(IllegalArgumentException::class.java) {
            remapRecoveredProject(project, listOf("Alice"), corrected)
        }
        assertEquals(listOf(1, 2), project.nexts)
    }

    @Test
    fun duplicateIdentitiesAcrossRatingsAndReactionsFailClosed() {
        val project = BabyNameProject().apply {
            scores[1] = 4f
            reactions[2] = Reaction.LOVE
            nameIdLayoutVersion = 0
        }
        assertThrows(IllegalArgumentException::class.java) {
            remapRecoveredProject(project, listOf("Alice", "Bob", "Bob"), corrected)
        }
        assertEquals(mapOf(1 to 4f), project.scores)
        assertEquals(mapOf(2 to Reaction.LOVE), project.reactions)
        assertEquals(0, project.nameIdLayoutVersion)
    }
}
