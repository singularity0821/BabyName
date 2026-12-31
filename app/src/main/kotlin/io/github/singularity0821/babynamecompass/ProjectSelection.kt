/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

internal fun updateProjectCandidates(
    project: BabyNameProject,
    matchingNameIds: List<Int>,
    keepExistingNames: Boolean,
    existingScores: Map<Int, Float>
) {
    project.migrateLegacyRatings()
    if (keepExistingNames) {
        val scoresToPreserve = existingScores + project.scores
        val selectedIds = matchingNameIds.distinct()
        project.nexts = selectedIds.shuffled()
        project.scores = HashMap(scoresToPreserve)
    } else {
        project.nexts = matchingNameIds.distinct().shuffled()
        project.scores.clear()
        project.reactions.clear()
    }
    project.nextsIndex = -1
    project.needSaving = true
}

internal fun applyEditedProject(project: BabyNameProject, editedProject: BabyNameProject) {
    project.title = editedProject.title
    project.migrateLegacyRatings()
    editedProject.migrateLegacyRatings()
    project.genderSelection = editedProject.genderSelection
    project.includeNeutralNames = editedProject.includeNeutralNames
    project.originsSelection = ArrayList(editedProject.originsSelection)
    project.originsSelectionLogic = editedProject.originsSelectionLogic
    project.pattern = editedProject.pattern
    project.namePatternFilters = editedProject.namePatternFilters
    project.nexts = editedProject.nexts.toList()
    project.scores = HashMap(editedProject.scores)
    project.reactions.clear()
    project.nextsIndex = editedProject.nextsIndex
    project.needSaving = true
}
