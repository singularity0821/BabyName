/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableIntStateOf
import fr.hnit.babyname.BabyNameProject.Companion.DROP_RATE_PERCENT
import fr.hnit.babyname.ui.theme.BabyNameTheme

open class FlipSearchActivity : AppCompatActivity() {
    private lateinit var project: BabyNameProject
    private var currentBabyName: BabyName? = null
    private lateinit var nameMeaningDatabase: NameMeaningDatabase

    private var nexts = ArrayList<Int>()
    private var scores = HashMap<Int, Float>()
    private var removedNames = HashMap<Int, RemovedName>()
    private var nextsIndex = -1
    private var needSaving = false
    private var navigationDirection = 1
    private var handoff = ReviewEditHandoff()
    private var carriedReviewFilters = ReviewFilters()
    private val screenRevision = mutableIntStateOf(0)
    private lateinit var builder: AlertDialog.Builder
    private var speechPreview: NameSpeechPreview? = null
    private var advanceGeneration = 0
    private val editProject = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        handoff.finish()
        reloadReview()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        supportActionBar?.hide()

        builder = AlertDialog.Builder(this, R.style.AlertDialogTheme)

        val index = intent.getIntExtra(MainActivity.PROJECT_EXTRA, 0)
        if (index >= 0 && MainActivity.projects.size > index) {
            project = MainActivity.projects[index]
        } else {
            finish()
            return
        }
        handoff = ReviewEditHandoff(savedInstanceState?.getBoolean("editorOpen") ?: false)

        nexts = ArrayList(project.nexts)
        scores = HashMap(project.scores)
        removedNames = HashMap(project.removedNames)
        val requestedNameId = intent.getIntExtra(REVIEW_ACTIVE_NAME_ID_EXTRA, -1)
        nextsIndex = if (requestedNameId in nexts) {
            nexts.indexOf(requestedNameId)
        } else {
            project.nextsIndex
        }
        needSaving = project.needSaving
        carriedReviewFilters = reviewFiltersFrom(intent.extras)

        if ((nextsIndex < 0 || nextsIndex >= nexts.size) && nexts.isNotEmpty()) {
            nextsIndex = 0
        }

        currentBabyName = getCurrentName()
        if (currentBabyName == null && removedNames.isEmpty()) {
            Toast.makeText(applicationContext, R.string.message_no_name_to_review, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        nameMeaningDatabase = NameMeaningDatabase.load(this)

        setContent {
            BabyNameTheme {
                val revision = screenRevision.intValue
                val babyName = currentBabyName
                FlipReviewScreen(
                    title = project.getDisplayTitle(this),
                    name = babyName?.name,
                    details = babyName?.let {
                        project.getLongOriginsString(applicationContext, it)
                    }.orEmpty(),
                    meaning = babyName?.let { nameMeaningDatabase.find(it.name) },
                    genderIcon = babyName?.let(::reviewGenderIcon),
                    position = nextsIndex + 1,
                    total = nexts.size,
                    ratedCount = reviewedNamesCount(nexts, scores),
                    revision = revision,
                    rating = babyName?.let { scores[it.id] } ?: 0f,
                    judgmentMode = MainActivity.settings.judgmentMode,
                    reaction = babyName?.let { ratingReaction(scores[it.id] ?: 0f) },
                    canGoPrevious = nextsIndex > 0,
                    canGoNext = nextsIndex + 1 < nexts.size,
                    candidates = nexts.map { it to MainActivity.database.getName(it).name },
                    onSelectCandidate = { id ->
                        val selectedIndex = nexts.indexOf(id)
                        navigationDirection = if (selectedIndex < nextsIndex) -1 else 1
                        nextsIndex = selectedIndex
                        needSaving = true
                        updateName()
                    },
                    onAddCandidate = { name -> addCandidate(name) },
                    onBack = { finish() },
                    onPrevious = { previousName() },
                    onNext = { nextName() },
                    onRemove = { removeName() },
                    onSpeak = { name ->
                        val preview = speechPreview ?: createNameSpeechPreview(this).also {
                            speechPreview = it
                        }
                        preview.preview(name)
                    },
                    onSearchWiktionary = { name -> searchWiktionary(name) },
                    onRatingChange = { rating -> updateRating(rating) },
                    onReactionChange = { reaction -> updateReaction(reaction) },
                    onMenuAction = { action -> onReviewMenuAction(action) },
                    onViewModeChange = { mode -> switchView(mode) },
                    navigationDirection = navigationDirection
                )
            }
        }
    }

    private fun refreshScreen() {
        screenRevision.intValue += 1
    }

    private fun switchView(mode: NameReviewMode) {
        if (mode != NameReviewMode.SCROLL) return
        val projectIndex = MainActivity.projects.indexOf(project)
        if (projectIndex < 0) {
            Toast.makeText(this, R.string.review_project_unavailable, Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val currentId = nexts.getOrNull(nextsIndex)
        if (currentId != null && !carriedReviewFilters.matcher()(
                MainActivity.database.getName(currentId)
            )
        ) {
            carriedReviewFilters = carriedReviewFilters.copy(
                gender = BabyNameProject.GenderSelection.ALL,
                includeNeutral = false,
                origins = emptySet()
            )
            Toast.makeText(this, R.string.review_search_filters_cleared, Toast.LENGTH_LONG).show()
        }

        saveFlipReview(project, nexts, scores, nextsIndex, removedNames)
        needSaving = true
        if (!BabyNameProject.storeProject(project, this)) {
            Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
            return
        }

        needSaving = false
        MainActivity.instance?.updateView()
        ReviewModePreference.set(this, mode)
        val intent = Intent(this, ScrollSearchActivity::class.java)
            .putExtra(MainActivity.PROJECT_EXTRA, projectIndex)
        currentId?.let { intent.putExtra(REVIEW_ACTIVE_NAME_ID_EXTRA, it) }
        carriedReviewFilters.putInto(intent)
        startActivity(intent)
        finish()
    }

    private fun addCandidate(name: String): Boolean {
        return try {
            val candidate = MainActivity.database.addCustomName(applicationContext, name)
            if (candidate.id !in nexts && !removalState().restore(candidate.id)) nexts.add(candidate.id)
            nextsIndex = nexts.indexOf(candidate.id)
            needSaving = true
            updateName()
            true
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.review_add_failed, e.localizedMessage), Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun searchWiktionary(name: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(wiktionarySearchUrl(name)))
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.review_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    private fun updateName() {
        speechPreview?.stop()
        currentBabyName = getCurrentName()

        refreshScreen()
    }

    private fun nextName() {
        navigationDirection = 1
        currentBabyName = getNextName()
        updateName()
    }

    private fun removeName(): () -> Unit {
        val generation = handoff.generation
        val nameId = nexts[nextsIndex]
        removalState().remove(nameId)
        val removedEntry = removedNames[nameId]
        nextsIndex = nextsIndex.coerceAtMost(nexts.size - 1)
        needSaving = true
        updateName()

        return undo@{
            if (generation != handoff.generation || isFinishing || isDestroyed) return@undo
            if (removedNames[nameId] === removedEntry && removalState().restore(nameId)) {
                nextsIndex = nexts.indexOf(nameId)
                needSaving = true
                currentBabyName = getCurrentName()
                refreshScreen()
            }
        }
    }

    private fun removalState() = ReviewRemovalState(nexts, scores, removedNames)

    private fun showRemovedNames() {
        showRestoreNamesDialog(this, removedNames.keys) { ids ->
            val currentId = getCurrentName()?.id
            if (removalState().restoreAll(ids) > 0) {
                nextsIndex = nexts.indexOf(currentId ?: nexts.first())
                needSaving = true
                updateName()
            }
        }
    }

    private fun getCurrentName(): BabyName? {
        return if (nextsIndex >= 0 && nextsIndex < nexts.size) {
            MainActivity.database.getName(nexts[nextsIndex])
        } else {
            null
        }
    }

    private fun getPreviousName(): BabyName? {
        return if (nextsIndex > 0 && nextsIndex <= nexts.size) {
            nextsIndex -= 1
            MainActivity.database.getName(nexts[nextsIndex])
        } else {
            null
        }
    }

    private fun getNextName(): BabyName? {
        return if (nextsIndex >= -1 && nextsIndex + 1 < nexts.size) {
            needSaving = true
            nextsIndex += 1
            MainActivity.database.getName(nexts[nextsIndex])
        } else {
            null
        }
    }

    private fun previousName() {
        navigationDirection = -1
        currentBabyName = getPreviousName()
        updateName()
    }

    private fun updateRating(rating: Float) {
        val babyName = currentBabyName ?: return
        scores[babyName.id] = rating
        Toast.makeText(
            applicationContext,
            String.format(getString(R.string.name_rated_score), babyName.name, rating),
            Toast.LENGTH_SHORT
        ).show()
        needSaving = true
        refreshScreen()
        scheduleAdvance(babyName)
    }

    private fun updateReaction(reaction: Reaction) {
        val babyName = currentBabyName ?: return
        scores[babyName.id] = reaction.toRating()
        needSaving = true
        refreshScreen()
        scheduleAdvance(babyName)
    }

    private fun scheduleAdvance(babyName: BabyName) {
        val request = ++advanceGeneration
        val mode = MainActivity.settings.judgmentMode
        if (MainActivity.settings.nextOnRating) {
            val generation = handoff.generation
            Handler(Looper.getMainLooper()).postDelayed({
                if (generation == handoff.generation && !handoff.editorOpen &&
                    request == advanceGeneration && mode == MainActivity.settings.judgmentMode &&
                    !isFinishing && !isDestroyed && babyName == currentBabyName
                ) {
                    nextName()
                }
            }, 500)
        }
    }

    private fun dropUnratedDialog() {
        val judgments = activeJudgmentScores(scores)
        val amountToRemove = nexts.count { !judgments.containsKey(it) }
        builder.setTitle(R.string.dialog_drop_unrated_title)
        builder.setMessage(
            String.format(
                getString(R.string.dialog_drop_unrated_message),
                amountToRemove,
                nexts.size
            )
        )
        builder.setPositiveButton(R.string.yes) { dialog, _ ->
            if (amountToRemove > 0) {
                removalState().removeAll(nexts.filter { !judgments.containsKey(it) }.toSet())
                nextsIndex = -1
                needSaving = true
                nextName()
            }
            dialog.dismiss()
        }
        builder.setNegativeButton(R.string.no) { dialog, _ -> dialog.dismiss() }
        builder.create().show()
    }

    private fun drop20PCDialog() {
        val judgments = activeJudgmentScores(scores)
        val amountToRemove = DROP_RATE_PERCENT * nexts.size / 100
        builder.setTitle(R.string.dialog_drop_worst_title)
        builder.setMessage(
            String.format(
                getString(R.string.dialog_drop_worst_message),
                amountToRemove,
                nexts.size
            )
        )
        builder.setPositiveButton(R.string.yes) { dialog, _ ->
            if (amountToRemove > 0) {
                val nextCopy = ArrayList(nexts)
                nextCopy.sortWith { i1, i2 ->
                    (judgments[i2] ?: -1f).compareTo(judgments[i1] ?: -1f)
                }
                val dropSet = HashSet(nextCopy.takeLast(amountToRemove))
                removalState().removeAll(dropSet)
                nextsIndex = -1
                needSaving = true
                nextName()
            }
            dialog.dismiss()
        }
        builder.setNegativeButton(R.string.no) { dialog, _ -> dialog.dismiss() }
        builder.create().show()
    }

    private fun jumpToStart() {
        nextsIndex = -1
        needSaving = true
        nextName()
    }

    private fun jumpToEnd() {
        if (nexts.isNotEmpty()) {
            nextsIndex = nexts.size - 2
            needSaving = true
        }
        nextName()
    }

    private fun onReviewMenuAction(action: ReviewMenuAction) {
        when (action) {
            ReviewMenuAction.SHUFFLE -> {
                nexts.shuffle()
                jumpToStart()
            }
            ReviewMenuAction.DROP_UNRATED -> dropUnratedDialog()
            ReviewMenuAction.DROP_WORST -> drop20PCDialog()
            ReviewMenuAction.RESTORE_REMOVED -> showRemovedNames()
            ReviewMenuAction.JUMP_START -> jumpToStart()
            ReviewMenuAction.JUMP_END -> jumpToEnd()
            ReviewMenuAction.ABORT -> {
                needSaving = false
                finish()
            }
            ReviewMenuAction.EDIT_FILTERS -> openEditor()
            ReviewMenuAction.SETTINGS -> startActivity(
                android.content.Intent(this, SettingsActivity::class.java)
            )
            ReviewMenuAction.TOP_NAMES -> {
                if (needSaving) {
                    saveFlipReview(project, nexts, scores, nextsIndex, removedNames)
                    if (!BabyNameProject.storeProject(project, this)) {
                        Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
                        return
                    }
                    needSaving = false
                    MainActivity.instance?.updateView()
                }
                startActivity(TopNamesActivity.createIntent(this, project))
            }
        }
    }

    private fun openEditor() {
        val index = MainActivity.projects.indexOf(project)
        if (index < 0) {
            Toast.makeText(this, R.string.review_project_unavailable, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (needSaving) {
            saveFlipReview(project, nexts, scores, nextsIndex, removedNames)
            if (!BabyNameProject.storeProject(project, this)) {
                Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
                return
            }
            MainActivity.instance?.updateView()
            needSaving = false
        }
        handoff.begin()
        editProject.launch(
            android.content.Intent(this, EditActivity::class.java)
                .putExtra(MainActivity.PROJECT_EXTRA, index)
        )
    }

    private fun reloadReview() {
        nexts = ArrayList(project.nexts)
        scores = HashMap(project.scores)
        removedNames = HashMap(project.removedNames)
        nextsIndex = project.nextsIndex
        if ((nextsIndex < 0 || nextsIndex >= nexts.size) && nexts.isNotEmpty()) {
            nextsIndex = 0
        }
        needSaving = false
        updateName()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("editorOpen", handoff.editorOpen)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (::project.isInitialized) refreshScreen()
    }

    override fun onPause() {
        advanceGeneration++
        super.onPause()
    }

    public override fun onStop() {
        speechPreview?.close()
        speechPreview = null
        if (needSaving && !handoff.editorOpen) {
            saveFlipReview(project, nexts, scores, nextsIndex, removedNames)
            if (BabyNameProject.storeProject(project, this)) {
                needSaving = false
            } else {
                Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
            }
            MainActivity.instance?.updateView()
        }
        super.onStop()
    }
}
