/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import io.github.singularity0821.babynamecompass.ui.theme.BabyNameTheme

class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        supportActionBar?.hide()
        setContent {
            BabyNameTheme { AboutScreen(onBack = { finish() }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { AppBarTitle(stringResource(R.string.menu_about)) },
                navigationIcon = { BackButton(onClick = onBack) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AppSurfaceCard(Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.size(88.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(colorResource(R.color.launcher_icon_background))
                            .padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = stringResource(R.string.about_app_icon_description),
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                scaleX = 1.25f
                                scaleY = 1.25f
                            },
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text(
                        stringResource(R.string.about_app_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            stringResource(R.string.about_app_version, BuildConfig.VERSION_NAME),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        stringResource(R.string.about_app_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            AboutTextSection(
                title = stringResource(R.string.about_project_section_title),
                text = stringResource(R.string.about_app)
            )
            AboutTextSection(
                title = stringResource(R.string.about_sources_section_title),
                text = stringResource(R.string.name_meaning_sources)
            )
            AppSurfaceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        stringResource(R.string.about_notes_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(stringResource(R.string.about_compound_names), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.about_genders_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium
                    )
                    val genders = listOf(
                        R.string.gender_male to R.string.gender_male_description,
                        R.string.gender_female to R.string.gender_female_description,
                        R.string.gender_mostly_male to R.string.gender_mostly_male_description,
                        R.string.gender_mostly_female to R.string.gender_mostly_female_description,
                        R.string.gender_somewhat_male to R.string.gender_somewhat_male_description,
                        R.string.gender_somewhat_female to R.string.gender_somewhat_female_description,
                        R.string.gender_unisex to R.string.gender_unisex_description
                    )
                    genders.forEach { (label, description) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(description),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutTextSection(title: String, text: String) {
    AppSurfaceCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            text.split("\n\n").forEach { paragraph ->
                LinkedAboutText(paragraph)
            }
        }
    }
}

@Composable
private fun LinkedAboutText(text: String) {
    val linkColor = MaterialTheme.colorScheme.primary
    val uriHandler = LocalUriHandler.current
    val linkedText = remember(text, linkColor, uriHandler) {
        buildAnnotatedString {
            var cursor = 0
            for (match in WebUrlPattern.findAll(text)) {
                val url = match.value.trimEnd { it in ".,;:!?)]}" }
                if (url.isEmpty()) continue
                val urlStart = match.range.first
                val matchEnd = match.range.last + 1
                append(text.substring(cursor, urlStart))
                withLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(style = SpanStyle(color = linkColor)),
                        linkInteractionListener = { uriHandler.openUri(url) }
                    )
                ) {
                    append(url)
                }
                append(text.substring(urlStart + url.length, matchEnd))
                cursor = matchEnd
            }
            append(text.substring(cursor))
        }
    }
    Text(
        text = linkedText,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private val WebUrlPattern = Regex("""https?://\S+""")
