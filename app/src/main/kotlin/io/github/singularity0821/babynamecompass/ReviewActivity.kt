/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme
import kotlin.concurrent.thread

internal data class ReviewMatch(val begin: Int, val length: Int)

internal data class ReviewSimilarityScore(val soundex: Int, val origin: Int)

internal fun buildReviewSimilarityScores(
    candidates: List<BabyName>,
    sources: List<Pair<BabyName, Float>>
): Map<Int, ReviewSimilarityScore> {
    if (sources.isEmpty()) return emptyMap()

    val candidateIdsByOrigin = HashMap<String, MutableList<Int>>()
    for (candidate in candidates) {
        for (originName in candidate.origins.map { it.name }.toSet()) {
            candidateIdsByOrigin.getOrPut(originName) { mutableListOf() }.add(candidate.id)
        }
    }

    val soundexScores = HashMap<Int, Int>()
    val originScores = HashMap<Int, Int>()
    for ((source, rating) in sources) {
        val sourceScore = (rating * 2f).toInt()
        if (sourceScore > (soundexScores[source.soundex] ?: 0)) {
            soundexScores[source.soundex] = sourceScore
        }

        val sourceOriginScores = HashMap<Int, Int>()
        for (originName in source.origins.map { it.name }.toSet()) {
            for (candidateId in candidateIdsByOrigin[originName].orEmpty()) {
                sourceOriginScores[candidateId] =
                    (sourceOriginScores[candidateId] ?: 0) + sourceScore
            }
        }
        for ((candidateId, score) in sourceOriginScores) {
            if (score > (originScores[candidateId] ?: 0)) {
                originScores[candidateId] = score
            }
        }
    }

    return candidates.associate { candidate ->
        candidate.id to ReviewSimilarityScore(
            soundexScores[candidate.soundex] ?: 0,
            originScores[candidate.id] ?: 0
        )
    }
}

internal fun sortReviewSnapshot(
    ids: List<Int>,
    comparator: (Int, Int) -> Int
): List<Int> = ids.sortedWith(comparator)

internal fun nextVisibleReviewId(visibleIds: List<Int>, currentId: Int, enabled: Boolean): Int? {
    if (!enabled) return null
    val index = visibleIds.indexOf(currentId)
    return if (index >= 0) visibleIds.getOrNull(index + 1) else null
}

class ReviewActivity : AppCompatActivity() {
    private lateinit var project: BabyNameProject
    private var nexts = ArrayList<Int>()
    private var scores = HashMap<Int, Float>()
    private var needSaving = false
    private var handoff = ReviewEditHandoff()
    private var filters by mutableStateOf(ReviewFilters())
    private var viewMode by mutableStateOf(NameReviewMode.SCROLL)
    private var randomSeed = System.nanoTime()
    private var activeReviewNameId: Int? = null
    private var navigationDirection = 1
    private val sortPattern: List<String>
        get() = if (filters.pattern.isEmpty()) emptyList() else filters.pattern.split("\\s".toRegex())
    private var sortGeneration = 0
    private val screenRevision = mutableIntStateOf(0)
    private val listRevision = mutableIntStateOf(0)
    private val sortRevision = mutableIntStateOf(0)
    private var scrollTarget by mutableStateOf<Pair<Int, Int>?>(null)
    private var scrollRequest = 0
    private var speechPreview: NameSpeechPreview? = null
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

        if (project.nexts.isEmpty()) {
            Toast.makeText(applicationContext, R.string.message_no_name_to_review, Toast.LENGTH_LONG).show()
            finish()
            return
        }

        nexts = ArrayList(project.nexts)
        scores = HashMap(project.scores)
        needSaving = project.needSaving
        val defaultSort = ShortlistSortPreference.get(this, project.iD, MainActivity.settings.defaultSort)
        filters = if (savedInstanceState != null) {
            reviewFiltersFrom(savedInstanceState, MainActivity.settings.hideBelowRating, defaultSort)
        } else {
            ShortlistFilterPreference.get(
                this,
                project.iD,
                ReviewFilters(hideBelowRating = MainActivity.settings.hideBelowRating, sort = defaultSort)
            )
        }
        viewMode = NameReviewMode.entries.firstOrNull {
            it.name == savedInstanceState?.getString("reviewViewMode")
        } ?: ReviewModePreference.get(this)
        savedInstanceState?.takeIf { it.containsKey("reviewRandomSeed") }?.let {
            randomSeed = it.getLong("reviewRandomSeed")
        }
        activeReviewNameId = savedInstanceState?.getInt(REVIEW_ACTIVE_NAME_ID_EXTRA, -1)
            ?.takeIf { it in nexts }
            ?: project.nexts.getOrNull(project.nextsIndex)

        setContent {
            BabyNameTheme {
                val revision = screenRevision.intValue
                val currentListRevision = listRevision.intValue
                val activeFilters = filters
                val visibleIds = remember(
                    currentListRevision,
                    revision,
                    activeFilters,
                    nexts,
                    scores
                ) { visibleNameIds() }
                val origins = remember(currentListRevision) {
                    shortlistOriginNames(nexts, MainActivity.database::getName)
                        .sortedBy { Origins.getLocaleOriginName(this, it) }
                }
                val candidates = remember(visibleIds) {
                    visibleIds.map { it to MainActivity.database.getName(it).name }
                }
                val shortlistCandidates = remember(currentListRevision, revision) {
                    nexts.map { it to MainActivity.database.getName(it).name }
                }
                if (viewMode == NameReviewMode.FLIP) {
                    val currentId = resolveActiveId(visibleIds)
                    val babyName = currentId?.let(MainActivity.database::getName)
                    val visibleIndex = currentId?.let(visibleIds::indexOf) ?: -1
                    FlipReviewScreen(
                        title = project.getDisplayTitle(this),
                        name = babyName?.name,
                        details = babyName?.let {
                            project.getLongOriginsString(applicationContext, it)
                        }.orEmpty(),
                        meaning = babyName?.let { NameMeaningDatabase.shared?.find(it.name) },
                        genderIcon = babyName?.let(::reviewGenderIcon),
                        position = visibleIndex.takeIf { it >= 0 }?.plus(1) ?: 0,
                        total = visibleIds.size,
                        candidateCount = nexts.size,
                        ratedCount = reviewedNamesCount(nexts, scores),
                        revision = revision,
                        rating = currentId?.let { scores[it] } ?: 0f,
                        judgmentMode = MainActivity.settings.judgmentMode,
                        reaction = currentId?.let { ratingReaction(scores[it] ?: 0f) },
                        canGoPrevious = visibleIndex > 0,
                        canGoNext = visibleIndex >= 0 && visibleIndex + 1 < visibleIds.size,
                        candidates = candidates,
                        filters = activeFilters,
                        origins = origins,
                        onSelectCandidate = { id -> selectCandidate(id) },
                        onAddCandidate = { name -> addCandidate(name) },
                        onBack = { finish() },
                        onPrevious = { moveCard(visibleIds, currentId, -1) },
                        onNext = { moveCard(visibleIds, currentId, 1) },
                        onFiltersChange = { updated -> changeFilters(updated) },
                        onSpeak = { name -> speak(name) },
                        onSearchWiktionary = { name -> searchWiktionary(name) },
                        onSearchWikipedia = { name -> searchWikipedia(name) },
                        onRatingChange = { rating ->
                            if (currentId != null) {
                                rate(currentId, rating, visibleIds, showToast = true)
                            }
                        },
                        onReactionChange = { reaction ->
                            if (currentId != null) {
                                rate(currentId, reaction.toRating(), visibleIds)
                            }
                        },
                        onMenuAction = { action -> onReviewMenuAction(action) },
                        viewMode = viewMode,
                        onViewModeChange = { mode -> switchView(mode) },
                        navigationDirection = navigationDirection,
                        autoAdvanceOnRating = MainActivity.settings.nextOnRating,
                        onReactionSwipe = { reaction, direction ->
                            if (currentId != null) {
                                rate(currentId, reaction.toRating(), visibleIds, -direction)
                            }
                        },
                        cardKey = currentId
                    )
                } else {
                    val matchCount = remember(visibleIds, activeFilters.pattern) {
                        getMatchCount(visibleIds)
                    }
                    val itemForId = remember(revision) {
                        { nameId: Int -> getReviewListItem(nameId) }
                    }
                    ListReviewScreen(
                        title = project.getDisplayTitle(this),
                        filters = activeFilters,
                        origins = origins,
                        matchCount = matchCount,
                        total = nexts.size,
                        ratedCount = reviewedNamesCount(nexts, scores),
                        sortRevision = sortRevision.intValue,
                        items = visibleIds,
                        itemForId = itemForId,
                        judgmentMode = MainActivity.settings.judgmentMode,
                        candidates = shortlistCandidates,
                        scrollTarget = scrollTarget,
                        onSelectCandidate = { id -> selectCandidate(id) },
                        onAddCandidate = { name -> addCandidate(name) },
                        onBack = { finish() },
                        onFiltersChange = { updated -> changeFilters(updated) },
                        onRatingChange = { nameId, rating ->
                            rate(nameId, rating, visibleIds)
                        },
                        onReactionChange = { nameId, reaction ->
                            rate(nameId, reaction.toRating(), visibleIds)
                        },
                        onSpeak = { name -> speak(name) },
                        onSearchWiktionary = { name -> searchWiktionary(name) },
                        onSearchWikipedia = { name -> searchWikipedia(name) },
                        onMenuAction = { action -> onReviewMenuAction(action) },
                        viewMode = viewMode,
                        onViewModeChange = { mode -> switchView(mode) },
                        onActiveNameChange = { id -> if (id != null) activeReviewNameId = id },
                        initialActiveId = resolveActiveId(visibleIds)
                    )
                }
            }
        }

        sortNexts(resetPosition = false)
    }

    private fun refreshScreen(listChanged: Boolean = false) {
        screenRevision.intValue += 1
        if (listChanged) listRevision.intValue += 1
    }

    private fun visibleNameIds(): List<Int> = visibleReviewIds(
        nexts,
        scores,
        filters,
        MainActivity.settings.judgmentMode
    ) { MainActivity.database.getName(it) }

    // The active name may be hidden by a filter or rating change; fall back to the next visible one.
    private fun resolveActiveId(visible: List<Int>): Int? {
        val current = activeReviewNameId
        if (current != null && current in visible) return current
        val position = current?.let(nexts::indexOf) ?: -1
        if (position >= 0) {
            val visibleSet = visible.toHashSet()
            nexts.drop(position + 1).firstOrNull { it in visibleSet }?.let { return it }
        }
        return visible.firstOrNull()
    }

    private fun switchView(mode: NameReviewMode) {
        if (mode == viewMode) return
        speechPreview?.stop()
        activeReviewNameId = resolveActiveId(visibleNameIds())
        scrollTarget = null
        viewMode = mode
        ReviewModePreference.set(this, mode)
    }

    private fun changeFilters(updated: ReviewFilters) {
        val previous = filters
        filters = updated
        val sortChanged = updated.sort != previous.sort
        if (sortChanged) ShortlistSortPreference.set(this, project.iD, updated.sort)
        if (updated.copy(sort = previous.sort) != previous) {
            ShortlistFilterPreference.set(this, project.iD, updated)
        }
        val reshuffle = updated.sort == ReviewSort.RANDOM
        if (reshuffle) randomSeed = System.nanoTime()
        if (sortChanged || reshuffle || updated.pattern != previous.pattern) {
            sortNexts()
        } else {
            refreshScreen()
        }
    }

    private fun speak(name: String) {
        val preview = speechPreview ?: createNameSpeechPreview(this).also {
            speechPreview = it
        }
        preview.preview(name)
    }

    private fun searchWiktionary(name: String) = openSearch(wiktionarySearchUrl(name))

    private fun searchWikipedia(name: String) = openSearch(
        wikipediaSearchUrl(
            getString(R.string.wikipedia_language),
            getString(R.string.wikipedia_search_query, name)
        )
    )

    private fun openSearch(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.review_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    private fun moveCard(visible: List<Int>, currentId: Int?, step: Int) {
        val index = currentId?.let(visible::indexOf) ?: return
        val target = visible.getOrNull(index + step) ?: return
        speechPreview?.stop()
        navigationDirection = step
        activeReviewNameId = target
        needSaving = true
        refreshScreen()
    }

    private fun jumpTo(first: Boolean) {
        val visible = visibleNameIds()
        val target = (if (first) visible.firstOrNull() else visible.lastOrNull()) ?: return
        navigationDirection = if (first) -1 else 1
        activeReviewNameId = target
        needSaving = true
        scrollTarget = target to ++scrollRequest
        refreshScreen()
    }

    private fun rate(
        nameId: Int,
        rating: Float,
        visibleIds: List<Int>,
        advanceDirection: Int = 1,
        showToast: Boolean = false
    ) {
        scrollRequest++
        val nextId = nextVisibleReviewId(visibleIds, nameId, MainActivity.settings.nextOnRating)
        val changed = rating != (scores[nameId] ?: 0f) || nameId !in scores
        if (showToast) {
            Toast.makeText(
                applicationContext,
                String.format(
                    getString(R.string.name_rated_score),
                    MainActivity.database.getName(nameId).name,
                    rating
                ),
                Toast.LENGTH_SHORT
            ).show()
        }
        if (changed) {
            scores[nameId] = rating
            needSaving = true
            refreshScreen()
        }
        if (nextId != null) navigationDirection = advanceDirection
        if (changed || nextId != null) {
            sortNexts(resetPosition = false, advanceTo = nextId)
        }
    }

    private fun addCandidate(name: String): Boolean {
        return try {
            val candidate = MainActivity.database.addCustomName(applicationContext, name)
            if (candidate.id !in nexts) nexts.add(candidate.id)
            needSaving = true
            refreshScreen(listChanged = true)
            selectCandidate(candidate.id)
            sortNexts(resetPosition = false)
            true
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.review_add_failed, e.localizedMessage), Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun selectCandidate(id: Int) {
        if (!filters.matcher()(MainActivity.database.getName(id))) {
            filters = filters.copy(
                gender = BabyNameProject.GenderSelection.ALL,
                includeNeutral = false,
                origins = emptySet()
            )
            ShortlistFilterPreference.set(this, project.iD, filters)
            Toast.makeText(this, R.string.review_search_filters_cleared, Toast.LENGTH_LONG).show()
        }
        val currentIndex = activeReviewNameId?.let(nexts::indexOf) ?: -1
        navigationDirection = if (nexts.indexOf(id) < currentIndex) -1 else 1
        speechPreview?.stop()
        activeReviewNameId = id
        needSaving = true
        scrollTarget = id to ++scrollRequest
        refreshScreen()
    }

    private fun getReviewListItem(nameId: Int): ReviewListItem {
        val babyName = MainActivity.database.getName(nameId)
        return ReviewListItem(
            id = nameId,
            name = babyName.name,
            details = project.getLongOriginsString(applicationContext, babyName),
            score = scores[nameId] ?: 0f,
            matchRanges = getMatches(babyName.name, sortPattern),
            reaction = ratingReaction(scores[nameId] ?: 0f),
            meaning = NameMeaningDatabase.shared?.find(babyName.name),
            genderIcon = reviewGenderIcon(babyName)
        )
    }

    private fun getMatchCount(ids: List<Int>): Int {
        if (sortPattern.isEmpty()) {
            return ids.size
        }
        return ids.count { nameId ->
            getMatches(MainActivity.database.getName(nameId).name, sortPattern).isNotEmpty()
        }
    }

    private fun sortNexts(resetPosition: Boolean = true, advanceTo: Int? = null) {
        val handoffGeneration = handoff.generation
        val nextsCopy = nexts.toList()
        val sortPatternCopy = sortPattern.toMutableList()
        val mode = MainActivity.settings.judgmentMode
        val scoresCopy = HashMap(activeJudgmentScores(scores))
        val similarityScores = if (mode == ReviewJudgmentMode.REACTIONS) {
            HashMap(scoresCopy.filterValues { it > 1f })
        } else {
            scoresCopy
        }
        val sortChoice = filters.sort
        val seed = randomSeed
        val generation = ++sortGeneration
        val advanceRequest = if (advanceTo != null) ++scrollRequest else null
        thread(start = true) {
            val candidateNamesById = if (sortChoice == ReviewSort.RELEVANCE) {
                nextsCopy.associateWith { MainActivity.database.getName(it) }
            } else {
                emptyMap()
            }
            val similarityScoresByName = if (sortChoice == ReviewSort.RELEVANCE) {
                val similaritySources = similarityScores.map { (id, rating) ->
                    MainActivity.database.getName(id) to rating
                }
                buildReviewSimilarityScores(candidateNamesById.values.toList(), similaritySources)
            } else {
                emptyMap()
            }
            val sortedNexts = sortReviewSnapshot(nextsCopy) { i, j ->
                val a = candidateNamesById[i] ?: MainActivity.database.getName(i)
                val b = candidateNamesById[j] ?: MainActivity.database.getName(j)
                compareReviewItems(
                    sortChoice, a, b, scoresCopy[i] ?: 0f, scoresCopy[j] ?: 0f, seed
                ) {
                    val aMatchLength = getMatchPercent(a.name, sortPatternCopy)
                    val bMatchLength = getMatchPercent(b.name, sortPatternCopy)

                    if (aMatchLength != bMatchLength) {
                        bMatchLength - aMatchLength
                    } else {
                        val aScore = ((scoresCopy[a.id] ?: 0f) * 2f).toInt()
                        val bScore = ((scoresCopy[b.id] ?: 0f) * 2f).toInt()
                        if (aScore != bScore) {
                            bScore - aScore
                        } else {
                            val aSimilarity = similarityScoresByName[a.id]
                                ?: ReviewSimilarityScore(0, 0)
                            val bSimilarity = similarityScoresByName[b.id]
                                ?: ReviewSimilarityScore(0, 0)
                            if (aSimilarity.soundex != bSimilarity.soundex) {
                                bSimilarity.soundex - aSimilarity.soundex
                            } else {
                                bSimilarity.origin - aSimilarity.origin
                            }
                        }
                    }
                }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || handoff.editorOpen ||
                    handoffGeneration != handoff.generation ||
                    generation != sortGeneration ||
                    sortPatternCopy != sortPattern ||
                    sortChoice != filters.sort ||
                    seed != randomSeed ||
                    mode != MainActivity.settings.judgmentMode ||
                    scoresCopy != activeJudgmentScores(scores) ||
                    nextsCopy != nexts
                ) {
                    return@runOnUiThread
                }
                val orderChanged = nexts != sortedNexts
                nexts = ArrayList(sortedNexts)
                if (resetPosition) {
                    sortRevision.intValue += 1
                    visibleNameIds().firstOrNull()?.let {
                        activeReviewNameId = it
                        navigationDirection = 1
                    }
                }
                refreshScreen(listChanged = orderChanged)
                if (advanceTo != null && advanceRequest != null && advanceRequest == scrollRequest) {
                    activeReviewNameId = advanceTo
                    scrollTarget = advanceTo to advanceRequest
                    needSaving = true
                    refreshScreen()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("editorOpen", handoff.editorOpen)
        outState.putString("reviewViewMode", viewMode.name)
        outState.putLong("reviewRandomSeed", randomSeed)
        filters.putInto(outState)
        activeReviewNameId?.let { outState.putInt(REVIEW_ACTIVE_NAME_ID_EXTRA, it) }
        super.onSaveInstanceState(outState)
    }

    private fun saveProject(): Boolean {
        saveScrollReview(
            project,
            nexts,
            scores,
            currentNameId = resolveActiveId(visibleNameIds())
        )
        return BabyNameProject.storeProject(project, this)
    }

    private fun onReviewMenuAction(action: ReviewMenuAction) {
        when (action) {
            ReviewMenuAction.SHUFFLE -> changeFilters(filters.copy(sort = ReviewSort.RANDOM))
            ReviewMenuAction.JUMP_START -> jumpTo(first = true)
            ReviewMenuAction.JUMP_END -> jumpTo(first = false)
            ReviewMenuAction.EDIT_FILTERS -> openEditor()
            ReviewMenuAction.SETTINGS -> startActivity(Intent(this, SettingsHubActivity::class.java))
            ReviewMenuAction.TOP_NAMES -> {
                if (needSaving) {
                    if (!saveProject()) {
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
            if (!saveProject()) {
                Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
                return
            }
            MainActivity.instance?.updateView()
            needSaving = false
        }
        handoff.begin()
        editProject.launch(
            Intent(this, EditActivity::class.java)
                .putExtra(MainActivity.PROJECT_EXTRA, index)
        )
    }

    private fun reloadReview() {
        nexts = ArrayList(project.nexts)
        scores = HashMap(project.scores)
        needSaving = false
        if (nexts.isEmpty()) {
            Toast.makeText(applicationContext, R.string.message_no_name_to_review, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (activeReviewNameId !in nexts) {
            activeReviewNameId = project.nexts.getOrNull(project.nextsIndex)
        }
        refreshScreen(listChanged = true)
        sortNexts(resetPosition = false)
    }

    override fun onResume() {
        super.onResume()
        if (::project.isInitialized) {
            refreshScreen()
            sortNexts(resetPosition = false)
        }
    }

    public override fun onStop() {
        speechPreview?.close()
        speechPreview = null
        if (needSaving && !handoff.editorOpen) {
            if (saveProject()) {
                needSaving = false
            } else {
                Toast.makeText(this, R.string.review_save_failed, Toast.LENGTH_LONG).show()
            }
            MainActivity.instance?.updateView()
        }
        super.onStop()
    }

    companion object {
        private fun getMatchPercent(value: String, patterns: List<String>): Int {
            if (patterns.isEmpty()) return 0
            val matches = getMatches(value, patterns)
            return ((10000 * matches.sumOf { it.length }) / value.length) / 100
        }

        internal fun getMatches(value: String, patterns: List<String>): List<ReviewMatch> {
            val caseSensitive = patterns.any { it.isNotEmpty() && it[0].isUpperCase() }
            val matchedValue = if (caseSensitive) value else value.lowercase()
            val matches = mutableListOf<ReviewMatch>()
            for (pattern in patterns) {
                val index = matchedValue.indexOf(pattern)
                if (index == -1) return emptyList()
                matches.add(ReviewMatch(index, pattern.length))
            }
            matches.sortBy { it.begin }

            var previous: ReviewMatch? = null
            val ranges = mutableListOf<ReviewMatch>()
            for (match in matches) {
                if (previous != null && match.begin <= previous.begin + previous.length) {
                    val length = previous.length.coerceAtLeast(match.begin + match.length - previous.begin)
                    previous = ReviewMatch(previous.begin, length)
                } else {
                    ranges.add(match)
                    previous = match
                }
            }
            return ranges
        }
    }
}
