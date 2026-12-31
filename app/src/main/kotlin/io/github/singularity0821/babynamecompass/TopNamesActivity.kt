/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme

class TopNamesActivity : AppCompatActivity() {
    private lateinit var project: BabyNameProject
    private var speechPreview: NameSpeechPreview? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        supportActionBar?.hide()

        val index = intent.getIntExtra(MainActivity.PROJECT_EXTRA, -1)
        if (index !in MainActivity.projects.indices) {
            finish()
            return
        }
        project = MainActivity.projects[index]

        setContent {
            BabyNameTheme {
                val mode = MainActivity.settings.judgmentMode
                val names = project.getTop10(mode).mapIndexed { index, id ->
                    val babyName = MainActivity.database.getName(id)
                    val score = project.scores[id] ?: 0f
                    TopNameRow(
                        rank = index + 1,
                        item = ReviewListItem(
                            id = id,
                            name = babyName.name,
                            details = project.getLongOriginsString(applicationContext, babyName),
                            score = score,
                            matchRanges = emptyList(),
                            reaction = nearestRatingReaction(score),
                            meaning = NameMeaningDatabase.shared?.find(babyName.name),
                            genderIcon = reviewGenderIcon(babyName)
                        )
                    )
                }
                TopNamesScreen(
                    title = project.getDisplayTitle(this),
                    names = names,
                    judgmentMode = mode,
                    onBack = { finish() },
                    onCopy = { copyTopNames(names) },
                    onSpeak = { speak(it) },
                    onSearchWiktionary = { searchWiktionary(it) },
                    onSearchWikipedia = { searchWikipedia(it) }
                )
            }
        }
    }

    override fun onStop() {
        speechPreview?.close()
        speechPreview = null
        super.onStop()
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

    private fun copyTopNames(names: List<TopNameRow>) {
        val emptyMessage = getString(
            if (MainActivity.settings.judgmentMode == ReviewJudgmentMode.STARS) R.string.no_name_rated
            else R.string.no_reactions_shortlist
        )
        val text = formatTopNames(names, emptyMessage) { getString(reactionLabel(it)) }
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("baby top10", text))
        Toast.makeText(this, R.string.text_copied, Toast.LENGTH_LONG).show()
    }

    companion object {
        fun createIntent(context: Context, project: BabyNameProject): Intent =
            Intent(context, TopNamesActivity::class.java).putExtra(
                MainActivity.PROJECT_EXTRA,
                MainActivity.projects.indexOf(project)
            )
    }
}
