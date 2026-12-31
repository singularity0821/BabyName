/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class SharedRunBackupPersistenceTest {
    @Test
    fun restoredBackupReplacesPersistedSharedRuns() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SharedRunStore.applyPendingRestore(context)
        val previousSessions = SharedRunStore.loadAll(context)
        val previous = createSession("Previous")
        val restored = createSession("Restored").let {
            it.rate(it.manifest.candidates.single().id, 7f, Reaction.LOVE).markFinished()
        }
        val stateFile = File(context.filesDir, SharedRunStore.BACKUP_STATE_FILE)

        try {
            SharedRunStore.save(context, previous)
            stateFile.writeBytes(SharedRunCodec.encodeSessions(listOf(restored)))
            SharedRunStore.applyPendingRestore(context)

            assertEquals(listOf(restored.id), SharedRunStore.loadAll(context).map { it.id })
            assertEquals(restored, SharedRunStore.load(context, restored.id))
            assertFalse(stateFile.exists())
        } finally {
            if (stateFile.exists()) {
                stateFile.writeBytes(SharedRunCodec.encodeSessions(previousSessions))
                SharedRunStore.applyPendingRestore(context)
            } else {
                SharedRunStore.replaceAll(context, previousSessions)
            }
        }
    }

    @Test
    fun deletingSharedRunRemovesOnlyTheSelectedRun() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SharedRunStore.applyPendingRestore(context)
        val previousSessions = SharedRunStore.loadAll(context)
        val retained = createSession("Retained")
        val deleted = createSession("Deleted")

        try {
            SharedRunStore.replaceAll(context, listOf(retained, deleted))
            SharedRunStore.delete(context, deleted.id)

            assertNull(SharedRunStore.load(context, deleted.id))
            assertEquals(listOf(retained.id), SharedRunStore.loadAll(context).map { it.id })
            assertFalse(File(context.filesDir, "shared-runs/${deleted.id}.manifest.json").exists())
        } finally {
            SharedRunStore.replaceAll(context, previousSessions)
        }
    }

    private fun createSession(title: String): SharedRunSession {
        val manifest = SharedRunManifest.create(
            title,
            "Parent 1",
            listOf(BabyName(0, "Ava", emptyArray()))
        )
        return SharedRunSession.create(manifest, UUID.randomUUID().toString())
    }
}
