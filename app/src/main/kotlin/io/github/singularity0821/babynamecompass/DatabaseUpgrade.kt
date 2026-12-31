/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.File
import java.io.ObjectInputStream

/** Adds newly shipped names to an existing install without losing saved runs. */
internal object DatabaseUpgrade {
    private const val SUPPLEMENT_MARKER = "# supplement-birth-names"

    /** Returns null unless the database is still based on the built-in one and lacks the supplement. */
    fun mergedDatabase(database: String, original: String, supplement: String): String? {
        if (database.lineSequence().any { it == SUPPLEMENT_MARKER }) return null
        // Line endings of the asset depend on the checkout that built the installed version.
        fun String.normalized() = replace("\r\n", "\n")
        if (!database.normalized().startsWith(original.normalized())) return null
        return database + "\n" + supplement
    }

    /** Name IDs are positions in the sorted list, so saved runs have to be remapped by name. */
    fun upgradeSnapshot(current: BackupSnapshot, database: ByteArray): BackupSnapshot {
        fun names(bytes: ByteArray, legacyReload: Boolean) = BabyNameDatabase().buildNameList(
            BabyNameDatabase.deserializeNames(String(bytes, Charsets.UTF_8)),
            current.customNames,
            legacyReload
        ).map { it.name }

        val oldNames = names(current.database, legacyReload = false)
        val newNames = names(database, legacyReload = false)
        val pending = current.pending.toMutableList()
        val pendingIds = pending.map { it.projectId }.toSet()
        val projects = current.projects.map { source ->
            val project = ObjectInputStream(ByteArrayInputStream(BackupRecoveryData.serialize(source)))
                .use { it.readObject() as BabyNameProject }
            require(project.nameIdLayoutVersion <= BabyNameProject.CURRENT_NAME_ID_LAYOUT_VERSION) {
                "Unsupported name ID layout"
            }
            when {
                project.iD in pendingIds -> Unit
                // The IDs of these runs are ambiguous; let the user choose, using the old lists.
                project.nameIdLayoutVersion == 0 && current.customNames.isNotEmpty() ->
                    pending.add(BackupPendingRecovery(project.iD, oldNames, names(current.database, legacyReload = true)))
                else -> remapRecoveredProject(project, oldNames, newNames)
            }
            project
        }
        return current.copy(database = database, projects = projects, pending = pending)
    }

    fun run(context: Context, settings: BabyNameSettings) {
        if (!settings.isLoaded || !BabyNameSettings.fileExists(context, BabyNameDatabase.DATABASE_PATH)) return
        try {
            val database = BabyNameSettings.readInternalFile(context, BabyNameDatabase.DATABASE_PATH)
            val merged = mergedDatabase(
                String(database, Charsets.UTF_8),
                BabyNameDatabase.readAsset(context, BabyNameDatabase.ORIGINAL_ASSET),
                BabyNameDatabase.readAsset(context, BabyNameDatabase.SUPPLEMENT_ASSET)
            ) ?: return
            val projects = context.fileList().mapNotNull(::projectFileName).distinct()
                .map { BackupRecoveryData.readLocalProject(File(context.filesDir, it)) }
            val (pending, history) = BackupRecoveryData.read(context.filesDir)
            val current = BackupSnapshot(
                database = database,
                nextOnRating = settings.nextOnRating,
                settingsVersion = settings.version,
                projects = projects,
                customNames = BabyNameDatabase.readCustomNames(context),
                judgmentMode = settings.judgmentMode,
                pending = pending,
                history = history,
                hideBelowRating = settings.hideBelowRating,
                sharedRuns = SharedRunStore.loadAll(context),
                defaultSort = settings.defaultSort
            )
            // Shared runs from other builds store names rather than IDs, so they can stay as they are.
            BackupRestoreTransaction.restore(
                context.filesDir, upgradeSnapshot(current, merged.toByteArray()), current,
                untouched = setOf("shared-runs")
            )
        } catch (e: RestoreUncertainException) {
            throw e
        } catch (e: Exception) {
            // The old data is untouched; try again on the next start.
            e.printStackTrace()
        }
    }
}
