/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class ReviewMenuAction {
    SHUFFLE,
    JUMP_START,
    JUMP_END,
    EDIT_FILTERS,
    SETTINGS,
    TOP_NAMES
}

internal fun reviewMenuActions(mode: NameReviewMode): List<ReviewMenuAction> = when (mode) {
    NameReviewMode.FLIP -> listOf(
        ReviewMenuAction.TOP_NAMES,
        ReviewMenuAction.SHUFFLE,
        ReviewMenuAction.EDIT_FILTERS,
        ReviewMenuAction.SETTINGS,
        ReviewMenuAction.JUMP_START,
        ReviewMenuAction.JUMP_END
    )
    NameReviewMode.SCROLL -> listOf(
        ReviewMenuAction.TOP_NAMES,
        ReviewMenuAction.SHUFFLE,
        ReviewMenuAction.EDIT_FILTERS,
        ReviewMenuAction.SETTINGS
    )
}

@Composable
private fun ReviewSortButton(
    sort: ReviewSort,
    judgmentMode: ReviewJudgmentMode,
    onSortChange: (ReviewSort) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSort by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { showSort = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Text(stringResource(
                R.string.review_sort_button,
                reviewSortLabel(sort, judgmentMode)
            ), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(
            expanded = showSort,
            onDismissRequest = { showSort = false }
        ) {
            ReviewSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = sort == option, onClick = null)
                            Text(
                                reviewSortLabel(option, judgmentMode),
                                modifier = Modifier.padding(start = 16.dp)
                            )
                        }
                    },
                    onClick = {
                        onSortChange(option)
                        showSort = false
                    }
                )
            }
        }
    }
}

internal data class ReviewListItem(
    val id: Int,
    val name: String,
    val details: String,
    val score: Float,
    val matchRanges: List<ReviewMatch>,
    val reaction: Reaction? = null,
    val meaning: NameMeaningMatch? = null,
    val genderIcon: ReviewGenderIcon? = null
)

internal enum class ReviewGenderIcon {
    MALE, FEMALE, UNISEX
}

internal fun reviewGenderIcon(name: BabyName): ReviewGenderIcon? {
    if (name.origins.isEmpty()) return null
    val genders = name.origins.map { it.gender }
    return when {
        genders.all { it == BabyName.Gender.MALE || it == BabyName.Gender.MOSTLY_MALE } ->
            ReviewGenderIcon.MALE
        genders.all { it == BabyName.Gender.FEMALE || it == BabyName.Gender.MOSTLY_FEMALE } ->
            ReviewGenderIcon.FEMALE
        else -> ReviewGenderIcon.UNISEX
    }
}

@Composable
internal fun reviewSortLabel(sort: ReviewSort, judgmentMode: ReviewJudgmentMode): String {
    val resource = when (sort) {
        ReviewSort.RANDOM -> R.string.review_sort_random
        ReviewSort.RELEVANCE -> R.string.review_sort_relevance
        ReviewSort.NAME_ASCENDING -> R.string.review_sort_name_ascending
        ReviewSort.NAME_DESCENDING -> R.string.review_sort_name_descending
        ReviewSort.RATING_DESCENDING -> if (judgmentMode == ReviewJudgmentMode.STARS) {
            R.string.review_sort_rating_descending
        } else {
            R.string.review_sort_reactions_descending
        }
        ReviewSort.RATING_ASCENDING -> if (judgmentMode == ReviewJudgmentMode.STARS) {
            R.string.review_sort_rating_ascending
        } else {
            R.string.review_sort_reactions_ascending
        }
    }
    return stringResource(resource)
}

@Composable
private fun ReviewProgressIndicator(
    ratedCount: Int,
    total: Int,
    namePosition: Int?,
    nameTotal: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        namePosition?.let {
            Text(
                text = stringResource(R.string.review_name_progress, it, nameTotal),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = stringResource(
                R.string.review_percent_complete,
                reviewedPercent(ratedCount, total)
            ),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    LinearProgressIndicator(
        progress = { reviewedFraction(ratedCount, total) },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun reviewCountSubtitle(shownCount: Int, totalCount: Int): String =
    stringResource(R.string.review_visible_count, shownCount, totalCount)

internal fun findReviewCandidates(candidates: List<Pair<Int, String>>, query: String): List<Pair<Int, String>> {
    val trimmed = query.trim()
    return if (trimmed.isEmpty()) emptyList()
    else candidates.filter { it.second.contains(trimmed, ignoreCase = true) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FlipReviewScreen(
    title: String,
    name: String?,
    details: String,
    meaning: NameMeaningMatch?,
    position: Int,
    total: Int,
    candidateCount: Int = total,
    ratedCount: Int = 0,
    revision: Int,
    rating: Float,
    judgmentMode: ReviewJudgmentMode,
    reaction: Reaction?,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    candidates: List<Pair<Int, String>>,
    filters: ReviewFilters,
    origins: List<String>,
    onSelectCandidate: (Int) -> Unit,
    onAddCandidate: (String) -> Boolean,
    onBack: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onFiltersChange: (ReviewFilters) -> Unit,
    onSpeak: (String) -> Unit,
    onSearchWiktionary: (String) -> Unit,
    onRatingChange: (Float) -> Unit,
    onReactionChange: (Reaction) -> Unit,
    onMenuAction: (ReviewMenuAction) -> Unit,
    viewMode: NameReviewMode = NameReviewMode.FLIP,
    onViewModeChange: (NameReviewMode) -> Unit = {},
    menuActions: List<ReviewMenuAction> = reviewMenuActions(NameReviewMode.FLIP),
    allowAddingCandidates: Boolean = true,
    onFinish: (() -> Unit)? = null,
    finishEnabled: Boolean = true,
    headerContent: (@Composable () -> Unit)? = null,
    genderIcon: ReviewGenderIcon? = null,
    navigationDirection: Int = 1,
    autoAdvanceOnRating: Boolean = true,
    onReactionSwipe: ((Reaction, Int) -> Unit)? = null,
    footerContent: (@Composable () -> Unit)? = null,
    cardKey: Any? = name,
    onSearchWikipedia: (String) -> Unit = {}
) {
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val detailsVisible = showDetails && details.isNotBlank()
    val detailsVisibilityState = remember {
        MutableTransitionState(detailsVisible)
    }
    detailsVisibilityState.targetState = detailsVisible
    val slideOffset = remember { Animatable(0f) }
    val slideDistance = with(LocalDensity.current) { 56.dp.toPx() }
    var displayedCardKey by remember { mutableStateOf(cardKey) }
    LaunchedEffect(cardKey) {
        if (displayedCardKey != cardKey) {
            displayedCardKey = cardKey
            slideOffset.snapTo(if (navigationDirection >= 0) slideDistance else -slideDistance)
            slideOffset.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
        }
    }
    ReviewSurface(
        title = title,
        subtitle = reviewCountSubtitle(total, candidateCount),
        onBack = onBack,
        menuActions = menuActions,
        onMenuAction = onMenuAction,
        viewMode = viewMode,
        onViewModeChange = onViewModeChange,
        filters = filters,
        judgmentMode = judgmentMode,
        ratedCount = ratedCount,
        progressTotal = candidateCount,
        namePosition = position,
        nameTotal = total,
        origins = origins,
        onFiltersChange = onFiltersChange,
        candidates = candidates,
        onSelectCandidate = onSelectCandidate,
        onAddCandidate = onAddCandidate,
        allowAddingCandidates = allowAddingCandidates,
        footerContent = footerContent ?: onFinish?.let { finish ->
            { ReviewFinishButton(finish, finishEnabled) }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
                headerContent?.invoke()
                val previousDescription = stringResource(R.string.review_previous_name)
                val nextDescription = stringResource(R.string.review_next_name)
                val reactionSwipeEnabled =
                    judgmentMode == ReviewJudgmentMode.REACTIONS && name != null
                val navigationThreshold = with(LocalDensity.current) { 64.dp.toPx() }
                ReviewSwipeContainer(
                    reactionMode = reactionSwipeEnabled,
                    onReaction = onReactionChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .offset { IntOffset(slideOffset.value.roundToInt(), 0) },
                    testTag = if (reactionSwipeEnabled) "flipReactionSwipe" else "flipNavigationCard",
                    swipeResetKey = cardKey,
                    animateCardSwipeOut = true,
                    autoAdvanceSwipe = autoAdvanceOnRating,
                    onReactionSwipe = onReactionSwipe,
                    navigationThreshold = navigationThreshold,
                    canNavigate = if (judgmentMode == ReviewJudgmentMode.STARS) { dragDistance ->
                        when {
                            name == null -> false
                            dragDistance <= -navigationThreshold -> canGoNext
                            dragDistance >= navigationThreshold -> canGoPrevious
                            else -> false
                        }
                    } else {
                        null
                    },
                    onNavigate = if (judgmentMode == ReviewJudgmentMode.STARS) { dragDistance ->
                        if (dragDistance < 0) onNext() else onPrevious()
                    } else {
                        null
                    }
                ) {
                    AppSurfaceCard(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (name == null) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.review_no_visible_names),
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("flipCardHeader"),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = name,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("flipCardName"),
                                        softWrap = true,
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("flipHeaderActions"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            modifier = Modifier.testTag("flipHeaderActionGroup"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (genderIcon != null) {
                                                Box(
                                                    modifier = Modifier.size(48.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    GenderIndicator(genderIcon, large = true)
                                                }
                                            }
                                            SpeakNameButton(
                                                name = name,
                                                onSpeak = onSpeak,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("flipSpeakButton")
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState())
                                        .testTag("flipMeaningOriginScroll"),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 40.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        meaning?.let { match ->
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("flipMeaningScroll")
                                            ) {
                                                MeaningText(match)
                                            }
                                        }
                                        if (meaning == null) {
                                            TextButton(
                                                onClick = { onSearchWikipedia(name) },
                                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                                            ) {
                                                Text(
                                                    stringResource(R.string.review_search_wikipedia),
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                            TextButton(
                                                onClick = { onSearchWiktionary(name) },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    stringResource(R.string.review_search_wiktionary),
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                        if (details.isNotBlank()) {
                                            ReviewOriginDetails(
                                                details = details,
                                                onToggle = { showDetails = !showDetails },
                                                visibilityState = detailsVisibilityState,
                                                testTagPrefix = "flip"
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("flipJudgmentFooter")
                            ) {
                                if (judgmentMode == ReviewJudgmentMode.STARS) {
                                    FlipRatingControl(
                                        rating = rating,
                                        revision = revision,
                                        enabled = name != null,
                                        name = name.orEmpty(),
                                        onRatingChange = onRatingChange
                                    )
                                } else {
                                    ReactionControl(
                                        name.orEmpty(),
                                        reaction,
                                        name != null,
                                        onReactionChange
                                    )
                                }
                            }
                        }
                        Box(Modifier.matchParentSize().testTag("flipNavigationArea")) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FlipSideNavigationButton(
                                    contentDescription = previousDescription,
                                    icon = R.drawable.ic_chevron_left,
                                    testTag = "flipPreviousSideButton",
                                    enabled = canGoPrevious,
                                    onClick = onPrevious
                                )
                                FlipSideNavigationButton(
                                    contentDescription = nextDescription,
                                    icon = R.drawable.ic_chevron_right,
                                    testTag = "flipNextSideButton",
                                    enabled = canGoNext,
                                    onClick = onNext
                                )
                            }
                        }
                    }
                    }
                }
            }
    }
}

@Composable
private fun ReviewOriginDetails(
    details: String,
    onToggle: () -> Unit,
    visibilityState: MutableTransitionState<Boolean>,
    testTagPrefix: String
) {
    TextButton(
        onClick = onToggle,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .heightIn(min = 48.dp)
            .testTag("${testTagPrefix}OriginDetailsToggle")
    ) {
        Text(stringResource(
            if (visibilityState.currentState || visibilityState.targetState) {
                R.string.review_details_hide
            } else {
                R.string.review_details_show
            }
        ))
    }
    AnimatedVisibility(
        visibleState = visibilityState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("${testTagPrefix}OriginDetails"),
        enter = slideInVertically(
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ) { height -> height / 3 } + fadeIn(
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ),
        exit = slideOutVertically(
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ) { height -> height / 3 } + fadeOut(
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Text(
                text = details.trimEnd(),
                modifier = Modifier.testTag("${testTagPrefix}OriginDetailsText"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FlipSideNavigationButton(
    contentDescription: String,
    icon: Int,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(52.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                alpha = if (enabled) 1f else 0.38f
            ),
            modifier = Modifier.testTag("${testTag}Icon")
        )
    }
}

@Composable
internal fun FlipRatingControl(
    rating: Float,
    revision: Int,
    enabled: Boolean,
    name: String = "",
    onRatingChange: (Float) -> Unit
) {
    var draft by remember(revision, rating) { mutableFloatStateOf(rating) }
    val currentOnRatingChange by rememberUpdatedState(onRatingChange)
    val description = stringResource(R.string.review_rating_accessibility, name)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(draft, 0f..7f, 13)
                if (!enabled) disabled()
                else setProgress { value ->
                    val next = (value.coerceIn(0f, 7f) * 2).roundToInt() / 2f
                    draft = next
                    currentOnRatingChange(next)
                    true
                }
            }
            .pointerInput(enabled, revision, rtl) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragging = false
                    var cancelled = down.isConsumed
                    var finished = false
                    while (!finished && !cancelled) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || change.isConsumed) {
                            cancelled = true
                        } else {
                            val position = change.position
                            val delta = position - down.position
                            if (!dragging && abs(delta.y) > viewConfiguration.touchSlop &&
                                abs(delta.y) > abs(delta.x)
                            ) {
                                cancelled = true
                            } else {
                                if (!dragging && abs(delta.x) > viewConfiguration.touchSlop) dragging = true
                                if (dragging) {
                                    change.consume()
                                    draft = ratingForPosition(position.x, size.width.toFloat(), rtl)
                                }
                                if (!change.pressed) {
                                    change.consume()
                                    draft = ratingForPosition(position.x, size.width.toFloat(), rtl)
                                    currentOnRatingChange(draft)
                                    finished = true
                                }
                            }
                        }
                    }
                    if (cancelled) draft = rating
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (star in 1..7) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                RatingStar((draft - (star - 1)).coerceIn(0f, 1f), enabled)
            }
        }
    }
}

internal fun ratingForPosition(x: Float, width: Float, rtl: Boolean): Float {
    if (width <= 0f) return 0f
    val fraction = (x / width).coerceIn(0f, 1f).let { if (rtl) 1f - it else it }
    return (fraction * 14).roundToInt() / 2f
}

@Composable
internal fun ReadOnlyRatingStars(
    rating: Float,
    name: String,
    modifier: Modifier = Modifier
) {
    val value = stringResource(R.string.review_rating_value, rating)
    val description = stringResource(R.string.top_name_rating_accessibility, name, value)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(rating, 0f..7f, 13)
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (star in 1..7) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                RatingStar((rating - (star - 1)).coerceIn(0f, 1f), enabled = true)
            }
        }
    }
}

@Composable
internal fun ReadOnlyReactionIcons(
    reaction: Reaction,
    name: String,
    modifier: Modifier = Modifier
) {
    val label = stringResource(reactionLabel(reaction))
    val description = stringResource(R.string.reaction_accessibility, label, name)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(reactionIcon(reaction)),
                contentDescription = null,
                modifier = Modifier.testTag("topNameReactionIcon-${reaction.name}"),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun RatingStar(fill: Float, enabled: Boolean) {
    val activeColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.onSurfaceVariant
    val alpha = if (enabled) 1f else 0.38f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = size.minDimension / 2f - 1.dp.toPx()
        val innerRadius = outerRadius * 0.4f
        val path = Path().apply {
            for (point in 0 until 10) {
                val angle = -PI / 2 + point * PI / 5
                val radius = if (point % 2 == 0) outerRadius else innerRadius
                val x = center.x + (cos(angle) * radius).toFloat()
                val y = center.y + (sin(angle) * radius).toFloat()
                if (point == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        val left = center.x - outerRadius
        val right = center.x + outerRadius
        clipRect(
            left = if (rtl) right - 2 * outerRadius * fill else left,
            right = if (rtl) right else left + 2 * outerRadius * fill
        ) {
            drawPath(path, activeColor, alpha = alpha)
        }
        drawPath(path, outlineColor, alpha = alpha, style = Stroke(width = 1.5.dp.toPx()))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListReviewScreen(
    title: String,
    filters: ReviewFilters,
    origins: List<String>,
    matchCount: Int,
    total: Int,
    ratedCount: Int = 0,
    sortRevision: Int,
    items: List<Int>,
    itemForId: (Int) -> ReviewListItem,
    judgmentMode: ReviewJudgmentMode,
    candidates: List<Pair<Int, String>>,
    scrollTarget: Pair<Int, Int>?,
    onSelectCandidate: (Int) -> Unit,
    onAddCandidate: (String) -> Boolean,
    onBack: () -> Unit,
    onFiltersChange: (ReviewFilters) -> Unit,
    onRatingChange: (Int, Float) -> Unit,
    onReactionChange: (Int, Reaction) -> Unit,
    onSpeak: (String) -> Unit,
    onMenuAction: (ReviewMenuAction) -> Unit,
    viewMode: NameReviewMode = NameReviewMode.SCROLL,
    onViewModeChange: (NameReviewMode) -> Unit = {},
    onActiveNameChange: (Int?) -> Unit = {},
    initialActiveId: Int? = null,
    onSearchWiktionary: (String) -> Unit = {},
    menuActions: List<ReviewMenuAction> = reviewMenuActions(NameReviewMode.SCROLL),
    allowAddingCandidates: Boolean = true,
    showViewModeSwitcher: Boolean = true,
    onFinish: (() -> Unit)? = null,
    finishEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    headerContent: (@Composable () -> Unit)? = null,
    onSearchWikipedia: (String) -> Unit = {}
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = items.indexOf(initialActiveId).coerceAtLeast(0)
    )
    val namePosition = if (items.isEmpty()) {
        null
    } else {
        listState.firstVisibleItemIndex.coerceIn(0, items.lastIndex) + 1
    }
    var detailId by remember { mutableStateOf<Int?>(null) }
    var searchDetailId by remember { mutableStateOf<Int?>(null) }
    detailId?.takeIf { it in items || it == searchDetailId }?.let { nameId ->
        val item = itemForId(nameId)
        ReviewDetailOverlay(
            item = item,
            judgmentMode = judgmentMode,
            onDismiss = {
                detailId = null
                searchDetailId = null
            },
            onSpeak = onSpeak,
            onRatingChange = { onRatingChange(item.id, it) },
            onReactionChange = { onReactionChange(item.id, it) },
            onSearchWiktionary = onSearchWiktionary,
            onSearchWikipedia = onSearchWikipedia
        )
    }
    ReviewSurface(
        title = title,
        subtitle = reviewCountSubtitle(items.size, total),
        onBack = onBack,
        menuActions = menuActions,
        onMenuAction = onMenuAction,
        viewMode = viewMode,
        onViewModeChange = onViewModeChange,
        filters = filters,
        judgmentMode = judgmentMode,
        ratedCount = ratedCount,
        progressTotal = total,
        namePosition = namePosition,
        nameTotal = items.size,
        origins = origins,
        onFiltersChange = onFiltersChange,
        candidates = candidates,
        onSelectCandidate = { id ->
            if (id in items) {
                searchDetailId = null
                onSelectCandidate(id)
            } else {
                detailId = id
                searchDetailId = id
            }
        },
        onAddCandidate = onAddCandidate,
        allowAddingCandidates = allowAddingCandidates,
        showViewModeSwitcher = showViewModeSwitcher,
        modifier = modifier,
        footerContent = onFinish?.let { finish ->
            { ReviewFinishButton(finish, finishEnabled) }
        }
    ) {
        val scope = rememberCoroutineScope()
        var handledSortRevision by remember { mutableIntStateOf(sortRevision) }
        LaunchedEffect(sortRevision) {
            if (handledSortRevision != sortRevision) {
                handledSortRevision = sortRevision
                listState.scrollToItem(0)
            }
        }
        LaunchedEffect(scrollTarget) {
            val targetId = scrollTarget?.first
            val index = if (targetId == null) -1 else items.indexOf(targetId)
            if (index >= 0) listState.scrollToItem(index)
        }
        LaunchedEffect(items, listState) {
            snapshotFlow { items.getOrNull(listState.firstVisibleItemIndex) }
                .collect(onActiveNameChange)
        }
        val goToTopDescription = stringResource(R.string.review_go_to_top)
        val navigationBarBottom = WindowInsets.navigationBars
            .asPaddingValues()
            .calculateBottomPadding()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp)
                .padding(top = 16.dp)
        ) {
            headerContent?.invoke()
            if (total == 0) {
                Text(
                    text = stringResource(R.string.review_no_visible_names),
                    modifier = Modifier.padding(vertical = 16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (filters.pattern.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.review_pattern_count, matchCount, items.size),
                    modifier = Modifier.padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (items.isEmpty() && total > 0) {
                Text(
                    text = stringResource(R.string.review_no_filter_results),
                    modifier = Modifier.padding(vertical = 16.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        bottom = navigationBarBottom + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(items = items, key = { _, id -> id }) { index, id ->
                        val item = itemForId(id)
                        ReviewSwipeContainer(
                            reactionMode = judgmentMode == ReviewJudgmentMode.REACTIONS,
                            onReaction = { onReactionChange(item.id, it) }
                        ) {
                            AppSurfaceCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { detailId = item.id }
                                    .testTag("reviewListItemCard-${item.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${index + 1}.",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = highlightedName(item.name, item.matchRanges),
                                                    modifier = Modifier
                                                        .weight(1f, fill = false),
                                                    style = MaterialTheme.typography.titleLarge,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                GenderIndicator(
                                                    item.genderIcon,
                                                    Modifier
                                                        .padding(start = 8.dp)
                                                        .offset(
                                                            y = if (item.genderIcon == ReviewGenderIcon.MALE) {
                                                                (-2).dp
                                                            } else {
                                                                0.dp
                                                            }
                                                        )
                                                )
                                            }
                                        }
                                        SpeakNameButton(name = item.name, onSpeak = onSpeak)
                                    }
                                    ReviewListMeaningText(item.meaning, item.id)
                                    if (judgmentMode == ReviewJudgmentMode.STARS) {
                                        FlipRatingControl(item.score, item.id, true, item.name) {
                                            onRatingChange(item.id, it)
                                        }
                                    } else {
                                        // 4dp more than the gap above to offset the name's descender space.
                                        Spacer(Modifier.height(14.dp))
                                        ReactionControl(item.name, item.reaction, true) {
                                            onReactionChange(item.id, it)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                    FloatingActionButton(
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(
                                end = 16.dp,
                                bottom = navigationBarBottom + 16.dp
                            )
                            .semantics { contentDescription = goToTopDescription }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_up),
                            contentDescription = null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewFinishButton(
    onFinish: () -> Unit,
    enabled: Boolean
) {
    Button(
        onClick = onFinish,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .heightIn(min = 50.dp)
    ) {
        Text(stringResource(R.string.shared_run_finish))
    }
}

@Composable
internal fun ReviewDetailOverlay(
    item: ReviewListItem,
    judgmentMode: ReviewJudgmentMode,
    onDismiss: () -> Unit,
    onSpeak: (String) -> Unit,
    onRatingChange: (Float) -> Unit,
    onReactionChange: (Reaction) -> Unit,
    onSearchWiktionary: (String) -> Unit = {},
    showJudgmentFooter: Boolean = true,
    onSearchWikipedia: (String) -> Unit = {}
) {
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val detailsVisibilityState = remember { MutableTransitionState(false) }
    detailsVisibilityState.targetState = showDetails && item.details.isNotBlank()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AppSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(16.dp)
                .testTag("reviewDetailOverlayCard")
        ) {
            Box(Modifier.fillMaxWidth().wrapContentHeight()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reviewDetailHeader"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = item.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reviewDetailName"),
                            softWrap = true,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reviewDetailHeaderActions"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.testTag("reviewDetailHeaderActionGroup"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (item.genderIcon != null) {
                                    Box(
                                        modifier = Modifier.size(48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        GenderIndicator(item.genderIcon, large = true)
                                    }
                                }
                                SpeakNameButton(
                                    name = item.name,
                                    onSpeak = onSpeak,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("reviewDetailSpeakButton")
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .testTag("reviewDetailContentScroll"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (item.meaning != null) {
                                MeaningText(item.meaning, Modifier.testTag("reviewDetailMeaning"))
                            } else {
                                TextButton(
                                    onClick = { onSearchWikipedia(item.name) },
                                    modifier = Modifier.testTag("reviewDetailWikipediaButton")
                                ) {
                                    Text(stringResource(R.string.review_search_wikipedia))
                                }
                                TextButton(
                                    onClick = { onSearchWiktionary(item.name) },
                                    modifier = Modifier.testTag("reviewDetailWiktionaryButton")
                                ) {
                                    Text(stringResource(R.string.review_search_wiktionary))
                                }
                            }
                            if (item.details.isNotBlank()) {
                                ReviewOriginDetails(
                                    details = item.details,
                                    onToggle = { showDetails = !showDetails },
                                    visibilityState = detailsVisibilityState,
                                    testTagPrefix = "reviewDetail"
                                )
                            }
                        }
                    }
                    if (showJudgmentFooter) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reviewDetailJudgmentFooter")
                        ) {
                            if (judgmentMode == ReviewJudgmentMode.STARS) {
                                FlipRatingControl(item.score, item.id, true, item.name) {
                                    onRatingChange(it)
                                    onDismiss()
                                }
                            } else {
                                ReactionControl(item.name, item.reaction, true) {
                                    onReactionChange(it)
                                    onDismiss()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GenderIndicator(
    gender: ReviewGenderIcon?,
    modifier: Modifier = Modifier,
    large: Boolean = false
) {
    if (gender == null) return
    val (symbol, description) = when (gender) {
        ReviewGenderIcon.MALE -> "♂" to stringResource(R.string.gender_male)
        ReviewGenderIcon.FEMALE -> "♀" to stringResource(R.string.gender_female)
        ReviewGenderIcon.UNISEX -> "⚥" to stringResource(R.string.gender_unisex)
    }
    Text(
        text = symbol,
        modifier = modifier
            .padding(bottom = if (large && gender == ReviewGenderIcon.MALE) 2.dp else 0.dp)
            .semantics { contentDescription = description },
        style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ReviewSwipeContainer(
    reactionMode: Boolean,
    onReaction: (Reaction) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "reactionSwipe",
    onNavigate: ((Float) -> Unit)? = null,
    navigationThreshold: Float = 0f,
    canNavigate: ((Float) -> Boolean)? = null,
    swipeResetKey: Any? = null,
    animateCardSwipeOut: Boolean = false,
    autoAdvanceSwipe: Boolean = false,
    onReactionSwipe: ((Reaction, Int) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (!reactionMode && onNavigate == null) {
        Box(modifier.fillMaxWidth().testTag(testTag)) { content() }
    } else {
        var width by remember { mutableIntStateOf(0) }
        var dragOffset by remember(swipeResetKey) { mutableFloatStateOf(0f) }
        var animationJob by remember(swipeResetKey) { mutableStateOf<Job?>(null) }
        var exitFeedback by remember(swipeResetKey) {
            mutableStateOf<ReviewSwipeAction?>(null)
        }
        val scope = rememberCoroutineScope()
        val action by remember(swipeResetKey) {
            derivedStateOf {
                exitFeedback ?: swipeReactionAction(dragOffset, width.toFloat())
            }
        }
        val dragDirection by remember(swipeResetKey) {
            derivedStateOf { dragOffset.compareTo(0f) }
        }
        val currentNavigate = rememberUpdatedState(onNavigate)
        val currentCanNavigate = rememberUpdatedState(canNavigate)
        val currentNavigationThreshold = rememberUpdatedState(navigationThreshold)
        val currentReaction = rememberUpdatedState(onReaction)
        val currentReactionSwipe = rememberUpdatedState(onReactionSwipe)
        val currentAutoAdvanceSwipe = rememberUpdatedState(autoAdvanceSwipe)
        fun animateSwipeOffset(target: Float, onFinished: () -> Unit = {}) {
            animationJob?.cancel()
            if (abs(dragOffset - target) < 0.5f) {
                dragOffset = target
                onFinished()
                return
            }
            animationJob = scope.launch {
                animate(
                    initialValue = dragOffset,
                    targetValue = target,
                    animationSpec = tween(180, easing = FastOutSlowInEasing)
                ) { value, _ ->
                    dragOffset = value
                }
                dragOffset = target
                onFinished()
            }
        }
        fun settleSwipeOffset() {
            if (animateCardSwipeOut) {
                animateSwipeOffset(0f)
            } else {
                animationJob?.cancel()
                dragOffset = 0f
            }
        }
        Box(
            modifier.fillMaxWidth().testTag(testTag)
                .onSizeChanged { width = it.width }
                .pointerInput(reactionMode, swipeResetKey) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            animationJob?.cancel()
                            exitFeedback = null
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragOffset = (dragOffset + amount)
                                .coerceIn(-size.width.toFloat(), size.width.toFloat())
                        },
                        onDragEnd = {
                            if (!reactionMode) {
                                val distance = dragOffset
                                val canNavigateNow =
                                    abs(distance) >= currentNavigationThreshold.value &&
                                        (currentCanNavigate.value?.invoke(distance) != false)
                                if (canNavigateNow) {
                                    val direction = distance.compareTo(0f)
                                    animateSwipeOffset(direction * width.toFloat()) {
                                        currentNavigate.value?.invoke(distance)
                                    }
                                } else {
                                    settleSwipeOffset()
                                }
                                return@detectHorizontalDragGestures
                            }

                            val distance = dragOffset
                            val direction = distance.compareTo(0f)
                            when (swipeReactionAction(distance, width.toFloat())) {
                                ReviewSwipeAction.LOVE, ReviewSwipeAction.PASS -> {
                                    val reaction = if (distance > 0) Reaction.LOVE else Reaction.PASS
                                    val swipeHandler = currentReactionSwipe.value
                                    if (
                                        animateCardSwipeOut &&
                                        currentAutoAdvanceSwipe.value &&
                                        swipeHandler != null
                                    ) {
                                        exitFeedback = if (reaction == Reaction.LOVE) {
                                            ReviewSwipeAction.LOVE
                                        } else {
                                            ReviewSwipeAction.PASS
                                        }
                                        animateSwipeOffset(direction * width.toFloat()) {
                                            swipeHandler(reaction, direction)
                                        }
                                    } else {
                                        currentReaction.value(reaction)
                                        settleSwipeOffset()
                                    }
                                }
                                null -> settleSwipeOffset()
                            }
                        },
                        onDragCancel = { settleSwipeOffset() }
                    )
                }
        ) {
            if (reactionMode && action != null) {
                Box(
                    Modifier.matchParentSize()
                        .background(
                            MaterialTheme.colorScheme.secondaryContainer,
                            RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (dragDirection > 0) {
                        AbsoluteAlignment.CenterLeft
                    } else {
                        AbsoluteAlignment.CenterRight
                    }
                ) {
                    val reaction = if (action == ReviewSwipeAction.LOVE) {
                        Reaction.LOVE
                    } else {
                        Reaction.PASS
                    }
                    Icon(
                        painterResource(
                            if (reaction == Reaction.LOVE) {
                                R.drawable.ic_review_love
                            } else {
                                R.drawable.ic_review_pass
                            }
                        ),
                        contentDescription = stringResource(reactionLabel(reaction)),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Box(
                Modifier.fillMaxSize().graphicsLayer { translationX = dragOffset }
            ) {
                content()
            }
        }
    }
}

internal enum class ReviewSwipeAction { LOVE, PASS }

internal fun swipeReactionAction(offset: Float, width: Float): ReviewSwipeAction? {
    if (width <= 0f) return null
    val distance = abs(offset) / width
    return when {
        distance >= 0.25f -> if (offset > 0) ReviewSwipeAction.LOVE else ReviewSwipeAction.PASS
        else -> null
    }
}

@Composable
internal fun ReactionControl(
    name: String,
    reaction: Reaction?,
    enabled: Boolean,
    onChange: (Reaction) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Reaction.LOVE, Reaction.MAYBE, Reaction.PASS).forEach { value ->
            val label = stringResource(reactionLabel(value))
            val description = stringResource(R.string.reaction_accessibility, label, name)
            FilterChip(
                selected = reaction == value,
                onClick = { onChange(value) },
                enabled = enabled,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                    contentDescription = description
                },
                label = {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Icon(painterResource(reactionIcon(value)), contentDescription = null)
                    }
                }
            )
        }
    }
}

internal fun reactionLabel(reaction: Reaction): Int = when (reaction) {
    Reaction.LOVE -> R.string.reaction_love
    Reaction.MAYBE -> R.string.reaction_maybe
    Reaction.PASS -> R.string.reaction_pass
}

internal fun reactionIcon(reaction: Reaction): Int = when (reaction) {
    Reaction.LOVE -> R.drawable.ic_review_love
    Reaction.MAYBE -> R.drawable.ic_review_maybe
    Reaction.PASS -> R.drawable.ic_review_pass
}

@Composable
internal fun reactionCutoffLabel(cutoff: Float): String {
    val reaction = ratingReaction(cutoff)
    return when {
        cutoff == 0f -> stringResource(R.string.settings_hide_below_reactions_all)
        reaction != null -> stringResource(reactionLabel(reaction))
        else -> stringResource(R.string.settings_hide_below_reactions_custom, cutoff)
    }
}

@Composable
internal fun SpeakNameButton(
    name: String,
    onSpeak: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val description = stringResource(R.string.speak_name_accessibility, name)
    IconButton(
        onClick = { onSpeak(name) },
        modifier = modifier.semantics { contentDescription = description }
    ) {
        Icon(painterResource(R.drawable.ic_review_speak), contentDescription = null)
    }
}

@Composable
internal fun ReviewListMeaningText(match: NameMeaningMatch?, nameId: Int) {
    val text = match?.let { meaningText(it) }.orEmpty()
    Text(
        text = text,
        // No top padding: the 48dp speak button already leaves about 10dp below the name.
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reviewListMeaning-$nameId"),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        minLines = 1,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun MeaningText(match: NameMeaningMatch, modifier: Modifier = Modifier) {
    Text(
        text = meaningText(match),
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun meaningText(match: NameMeaningMatch): String = if (match.matchType == NameMeaningMatchType.VARIANT) {
    stringResource(R.string.review_name_meaning_variant, match.sourceName.replaceFirstChar { it.titlecase() }, match.meaning)
} else {
    match.meaning
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewFilterSheet(
    filters: ReviewFilters,
    origins: List<String>,
    judgmentMode: ReviewJudgmentMode,
    onChange: (ReviewFilters) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.review_filters), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.review_filter_scope), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.review_filter_gender), style = MaterialTheme.typography.titleMedium)
            GenderSegmentedButtonRow(
                selection = filters.gender,
                onSelectionChange = { gender ->
                    onChange(filters.copy(
                        gender = gender,
                        includeNeutral = filters.includeNeutral &&
                            gender != BabyNameProject.GenderSelection.ALL &&
                            gender != BabyNameProject.GenderSelection.NEUTRAL
                    ))
                }
            )
            if (filters.gender == BabyNameProject.GenderSelection.MALE ||
                filters.gender == BabyNameProject.GenderSelection.FEMALE
            ) {
                Row(
                    Modifier.fillMaxWidth().toggleable(
                        value = filters.includeNeutral,
                        role = Role.Checkbox,
                        onValueChange = { onChange(filters.copy(includeNeutral = it)) }
                    ).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = filters.includeNeutral, onCheckedChange = null)
                    Text(stringResource(R.string.include_neutral_names), modifier = Modifier.padding(start = 8.dp))
                }
            }
            Text(stringResource(R.string.review_filter_origin), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.origins_logic_description), style = MaterialTheme.typography.bodySmall)
            Text(
                stringResource(R.string.review_origin_count, filters.origins.size),
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BabyNameProject.OriginsLogic.entries.forEach { logic ->
                    FilterChip(
                        selected = filters.originsLogic == logic,
                        onClick = { onChange(filters.copy(originsLogic = logic)) },
                        label = {
                            Text(stringResource(if (logic == BabyNameProject.OriginsLogic.OR) {
                                R.string.review_origin_any
                            } else {
                                R.string.review_origin_all
                            }))
                        }
                    )
                }
            }
            OriginTreePicker(
                origins = origins,
                selectedOrigins = filters.origins,
                onSelectedOriginsChange = { onChange(filters.copy(origins = it)) },
                maxHeight = 240.dp
            )
            val selectedRatingLevels = filters.ratingLevelsForMode(judgmentMode)
            val selectedRatingCount = selectedRatingLevels.size + if (filters.includeUnrated) 1 else 0
            val ratingMenuLabel = if (selectedRatingCount == 0) {
                stringResource(R.string.review_filter_ratings_all)
            } else {
                stringResource(R.string.review_filter_ratings_selected, selectedRatingCount)
            }
            var ratingMenuExpanded by rememberSaveable { mutableStateOf(false) }
            Text(
                stringResource(
                    if (judgmentMode == ReviewJudgmentMode.STARS) {
                        R.string.review_filter_rating_title
                    } else {
                        R.string.review_filter_reaction_title
                    }
                ),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(
                    if (judgmentMode == ReviewJudgmentMode.STARS) {
                        R.string.review_filter_rating_summary
                    } else {
                        R.string.review_filter_reaction_summary
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (judgmentMode == ReviewJudgmentMode.STARS) {
                Box {
                    OutlinedButton(
                        onClick = { ratingMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            ratingMenuLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(
                        expanded = ratingMenuExpanded,
                        onDismissRequest = { ratingMenuExpanded = false }
                    ) {
                        (0..7).forEach { step ->
                            val rating = step.toFloat()
                            DropdownMenuItem(
                                text = {
                                    Text(stringResource(R.string.rating_filter_value, rating))
                                },
                                leadingIcon = {
                                    Checkbox(
                                        checked = rating in selectedRatingLevels,
                                        onCheckedChange = null
                                    )
                                },
                                onClick = {
                                    onChange(filters.copy(
                                        ratingLevels = if (rating in selectedRatingLevels) {
                                            selectedRatingLevels - rating
                                        } else {
                                            selectedRatingLevels + rating
                                        }
                                    ))
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.review_filter_unrated)) },
                            leadingIcon = {
                                Checkbox(checked = filters.includeUnrated, onCheckedChange = null)
                            },
                            onClick = {
                                onChange(filters.copy(includeUnrated = !filters.includeUnrated))
                            }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Reaction.LOVE to R.string.reaction_love,
                        Reaction.MAYBE to R.string.reaction_maybe,
                        Reaction.PASS to R.string.reaction_pass
                    ).forEach { (reaction, label) ->
                        val rating = reaction.toRating()
                        FilterChip(
                            selected = rating in selectedRatingLevels,
                            onClick = {
                                onChange(filters.copy(
                                    ratingLevels = if (rating in selectedRatingLevels) {
                                        selectedRatingLevels - rating
                                    } else {
                                        selectedRatingLevels + rating
                                    }
                                ))
                            },
                            label = { Text(stringResource(label)) }
                        )
                    }
                    FilterChip(
                        selected = filters.includeUnrated,
                        onClick = { onChange(filters.copy(includeUnrated = !filters.includeUnrated)) },
                        label = { Text(stringResource(R.string.review_filter_unrated)) }
                    )
                }
            }
            Text(
                stringResource(R.string.review_filter_hide_below_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.review_filter_hide_below_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val cutoffLabel = if (filters.hideBelowRating == 0f) {
                stringResource(R.string.review_filter_hide_below_off)
            } else if (judgmentMode == ReviewJudgmentMode.STARS) {
                stringResource(R.string.rating_filter_value, filters.hideBelowRating)
            } else {
                reactionCutoffLabel(filters.hideBelowRating)
            }
            val cutoffButtonLabel = stringResource(
                R.string.review_filter_hide_below_current,
                cutoffLabel
            )
            var cutoffMenuExpanded by rememberSaveable { mutableStateOf(false) }
            Box {
                OutlinedButton(
                    onClick = { cutoffMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth().testTag("reviewHideBelowCutoffButton")
                ) {
                    Text(
                        cutoffButtonLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DropdownMenu(
                    expanded = cutoffMenuExpanded,
                    onDismissRequest = { cutoffMenuExpanded = false }
                ) {
                    hideBelowRatingOptions(judgmentMode).forEach { cutoff ->
                        val optionLabel = if (cutoff == 0f) {
                            stringResource(R.string.review_filter_hide_below_off)
                        } else if (judgmentMode == ReviewJudgmentMode.STARS) {
                            stringResource(R.string.rating_filter_value, cutoff)
                        } else {
                            reactionCutoffLabel(cutoff)
                        }
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(
                                        selected = filters.hideBelowRating == cutoff,
                                        onClick = null
                                    )
                                    Text(optionLabel, modifier = Modifier.padding(start = 16.dp))
                                }
                            },
                            modifier = Modifier.testTag("reviewHideBelowCutoffOption-$cutoff"),
                            onClick = {
                                onChange(filters.copy(hideBelowRating = cutoff))
                                cutoffMenuExpanded = false
                            }
                        )
                    }
                }
            }
            TextButton(onClick = {
                onChange(filters.copy(
                    gender = BabyNameProject.GenderSelection.ALL,
                    includeNeutral = false,
                    origins = emptySet(),
                    originsLogic = BabyNameProject.OriginsLogic.OR,
                    ratingLevels = emptySet(),
                    includeUnrated = false,
                    hideBelowRating = 0f
                ))
            }) {
                Text(stringResource(R.string.review_clear_filters))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewSearchBar(
    pattern: String,
    candidates: List<Pair<Int, String>>,
    onPatternChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onAddCandidate: (String) -> Boolean,
    allowAddingCandidates: Boolean
) {
    val trimmed = pattern.trim()
    val matches = remember(candidates, trimmed) {
        findReviewCandidates(candidates, trimmed)
    }
    val exactMatch = matches.any { it.second.equals(trimmed, ignoreCase = true) }
    val clearSearchDescription = stringResource(R.string.review_search_clear)

    Dialog(onDismissRequest = onDismiss) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        Surface(
            modifier = Modifier.fillMaxWidth().imePadding().testTag("reviewSearchContainer"),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.heightIn(min = 280.dp, max = 500.dp)) {
                SearchBarDefaults.InputField(
                    query = pattern,
                    onQueryChange = onPatternChange,
                    onSearch = { onDismiss() },
                    expanded = true,
                    onExpandedChange = { if (!it) onDismiss() },
                    placeholder = { Text(stringResource(R.string.review_search_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("reviewSearchInput"),
                    leadingIcon = {
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("reviewSearchClose")) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.navigate_back)
                            )
                        }
                    },
                    trailingIcon = {
                        if (pattern.isNotEmpty()) {
                            IconButton(
                                onClick = { onPatternChange("") },
                                modifier = Modifier.semantics {
                                    contentDescription = clearSearchDescription
                                }
                            ) {
                                Text("×", fontSize = 22.sp)
                            }
                        }
                    }
                )
                Text(
                    text = stringResource(R.string.review_pattern_help),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (trimmed.isNotEmpty()) {
                    if (matches.isEmpty()) {
                        Text(
                            stringResource(R.string.review_search_no_matches),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                            items(matches, key = { it.first }) { candidate ->
                                androidx.compose.material3.ListItem(
                                    headlineContent = { Text(candidate.second) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("reviewSearchCandidate-${candidate.first}")
                                        .clickable {
                                            onSelectCandidate(candidate.first)
                                            onDismiss()
                                        }
                                )
                            }
                        }
                    }
                    if (allowAddingCandidates && BabyNameDatabase.isValidCustomName(trimmed) && !exactMatch) {
                        TextButton(
                            onClick = {
                                if (onAddCandidate(trimmed)) onDismiss()
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(stringResource(R.string.review_add_name))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppliedReviewFilterChips(
    filters: ReviewFilters,
    judgmentMode: ReviewJudgmentMode,
    onFiltersChange: (ReviewFilters) -> Unit,
    onOpenSearch: () -> Unit
) {
    val selectedRatings = filters.ratingLevelsForMode(judgmentMode)
    val selectedRatingCount = selectedRatings.size + if (filters.includeUnrated) 1 else 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (filters.gender != BabyNameProject.GenderSelection.ALL) {
            val genderLabel = stringResource(when (filters.gender) {
                BabyNameProject.GenderSelection.MALE -> R.string.gender_male
                BabyNameProject.GenderSelection.FEMALE -> R.string.gender_female
                BabyNameProject.GenderSelection.NEUTRAL -> R.string.gender_neutral
                BabyNameProject.GenderSelection.ALL -> R.string.gender_all
            })
            FilterChip(
                selected = true,
                onClick = {
                    onFiltersChange(filters.copy(
                        gender = BabyNameProject.GenderSelection.ALL,
                        includeNeutral = false
                    ))
                },
                label = { Text(genderLabel) }
            )
        }
        if (filters.includeNeutral) {
            FilterChip(
                selected = true,
                onClick = { onFiltersChange(filters.copy(includeNeutral = false)) },
                label = { Text(stringResource(R.string.include_neutral_names)) }
            )
        }
        if (filters.origins.isNotEmpty()) {
            FilterChip(
                selected = true,
                onClick = {
                    onFiltersChange(filters.copy(
                        origins = emptySet(),
                        originsLogic = BabyNameProject.OriginsLogic.OR
                    ))
                },
                label = {
                    Text(stringResource(
                        R.string.review_filter_origins_active,
                        filters.origins.size,
                        stringResource(
                            if (filters.originsLogic == BabyNameProject.OriginsLogic.OR) {
                                R.string.review_origin_any
                            } else {
                                R.string.review_origin_all
                            }
                        )
                    ))
                }
            )
        }
        if (judgmentMode == ReviewJudgmentMode.REACTIONS) {
            listOf(
                Reaction.LOVE to R.string.reaction_love,
                Reaction.MAYBE to R.string.reaction_maybe,
                Reaction.PASS to R.string.reaction_pass
            ).forEach { (reaction, label) ->
                val rating = reaction.toRating()
                if (rating in selectedRatings) {
                    FilterChip(
                        selected = true,
                        onClick = {
                            onFiltersChange(filters.copy(ratingLevels = selectedRatings - rating))
                        },
                        label = { Text(stringResource(label)) },
                        modifier = Modifier.testTag("reviewAppliedReactionFilter-${reaction.name}")
                    )
                }
            }
            if (filters.includeUnrated) {
                FilterChip(
                    selected = true,
                    onClick = { onFiltersChange(filters.copy(includeUnrated = false)) },
                    label = { Text(stringResource(R.string.review_filter_unrated)) },
                    modifier = Modifier.testTag("reviewAppliedUnratedFilter")
                )
            }
        } else if (selectedRatingCount > 0) {
            FilterChip(
                selected = true,
                onClick = {
                    onFiltersChange(filters.copy(ratingLevels = emptySet(), includeUnrated = false))
                },
                label = {
                    Text(stringResource(R.string.review_filter_ratings_active, selectedRatingCount))
                }
            )
        }
        if (filters.hideBelowRating > 0f) {
            val cutoffLabel = if (judgmentMode == ReviewJudgmentMode.STARS) {
                stringResource(R.string.rating_filter_value, filters.hideBelowRating)
            } else {
                reactionCutoffLabel(filters.hideBelowRating)
            }
            FilterChip(
                selected = true,
                onClick = { onFiltersChange(filters.copy(hideBelowRating = 0f)) },
                label = {
                    Text(stringResource(R.string.review_filter_hide_below_current, cutoffLabel))
                }
            )
        }
        if (filters.pattern.isNotBlank()) {
            FilterChip(
                selected = true,
                onClick = onOpenSearch,
                label = {
                    Text(stringResource(R.string.review_search_pattern_active, filters.pattern))
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewSurface(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    menuActions: List<ReviewMenuAction>,
    onMenuAction: (ReviewMenuAction) -> Unit,
    viewMode: NameReviewMode,
    onViewModeChange: (NameReviewMode) -> Unit,
    filters: ReviewFilters,
    judgmentMode: ReviewJudgmentMode,
    ratedCount: Int,
    progressTotal: Int,
    namePosition: Int?,
    nameTotal: Int,
    origins: List<String>,
    onFiltersChange: (ReviewFilters) -> Unit,
    candidates: List<Pair<Int, String>>,
    onSelectCandidate: (Int) -> Unit,
    onAddCandidate: (String) -> Boolean,
    allowAddingCandidates: Boolean = true,
    showViewModeSwitcher: Boolean = true,
    modifier: Modifier = Modifier,
    footerContent: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val menuDescription = stringResource(R.string.review_more_actions)
    if (showFilters) {
        ReviewFilterSheet(
            filters = filters,
            origins = origins,
            judgmentMode = judgmentMode,
            onChange = onFiltersChange,
            onDismiss = { showFilters = false }
        )
    }
    if (searchExpanded) {
        ReviewSearchBar(
            pattern = filters.pattern,
            candidates = candidates,
            onPatternChange = { onFiltersChange(filters.copy(pattern = it)) },
            onDismiss = { searchExpanded = false },
            onSelectCandidate = onSelectCandidate,
            onAddCandidate = onAddCandidate,
            allowAddingCandidates = allowAddingCandidates
        )
    }
    val contentWindowInsets = if (viewMode == NameReviewMode.SCROLL) {
        ScaffoldDefaults.contentWindowInsets.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        )
    } else {
        ScaffoldDefaults.contentWindowInsets
    }
    Scaffold(
        modifier = modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = contentWindowInsets,
        topBar = {
            // The default bar height cannot fit a two-line title above the subtitle.
            val titleBlockHeight = with(LocalDensity.current) {
                val typography = MaterialTheme.typography
                (typography.titleLarge.lineHeight.toDp() * 2) +
                    typography.bodySmall.lineHeight.toDp()
            }
            TopAppBar(
                expandedHeight = maxOf(TopAppBarDefaults.TopAppBarExpandedHeight, titleBlockHeight + 8.dp),
                title = {
                    Column {
                        AppBarTitle(title, maxLines = 2)
                        subtitle?.let {
                            Text(
                                it,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = { BackButton(onClick = onBack) },
                actions = {
                    IconButton(
                        onClick = { searchExpanded = true },
                        modifier = Modifier.testTag("reviewSearchAction")
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_review_search),
                            contentDescription = stringResource(R.string.review_search_action)
                        )
                    }
                    if (menuActions.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.semantics {
                                    contentDescription = menuDescription
                                }
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                menuActions.forEach { action ->
                                    if (action == ReviewMenuAction.SHUFFLE ||
                                        action == ReviewMenuAction.SETTINGS
                                    ) {
                                        HorizontalDivider()
                                    }
                                    DropdownMenuItem(
                                        text = { Text(reviewActionLabel(action)) },
                                        onClick = {
                                            menuExpanded = false
                                            onMenuAction(action)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (showViewModeSwitcher) {
                val reviewModes = listOf(NameReviewMode.SCROLL, NameReviewMode.FLIP)
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                ) {
                    reviewModes.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = viewMode == mode,
                            onClick = { onViewModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = reviewModes.size
                            ),
                            label = {
                                Text(stringResource(
                                    if (mode == NameReviewMode.SCROLL) {
                                        R.string.review_view_list
                                    } else {
                                        R.string.review_view_flip
                                    }
                                ))
                            }
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reviewControlPanel")
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showFilters = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(
                            if (filters.hasFilterChanges(judgmentMode)) {
                                R.string.review_filters_active
                            } else {
                                R.string.review_filters
                            }
                        ), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    ReviewSortButton(
                        sort = filters.sort,
                        judgmentMode = judgmentMode,
                        onSortChange = { onFiltersChange(filters.copy(sort = it)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (filters.hasFilterChanges(judgmentMode)) {
                    Spacer(Modifier.height(8.dp))
                    AppliedReviewFilterChips(
                        filters = filters,
                        judgmentMode = judgmentMode,
                        onFiltersChange = onFiltersChange,
                        onOpenSearch = { searchExpanded = true }
                    )
                }
                Spacer(Modifier.height(16.dp))
                ReviewProgressIndicator(
                    ratedCount = ratedCount,
                    total = progressTotal,
                    namePosition = namePosition,
                    nameTotal = nameTotal
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                content()
            }
            footerContent?.let { footer ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (viewMode == NameReviewMode.SCROLL) {
                                Modifier.navigationBarsPadding()
                            } else {
                                Modifier
                            }
                        )
                ) {
                    footer()
                }
            }
        }
    }
}

@Composable
private fun reviewActionLabel(action: ReviewMenuAction): String = when (action) {
    ReviewMenuAction.SHUFFLE -> stringResource(R.string.menu_shuffle)
    ReviewMenuAction.JUMP_START -> stringResource(R.string.menu_jump_start)
    ReviewMenuAction.JUMP_END -> stringResource(R.string.menu_jump_end)
    ReviewMenuAction.EDIT_FILTERS -> stringResource(R.string.saved_runs_edit_filters)
    ReviewMenuAction.SETTINGS -> stringResource(R.string.menu_settings)
    ReviewMenuAction.TOP_NAMES -> stringResource(R.string.saved_runs_top_names)
}

@Composable
internal fun highlightedName(
    value: String,
    matches: List<ReviewMatch>
): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    var cursor = 0
    for (match in matches) {
        val start = match.begin.coerceIn(cursor, value.length)
        val end = (match.begin + match.length).coerceIn(start, value.length)
        append(value.substring(cursor, start))
        pushStyle(
            SpanStyle(
                background = MaterialTheme.colorScheme.primaryContainer,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        )
        append(value.substring(start, end))
        pop()
        cursor = end
    }
    append(value.substring(cursor))
}
