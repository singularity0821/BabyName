/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseImportTest {
    @Test
    fun readsShortStreamChunksAndClosesTheStream() {
        val expected = "database;France:F;\n".toByteArray()
        var offset = 0
        var closed = false
        val input = object : InputStream() {
            override fun read(): Int =
                if (offset >= expected.size) -1 else expected[offset++].toInt() and 0xff

            override fun read(buffer: ByteArray, start: Int, length: Int): Int {
                if (offset >= expected.size) return -1
                val count = minOf(2, length, expected.size - offset)
                expected.copyInto(buffer, start, offset, offset + count)
                offset += count
                return count
            }

            override fun close() {
                closed = true
            }
        }

        assertArrayEquals(expected, readStreamFully(input))
        assertTrue(closed)
    }

    @Test
    fun readsAnEmptyStreamWithoutNeedingReportedSizeMetadata() {
        var closed = false
        val input = object : InputStream() {
            override fun read(): Int = -1
            override fun close() {
                closed = true
            }
        }

        assertArrayEquals(byteArrayOf(), readStreamFully(input))
        assertTrue(closed)
    }
}
