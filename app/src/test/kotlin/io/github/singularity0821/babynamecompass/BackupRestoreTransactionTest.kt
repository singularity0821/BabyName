/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import java.io.File
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupRestoreTransactionTest {
    @get:Rule val folder = TemporaryFolder()

    private open class LocalOperations : RestoreFileOperations {
        override fun syncDirectory(directory: File) = Unit
        override fun rename(source: File, destination: File) {
            Files.move(source.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun snapshot(
        id: String,
        name: String,
        rating: Boolean,
        sharedRuns: List<SharedRunSession> = emptyList()
    ): BackupSnapshot {
        val project = BabyNameProject().apply {
            iD = id
            title = name
            nexts = listOf(0)
            scores[0] = 4.5f
        }
        return BackupSnapshot(
            "$name;France:F;\n".toByteArray(), rating, "test", listOf(project), hideBelowRating = 2.5f,
            sharedRuns = sharedRuns,
            defaultSort = if (rating) ReviewSort.RELEVANCE else ReviewSort.NAME_ASCENDING
        )
    }

    private fun sharedRun(name: String): SharedRunSession {
        val manifest = SharedRunManifest.create(
            name,
            "Parent 1",
            listOf(BabyName(0, "Ava", emptyArray()))
        )
        return SharedRunSession.create(manifest)
    }

    private fun readProject(name: String): BabyNameProject =
        ObjectInputStream(File(folder.root, "$name.baby").inputStream()).use {
            it.readObject() as BabyNameProject
        }

    @Test
    fun replaceRemovesOldProjectsAndWritesAllIncludedData() {
        val old = snapshot("old", "Alice", false)
        val session = sharedRun("Shared favorites")
        val incoming = snapshot("new", "Bella", true, listOf(session))
        File(folder.root, "old.baby").writeText("old")
        BackupRestoreTransaction.restore(folder.root, incoming, old, LocalOperations())
        assertFalse(File(folder.root, "old.baby").exists())
        assertEquals("Bella", readProject("new").title)
        assertTrue(File(folder.root, "settings.json").readText().contains("\"next_on_rating\":true"))
        assertTrue(File(folder.root, "settings.json").readText().contains("\"hide_below_rating\":2.5"))
        assertTrue(File(folder.root, "settings.json").readText().contains("\"default_sort\":\"RELEVANCE\""))
        assertTrue(File(folder.root, "babynames.csv").readBytes().contentEquals(incoming.database))
        assertEquals(
            incoming.sharedRuns,
            SharedRunCodec.decodeSessions(File(folder.root, SharedRunStore.BACKUP_STATE_FILE).readBytes())
        )
        assertEquals(
            session.manifest,
            SharedRunCodec.decodeManifest(
                File(File(folder.root, "shared-runs"), "${session.id}.manifest.json").readBytes()
            )
        )
        assertFalse(File(folder.root, ".backup-restore").exists())
        assertFalse(File(folder.root, "inventory.json").exists())
        BackupRestoreTransaction.requireSupportedFiles(folder.root)
    }

    @Test
    fun untouchedDirectoriesSurviveOnlyWhenAllowed() {
        val old = snapshot("old", "Alice", false)
        val incoming = snapshot("new", "Bella", true)
        val other = File(folder.root, "shared-runs").apply { mkdir() }
        File(other, "run.json").writeText("shared")
        assertThrows(IllegalArgumentException::class.java) {
            BackupRestoreTransaction.restore(folder.root, incoming, old, LocalOperations())
        }
        BackupRestoreTransaction.restore(
            folder.root, incoming, old, LocalOperations(), untouched = setOf("shared-runs")
        )
        assertEquals("shared", File(other, "run.json").readText())
        assertEquals("Bella", readProject("new").title)
    }

    @Test
    fun interruptedReplacementRecoversDirtyInMemoryState() {
        val old = snapshot("old", "Alice", false, listOf(sharedRun("Old shared run")))
            .copy(judgmentMode = ReviewJudgmentMode.REACTIONS)
        old.projects.single().reactions[0] = Reaction.LOVE
        val incoming = snapshot("new", "Bella", true, listOf(sharedRun("New shared run")))
        File(folder.root, "old.baby").writeText("stale")
        val crash = object : LocalOperations() {
            var renames = 0
            override fun rename(source: File, destination: File) {
                super.rename(source, destination)
                if (++renames == 1) throw SimulatedCrash()
            }
        }
        try {
            BackupRestoreTransaction.restore(folder.root, incoming, old, crash)
        } catch (_: SimulatedCrash) {
            // The process would terminate before the transaction can roll itself back.
        }
        BackupRestoreTransaction.recover(folder.root, LocalOperations())
        assertEquals("Alice", readProject("old").title)
        assertEquals(mapOf(0 to 4.5f), readProject("old").scores)
        assertTrue(readProject("old").reactions.isEmpty())
        assertTrue(File(folder.root, "settings.json").readText().contains("\"judgment_mode\":\"REACTIONS\""))
        assertFalse(File(folder.root, "new.baby").exists())
        assertTrue(File(folder.root, "babynames.csv").readBytes().contentEquals(old.database))
        assertEquals(
            old.sharedRuns,
            SharedRunCodec.decodeSessions(File(folder.root, SharedRunStore.BACKUP_STATE_FILE).readBytes())
        )
        assertFalse(File(folder.root, ".backup-restore").exists())
    }

    @Test
    fun interruptedCleanupKeepsCommittedReplacement() {
        val old = snapshot("old", "Alice", false, listOf(sharedRun("Old shared run")))
        val incoming = snapshot("new", "Bella", true, listOf(sharedRun("New shared run")))
        val crash = object : LocalOperations() {
            override fun rename(source: File, destination: File) {
                super.rename(source, destination)
                if (destination.name == ".backup-restore-finished") throw SimulatedCrash()
            }
        }
        try {
            BackupRestoreTransaction.restore(folder.root, incoming, old, crash)
        } catch (_: SimulatedCrash) {
            // Simulate process death after the transaction was committed.
        }
        BackupRestoreTransaction.recover(folder.root, LocalOperations())
        assertEquals("Bella", readProject("new").title)
        assertEquals(
            incoming.sharedRuns,
            SharedRunCodec.decodeSessions(File(folder.root, SharedRunStore.BACKUP_STATE_FILE).readBytes())
        )
        assertFalse(File(folder.root, ".backup-restore-finished").exists())
    }

    @Test
    fun damagedRecoveryDataDoesNotDeleteLiveFiles() {
        val old = snapshot("old", "Alice", false)
        val incoming = snapshot("new", "Bella", true)
        val crash = object : LocalOperations() {
            override fun rename(source: File, destination: File) {
                super.rename(source, destination)
                if (destination.name == "new.baby") throw SimulatedCrash()
            }
        }
        try {
            BackupRestoreTransaction.restore(folder.root, incoming, old, crash)
        } catch (_: SimulatedCrash) {
            // Leave a prepared transaction as a terminated process would.
        }
        File(File(File(folder.root, ".backup-restore"), "original"), "babynames.csv").writeText("invalid")
        try {
            BackupRestoreTransaction.recover(folder.root, LocalOperations())
            throw AssertionError("Expected recovery failure")
        } catch (_: Exception) {
            assertTrue(File(folder.root, "new.baby").exists())
        }
    }

    @Test
    fun missingRecoveryProjectDoesNotDeleteLiveFiles() {
        val old = snapshot("old", "Alice", false)
        val incoming = snapshot("new", "Bella", true)
        val crash = object : LocalOperations() {
            override fun rename(source: File, destination: File) {
                super.rename(source, destination)
                if (destination.name == "new.baby") throw SimulatedCrash()
            }
        }
        try {
            BackupRestoreTransaction.restore(folder.root, incoming, old, crash)
        } catch (_: SimulatedCrash) {
            // Leave a prepared transaction as a terminated process would.
        }
        val original = File(File(folder.root, ".backup-restore"), "original")
        assertTrue(File(original, "old.baby").delete())
        try {
            BackupRestoreTransaction.recover(folder.root, LocalOperations())
            throw AssertionError("Expected recovery failure")
        } catch (_: Exception) {
            assertTrue(File(folder.root, "new.baby").exists())
        }
    }

    @Test
    fun replacementMigratesRemovedNamesAndRestoresCustomNames() {
        val old = snapshot("old", "Alice", false)
        val incoming = snapshot("new", "Bella", true).copy(
            customNames = listOf("Zoe"), judgmentMode = ReviewJudgmentMode.REACTIONS
        )
        incoming.projects.single().apply {
            nexts = listOf(1)
            scores.clear()
            scores[1] = 4f
            reactions[1] = Reaction.LOVE
            removedNames[0] = RemovedName(3f, 0, Reaction.MAYBE)
        }
        BackupRestoreTransaction.restore(folder.root, incoming, old, LocalOperations())
        assertEquals("[\"Zoe\"]", File(folder.root, "custom_names.json").readText())
        assertEquals(listOf(0, 1), readProject("new").nexts)
        assertEquals(mapOf(0 to 3f, 1 to 4f), readProject("new").scores)
        assertTrue(readProject("new").removedNames.isEmpty())
        assertTrue(readProject("new").reactions.isEmpty())
        assertTrue(File(folder.root, "settings.json").readText().contains("\"judgment_mode\":\"REACTIONS\""))
    }

    @Test
    fun archiveRestoresNamesAndJudgmentsUsingReloadedIds() {
        val bytes = "Alice;France:F;\nBob;France:M;\n".toByteArray()
        val liveNames = BabyNameDatabase.deserializeNames(bytes.toString(Charsets.UTF_8)).apply {
            add(BabyName(2, "Zoe", emptyArray()))
        }
        val project = BabyNameProject().apply {
            iD = "new"
            nexts = listOf(1, 2)
            scores[2] = 4.5f
            removedNames[0] = RemovedName(3f, 0)
        }
        val captured = BackupArchive.remapForReload(
            BackupSnapshot(bytes, true, "test", listOf(project), listOf("Zoe")), liveNames
        )
        val archive = ByteArrayOutputStream()
        BackupArchive.write(captured, archive)
        val incoming = BackupArchive.read(ByteArrayInputStream(archive.toByteArray()))
        BackupRestoreTransaction.restore(folder.root, incoming, snapshot("old", "Ava", false), LocalOperations())
        val restored = readProject("new")
        val custom = org.json.JSONArray(File(folder.root, "custom_names.json").readText())
        val names = BabyNameDatabase().buildNameList(
            BabyNameDatabase.deserializeNames(File(folder.root, "babynames.csv").readText()),
            List(custom.length()) { custom.getString(it) }, false
        )
        assertEquals(listOf("Alice", "Bob", "Zoe"), restored.nexts.map { names[it].name })
        assertEquals(4.5f, restored.scores.getValue(restored.nexts[2]), 0f)
        assertEquals(3f, restored.scores.getValue(restored.nexts[0]), 0f)
        assertTrue(restored.removedNames.isEmpty())
    }

    private fun recoverySnapshot(): BackupSnapshot {
        val project = BabyNameProject().apply {
            iD = "legacy"
            nameIdLayoutVersion = 0
            nexts = listOf(0, 1)
            reactions[1] = Reaction.LOVE
        }
        val metadata = org.json.JSONObject()
            .put("schemaVersion", 1).put("originalNameIdLayoutVersion", 0)
            .put("selectedLayout", "afterReload")
            .put("beforeReload", org.json.JSONObject().put("0", "Alice").put("1", "Zoe"))
            .put("afterReload", org.json.JSONObject().put("0", "Alice").put("1", "Zoe"))
            .toString()
        return BackupSnapshot(
            "Alice;France:F;\n".toByteArray(), false, "test", listOf(project), listOf("Zoe"),
            pending = listOf(BackupPendingRecovery("legacy", listOf("Alice", "Zoe"), listOf("Alice", "Zoe"))),
            history = listOf(BackupRecoveryHistory("legacy.baby.backup", project, metadata))
        )
    }

    @Test
    fun replacementRegeneratesPendingHashAndPreservesHistory() {
        val incoming = recoverySnapshot()
        BackupRestoreTransaction.restore(folder.root, incoming, snapshot("old", "Ava", false), LocalOperations())
        val pendingFile = File(File(folder.root, "recovery-pending"), "legacy.baby.json")
        val metadata = org.json.JSONObject(pendingFile.readText())
        assertEquals(BackupRecoveryData.hash(File(folder.root, "legacy.baby").readBytes()),
            metadata.getString("originalSha256"))
        val (pending, history) = BackupRecoveryData.read(folder.root)
        assertEquals(incoming.pending, pending)
        assertEquals(incoming.history.single().filename, history.single().filename)
        assertEquals(mapOf(1 to 7f), history.single().project.scores)
        assertTrue(history.single().project.reactions.isEmpty())
        assertEquals(0, readProject("legacy").nameIdLayoutVersion)
    }

    @Test
    fun interruptedReplacementRestoresRecoveryDirectories() {
        val old = recoverySnapshot()
        BackupRestoreTransaction.restore(folder.root, old, snapshot("old", "Ava", false), LocalOperations())
        val crash = object : LocalOperations() {
            override fun rename(source: File, destination: File) {
                super.rename(source, destination)
                if (destination.name == "new.baby") throw SimulatedCrash()
            }
        }
        try {
            BackupRestoreTransaction.restore(folder.root, snapshot("new", "Bella", true), old, crash)
        } catch (_: SimulatedCrash) {
            // Simulate process death before commit.
        }
        BackupRestoreTransaction.recover(folder.root, LocalOperations())
        val (pending, history) = BackupRecoveryData.read(folder.root)
        assertEquals(old.pending, pending)
        assertEquals(old.history.single().filename, history.single().filename)
        assertEquals(mapOf(1 to 7f), readProject("legacy").scores)
        assertTrue(readProject("legacy").reactions.isEmpty())
        assertFalse(File(folder.root, "new.baby").exists())
    }

    @Test
    fun damagedRecoveryHistoryPreventsRollbackFromDeletingLiveFiles() {
        val old = recoverySnapshot()
        BackupRestoreTransaction.restore(folder.root, old, snapshot("old", "Ava", false), LocalOperations())
        val crash = object : LocalOperations() {
            override fun rename(source: File, destination: File) {
                super.rename(source, destination)
                if (destination.name == "new.baby") throw SimulatedCrash()
            }
        }
        try {
            BackupRestoreTransaction.restore(folder.root, snapshot("new", "Bella", true), old, crash)
        } catch (_: SimulatedCrash) {
            // Leave a prepared transaction as a terminated process would.
        }
        val original = File(File(folder.root, ".backup-restore"), "original")
        val sidecar = File(File(original, "recovery-backups"), "legacy.baby.backup.json")
        assertTrue(sidecar.delete())
        try {
            BackupRestoreTransaction.recover(folder.root, LocalOperations())
            throw AssertionError("Expected recovery failure")
        } catch (_: Exception) {
            assertTrue(File(folder.root, "new.baby").exists())
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMismatchedPendingHash() {
        val incoming = recoverySnapshot()
        BackupRestoreTransaction.restore(folder.root, incoming, snapshot("old", "Ava", false), LocalOperations())
        val metadataFile = File(File(folder.root, "recovery-pending"), "legacy.baby.json")
        val metadata = org.json.JSONObject(metadataFile.readText()).put("originalSha256", "invalid")
        metadataFile.writeText(metadata.toString())
        BackupRecoveryData.read(folder.root)
    }

    @Test
    fun ioFailureRollsBackBeforeReturning() {
        val old = snapshot("old", "Alice", false)
        val incoming = snapshot("new", "Bella", true)
        val failure = object : LocalOperations() {
            var failed = false
            override fun rename(source: File, destination: File) {
                if (!failed && destination.name == "babynames.csv") {
                    failed = true
                    throw java.io.IOException("Simulated failure")
                }
                super.rename(source, destination)
            }
        }
        try {
            BackupRestoreTransaction.restore(folder.root, incoming, old, failure)
            throw AssertionError("Expected failure")
        } catch (_: java.io.IOException) {
            assertEquals("Alice", readProject("old").title)
            assertTrue(File(folder.root, "babynames.csv").readBytes().contentEquals(old.database))
        }
    }

    @Test
    fun cleanupFailureReportsUncertainOutcomeWithoutRollingBackCommittedData() {
        val old = snapshot("old", "Alice", false)
        val incoming = snapshot("new", "Bella", true)
        val failure = object : LocalOperations() {
            var failed = false
            override fun rename(source: File, destination: File) {
                if (!failed && destination.name == ".backup-restore-finished") {
                    failed = true
                    throw java.io.IOException("Simulated cleanup failure")
                }
                super.rename(source, destination)
            }
        }
        try {
            BackupRestoreTransaction.restore(folder.root, incoming, old, failure)
            throw AssertionError("Expected uncertain outcome")
        } catch (_: RestoreUncertainException) {
            assertEquals("Bella", readProject("new").title)
        }
    }

    @Test
    fun unknownAppDataBlocksReplacement() {
        File(folder.root, "custom-names.json").writeText("{}")
        val error = assertThrows(IllegalArgumentException::class.java) {
            BackupRestoreTransaction.restore(
                folder.root, snapshot("new", "Bella", true), snapshot("old", "Alice", false), LocalOperations()
            )
        }
        assertTrue(error.message!!.contains("custom-names.json"))
        assertEquals("{}", File(folder.root, "custom-names.json").readText())
    }

    @Test
    fun profileInstallerMarkersSurviveRestore() {
        val markers = listOf("profileInstalled", "profileinstaller_profileWrittenFor_lastUpdateTime.dat")
        markers.forEach { File(folder.root, it).writeText("framework marker") }
        BackupRestoreTransaction.requireSupportedFiles(folder.root)
        BackupRestoreTransaction.restore(
            folder.root, snapshot("new", "Bella", true), snapshot("old", "Alice", false), LocalOperations()
        )
        markers.forEach { assertEquals("framework marker", File(folder.root, it).readText()) }
        assertEquals("Bella", readProject("new").title)
    }

    @Test
    fun profileInstallerMarkerDirectoryBlocksRestore() {
        File(folder.root, "profileinstaller_profileWrittenFor_lastUpdateTime.dat").mkdir()
        assertThrows(IllegalArgumentException::class.java) {
            BackupRestoreTransaction.restore(
                folder.root, snapshot("new", "Bella", true), snapshot("old", "Alice", false), LocalOperations()
            )
        }
    }

    private class SimulatedCrash : Error()
}
