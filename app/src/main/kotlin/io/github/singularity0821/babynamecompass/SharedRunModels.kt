/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import android.content.Context
import java.security.SecureRandom
import java.util.UUID

internal const val SHARED_RUN_PROTOCOL_VERSION = 1
internal const val MAX_SHARED_RUN_CANDIDATES = 100_000

internal data class SharedRunOrigin(
    val name: String,
    val gender: BabyName.Gender
)

internal data class SharedRunCandidate(
    val id: String,
    val name: String,
    val origins: List<SharedRunOrigin>
)

internal data class SharedRunParticipant(
    val id: String,
    val label: String
)

internal data class SharedRunManifest(
    val id: String,
    val title: String,
    val createdAtMillis: Long,
    val owner: SharedRunParticipant,
    val candidates: List<SharedRunCandidate>,
    val protocolVersion: Int = SHARED_RUN_PROTOCOL_VERSION
) {
    fun validate() {
        require(isUuid(id)) { "Invalid shared-run ID" }
        require(title.isNotBlank() && title.length <= 160) { "Invalid shared-run title" }
        require(createdAtMillis > 0) { "Invalid shared-run creation time" }
        require(protocolVersion == SHARED_RUN_PROTOCOL_VERSION) { "Unsupported shared-run version" }
        requireValidParticipant(owner)
        require(candidates.size in 1..MAX_SHARED_RUN_CANDIDATES) { "Invalid shared-run candidate count" }
        require(candidates.map { it.id }.distinct().size == candidates.size) { "Duplicate candidate ID" }
        candidates.forEach { candidate ->
            require(isUuid(candidate.id)) { "Invalid candidate ID" }
            require(candidate.name.isNotBlank() && candidate.name.length <= 256) { "Invalid candidate name" }
            candidate.origins.forEach { origin ->
                require(origin.name.isNotBlank() && origin.name.length <= 128) { "Invalid candidate origin" }
            }
        }
    }

    companion object {
        fun create(
            title: String,
            ownerLabel: String,
            names: List<BabyName>,
            nowMillis: Long = System.currentTimeMillis()
        ): SharedRunManifest {
            require(names.isNotEmpty()) { "A shared run needs at least one candidate" }
            val manifest = SharedRunManifest(
                id = UUID.randomUUID().toString(),
                title = title.trim(),
                createdAtMillis = nowMillis,
                owner = SharedRunParticipant(UUID.randomUUID().toString(), ownerLabel),
                candidates = names.map { name ->
                    SharedRunCandidate(
                        id = UUID.randomUUID().toString(),
                        name = name.name,
                        origins = name.origins.map { SharedRunOrigin(it.name, it.gender) }
                    )
                }
            )
            manifest.validate()
            return manifest
        }
    }
}

internal data class SharedRunRating(
    val value: Float?,
    val reaction: Reaction?,
    val revision: Long
) {
    fun validate() {
        require(revision > 0) { "Invalid rating revision" }
        if (value == null) {
            require(reaction == null) { "A cleared rating cannot have a reaction" }
        } else {
            require(isValidRatingCutoff(value)) { "Invalid shared-run rating" }
            require(reaction == null || reaction.toRating() == value) { "Reaction and rating do not match" }
        }
    }
}

internal data class SharedRunParticipantState(
    val participant: SharedRunParticipant,
    val revision: Long = 0,
    val finished: Boolean = false,
    val ratings: Map<String, SharedRunRating> = emptyMap()
) {
    fun validate(candidateIds: Set<String>) {
        requireValidParticipant(participant)
        require(revision >= 0) { "Invalid participant revision" }
        require(ratings.keys.all { isUuid(it) && it in candidateIds }) { "Rating references an unknown candidate" }
        ratings.values.forEach(SharedRunRating::validate)
        require(ratings.values.all { it.revision <= revision }) { "Rating revision is newer than participant state" }
    }

    val ratedCount: Int
        get() = ratings.values.count { it.value != null }
}

internal data class SharedRunPacket(
    val sessionId: String,
    val sender: SharedRunParticipantState,
    val manifest: SharedRunManifest? = null,
    val ratingsIncluded: Boolean = true,
    val protocolVersion: Int = SHARED_RUN_PROTOCOL_VERSION
)

internal data class SharedRunMergeResult(
    val session: SharedRunSession,
    val changed: Boolean
)

internal enum class SharedMatchCategory {
    MUTUAL_LIKE,
    MUTUAL_MAYBE,
    ONE_SIDED
}

internal data class SharedRunMatch(
    val candidate: SharedRunCandidate,
    val localRating: SharedRunRating,
    val partnerRating: SharedRunRating,
    val category: SharedMatchCategory
)

internal data class SharedRunSession(
    val manifest: SharedRunManifest,
    val localParticipantId: String,
    val participantStates: Map<String, SharedRunParticipantState>,
    val pairingSecret: String,
    val sourceProjectId: String? = null
) {
    init {
        require(localParticipantId in participantStates) { "Local participant is missing" }
    }

    val id: String get() = manifest.id
    val localState: SharedRunParticipantState get() = participantStates.getValue(localParticipantId)
    val partnerState: SharedRunParticipantState?
        get() = participantStates.values.firstOrNull { it.participant.id != localParticipantId }

    fun rate(
        candidateId: String,
        value: Float?,
        reaction: Reaction? = null
    ): SharedRunSession {
        require(manifest.candidates.any { it.id == candidateId }) { "Unknown shared-run candidate" }
        val nextRevision = localState.revision + 1
        val rating = SharedRunRating(value, reaction, nextRevision)
        rating.validate()
        val updatedState = localState.copy(
            revision = nextRevision,
            finished = false,
            ratings = localState.ratings + (candidateId to rating)
        )
        return copy(participantStates = participantStates + (localParticipantId to updatedState))
    }

    fun markFinished(): SharedRunSession {
        if (localState.finished) return this
        val updatedState = localState.copy(revision = localState.revision + 1, finished = true)
        return copy(participantStates = participantStates + (localParticipantId to updatedState))
    }

    fun reopenRatings(): SharedRunSession {
        if (!localState.finished) return this
        val updatedState = localState.copy(revision = localState.revision + 1, finished = false)
        return copy(participantStates = participantStates + (localParticipantId to updatedState))
    }

    fun progress(participantId: String): Pair<Int, Int> {
        val state = participantStates[participantId] ?: return 0 to manifest.candidates.size
        return state.ratedCount to manifest.candidates.size
    }

    fun readyForResults(): Boolean =
        participantStates.size == 2 && participantStates.values.all { it.finished }

    fun invitationPacket(): SharedRunPacket = SharedRunPacket(
        sessionId = id,
        sender = SharedRunParticipantState(manifest.owner),
        manifest = manifest,
        ratingsIncluded = false
    )

    fun packet(
        includeManifest: Boolean = false,
        includeRatings: Boolean = readyForResults()
    ): SharedRunPacket = SharedRunPacket(
        sessionId = id,
        sender = localState.copy(ratings = if (includeRatings) localState.ratings else emptyMap()),
        manifest = if (includeManifest) manifest else null,
        ratingsIncluded = includeRatings
    )

    fun merge(packet: SharedRunPacket): SharedRunMergeResult {
        require(packet.protocolVersion == SHARED_RUN_PROTOCOL_VERSION) { "Unsupported sync packet version" }
        require(packet.sessionId == id) { "This sync packet belongs to another shared run" }
        packet.manifest?.let {
            it.validate()
            require(it == manifest) { "Shared-run candidate list does not match" }
        }
        val senderId = packet.sender.participant.id
        require(senderId != localParticipantId) { "Cannot import your own ratings" }
        require(packet.ratingsIncluded || packet.sender.ratings.isEmpty()) {
            "A private sync packet cannot contain ratings"
        }
        val candidateIds = manifest.candidates.map { it.id }.toSet()
        packet.sender.validate(candidateIds)

        val current = participantStates[senderId]
        if (current == null) {
            require(participantStates.size == 1 && packet.manifest == manifest) {
                "A new participant must join using the shared-run invitation"
            }
            require(!packet.ratingsIncluded && packet.sender.ratings.isEmpty()) {
                "A new participant cannot send ratings while joining"
            }
            return SharedRunMergeResult(
                copy(participantStates = participantStates + (senderId to packet.sender)),
                changed = true
            )
        }
        if (packet.sender.revision < current.revision) {
            return SharedRunMergeResult(this, changed = false)
        }
        if (packet.sender.revision == current.revision) {
            require(
                packet.sender.copy(ratings = current.ratings) == current
            ) { "Conflicting shared-run revision" }
            if (!packet.ratingsIncluded) return SharedRunMergeResult(this, changed = false)
            require(localState.finished && packet.sender.finished) {
                "Ratings cannot be exchanged until both participants finish"
            }
            require(current.ratings.all { (candidateId, rating) ->
                val incomingRating = packet.sender.ratings[candidateId]
                incomingRating == rating ||
                    (incomingRating != null && incomingRating.revision > rating.revision)
            }) { "Conflicting shared-run rating data" }
            if (packet.sender.ratings == current.ratings) return SharedRunMergeResult(this, changed = false)
            return SharedRunMergeResult(
                copy(participantStates = participantStates + (senderId to packet.sender)),
                changed = true
            )
        }
        require(!packet.ratingsIncluded || (localState.finished && packet.sender.finished)) {
            "Ratings cannot be exchanged until both participants finish"
        }
        val mergedSender = if (packet.ratingsIncluded) packet.sender else
            packet.sender.copy(ratings = emptyMap())
        return SharedRunMergeResult(
            copy(participantStates = participantStates + (senderId to mergedSender)),
            changed = true
        )
    }

    fun matches(): List<SharedRunMatch> {
        val partner = partnerState ?: return emptyList()
        return manifest.candidates.mapNotNull { candidate ->
            val own = localState.ratings[candidate.id]?.takeIf { it.value != null } ?: return@mapNotNull null
            val theirs = partner.ratings[candidate.id]?.takeIf { it.value != null } ?: return@mapNotNull null
            val ownScore = requireNotNull(own.value)
            val partnerScore = requireNotNull(theirs.value)
            val category = when {
                ownScore >= MUTUAL_LIKE_THRESHOLD && partnerScore >= MUTUAL_LIKE_THRESHOLD ->
                    SharedMatchCategory.MUTUAL_LIKE
                ownScore in MAYBE_RANGE && partnerScore in MAYBE_RANGE ->
                    SharedMatchCategory.MUTUAL_MAYBE
                ownScore >= MUTUAL_LIKE_THRESHOLD || partnerScore >= MUTUAL_LIKE_THRESHOLD ->
                    SharedMatchCategory.ONE_SIDED
                else -> return@mapNotNull null
            }
            SharedRunMatch(candidate, own, theirs, category)
        }.sortedWith(
            compareBy<SharedRunMatch> { it.category.ordinal }
                .thenByDescending { minOf(it.localRating.value ?: 0f, it.partnerRating.value ?: 0f) }
                .thenByDescending { (it.localRating.value ?: 0f) + (it.partnerRating.value ?: 0f) }
                .thenBy { it.candidate.name.lowercase() }
        )
    }

    companion object {
        const val MUTUAL_LIKE_THRESHOLD = 5f
        private val MAYBE_RANGE = 3.5f..4.5f

        fun create(
            manifest: SharedRunManifest,
            sourceProjectId: String? = null
        ): SharedRunSession {
            manifest.validate()
            val ownerState = SharedRunParticipantState(manifest.owner)
            return SharedRunSession(
                manifest = manifest,
                localParticipantId = manifest.owner.id,
                participantStates = mapOf(manifest.owner.id to ownerState),
                pairingSecret = createPairingSecret(),
                sourceProjectId = sourceProjectId
            )
        }

        fun join(
            invitation: SharedRunPacket,
            participantLabel: String,
            pairingSecret: String = createPairingSecret()
        ): SharedRunSession {
            require(invitation.protocolVersion == SHARED_RUN_PROTOCOL_VERSION) { "Unsupported invitation version" }
            val manifest = requireNotNull(invitation.manifest) { "Invitation is missing its candidate list" }
            manifest.validate()
            require(invitation.sessionId == manifest.id && invitation.sender.participant == manifest.owner) {
                "Invalid shared-run invitation"
            }
            require(invitation.sender.revision == 0L && invitation.sender.ratings.isEmpty() &&
                !invitation.sender.finished) { "An invitation cannot contain ratings" }
            require(pairingSecret.matches(Regex("[0-9a-f]{64}"))) { "Invalid pairing secret" }
            val local = SharedRunParticipant(UUID.randomUUID().toString(), participantLabel)
            val localState = SharedRunParticipantState(local)
            invitation.sender.validate(manifest.candidates.map { it.id }.toSet())
            require(!invitation.ratingsIncluded && invitation.sender.ratings.isEmpty()) {
                "An invitation cannot contain ratings"
            }
            return SharedRunSession(
                manifest = manifest,
                localParticipantId = local.id,
                participantStates = mapOf(
                    invitation.sender.participant.id to invitation.sender,
                    local.id to localState
                ),
                pairingSecret = pairingSecret
            )
        }
    }
}

internal fun sharedRunForSourceProject(
    sessions: List<SharedRunSession>,
    projectId: String
): SharedRunSession? = sessions.firstOrNull { it.sourceProjectId == projectId }

internal fun sharedRunManifestFromProject(
    project: BabyNameProject,
    context: Context,
    ownerLabel: String = context.getString(R.string.shared_run_parent_one)
): SharedRunManifest {
    project.migrateLegacyRatings()
    val names = project.nexts.distinct().map { id -> MainActivity.database.getName(id) }
    return SharedRunManifest.create(project.getDisplayTitle(context), ownerLabel, names)
}

internal fun sharedRunSessionFromProject(
    project: BabyNameProject,
    manifest: SharedRunManifest,
    candidateProjectIds: List<Int>
): SharedRunSession {
    val candidateIds = manifest.candidates.map { it.id }
    require(candidateProjectIds.size == candidateIds.size) {
        "Shared-run candidates do not match the saved shortlist"
    }
    val session = SharedRunSession.create(manifest, project.iD)
    var revision = 0L
    val ratings = candidateProjectIds.mapIndexedNotNull { index, projectId ->
        project.scores[projectId]?.let { value ->
            revision++
            candidateIds[index] to SharedRunRating(value, null, revision)
        }
    }.toMap()
    val localState = session.localState.copy(revision = revision, ratings = ratings)
    return session.copy(participantStates = mapOf(localState.participant.id to localState))
}

internal data class SharedRunReviewCandidate(
    val reviewId: Int,
    val candidateId: String,
    val name: BabyName
)

internal fun sharedRunReviewCandidates(manifest: SharedRunManifest): List<SharedRunReviewCandidate> =
    manifest.candidates.mapIndexed { index, candidate ->
        SharedRunReviewCandidate(
            reviewId = index,
            candidateId = candidate.id,
            name = BabyName(
                id = index,
                name = candidate.name,
                origins = candidate.origins.map { origin ->
                    BabyName.Origin(origin.name, origin.gender, null)
                }.toTypedArray()
            )
        )
    }

private fun requireValidParticipant(participant: SharedRunParticipant) {
    require(isUuid(participant.id)) { "Invalid participant ID" }
    require(participant.label.isNotBlank() && participant.label.length <= 80) { "Invalid participant label" }
}

internal fun isUuid(value: String): Boolean =
    try {
        UUID.fromString(value).toString() == value.lowercase()
    } catch (_: IllegalArgumentException) {
        false
    }

internal fun createPairingSecret(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
