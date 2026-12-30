/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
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

    fun find(name: String): NameMeaningMatch? {
        val key = normalize(name)
        if (key.isEmpty()) return null

        recordsByName[key]?.let { return it.toMatch(NameMeaningMatchType.DIRECT) }

        aliasesByName[key]?.let { candidates ->
            if (candidates.size != 1) return null
            return candidates.single().toMatch(NameMeaningMatchType.ALIAS)
        }

        val candidates = variantsByName[key] ?: return null
        if (candidates.size != 1) return null
        return candidates.single().toMatch(NameMeaningMatchType.VARIANT)
    }

    private fun NameMeaningRecord.toMatch(matchType: NameMeaningMatchType) =
        NameMeaningMatch(name, meaning, matchType)

    private fun normalize(value: String) = value.trim().lowercase(Locale.ROOT)

    companion object {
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
