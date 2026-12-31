/*
* Copyright (C) 2025 Baby Name Developers
* SPDX-License-Identifier: GPL-3.0-or-later
*/

package io.github.singularity0821.babynamecompass

import java.io.Serializable

// Kept only so Java serialization can read older projects and backup history.
internal data class RemovedName(
    val score: Float?,
    val position: Int,
    // Kept for Java serialization compatibility with older saved runs.
    val reaction: Reaction? = null
) : Serializable {
    companion object {
        private const val serialVersionUID = 1L
    }
}
