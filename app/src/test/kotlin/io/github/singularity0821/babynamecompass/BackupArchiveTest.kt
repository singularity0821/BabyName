/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.regex.Pattern
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupArchiveTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun invalidSnapshotDoesNotOpenDestination() {
        var opened = false
        val snapshot = BackupSnapshot(byteArrayOf(), false, "test", emptyList())
        try {
            BackupArchive.writePrepared(snapshot, folder.root) {
                opened = true
                ByteArrayOutputStream()
            }
            throw AssertionError("Expected validation failure")
        } catch (_: IllegalArgumentException) {
            assertFalse(opened)
            assertTrue(folder.root.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun roundTripPreservesDatabaseSettingsAndRun() {
        val manifest = SharedRunManifest.create(
            "Shared favorites",
            "Parent 1",
            listOf(BabyName(0, "Ava", emptyArray()))
        )
        val sharedRun = SharedRunSession.create(manifest)
            .rate(manifest.candidates.single().id, 7f, Reaction.LOVE)
            .markFinished()
        val project = BabyNameProject().apply {
            iD = "legacy-id"
            title = "Favorites"
            genderSelection = BabyNameProject.GenderSelection.FEMALE
            includeNeutralNames = true
            originsSelection.add("France")
            pattern = Pattern.compile("a.*", Pattern.CASE_INSENSITIVE)
            namePatternFilters = NamePatternFilters(startsWith = "A", minimumLetters = 3)
            nexts = listOf(1, 0)
            nextsIndex = 1
            scores[1] = 4.5f
        }
        val snapshot = BackupSnapshot(
            "Alice;France:F;\nBob;France:M;\n".toByteArray(),
            true,
            "2.0.4",
            listOf(project),
            sharedRuns = listOf(sharedRun),
            defaultSort = ReviewSort.RATING_DESCENDING
        )
        val output = ByteArrayOutputStream()
        BackupArchive.write(snapshot, output)
        val restored = BackupArchive.read(ByteArrayInputStream(output.toByteArray()))
        assertTrue(restored.database.contentEquals(snapshot.database))
        assertTrue(restored.nextOnRating)
        assertEquals("2.0.4", restored.settingsVersion)
        assertEquals(snapshot.defaultSort, restored.defaultSort)
        val run = restored.projects.single()
        assertEquals(project.iD, run.iD)
        assertEquals(project.title, run.title)
        assertEquals(project.genderSelection, run.genderSelection)
        assertEquals(project.includeNeutralNames, run.includeNeutralNames)
        assertEquals(project.originsSelection, run.originsSelection)
        assertEquals(project.pattern.pattern(), run.pattern.pattern())
        assertEquals(project.pattern.flags(), run.pattern.flags())
        assertEquals(project.namePatternFilters, run.namePatternFilters)
        assertEquals(project.nexts, run.nexts)
        assertEquals(project.nextsIndex, run.nextsIndex)
        assertEquals(project.scores, run.scores)
        assertEquals(listOf(sharedRun), restored.sharedRuns)
    }

    @Test
    fun roundTripPreservesGroupedNameConditions() {
        val filters = NamePatternFilters(
            conditions = listOf(
                NamePatternCondition(
                    NamePatternConditionType.STARTS_WITH,
                    "A",
                    negated = true
                ),
                NamePatternCondition(NamePatternConditionType.CONTAINS, "e")
            ),
            logic = NamePatternConditionLogic.ANY
        )
        val project = BabyNameProject().apply { namePatternFilters = filters }
        val output = ByteArrayOutputStream()

        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            output
        )

        assertEquals(
            filters,
            BackupArchive.read(ByteArrayInputStream(output.toByteArray()))
                .projects.single().namePatternFilters
        )
    }

    @Test
    fun roundTripPreservesDefaultSort() {
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot(
                "Alice;France:F;\n".toByteArray(), false, "test", emptyList(),
                defaultSort = ReviewSort.RELEVANCE
            ),
            output
        )

        assertEquals(
            ReviewSort.RELEVANCE,
            BackupArchive.read(ByteArrayInputStream(output.toByteArray())).defaultSort
        )
    }

    @Test
    fun readsVersionSevenFiltersWithoutGroupedConditions() {
        val filters = NamePatternFilters(startsWith = "A", contains = "e")
        val project = BabyNameProject().apply { namePatternFilters = filters }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            output
        )
        val versionSeven = rewrite(output.toByteArray(), "projects.json") {
            org.json.JSONArray(it).also { projects ->
                projects.getJSONObject(0).getJSONObject("namePatternFilters").apply {
                    remove("conditions")
                    remove("logic")
                }
            }.toString()
        }.let { archive ->
            rewrite(archive, "manifest.json") {
                org.json.JSONObject(it).put("format", 7).toString()
            }
        }.let { archive ->
            rewrite(archive, "settings.json") {
                org.json.JSONObject(it).also { settings -> settings.remove("defaultSort") }.toString()
            }
        }

        assertEquals(
            filters,
            BackupArchive.read(ByteArrayInputStream(versionSeven))
                .projects.single().namePatternFilters
        )
    }

    @Test
    fun readsVersionEightGroupedConditionsAndDefaultSort() {
        val filters = NamePatternFilters(
            conditions = listOf(NamePatternCondition(NamePatternConditionType.STARTS_WITH, "Al")),
            logic = NamePatternConditionLogic.ANY
        )
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot(
                "Alice;France:F;\n".toByteArray(), false, "test",
                listOf(BabyNameProject().apply { namePatternFilters = filters }),
                defaultSort = ReviewSort.RELEVANCE
            ),
            output
        )
        val versionEight = rewrite(output.toByteArray(), "manifest.json") {
            org.json.JSONObject(it).put("format", 8).toString()
        }

        val restored = BackupArchive.read(ByteArrayInputStream(versionEight))
        assertEquals(filters, restored.projects.single().namePatternFilters)
        assertEquals(ReviewSort.RELEVANCE, restored.defaultSort)
    }

    @Test
    fun readsVersionSixProjectsWithoutVisualFilterMetadata() {
        val project = BabyNameProject().apply {
            pattern = Pattern.compile("A.*")
        }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            output
        )
        val withoutFilterMetadata = rewrite(output.toByteArray(), "projects.json") {
            org.json.JSONArray(it).also { projects ->
                projects.getJSONObject(0).remove("namePatternFilters")
            }.toString()
        }
        val versionSix = rewrite(
            withoutFilterMetadata,
            "manifest.json",
            setOf("shared-runs.json")
        ) {
            org.json.JSONObject(it).put("format", 6).toString()
        }.let { archive ->
            rewrite(archive, "settings.json") {
                org.json.JSONObject(it).also { settings -> settings.remove("defaultSort") }.toString()
            }
        }

        val restored = BackupArchive.read(ByteArrayInputStream(versionSix))

        assertNull(restored.projects.single().namePatternFilters)
        assertEquals("A.*", restored.projects.single().pattern.toString())
    }

    @Test
    fun readsUpstreamFormatSevenWithoutSharedRuns() {
        val project = BabyNameProject().apply {
            namePatternFilters = NamePatternFilters(startsWith = "A")
        }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            output
        )
        val withoutGroupedConditions = rewrite(output.toByteArray(), "projects.json") {
            org.json.JSONArray(it).also { projects ->
                projects.getJSONObject(0).getJSONObject("namePatternFilters").apply {
                    remove("conditions")
                    remove("logic")
                }
            }.toString()
        }
        val withoutDefaultSort = rewrite(withoutGroupedConditions, "settings.json") {
            org.json.JSONObject(it).also { settings -> settings.remove("defaultSort") }.toString()
        }
        val formatSeven = rewrite(
            withoutDefaultSort,
            "manifest.json",
            setOf("shared-runs.json")
        ) { it.replace("\"format\":10", "\"format\":7") }

        val restored = BackupArchive.read(ByteArrayInputStream(formatSeven))

        assertEquals(project.namePatternFilters, restored.projects.single().namePatternFilters)
        assertTrue(restored.sharedRuns.isEmpty())
    }

    @Test
    fun readsBranchFormatSevenWithSharedRunsWithoutPatternFilters() {
        val project = BabyNameProject().apply {
            namePatternFilters = NamePatternFilters(startsWith = "A")
        }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            output
        )
        val withoutPatternFilters = rewrite(output.toByteArray(), "projects.json") {
            org.json.JSONArray(it).also {
                it.getJSONObject(0).remove("namePatternFilters")
            }.toString()
        }
        val withoutDefaultSort = rewrite(withoutPatternFilters, "settings.json") {
            org.json.JSONObject(it).also { settings -> settings.remove("defaultSort") }.toString()
        }
        val formatSeven = rewrite(withoutDefaultSort, "manifest.json") {
            it.replace("\"format\":10", "\"format\":7")
        }

        val restored = BackupArchive.read(ByteArrayInputStream(formatSeven))

        assertNull(restored.projects.single().namePatternFilters)
        assertTrue(restored.sharedRuns.isEmpty())
    }

    @Test
    fun roundTripWithBundledDatabaseMigratesLegacyRemovedName() {
        val databaseFile = File(File(File("src", "main"), "assets"), "babynames_original.csv")
        val bytes = databaseFile.readBytes()
        val names = BabyNameDatabase().buildLegacyNames(
            BabyNameDatabase.deserializeNames(bytes.toString(Charsets.UTF_8)), emptyList()
        )
        val custom = "__backup_test_name__"
        names.add(BabyName(names.size, custom, emptyArray()))
        val customId = names.lastIndex
        val project = BabyNameProject().apply {
            nexts = listOf(0, customId)
            scores[customId] = 4.5f
            removedNames[1] = RemovedName(3f, 0)
        }
        val snapshot = BackupArchive.remapForReload(
            BackupSnapshot(bytes, true, "test", listOf(project), listOf(custom)), names
        )
        val archive = ByteArrayOutputStream()
        BackupArchive.write(snapshot, archive)
        val restored = BackupArchive.read(ByteArrayInputStream(archive.toByteArray()))
        val restoredNames = BabyNameDatabase().buildNameList(
            BabyNameDatabase.deserializeNames(restored.database.toString(Charsets.UTF_8)), restored.customNames, false
        )
        val run = restored.projects.single()
        val customIdInArchive = run.nexts.single { restoredNames[it].name == custom }
        assertEquals(4.5f, run.scores.getValue(customIdInArchive), 0f)
        assertEquals(names[1].name, restoredNames[run.nexts.first()].name)
        assertEquals(3f, run.scores.getValue(run.nexts.first()), 0f)
        assertTrue(run.removedNames.isEmpty())
    }

    @Test
    fun preservesLegacyRemovedRatingsAcrossReloadOrder() {
        val database = "Alice;France:F;\nBob;France:M;\n".toByteArray()
        val project = BabyNameProject().apply {
            nexts = listOf(1, 2)
            scores[1] = 4.5f
            scores[2] = 3f
            reactions[1] = Reaction.LOVE
            reactions[2] = Reaction.MAYBE
            removedNames[0] = RemovedName(2.5f, 1, Reaction.PASS)
            removedNames[3] = RemovedName(5f, 2, Reaction.LOVE)
        }
        val snapshot = BackupSnapshot(database, false, "test", listOf(project), listOf("Zoe", "Zara"),
            ReviewJudgmentMode.REACTIONS)
        val live = BabyNameDatabase.deserializeNames(database.toString(Charsets.UTF_8)).apply {
            add(BabyName(2, "Zoe", emptyArray()))
            add(BabyName(3, "Zara", emptyArray()))
        }
        val normalized = BackupArchive.remapForReload(snapshot, live)
        val output = ByteArrayOutputStream()
        BackupArchive.write(normalized, output)
        val restored = BackupArchive.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals(listOf("Zoe", "Zara"), restored.customNames)
        assertEquals(listOf(1, 0, 3, 2), restored.projects.single().nexts)
        assertEquals(mapOf(0 to 2.5f, 1 to 4.5f, 2 to 3f, 3 to 5f), restored.projects.single().scores)
        assertTrue(restored.projects.single().reactions.isEmpty())
        assertEquals(ReviewJudgmentMode.REACTIONS, restored.judgmentMode)
        assertTrue(restored.projects.single().removedNames.isEmpty())
    }

    @Test(expected = IllegalStateException::class)
    fun refusesToRemapMissingLiveName() {
        val snapshot = BackupSnapshot(
            "Alice;France:F;\n".toByteArray(), false, "test",
            listOf(BabyNameProject().apply { nexts = listOf(0) })
        )
        val live = listOf(BabyName(0, "Different", emptyArray()))
        BackupArchive.remapForReload(snapshot, live)
    }

    @Test(expected = IllegalStateException::class)
    fun refusesToRemapCustomNameMergedWithLaterImportedName() {
        val bytes = "Alice;France:F;\nBob;France:M;\n".toByteArray()
        val live = BabyNameDatabase.deserializeNames(bytes.toString(Charsets.UTF_8)).apply {
            add(BabyName(2, "Bob", emptyArray()))
        }
        val project = BabyNameProject().apply {
            nexts = listOf(1, 2)
            scores[1] = 4f
            scores[2] = 5f
        }
        val snapshot = BackupSnapshot(bytes, false, "test", listOf(project), listOf("Bob"))
        BackupArchive.remapForReload(snapshot, live)
    }

    @Test
    fun readsVersionOneBackup() {
        val project = BabyNameProject().apply {
            nexts = listOf(0)
            scores[0] = 4f
        }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), true, "test", listOf(project)), output
        )
        val legacy = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { input ->
            ZipOutputStream(legacy).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val content = input.readBytes().toString(Charsets.UTF_8)
                    if (entry.name in setOf("custom_names.json", "recovery.json", "shared-runs.json")) continue
                    val text = when (entry.name) {
                        "manifest.json" -> org.json.JSONObject(content).put("format", 1).toString()
                        "projects.json" -> org.json.JSONArray(content).also {
                            it.getJSONObject(0).remove("removed")
                            it.getJSONObject(0).remove("reactions")
                            it.getJSONObject(0).remove("nameIdLayoutVersion")
                            it.getJSONObject(0).remove("needSaving")
                            it.getJSONObject(0).remove("namePatternFilters")
                        }.toString()
                        "settings.json" -> org.json.JSONObject(content).also {
                            it.remove("judgmentMode")
                            it.remove("hideBelowRating")
                            it.remove("defaultSort")
                        }.toString()
                        else -> content
                    }
                    zip.putNextEntry(ZipEntry(entry.name))
                    zip.write(text.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
        }
        val restored = BackupArchive.read(ByteArrayInputStream(legacy.toByteArray()))
        assertTrue(restored.customNames.isEmpty())
        assertTrue(restored.projects.single().removedNames.isEmpty())
        assertTrue(restored.projects.single().reactions.isEmpty())
        assertEquals(ReviewJudgmentMode.STARS, restored.judgmentMode)
        assertEquals(mapOf(0 to 4f), restored.projects.single().scores)
        assertTrue(restored.sharedRuns.isEmpty())
    }

    @Test
    fun readsVersionTwoBackup() {
        val project = BabyNameProject().apply {
            nexts = listOf(1)
            removedNames[0] = RemovedName(3f, 0)
        }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test",
                listOf(project), listOf("Zoe")), output
        )
        val legacy = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { input ->
            ZipOutputStream(legacy).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val content = input.readBytes().toString(Charsets.UTF_8)
                    if (entry.name in setOf("recovery.json", "shared-runs.json")) continue
                    val text = when (entry.name) {
                        "manifest.json" -> org.json.JSONObject(content).put("format", 2).toString()
                        "projects.json" -> org.json.JSONArray(content).also {
                            val run = it.getJSONObject(0)
                            run.remove("reactions")
                            run.remove("nameIdLayoutVersion")
                            run.remove("needSaving")
                            run.remove("namePatternFilters")
                            run.put("nexts", org.json.JSONArray().put(1))
                            run.put("scores", org.json.JSONArray())
                            run.put("removed", org.json.JSONArray().put(
                                org.json.JSONObject().put("id", 0).put("position", 0).put("score", 3)
                            ))
                        }.toString()
                        "settings.json" -> org.json.JSONObject(content).also {
                            it.remove("judgmentMode")
                            it.remove("hideBelowRating")
                            it.remove("defaultSort")
                        }.toString()
                        else -> content
                    }
                    zip.putNextEntry(ZipEntry(entry.name))
                    zip.write(text.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
        }
        val restored = BackupArchive.read(ByteArrayInputStream(legacy.toByteArray()))
        assertEquals(listOf("Zoe"), restored.customNames)
        assertEquals(listOf(0, 1), restored.projects.single().nexts)
        assertEquals(mapOf(0 to 3f), restored.projects.single().scores)
        assertTrue(restored.projects.single().removedNames.isEmpty())
        assertTrue(restored.projects.single().reactions.isEmpty())
        assertEquals(ReviewJudgmentMode.STARS, restored.judgmentMode)
    }

    @Test
    fun readsVersionThreeLegacyCustomNameIds() {
        val project = BabyNameProject().apply {
            nexts = listOf(1, 2)
            scores[1] = 4f
        }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\nBob;France:M;\n".toByteArray(), false, "test",
                listOf(project), listOf("Zoe"), ReviewJudgmentMode.REACTIONS), output
        )
        val legacy = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { input ->
            ZipOutputStream(legacy).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val content = input.readBytes().toString(Charsets.UTF_8)
                    if (entry.name in setOf("recovery.json", "shared-runs.json")) continue
                    val text = when (entry.name) {
                        "manifest.json" -> org.json.JSONObject(content).put("format", 3).toString()
                        "projects.json" -> org.json.JSONArray(content).also {
                            val run = it.getJSONObject(0)
                            run.remove("nameIdLayoutVersion")
                            run.remove("needSaving")
                            run.remove("namePatternFilters")
                            run.put("removed", org.json.JSONArray())
                            run.put("nexts", org.json.JSONArray(listOf(2, 1)))
                            run.getJSONArray("scores").getJSONObject(0).put("id", 2)
                            run.put("reactions", org.json.JSONArray().put(
                                org.json.JSONObject().put("id", 1).put("reaction", Reaction.LOVE.name)
                            ))
                        }.toString()
                        "settings.json" -> org.json.JSONObject(content).also {
                            it.remove("hideBelowRating")
                            it.remove("defaultSort")
                        }.toString()
                        else -> content
                    }
                    zip.putNextEntry(ZipEntry(entry.name))
                    zip.write(text.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
        }
        val restored = BackupArchive.read(ByteArrayInputStream(legacy.toByteArray()))
        assertEquals(listOf(1, 2), restored.projects.single().nexts)
        assertEquals(mapOf(1 to 4f, 2 to 7f), restored.projects.single().scores)
        assertTrue(restored.projects.single().reactions.isEmpty())
        assertEquals(BabyNameProject.CURRENT_NAME_ID_LAYOUT_VERSION, restored.projects.single().nameIdLayoutVersion)
    }

    @Test
    fun newBackupStoresNoRemovalStateAndMigratesLegacyVersionFourReactions() {
        val project = BabyNameProject().apply {
            nexts = listOf(0)
            removedNames[1] = RemovedName(null, 0)
        }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot(
                "Alice;France:F;\nBob;France:M;\n".toByteArray(),
                false,
                "test",
                listOf(project),
                hideBelowRating = 2.5f,
                defaultSort = ReviewSort.RELEVANCE
            ),
            output
        )

        var archiveVersion = 0
        var projects: org.json.JSONArray? = null
        var savedSettings: org.json.JSONObject? = null
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val text = zip.readBytes().toString(Charsets.UTF_8)
                when (entry.name) {
                    "manifest.json" -> archiveVersion = org.json.JSONObject(text).getInt("format")
                    "projects.json" -> projects = org.json.JSONArray(text)
                    "settings.json" -> savedSettings = org.json.JSONObject(text)
                }
            }
        }
        assertEquals(10, archiveVersion)
        val savedProject = projects!!.getJSONObject(0)
        assertFalse(savedProject.has("reactions"))
        assertFalse(savedProject.has("removed"))
        assertEquals(2.5, savedSettings!!.getDouble("hideBelowRating"), 0.0)
        assertEquals(ReviewSort.RELEVANCE.name, savedSettings!!.getString("defaultSort"))

        val legacy = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { input ->
            ZipOutputStream(legacy).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val content = input.readBytes().toString(Charsets.UTF_8)
                    if (entry.name == "shared-runs.json") continue
                    val text = when (entry.name) {
                        "manifest.json" -> org.json.JSONObject(content).put("format", 4).toString()
                        "projects.json" -> org.json.JSONArray(content).also {
                            val run = it.getJSONObject(0)
                            run.remove("namePatternFilters")
                            run.put("nexts", org.json.JSONArray().put(0))
                            run.put("scores", org.json.JSONArray())
                            run.put("removed", org.json.JSONArray().put(
                                org.json.JSONObject().put("id", 1).put("position", 0)
                                    .put("score", org.json.JSONObject.NULL).put("reaction", Reaction.LOVE.name)
                            ))
                            run.put("reactions", org.json.JSONArray().put(
                                org.json.JSONObject().put("id", 0).put("reaction", Reaction.MAYBE.name)
                            ))
                        }.toString()
                        "settings.json" -> org.json.JSONObject(content).also {
                            it.remove("hideBelowRating")
                            it.remove("defaultSort")
                        }.toString()
                        else -> content
                    }
                    zip.putNextEntry(ZipEntry(entry.name))
                    zip.write(text.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
        }
        val restored = BackupArchive.read(ByteArrayInputStream(legacy.toByteArray()))
        assertEquals(listOf(1, 0), restored.projects.single().nexts)
        assertEquals(mapOf(0 to 4f, 1 to 7f), restored.projects.single().scores)
        assertEquals(DEFAULT_HIDE_BELOW_RATING, restored.hideBelowRating)
        assertTrue(restored.projects.single().removedNames.isEmpty())
        assertTrue(restored.projects.single().reactions.isEmpty())
    }

    @Test
    fun roundTripPreservesDeferredRecoveryAndHistory() {
        val project = BabyNameProject().apply {
            iD = "legacy"
            nameIdLayoutVersion = 0
            nexts = listOf(0, 1)
            scores[0] = 4f
            reactions[1] = Reaction.LOVE
        }
        val metadata = org.json.JSONObject()
            .put("schemaVersion", 1).put("originalNameIdLayoutVersion", 0)
            .put("selectedLayout", "beforeReload")
            .put("beforeReload", org.json.JSONObject().put("0", "Alice").put("1", "Zoe"))
            .put("afterReload", org.json.JSONObject().put("0", "Alice").put("1", "Zoe"))
            .toString()
        val original = BackupSnapshot(
            "Alice;France:F;\n".toByteArray(), false, "test", listOf(project), listOf("Zoe"),
            pending = listOf(BackupPendingRecovery("legacy", listOf("Alice", "Zoe"), listOf("Alice", "Zoe"))),
            history = listOf(BackupRecoveryHistory("legacy.baby.backup", project, metadata))
        )
        val output = ByteArrayOutputStream()
        BackupArchive.write(original, output)
        val restored = BackupArchive.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals(original.pending, restored.pending)
        assertEquals(0, restored.projects.single().nameIdLayoutVersion)
        assertEquals(mapOf(0 to 4f, 1 to 7f), restored.projects.single().scores)
        assertTrue(restored.projects.single().reactions.isEmpty())
        assertEquals(original.history.single().filename, restored.history.single().filename)
        assertEquals(org.json.JSONObject(metadata).toString(), org.json.JSONObject(restored.history.single().metadata).toString())
        assertEquals(mapOf(0 to 4f, 1 to 7f), restored.history.single().project.scores)
        assertTrue(restored.history.single().project.reactions.isEmpty())
    }

    @Test
    fun preservesDeferredReactionOutsideCandidates() {
        val project = BabyNameProject().apply {
            iD = "legacy"
            nameIdLayoutVersion = 0
            nexts = listOf(0)
            reactions[1] = Reaction.PASS
        }
        val pending = BackupPendingRecovery("legacy", listOf("Alice", "Zoe"), listOf("Alice", "Zoe"))
        val snapshot = BackupSnapshot(
            "Alice;France:F;\n".toByteArray(), false, "test", listOf(project),
            pending = listOf(pending)
        )
        val output = ByteArrayOutputStream()
        BackupArchive.write(snapshot, output)
        val restored = BackupArchive.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals(mapOf(1 to 1f), restored.projects.single().scores)
        assertTrue(restored.projects.single().reactions.isEmpty())
        assertEquals(listOf(pending), restored.pending)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownRecoveryMetadataFields() {
        val project = BabyNameProject().apply {
            iD = "legacy"
            nameIdLayoutVersion = 0
        }
        val metadata = org.json.JSONObject()
            .put("schemaVersion", 1).put("originalNameIdLayoutVersion", 0)
            .put("selectedLayout", "beforeReload")
            .put("beforeReload", org.json.JSONObject()).put("afterReload", org.json.JSONObject())
            .put("unknown", true).toString()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", emptyList(),
                history = listOf(BackupRecoveryHistory("legacy.baby.backup", project, metadata))),
            ByteArrayOutputStream()
        )
    }

    fun legacyRemovedNameThatIsAlsoActiveDoesNotDuplicateCandidate() {
        val project = BabyNameProject().apply {
            nexts = listOf(0)
            removedNames[0] = RemovedName(null, 0)
        }
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            ByteArrayOutputStream()
        )
        assertEquals(listOf(0), project.nexts)
        assertEquals(1f, project.scores.getValue(0), 0f)
        assertTrue(project.removedNames.isEmpty())
    }

    @Test
    fun legacyReactionOutsideActiveCandidatesBecomesSavedRating() {
        val project = BabyNameProject().apply {
            nexts = listOf(0)
            reactions[1] = Reaction.LOVE
        }
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\nBob;France:M;\n".toByteArray(), false, "test", listOf(project)),
            ByteArrayOutputStream()
        )
        assertEquals(mapOf(1 to 7f), project.scores)
        assertTrue(project.reactions.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownJudgmentMode() {
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", emptyList()), output
        )
        val modified = rewrite(output.toByteArray(), "settings.json") {
            it.replace("\"judgmentMode\":\"STARS\"", "\"judgmentMode\":\"UNKNOWN\"")
        }
        BackupArchive.read(ByteArrayInputStream(modified))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOutOfRangeNameIds() {
        val project = BabyNameProject().apply { nexts = listOf(1) }
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            ByteArrayOutputStream()
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsIncompleteArchive() {
        BackupArchive.read(ByteArrayInputStream(byteArrayOf()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTruncatedDirectory() {
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", emptyList()),
            output
        )
        val bytes = output.toByteArray()
        BackupArchive.read(ByteArrayInputStream(bytes.copyOf(bytes.size - 1)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFractionalCandidateId() {
        val project = BabyNameProject().apply { nexts = listOf(0) }
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            output
        )
        val modified = rewrite(output.toByteArray(), "projects.json") {
            it.replace("\"nexts\":[0]", "\"nexts\":[0.5]")
        }
        BackupArchive.read(ByteArrayInputStream(modified))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownSettingsFields() {
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", emptyList()),
            output
        )
        val modified = rewrite(output.toByteArray(), "settings.json") {
            it.replace("}", ",\"newSetting\":true}")
        }
        BackupArchive.read(ByteArrayInputStream(modified))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFutureFormat() {
        val output = ByteArrayOutputStream()
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", emptyList()),
            output
        )
        val modified = rewrite(output.toByteArray(), "manifest.json") {
            it.replace("\"format\":10", "\"format\":11")
        }
        BackupArchive.read(ByteArrayInputStream(modified))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOutOfRangeRating() {
        val project = BabyNameProject().apply {
            nexts = listOf(0)
            scores[0] = 8f
        }
        BackupArchive.write(
            BackupSnapshot("Alice;France:F;\n".toByteArray(), false, "test", listOf(project)),
            ByteArrayOutputStream()
        )
    }

    private fun rewrite(bytes: ByteArray, target: String, edit: (String) -> String): ByteArray =
        rewrite(bytes, target, emptySet(), edit)

    private fun rewrite(
        bytes: ByteArray,
        target: String,
        removeEntries: Set<String>,
        edit: (String) -> String
    ): ByteArray {
        val result = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(bytes)).use { input ->
            ZipOutputStream(result).use { output ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val data = input.readBytes()
                    if (entry.name in removeEntries) continue
                    output.putNextEntry(ZipEntry(entry.name))
                    output.write(if (entry.name == target) edit(data.toString(Charsets.UTF_8)).toByteArray() else data)
                    output.closeEntry()
                }
            }
        }
        return result.toByteArray()
    }
}
