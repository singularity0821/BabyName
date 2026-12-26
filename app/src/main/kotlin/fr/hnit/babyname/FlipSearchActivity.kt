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
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableIntStateOf
import fr.hnit.babyname.ui.theme.BabyNameTheme

open class FlipSearchActivity : AppCompatActivity() {
    private lateinit var project: BabyNameProject
    private var currentBabyName: BabyName? = null
    private lateinit var nameMeaningDatabase: NameMeaningDatabase

    private var nexts = ArrayList<Int>()
    private var scores = HashMap<Int, Float>()
    private var nextsIndex = -1
    private var needSaving = false
    private var navigationDirection = 1
    private var handoff = ReviewEditHandoff()
    private var carriedReviewFilters = ReviewFilters()
    private val screenRevision = mutableIntStateOf(0)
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
        val requestedNameId = intent.getIntExtra(REVIEW_ACTIVE_NAME_ID_EXTRA, -1)
        nextsIndex = if (requestedNameId in nexts) {
            nexts.indexOf(requestedNameId)
        } else {
            project.nextsIndex
        }
        needSaving = project.needSaving
        val filterState = if (savedInstanceState?.containsKey("reviewPattern") == true) {
            savedInstanceState
        } else {
            intent.extras
        }
        carriedReviewFilters = reviewFiltersFrom(filterState)

        if ((nextsIndex < 0 || nextsIndex >= nexts.size) && nexts.isNotEmpty()) {
            nextsIndex = 0
        }

        currentBabyName = getCurrentName()
        if (nexts.isEmpty()) {
            Toast.makeText(applicationContext, R.string.message_no_name_to_review, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        nameMeaningDatabase = NameMeaningDatabase.load(this)
        val origins = MainActivity.database.getAllOriginNames()
            .sortedBy { Origins.getLocaleOriginName(this, it) }

        setContent {
            BabyNameTheme {
                val revision = screenRevision.intValue
                val visibleIds = visibleNameIds()
                val babyName = currentBabyName
                val visibleIndex = babyName?.id?.let(visibleIds::indexOf) ?: -1
                FlipReviewScreen(
                    title = project.getDisplayTitle(this),
                    name = babyName?.name,
                    details = babyName?.let {
                        project.getLongOriginsString(applicationContext, it)
                    }.orEmpty(),
                    meaning = babyName?.let { nameMeaningDatabase.find(it.name) },
                    genderIcon = babyName?.let(::reviewGenderIcon),
                    position = visibleIndex.takeIf { it >= 0 }?.plus(1) ?: 0,
                    total = visibleIds.size,
                    ratedCount = reviewedNamesCount(visibleIds, scores),
                    revision = revision,
                    rating = babyName?.let { scores[it.id] } ?: 0f,
                    judgmentMode = MainActivity.settings.judgmentMode,
                    reaction = babyName?.let { ratingReaction(scores[it.id] ?: 0f) },
                    canGoPrevious = visibleIndex > 0,
                    canGoNext = visibleIndex >= 0 && visibleIndex + 1 < visibleIds.size,
                    candidates = visibleIds.map { it to MainActivity.database.getName(it).name },
                    filters = carriedReviewFilters,
                    origins = origins,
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
                    onFiltersChange = { updated ->
                        carriedReviewFilters = updated
                        updateName()
                    },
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
                    navigationDirection = navigationDirection,
                    autoAdvanceOnRating = MainActivity.settings.nextOnRating,
                    onReactionSwipe = { reaction, direction ->
                        updateReaction(reaction, swipeDirection = direction)
                    },
                    cardKey = babyName?.id
                )
            }
        }
    }

    private fun refreshScreen() {
        screenRevision.intValue += 1
    }

    private fun visibleNameIds(): List<Int> = visibleReviewIds(
        nexts,
        scores,
        carriedReviewFilters,
        MainActivity.settings.hideBelowRating,
        MainActivity.settings.judgmentMode
    ) { MainActivity.database.getName(it) }

    private fun switchView(mode: NameReviewMode) {
        if (mode != NameReviewMode.SCROLL) return
        val projectIndex = MainActivity.projects.indexOf(project)
        if (projectIndex < 0) {
            Toast.makeText(this, R.string.review_project_unavailable, Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val currentId = currentBabyName?.id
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

        saveFlipReview(project, nexts, scores, nextsIndex)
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
            if (candidate.id !in nexts) nexts.add(candidate.id)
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

    private fun nextName(direction: Int = 1) {
        navigationDirection = direction
        currentBabyName = getNextName()
        updateName()
    }

    private fun getCurrentName(): BabyName? {
        val visible = visibleNameIds()
        val currentId = nexts.getOrNull(nextsIndex)
        val selectedId = currentId?.takeIf { it in visible }
            ?: visible.firstOrNull { nexts.indexOf(it) >= nextsIndex.coerceAtLeast(0) }
            ?: visible.firstOrNull()
        nextsIndex = selectedId?.let(nexts::indexOf) ?: -1
        return selectedId?.let(MainActivity.database::getName)
    }

    private fun getPreviousName(): BabyName? {
        val visible = visibleNameIds()
        val index = currentBabyName?.id?.let(visible::indexOf) ?: -1
        val previousId = visible.getOrNull(index - 1) ?: return null
        nextsIndex = nexts.indexOf(previousId)
        return MainActivity.database.getName(previousId)
    }

    private fun getNextName(): BabyName? {
        val visible = visibleNameIds()
        val index = currentBabyName?.id?.let(visible::indexOf) ?: -1
        val nextId = visible.getOrNull(index + 1) ?: return null
        nextsIndex = nexts.indexOf(nextId)
        needSaving = true
        return MainActivity.database.getName(nextId)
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
        if (!isRatingVisible(rating, MainActivity.settings.hideBelowRating) ||
            !carriedReviewFilters.matchesRating(rating, MainActivity.settings.judgmentMode)
        ) {
            currentBabyName = getCurrentName()
        }
        refreshScreen()
        scheduleAdvance(babyName)
    }

    private fun updateReaction(reaction: Reaction, swipeDirection: Int? = null) {
        val babyName = currentBabyName ?: return
        scores[babyName.id] = reaction.toRating()
        needSaving = true
        if (!isRatingVisible(scores[babyName.id], MainActivity.settings.hideBelowRating) ||
            !carriedReviewFilters.matchesRating(scores[babyName.id], MainActivity.settings.judgmentMode)
        ) {
            currentBabyName = getCurrentName()
        }
        refreshScreen()
        scheduleAdvance(babyName, swipeDirection?.let { -it } ?: 1)
    }

    private fun scheduleAdvance(babyName: BabyName, nextDirection: Int = 1) {
        val request = ++advanceGeneration
        val mode = MainActivity.settings.judgmentMode
        if (MainActivity.settings.nextOnRating) {
            val generation = handoff.generation
            Handler(Looper.getMainLooper()).post {
                if (generation == handoff.generation && !handoff.editorOpen &&
                    request == advanceGeneration && mode == MainActivity.settings.judgmentMode &&
                    !isFinishing && !isDestroyed && babyName == currentBabyName
                ) {
                    nextName(nextDirection)
                }
            }
        }
    }

    private fun jumpToStart() {
        val firstId = visibleNameIds().firstOrNull()
        nextsIndex = firstId?.let(nexts::indexOf) ?: -1
        currentBabyName = firstId?.let(MainActivity.database::getName)
        needSaving = true
        updateName()
    }

    private fun jumpToEnd() {
        val lastId = visibleNameIds().lastOrNull()
        nextsIndex = lastId?.let(nexts::indexOf) ?: -1
        currentBabyName = lastId?.let(MainActivity.database::getName)
        needSaving = true
        updateName()
    }

    private fun onReviewMenuAction(action: ReviewMenuAction) {
        when (action) {
            ReviewMenuAction.SHUFFLE -> {
                nexts.shuffle()
                jumpToStart()
            }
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
                    saveFlipReview(project, nexts, scores, nextsIndex)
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
            saveFlipReview(project, nexts, scores, nextsIndex)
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
        nextsIndex = project.nextsIndex
        if ((nextsIndex < 0 || nextsIndex >= nexts.size) && nexts.isNotEmpty()) {
            nextsIndex = 0
        }
        needSaving = false
        updateName()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("editorOpen", handoff.editorOpen)
        carriedReviewFilters.putInto(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (::project.isInitialized) {
            currentBabyName = getCurrentName()
            refreshScreen()
        }
    }

    override fun onPause() {
        advanceGeneration++
        super.onPause()
    }

    public override fun onStop() {
        speechPreview?.close()
        speechPreview = null
        if (needSaving && !handoff.editorOpen) {
            saveFlipReview(project, nexts, scores, nextsIndex)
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
