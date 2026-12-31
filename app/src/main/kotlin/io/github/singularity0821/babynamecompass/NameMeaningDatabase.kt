/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import java.text.Normalizer
import java.util.Locale
import kotlin.concurrent.thread

internal data class NameMeaningRecord(
    val name: String,
    val meaning: String,
    val aliases: List<String>
)

internal data class NameMeaningVariant(
    val name: String,
    val variantOf: String
)

internal enum class NameMeaningMatchType {
    DIRECT,
    ALIAS,
    VARIANT
}

internal data class NameMeaningMatch(
    val sourceName: String,
    val meaning: String,
    val matchType: NameMeaningMatchType
)

internal class NameMeaningDatabase(
    records: List<NameMeaningRecord>,
    variants: List<NameMeaningVariant> = emptyList()
) {
    private val recordsByName = records.associateBy { normalize(it.name) }
    private val aliasesByName: Map<String, Set<NameMeaningRecord>>
    private val variantsByName: Map<String, Set<NameMeaningRecord>>

    init {
        require(recordsByName.size == records.size) { "Duplicate canonical name in meaning data" }

        val aliases = mutableMapOf<String, MutableSet<NameMeaningRecord>>()
        for (record in records) {
            for (alias in record.aliases) {
                aliases.getOrPut(normalize(alias)) { mutableSetOf() }.add(record)
            }
        }
        aliasesByName = aliases

        val variantNames = mutableMapOf<String, MutableSet<NameMeaningRecord>>()
        for (variant in variants) {
            val record = recordsByName[normalize(variant.variantOf)]
                ?: error("Unknown name meaning variant target: ${variant.variantOf}")
            variantNames.getOrPut(normalize(variant.name)) { mutableSetOf() }.add(record)
        }
        variantsByName = variantNames
    }

    private val exactIndexes by lazy {
        listOf(
            NameMeaningMatchType.DIRECT to recordsByName.mapValues { setOf(it.value) },
            NameMeaningMatchType.ALIAS to aliasesByName,
            NameMeaningMatchType.VARIANT to variantsByName
        )
    }
    private val unaccentedIndexes by lazy {
        exactIndexes.map { (type, index) ->
            val merged = mutableMapOf<String, MutableSet<NameMeaningRecord>>()
            for ((key, candidates) in index) {
                merged.getOrPut(withoutAccents(key)) { mutableSetOf() }.addAll(candidates)
            }
            type to merged
        }
    }

    fun find(name: String): NameMeaningMatch? {
        val key = normalize(name)
        if (key.isEmpty()) return null

        // The exact spelling wins, then the spelling without accents, then other accented spellings.
        val plain = withoutAccents(key)
        val (type, candidates) = search(exactIndexes, key)
            ?: search(exactIndexes, plain)
            ?: search(unaccentedIndexes, plain)
            ?: return null
        return candidates.singleOrNull()?.toMatch(type)
    }

    private fun search(
        indexes: List<Pair<NameMeaningMatchType, Map<String, Set<NameMeaningRecord>>>>,
        key: String
    ) = indexes.firstNotNullOfOrNull { (type, index) -> index[key]?.let { type to it } }

    private fun withoutAccents(value: String) = Normalizer.normalize(
        Normalizer.normalize(value, Normalizer.Form.NFD).replace(ACCENTS, ""),
        Normalizer.Form.NFC
    )

    private fun NameMeaningRecord.toMatch(matchType: NameMeaningMatchType) =
        NameMeaningMatch(name, meaning, matchType)

    private fun normalize(value: String) = value.trim().lowercase(Locale.ROOT)

    companion object {
        // Accents on Latin letters, except the ring: Å is its own letter (Åsa is not Asa).
        private val ACCENTS = Regex("(?<=[a-z][\\u0300-\\u036F]{0,2})[\\u0300-\\u0309\\u030B-\\u036F]")

        // Observable, so a screen opened before loading has finished shows the meanings afterwards.
        var shared by mutableStateOf<NameMeaningDatabase?>(null)
            private set

        /** Parses the assets once per process, off the main thread. */
        fun preload(context: Context) {
            val appContext = context.applicationContext
            thread { shared = load(appContext) }
        }

        private fun load(context: Context): NameMeaningDatabase {
            val recordsJson = context.assets.open("name_meanings.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val records = JSONArray(recordsJson).let { array ->
                List(array.length()) { index ->
                    val item = array.getJSONObject(index)
                    val aliases = item.getJSONArray("aliases")
                    NameMeaningRecord(
                        name = item.getString("name"),
                        meaning = item.getString("meaning"),
                        aliases = List(aliases.length()) { aliasIndex -> aliases.getString(aliasIndex) }
                    )
                }
            }
            val variantsJson = context.assets.open("name_meaning_variants.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val variants = JSONArray(variantsJson).let { array ->
                List(array.length()) { index ->
                    val item = array.getJSONObject(index)
                    NameMeaningVariant(
                        name = item.getString("name"),
                        variantOf = item.getString("variantOf")
                    )
                }
            }
            return NameMeaningDatabase(records, variants)
        }
    }
}
