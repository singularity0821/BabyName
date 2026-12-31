/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

class EditActivity : AppCompatActivity() {
    private lateinit var project: BabyNameProject
    private var existingNexts = listOf<Int>()
    private var existingScores = HashMap<Int, Float>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        supportActionBar?.hide()

        val projectIndex = intent.getIntExtra(MainActivity.PROJECT_EXTRA, -1)
        val isNewProject = projectIndex == -1
        project = if (isNewProject) {
            BabyNameProject()
        } else {
            MainActivity.projects[projectIndex]
        }
        existingNexts = project.nexts.toList()
        existingScores = HashMap(project.scores)

        val origins = MainActivity.database.getAllOriginNames().sorted()
        setContent {
            BabyNameTheme {
                EditScreen(
                    project = project,
                    isNewProject = isNewProject,
                    origins = origins,
                    existingTitles = MainActivity.projects
                        .filterNot { it.iD == project.iD }
                        .map { it.getDisplayTitle(this) },
                    existingNexts = existingNexts,
                    onCancel = ::finish,
                    onSave = ::saveProject
                )
            }
        }
    }

    private fun saveProject(form: EditFormState) {
        if (form.title.isBlank()) {
            Toast.makeText(this, R.string.run_name_required, Toast.LENGTH_SHORT).show()
            return
        }

        val compiledPattern = try {
            Pattern.compile(form.pattern.trim())
        } catch (e: PatternSyntaxException) {
            Toast.makeText(
                this,
                String.format(getString(R.string.name_pattern_malformed), e.message),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val editedProject = project.cloneProject()
        editedProject.title = form.title.trim()
        editedProject.genderSelection = form.genderSelection
        editedProject.includeNeutralNames = form.includeNeutralNames
        editedProject.originsSelection.clear()
        editedProject.originsSelection.addAll(form.selectedOrigins)
        editedProject.originsSelectionLogic = form.originsLogic
        editedProject.pattern = compiledPattern
        editedProject.namePatternFilters = form.namePatternFilters

        val matchingNames = buildList {
            for (i in 0 until MainActivity.database.size()) {
                if (editedProject.isNameValid(MainActivity.database.getName(i))) {
                    add(i)
                }
            }
        }
        if (matchingNames.isEmpty() &&
            (!form.keepExistingNames || (existingNexts.isEmpty() && existingScores.isEmpty()))
        ) {
            Toast.makeText(this, R.string.too_much_constraint, Toast.LENGTH_SHORT).show()
            return
        }

        updateProjectCandidates(
            project = editedProject,
            matchingNameIds = matchingNames,
            keepExistingNames = form.keepExistingNames,
            existingScores = existingScores
        )

        applyEditedProject(project, editedProject)
        val isNewProject = MainActivity.projects.indexOf(project) == -1
        if (isNewProject) {
            MainActivity.projects.add(project)
            val projectPosition = MainActivity.projects.lastIndex
            val nextActivity = if (intent.getBooleanExtra(EXTRA_CREATE_SHARED_RUN, false)) {
                SharedRunActivity.createIntent(this, projectPosition)
            } else {
                Intent(this, ReviewActivity::class.java)
                    .putExtra(MainActivity.PROJECT_EXTRA, projectPosition)
            }
            startActivity(nextActivity)
        }
        finish()
    }

    companion object {
        private const val EXTRA_CREATE_SHARED_RUN = "create_shared_run_after_save"

        fun createSharedRunIntent(context: android.content.Context): Intent =
            Intent(context, EditActivity::class.java)
                .putExtra(EXTRA_CREATE_SHARED_RUN, true)
    }
}
