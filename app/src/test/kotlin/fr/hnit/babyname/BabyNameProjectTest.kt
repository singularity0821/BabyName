/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import fr.hnit.babyname.BabyName.Gender
import fr.hnit.babyname.BabyName.Origin
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.ObjectStreamClass
import java.util.Base64
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BabyNameProjectTest {
    @Test
    fun defaultFiltersMatchAnyNamedOrigin() {
        val project = BabyNameProject()

        assertTrue(project.isNameValid(name("Alex", origin("France", Gender.UNISEX))))
        assertFalse(project.isNameValid(null))
    }

    @Test
    fun genderFiltersKeepTheirExistingInclusiveRules() {
        val cases = listOf(
            BabyNameProject.GenderSelection.MALE to setOf(
                Gender.MALE,
                Gender.MOSTLY_MALE,
                Gender.SOMEWHAT_MALE
            ),
            BabyNameProject.GenderSelection.FEMALE to setOf(
                Gender.FEMALE,
                Gender.MOSTLY_FEMALE,
                Gender.SOMEWHAT_FEMALE
            ),
            BabyNameProject.GenderSelection.NEUTRAL to setOf(
                Gender.UNISEX,
                Gender.SOMEWHAT_MALE,
                Gender.SOMEWHAT_FEMALE
            )
        )

        for ((selection, matchingGenders) in cases) {
            val project = BabyNameProject()
            project.genderSelection = selection

            for (gender in Gender.entries) {
                assertEquals(
                    "$selection should ${if (gender in matchingGenders) "include" else "exclude"} $gender",
                    gender in matchingGenders,
                    project.isNameValid(name("Alex", origin("France", gender)))
                )
            }
        }
    }

    @Test
    fun genderFiltersCanAddNeutralNamesWithoutChangingLegacyDefaults() {
        val project = BabyNameProject()
        project.genderSelection = BabyNameProject.GenderSelection.MALE

        assertFalse(project.includeNeutralNames)
        assertFalse(project.isNameValid(name("Alex", origin("France", Gender.UNISEX))))
        assertTrue(project.isNameValid(name("Alex", origin("France", Gender.MALE))))

        project.includeNeutralNames = true
        assertTrue(project.isNameValid(name("Alex", origin("France", Gender.UNISEX))))
        assertTrue(project.isNameValid(name("Alex", origin("France", Gender.SOMEWHAT_FEMALE))))
        assertTrue(project.isNameValid(name("Alex", origin("France", Gender.SOMEWHAT_MALE))))
        assertFalse(project.isNameValid(name("Alex", origin("France", Gender.FEMALE))))

        project.genderSelection = BabyNameProject.GenderSelection.FEMALE
        assertTrue(project.isNameValid(name("Alex", origin("France", Gender.UNISEX))))
        assertTrue(project.isNameValid(name("Alex", origin("France", Gender.SOMEWHAT_MALE))))
        assertFalse(project.isNameValid(name("Alex", origin("France", Gender.MALE))))

        project.genderSelection = BabyNameProject.GenderSelection.NEUTRAL
        assertTrue(project.isNameValid(name("Alex", origin("France", Gender.UNISEX))))
        assertFalse(project.isNameValid(name("Alex", origin("France", Gender.MALE))))
    }

    @Test
    fun originSelectionSupportsOrAndAndRequiresSelectedGenderForEachOrigin() {
        val france = origin("France", Gender.FEMALE)
        val ireland = origin("Ireland", Gender.FEMALE)
        val project = BabyNameProject()
        project.originsSelection.addAll(listOf("France", "Ireland"))

        assertTrue(project.isNameValid(name("Adele", france)))
        assertFalse(project.isNameValid(name("Adele", origin("Germany", Gender.FEMALE))))

        project.originsSelectionLogic = BabyNameProject.OriginsLogic.AND
        assertFalse(project.isNameValid(name("Adele", france)))
        assertTrue(project.isNameValid(name("Adele", france, ireland)))

        project.genderSelection = BabyNameProject.GenderSelection.MALE
        assertFalse(project.isNameValid(name(
            "Alex",
            origin("France", Gender.FEMALE),
            origin("Ireland", Gender.MALE)
        )))
    }

    @Test
    fun regexUsesFullNameMatchingAndPreservesCaseSensitivity() {
        val project = BabyNameProject()
        project.pattern = Pattern.compile("A.*")

        assertTrue(project.isNameValid(name("Alice", origin("France", Gender.FEMALE))))
        assertFalse(project.isNameValid(name("Marie Alice", origin("France", Gender.FEMALE))))
        assertFalse(project.isNameValid(name("alice", origin("France", Gender.FEMALE))))
    }

    @Test
    fun updatingCandidatesKeepsPriorNamesAndRatingsWhenRequested() {
        val project = BabyNameProject()
        project.nextsIndex = 2
        project.removedNames[1] = RemovedName(4.5f, 0)
        project.removedNames[8] = RemovedName(null, 1)
        val previousScores = hashMapOf(4 to 3.5f, 5 to 2.0f)

        updateProjectCandidates(
            project,
            matchingNameIds = listOf(1, 2, 4),
            keepExistingNames = true,
            existingScores = previousScores
        )

        assertEquals(setOf(1, 2, 4), project.nexts.toSet())
        assertEquals(mapOf(1 to 4.5f, 4 to 3.5f, 5 to 2f, 8 to 1f), project.scores)
        assertTrue(project.removedNames.isEmpty())
        assertEquals(-1, project.nextsIndex)
        assertTrue(project.needSaving)
    }

    @Test
    fun editingRunFiltersKeepsRatingsOutsideTheActiveCandidateSet() {
        val project = BabyNameProject()
        project.nexts = listOf(10, 11, 12, 13)
        project.scores[11] = 5f

        updateProjectCandidates(
            project,
            matchingNameIds = listOf(10, 13),
            keepExistingNames = true,
            existingScores = project.scores.toMap()
        )

        assertEquals(setOf(10, 13), project.nexts.toSet())
        assertEquals(mapOf(11 to 5f), project.scores)
        assertTrue(project.removedNames.isEmpty())
    }

    @Test
    fun updatingCandidatesRebuildsListAndClearsRatingsWhenNotRequested() {
        val project = BabyNameProject()
        project.nextsIndex = 2
        project.scores[9] = 4.0f
        project.removedNames[7] = RemovedName(3f, 0)

        updateProjectCandidates(
            project,
            matchingNameIds = listOf(1, 2, 2),
            keepExistingNames = false,
            existingScores = mapOf(9 to 4.0f)
        )

        assertEquals(setOf(1, 2), project.nexts.toSet())
        assertTrue(project.scores.isEmpty())
        assertTrue(project.removedNames.isEmpty())
        assertEquals(-1, project.nextsIndex)
        assertTrue(project.needSaving)
    }

    @Test
    fun runTitleFallsBackToLocalizedFilterSummaryWhenMissingOrBlank() {
        val fallback = {
            BabyNameProject.formatRunTitle(
                genderLabel = "Female",
                originLabels = listOf("France", "Ireland"),
                originsLogic = BabyNameProject.OriginsLogic.AND,
                anyOriginLabel = "Any origin",
                andLabel = "and",
                orLabel = "or",
                pattern = "A.*",
                patternLabelFormat = "Pattern %s"
            )
        }

        assertEquals(
            "Female · France and Ireland · Pattern A.*",
            BabyNameProject.resolveRunTitle(null, fallback)
        )
        assertEquals(
            "Female · France and Ireland · Pattern A.*",
            BabyNameProject.resolveRunTitle("  ", fallback)
        )
        assertEquals(
            "French favorites",
            BabyNameProject.resolveRunTitle(" French favorites ", fallback)
        )
        assertEquals(
            "All genders · Any origin",
            BabyNameProject.formatRunTitle(
                genderLabel = "All genders",
                originLabels = emptyList(),
                originsLogic = BabyNameProject.OriginsLogic.OR,
                anyOriginLabel = "Any origin",
                andLabel = "and",
                orLabel = "or",
                pattern = ".*",
                patternLabelFormat = "Pattern %s"
            )
        )
        assertEquals(
            "Female · France or Ireland",
            BabyNameProject.formatRunTitle(
                genderLabel = "Female",
                originLabels = listOf("France", "Ireland"),
                originsLogic = BabyNameProject.OriginsLogic.OR,
                anyOriginLabel = "Any origin",
                andLabel = "and",
                orLabel = "or",
                pattern = ".*",
                patternLabelFormat = "Pattern %s"
            )
        )
        assertEquals(
            "Male + neutral names · Any origin",
            BabyNameProject.formatRunTitle(
                genderLabel = "Male",
                originLabels = emptyList(),
                originsLogic = BabyNameProject.OriginsLogic.OR,
                anyOriginLabel = "Any origin",
                andLabel = "and",
                orLabel = "or",
                pattern = ".*",
                patternLabelFormat = "Pattern %s",
                includeNeutralNames = true
            )
        )
        assertEquals(
            "Female · France · Pattern starts with A",
            BabyNameProject.formatRunTitle(
                genderLabel = "Female",
                originLabels = listOf("France"),
                originsLogic = BabyNameProject.OriginsLogic.OR,
                anyOriginLabel = "Any origin",
                andLabel = "and",
                orLabel = "or",
                pattern = "(?iu)^A.*$",
                patternLabelFormat = "Pattern %s",
                patternSummary = "starts with A"
            )
        )
    }

    @Test
    fun automaticRunTitleAddsAnIncrementWhenTheDateAndGenderAlreadyExist() {
        val base = "12/29/26 · Female"

        assertEquals(
            "$base (3)",
            BabyNameProject.uniqueAutomaticRunTitle(
                base,
                listOf(base, "$base (2)")
            )
        )
        assertEquals(base, BabyNameProject.uniqueAutomaticRunTitle(base, emptyList()))
    }

    @Test
    fun clonedProjectKeepsItsFriendlyTitle() {
        val project = BabyNameProject()
        project.title = "French favorites"
        project.includeNeutralNames = true
        project.namePatternFilters = NamePatternFilters(startsWith = "A")

        val cloned = project.cloneProject()
        assertEquals(project.title, cloned.title)
        assertTrue(cloned.includeNeutralNames)
        assertEquals(project.namePatternFilters, cloned.namePatternFilters)
    }

    @Test
    fun applyingEditedProjectCopiesNamePatternFilters() {
        val project = BabyNameProject()
        val editedProject = project.cloneProject().apply {
            namePatternFilters = NamePatternFilters(contains = "elle")
        }

        applyEditedProject(project, editedProject)

        assertEquals(editedProject.namePatternFilters, project.namePatternFilters)
    }

    @Test
    fun topNamesAreOrderedByScoreAndLimitedToTen() {
        val project = BabyNameProject()
        project.nexts = (0..11).toList()
        for (nameId in 0..11) {
            project.scores[nameId] = nameId.toFloat()
        }

        assertEquals((11 downTo 2).toList(), project.getTop10())
    }

    @Test
    fun serializedProjectRoundTripPreservesSavedRunState() {
        val project = BabyNameProject()
        project.title = "French favorites"
        project.includeNeutralNames = true
        project.genderSelection = BabyNameProject.GenderSelection.FEMALE
        project.originsSelection.addAll(listOf("France", "Ireland"))
        project.originsSelectionLogic = BabyNameProject.OriginsLogic.AND
        project.pattern = Pattern.compile("A.*")
        project.namePatternFilters = NamePatternFilters(startsWith = "A")
        project.scores[2] = 4.5f
        project.reactions[2] = Reaction.MAYBE
        project.nexts = listOf(2, 4, 6)
        project.nextsIndex = 1
        project.removedNames[8] = RemovedName(3.5f, 2)
        project.removedNames[9] = RemovedName(null, 0, Reaction.PASS)

        val bytes = ByteArrayOutputStream().use { output ->
            ObjectOutputStream(output).use { it.writeObject(project) }
            output.toByteArray()
        }
        val restored = ObjectInputStream(ByteArrayInputStream(bytes)).use {
            it.readObject() as BabyNameProject
        }

        assertEquals(project.iD, restored.iD)
        assertEquals(project.title, restored.title)
        assertTrue(restored.includeNeutralNames)
        assertEquals(project.genderSelection, restored.genderSelection)
        assertEquals(project.originsSelection, restored.originsSelection)
        assertEquals(project.originsSelectionLogic, restored.originsSelectionLogic)
        assertEquals(project.pattern.toString(), restored.pattern.toString())
        assertEquals(project.namePatternFilters, restored.namePatternFilters)
        assertEquals(mapOf(2 to 4.5f, 8 to 3.5f, 9 to 1f), restored.scores)
        assertTrue(restored.reactions.isEmpty())
        assertEquals(listOf(9, 2, 8, 4, 6), restored.nexts)
        assertEquals(3, restored.nextsIndex)
        assertEquals(BabyNameProject.CURRENT_NAME_ID_LAYOUT_VERSION, restored.nameIdLayoutVersion)
        assertEquals(mapOf(2 to 4.5f, 8 to 3.5f, 9 to 1f), restored.scores)
        assertTrue(restored.removedNames.isEmpty())
    }

    @Test
    fun serializedRemovedNamesBecomeRatedCandidatesWithoutOverwritingExistingScores() {
        val project = BabyNameProject().apply {
            nexts = listOf(1, 2)
            nextsIndex = 1
            scores[1] = 6f
            removedNames[3] = RemovedName(null, 0)
            removedNames[4] = RemovedName(3.5f, 2)
            removedNames[1] = RemovedName(2f, 1)
        }
        val bytes = ByteArrayOutputStream().use { output ->
            ObjectOutputStream(output).use { it.writeObject(project) }
            output.toByteArray()
        }
        val restored = ObjectInputStream(ByteArrayInputStream(bytes)).use {
            it.readObject() as BabyNameProject
        }

        assertEquals(listOf(3, 1, 4, 2), restored.nexts)
        assertEquals(3, restored.nextsIndex)
        assertEquals(mapOf(1 to 6f, 3 to 1f, 4 to 3.5f), restored.scores)
        assertTrue(restored.removedNames.isEmpty())
    }

    @Test
    fun legacySerializedProjectDefaultsNeutralAdditionToFalse() {
        val encodedFixture = checkNotNull(javaClass.getResourceAsStream("/legacy-project.b64"))
            .bufferedReader()
            .use { it.readText().trim() }
        val legacyBytes = Base64.getDecoder().decode(encodedFixture)
        val restored = ObjectInputStream(ByteArrayInputStream(legacyBytes)).use {
            it.readObject() as BabyNameProject
        }

        assertEquals("legacy-id", restored.iD)
        assertEquals(BabyNameProject.GenderSelection.MALE, restored.genderSelection)
        assertFalse(restored.includeNeutralNames)
        assertEquals(0, restored.nameIdLayoutVersion)
        assertNull(restored.namePatternFilters)
        assertTrue(restored.removedNames.isEmpty())
        assertTrue(restored.reactions.isEmpty())
    }

    @Test
    fun reactionRankingRoundsStarScoresAndResetClearsThem() {
        val project = BabyNameProject()
        project.nexts = listOf(1, 2, 3)
        project.scores.putAll(mapOf(1 to 5f, 2 to 3f))
        project.reactions.putAll(mapOf(1 to Reaction.PASS, 2 to Reaction.MAYBE, 3 to Reaction.LOVE))

        project.migrateLegacyRatings()
        assertEquals(listOf(3, 1, 2), project.getTop10(ReviewJudgmentMode.REACTIONS))
        assertEquals(listOf(3, 1, 2), project.getTop10(ReviewJudgmentMode.STARS))
        project.resetReactions()
        assertTrue(project.scores.isEmpty())
    }

    @Test
    fun clonedAndRemappedLegacyReactionsBecomeRatings() {
        val project = BabyNameProject()
        project.nexts = listOf(1, 2)
        project.scores.putAll(mapOf(1 to 2f, 2 to 4f))
        project.reactions.putAll(mapOf(1 to Reaction.LOVE, 2 to Reaction.MAYBE))
        val clone = project.cloneProject()
        assertTrue(clone.reactions.isEmpty())
        assertTrue(project.reactions.isEmpty())
        project.updateIDs(hashMapOf(1 to 7))
        assertTrue(project.reactions.isEmpty())
        assertEquals(mapOf(7 to 2f, 2 to 4f), project.scores)
    }

    @Test
    fun initialModeDistinguishesExistingDataFromNewInstall() {
        assertEquals(ReviewJudgmentMode.STARS, initialJudgmentMode(true))
        assertEquals(ReviewJudgmentMode.REACTIONS, initialJudgmentMode(false))
        assertEquals(ReviewJudgmentMode.STARS, savedJudgmentMode(null))
        assertEquals(ReviewJudgmentMode.REACTIONS, savedJudgmentMode("REACTIONS"))
        assertEquals(ReviewJudgmentMode.STARS, savedJudgmentMode("STARS"))
        assertEquals("run.baby", projectFileName("run.baby.bak"))
        assertEquals("run.baby", projectFileName("run.baby"))
        assertEquals(null, projectFileName("settings.json"))
    }

    @Test
    fun editingAndSavingAReviewKeepsOneUnifiedRating() {
        val project = BabyNameProject()
        project.nexts = listOf(1, 2)
        project.scores[1] = 4f
        project.reactions[1] = Reaction.MAYBE
        val edited = project.cloneProject()
        updateProjectCandidates(edited, listOf(1, 2, 3), true, project.scores)
        applyEditedProject(project, edited)
        assertEquals(4f, project.scores[1])
        assertTrue(project.reactions.isEmpty())

        saveScrollReview(project, listOf(1, 2), project.scores)
        assertEquals(4f, project.scores[1])
        assertTrue(project.reactions.isEmpty())
    }

    @Test
    fun serializedProjectKeepsItsLegacyVersionIdentifier() {
        assertEquals(
            -8303271013051883667L,
            ObjectStreamClass.lookup(BabyNameProject::class.java).serialVersionUID
        )
    }

    private fun name(name: String, vararg origins: Origin): BabyName {
        return BabyName(0, name, arrayOf(*origins))
    }

    private fun origin(name: String, gender: Gender): Origin {
        return Origin(name, gender, null)
    }
}
