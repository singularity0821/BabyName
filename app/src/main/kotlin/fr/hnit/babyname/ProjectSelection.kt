/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

internal fun updateProjectCandidates(
    project: BabyNameProject,
    matchingNameIds: List<Int>,
    keepExistingNames: Boolean,
    existingNexts: List<Int>,
    existingScores: Map<Int, Float>
) {
    project.migrateLegacyRatings()
    if (keepExistingNames) {
        val scoresToPreserve = existingScores + project.scores
        val selectedIds = matchingNameIds.distinct()
        val selectedIdSet = selectedIds.toSet()
        val previousNextIds = existingNexts.toSet()
        val previousIds = (
            existingNexts + (scoresToPreserve.keys - previousNextIds).sorted()
        ).distinct()
        val previousPositions = previousIds.withIndex().associate { (position, id) ->
            id to position
        }

        previousIds.filterNot { it in selectedIdSet }.forEach { id ->
            val previousRemoved = project.removedNames[id]
            project.removedNames[id] = RemovedName(
                score = scoresToPreserve[id] ?: previousRemoved?.score,
                position = previousRemoved?.position ?: previousPositions.getValue(id)
            )
        }

        val preservedScores = scoresToPreserve.filterKeys { it in selectedIdSet }.toMutableMap()
        for (id in selectedIds) {
            val removed = project.removedNames.remove(id)
            if (removed?.score != null && id !in preservedScores) {
                preservedScores[id] = removed.score
            }
            if (removed?.reaction != null && id !in preservedScores) {
                preservedScores[id] = removed.reaction.toRating()
            }
        }

        project.nexts = selectedIds.shuffled()
        project.scores = HashMap(preservedScores)
    } else {
        project.nexts = matchingNameIds.distinct().shuffled()
        project.scores.clear()
        project.reactions.clear()
        project.removedNames.clear()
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
    project.nexts = editedProject.nexts.toList()
    project.scores = HashMap(editedProject.scores)
    project.reactions.clear()
    project.removedNames = HashMap(editedProject.removedNames)
    project.nextsIndex = editedProject.nextsIndex
    project.needSaving = true
}
