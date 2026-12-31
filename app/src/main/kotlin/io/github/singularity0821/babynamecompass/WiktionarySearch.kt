/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import java.net.URLEncoder

internal fun wiktionarySearchUrl(name: String): String =
    "https://en.wiktionary.org/w/index.php?search=${URLEncoder.encode(name, "UTF-8")}"

/** [query] should include a word such as "name", so that articles about the name rank first. */
internal fun wikipediaSearchUrl(language: String, query: String): String =
    "https://$language.wikipedia.org/w/index.php?search=${URLEncoder.encode(query, "UTF-8")}"
