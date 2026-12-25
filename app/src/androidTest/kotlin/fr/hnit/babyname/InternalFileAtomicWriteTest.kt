/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package fr.hnit.babyname

import android.content.ContextWrapper
import android.util.AtomicFile
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import java.util.UUID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InternalFileAtomicWriteTest {
    @Test
    fun failedReplacementPreservesTheExistingFile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, "atomic-write-test-${UUID.randomUUID()}")
        check(root.mkdir())
        val destination = File(root, "database.csv")
        val original = "old database".toByteArray()
        destination.writeBytes(original)

        try {
            try {
                BabyNameSettings.writeInternalFile(destination) { output ->
                    output.write("partial replacement".toByteArray())
                    throw IOException("simulated write failure")
                }
                throw AssertionError("Expected the replacement to fail")
            } catch (_: IOException) {
            }

            assertArrayEquals(original, destination.readBytes())
        } finally {
            check(root.deleteRecursively())
        }
    }

    @Test
    fun interruptedReplacementCanReadThePreviousFile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, "atomic-recovery-test-${UUID.randomUUID()}")
        check(root.mkdir())
        val destination = File(root, "database.csv")
        val original = "old database".toByteArray()
        destination.writeBytes(original)
        val testContext = object : ContextWrapper(context) {
            override fun getFilesDir(): File = root
        }

        try {
            AtomicFile(destination).startWrite().apply {
                write("partial replacement".toByteArray())
                close()
            }
            check(destination.delete())

            assertTrue(BabyNameSettings.fileExists(testContext, "database.csv"))
            assertArrayEquals(original, BabyNameSettings.readInternalFile(testContext, "database.csv"))
            assertArrayEquals(original, destination.readBytes())
        } finally {
            check(root.deleteRecursively())
        }
    }
}
