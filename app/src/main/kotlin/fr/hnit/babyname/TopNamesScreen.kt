/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal data class TopNameRow(
    val rank: Int,
    val item: ReviewListItem
)

internal fun formatTopNames(
    names: List<TopNameRow>,
    emptyMessage: String,
    reactionText: (Reaction) -> String = { it.name }
): String {
    if (names.isEmpty()) return emptyMessage
    return buildString {
        names.forEach {
            append("${it.item.name}: ${it.item.reaction?.let(reactionText) ?: it.item.score}\n")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopNamesScreen(
    title: String,
    names: List<TopNameRow>,
    judgmentMode: ReviewJudgmentMode = ReviewJudgmentMode.STARS,
    onBack: () -> Unit,
    onCopy: () -> Unit,
    onSpeak: (String) -> Unit,
    onSearchWiktionary: (String) -> Unit
) {
    val backDescription = stringResource(R.string.navigate_back)
    var selectedItem by remember { mutableStateOf<ReviewListItem?>(null) }
    selectedItem?.let { item ->
        ReviewDetailOverlay(
            item = item,
            judgmentMode = judgmentMode,
            onDismiss = { selectedItem = null },
            onSpeak = onSpeak,
            onRatingChange = {},
            onReactionChange = {},
            onSearchWiktionary = onSearchWiktionary,
            showJudgmentFooter = false
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.top_title))
                        Text(
                            title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics {
                            contentDescription = backDescription
                        }
                    ) {
                        Text("‹", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            if (names.isEmpty()) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(
                        if (judgmentMode == ReviewJudgmentMode.STARS) R.string.no_name_rated
                        else R.string.no_reactions_shortlist
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(names, key = { _, row -> row.item.id }) { _, row ->
                        val item = row.item
                        AppSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedItem = item }
                                .testTag("topNameRow-${item.id}")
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
                                        text = "${row.rank}.",
                                        modifier = Modifier.padding(end = 8.dp),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.name,
                                            modifier = Modifier.weight(1f, fill = false),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        GenderIndicator(
                                            item.genderIcon,
                                            Modifier.padding(start = 8.dp)
                                        )
                                    }
                                    SpeakNameButton(
                                        name = item.name,
                                        onSpeak = onSpeak,
                                        modifier = Modifier.testTag("topNameSpeak-${item.id}")
                                    )
                                }
                                ReviewListMeaningText(item.meaning, item.id)
                                val ratingTag = Modifier.testTag("topNameRating-${item.id}")
                                if (judgmentMode == ReviewJudgmentMode.STARS) {
                                    ReadOnlyRatingStars(item.score, item.name, ratingTag)
                                } else {
                                    item.reaction?.let { reaction ->
                                        ReadOnlyReactionIcons(reaction, item.name, ratingTag)
                                    } ?: ReadOnlyRatingStars(item.score, item.name, ratingTag)
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = onCopy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(13.dp)
                ) {
                    Text(stringResource(R.string.copy))
                }
            }
        }
    }
}
