/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewEditHandoffTest {
    @Test
    fun bothReviewMenusOfferEditing() {
        for (mode in NameReviewMode.entries) {
            assertTrue(reviewMenuActions(mode).contains(ReviewMenuAction.EDIT_FILTERS))
        }
    }

    @Test
    fun reviewMenuPutsEditImmediatelyBeforeSeparatedSettings() {
        for (mode in NameReviewMode.entries) {
            val actions = reviewMenuActions(mode)
            assertEquals(ReviewMenuAction.TOP_NAMES, actions.first())
            assertEquals(ReviewMenuAction.SHUFFLE, actions[1])
            val editIndex = actions.indexOf(ReviewMenuAction.EDIT_FILTERS)
            val settingsIndex = actions.indexOf(ReviewMenuAction.SETTINGS)
            assertEquals(editIndex + 1, settingsIndex)
        }
    }

    @Test
    fun handoffBlocksStopWritesAndInvalidatesPendingCallbacks() {
        val handoff = ReviewEditHandoff()
        val beforeEdit = handoff.generation
        handoff.begin()
        assertTrue(handoff.editorOpen)
        assertNotEquals(beforeEdit, handoff.generation)

        val duringEdit = handoff.generation
        handoff.finish()
        assertFalse(handoff.editorOpen)
        assertNotEquals(beforeEdit, handoff.generation)
        assertNotEquals(duringEdit, handoff.generation)
        assertTrue(ReviewEditHandoff(editorOpen = true).editorOpen)
    }

    @Test
    fun snapshotSurvivesCancelAndDoesNotAliasReviewState() {
        val project = BabyNameProject()
        project.nexts = listOf(3, 1)
        val names = arrayListOf(3, 1)
        val scores = hashMapOf(3 to 4f)
        saveScrollReview(project, names, scores, currentNameId = 1)

        names.clear()
        scores.clear()
        assertEquals(listOf(3, 1), project.nexts)
        assertEquals(mapOf(3 to 4f), project.scores)
        assertEquals(1, project.nextsIndex)
        assertTrue(project.needSaving)
    }

    @Test
    fun scrollSnapshotPreservesProjectOrderAndCurrentName() {
        val project = BabyNameProject()
        project.nexts = listOf(1, 2, 3)
        project.nextsIndex = 2
        saveScrollReview(project, listOf(3, 1), mapOf(3 to 2f))

        assertEquals(listOf(1, 3), project.nexts)
        assertEquals(1, project.nextsIndex)
        assertEquals(mapOf(3 to 2f), project.scores)
        saveScrollReview(project, listOf(1), emptyMap())
        assertEquals(-1, project.nextsIndex)
    }

    @Test
    fun scrollToFlipHandoffKeepsTheVisibleNameSelected() {
        val project = BabyNameProject()
        project.nexts = listOf(1, 2, 3)
        project.nextsIndex = 0

        saveScrollReview(
            project,
            nexts = listOf(3, 1, 2),
            scores = mapOf(2 to 4f),
            currentNameId = 2
        )

        assertEquals(2, project.nexts[project.nextsIndex])
        assertEquals(mapOf(2 to 4f), project.scores)
    }

    @Test
    fun editorSaveUsesSnapshotAndPreservesProjectIdentity() {
        for (keep in listOf(true, false)) {
            val project = BabyNameProject()
            val id = project.iD
            project.nexts = listOf(1, 2)
            saveScrollReview(project, listOf(1, 2), mapOf(1 to 4f), currentNameId = 2)
            val edited = project.cloneProject()
            edited.title = "Updated"
            updateProjectCandidates(edited, listOf(3), keep, project.scores)
            applyEditedProject(project, edited)

            assertEquals(id, project.iD)
            assertEquals("Updated", project.title)
            assertEquals(setOf(3), project.nexts.toSet())
            assertEquals(if (keep) mapOf(1 to 4f) else emptyMap<Int, Float>(), project.scores)
            assertTrue(project.removedNames.isEmpty())
            assertEquals(-1, project.nextsIndex)
        }
    }

    @Test
    fun discardedEmptyEditDoesNotChangeOriginalProject() {
        val project = BabyNameProject()
        project.title = "Original"
        project.nexts = listOf(1)
        saveScrollReview(project, listOf(1), mapOf(1 to 3f), currentNameId = 1)
        val edited = project.cloneProject()
        edited.title = "Invalid"
        updateProjectCandidates(edited, emptyList(), false, project.scores)

        assertTrue(edited.nexts.isEmpty())
        assertEquals("Original", project.title)
        assertEquals(listOf(1), project.nexts)
        assertEquals(mapOf(1 to 3f), project.scores)
        assertEquals(0, project.nextsIndex)
    }

    @Test
    fun savedRatingsSurviveReviewAndEditorHandoffs() {
        val project = BabyNameProject()
        project.nexts = listOf(1, 2)
        project.nextsIndex = 0
        project.scores[2] = 4f
        saveScrollReview(project, listOf(2, 1, 4), mapOf(2 to 4f, 4 to 3f), currentNameId = 2)
        assertEquals(listOf(1, 2, 4), project.nexts)
        assertEquals(mapOf(2 to 4f, 4 to 3f), project.scores)

        val edited = project.cloneProject()
        updateProjectCandidates(edited, listOf(3), true, project.scores)
        applyEditedProject(project, edited)
        assertEquals(mapOf(2 to 4f, 4 to 3f), project.scores)
        assertTrue(3 in project.nexts)

        val rebuilt = project.cloneProject()
        updateProjectCandidates(rebuilt, listOf(5), false, project.scores)
        applyEditedProject(project, rebuilt)
        assertTrue(project.scores.isEmpty())
        assertEquals(listOf(5), project.nexts)
    }
}
