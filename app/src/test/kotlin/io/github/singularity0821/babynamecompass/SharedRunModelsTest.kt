/*
 * Copyright (C) 2025 Baby Name Developers
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.singularity0821.babynamecompass

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.UUID

class SharedRunModelsTest {
    @Test
    fun invitationAndRatingPacketsRoundTripAndUnlockResultsAfterBothFinish() {
        val manifest = manifest()
        val creator = SharedRunSession.create(manifest)
        val hostRated = creator.rate(manifest.candidates[0].id, 7f, Reaction.LOVE).markFinished()
        val invitation = SharedRunCodec.decodePacket(
            SharedRunCodec.encodePacket(hostRated.invitationPacket())
        )
        assertFalse(invitation.ratingsIncluded)
        assertTrue(invitation.sender.ratings.isEmpty())
        val partner = SharedRunSession.join(invitation, "Parent 2", creator.pairingSecret)
        val joined = hostRated.merge(
            SharedRunCodec.decodePacket(
                SharedRunCodec.encodePacket(partner.packet(includeManifest = true, includeRatings = false))
            )
        ).session

        assertEquals(manifest.candidates.map { it.id }, partner.manifest.candidates.map { it.id })
        assertFalse(joined.readyForResults())
        val hiddenStatus = joined.packet()
        assertFalse(hiddenStatus.ratingsIncluded)
        assertTrue(hiddenStatus.sender.ratings.isEmpty())

        val partnerWithCreatorStatus = partner.merge(
            SharedRunCodec.decodePacket(
                SharedRunCodec.encodePacket(hiddenStatus)
            )
        ).session
        assertFalse(partnerWithCreatorStatus.readyForResults())
        assertTrue(partnerWithCreatorStatus.partnerState?.ratings?.isEmpty() == true)

        val partnerFinished = partnerWithCreatorStatus
            .rate(manifest.candidates[0].id, 5f)
            .markFinished()
        val bothFinished = joined.merge(
            SharedRunCodec.decodePacket(
                SharedRunCodec.encodePacket(partnerFinished.packet())
            )
        ).session
        val partnerWithResults = partnerFinished.merge(
            SharedRunCodec.decodePacket(SharedRunCodec.encodePacket(bothFinished.packet()))
        ).session

        assertTrue(bothFinished.readyForResults())
        assertEquals(SharedMatchCategory.MUTUAL_LIKE, bothFinished.matches().single().category)
        assertEquals(SharedMatchCategory.MUTUAL_LIKE, partnerWithResults.matches().single().category)
        assertEquals(bothFinished, SharedRunCodec.decodeSession(SharedRunCodec.encodeSession(bothFinished)))
    }

    @Test
    fun editedRatingsCanBeResyncedAfterPreviousResultsWereShared() {
        val manifest = manifest()
        val candidateId = manifest.candidates.single().id
        val creator = SharedRunSession.create(manifest)
        val partner = SharedRunSession.join(
            creator.invitationPacket(),
            "Parent 2",
            creator.pairingSecret
        )
        var hostSession = creator.merge(
            partner.packet(includeManifest = true, includeRatings = false)
        ).session
        var partnerSession = partner.merge(hostSession.packet(includeRatings = false)).session

        hostSession = hostSession.rate(candidateId, 5f).markFinished()
        partnerSession = partnerSession.rate(candidateId, 5f).markFinished()
        hostSession = hostSession.merge(partnerSession.packet(includeRatings = false)).session
        partnerSession = partnerSession.merge(hostSession.packet(includeRatings = false)).session
        hostSession = hostSession.merge(partnerSession.packet()).session
        partnerSession = partnerSession.merge(hostSession.packet()).session

        assertTrue(hostSession.readyForResults())
        val editedPartnerSession = partnerSession.rate(candidateId, 6f).markFinished()
        val hostWithPartnerProgress = hostSession.merge(
            editedPartnerSession.packet(includeRatings = false)
        ).session
        val hostStateFromFailedOlderSync = hostSession.copy(
            participantStates = hostSession.participantStates + (
                editedPartnerSession.localParticipantId to editedPartnerSession.localState.copy(
                    ratings = hostSession.partnerState!!.ratings
                )
                )
        )

        assertTrue(hostWithPartnerProgress.partnerState?.ratings?.isEmpty() == true)
        val partnerWithHostRatings = editedPartnerSession.merge(
            hostWithPartnerProgress.packet()
        ).session
        val fullySynced = hostWithPartnerProgress.merge(partnerWithHostRatings.packet()).session

        assertEquals(
            6f,
            requireNotNull(fullySynced.partnerState?.ratings?.get(candidateId)?.value),
            0f
        )
        val recoveredAfterFailedSync = hostStateFromFailedOlderSync.merge(
            editedPartnerSession.packet()
        ).session
        assertEquals(
            6f,
            requireNotNull(recoveredAfterFailedSync.partnerState?.ratings?.get(candidateId)?.value),
            0f
        )
    }

    @Test
    fun manifestRoundTripsWithMoreThan32OriginsForACandidate() {
        val base = manifest(candidateCount = 72)
        val expanded = base.copy(
            candidates = base.candidates.mapIndexed { index, candidate ->
                if (index == 0) {
                    candidate.copy(
                        origins = (1..33).map { originIndex ->
                            SharedRunOrigin("Origin $originIndex", BabyName.Gender.UNISEX)
                        }
                    )
                } else {
                    candidate
                }
            }
        )

        assertEquals(
            expanded,
            SharedRunCodec.decodeManifest(SharedRunCodec.encodeManifest(expanded))
        )
    }

    @Test
    fun reviewCandidatesKeepSyntheticUiIdsSeparateFromSharedIds() {
        val runManifest = manifest(candidateCount = 2)

        val reviewCandidates = sharedRunReviewCandidates(runManifest)

        assertEquals(listOf(0, 1), reviewCandidates.map { it.reviewId })
        assertEquals(runManifest.candidates.map { it.id }, reviewCandidates.map { it.candidateId })
        assertEquals(runManifest.candidates.map { it.name }, reviewCandidates.map { it.name.name })
        assertEquals("Origin", reviewCandidates.first().name.origins.single().name)
    }

    @Test
    fun sourceProjectLinkPersistsLocallyButIsNotIncludedInPackets() {
        val sourceProjectId = UUID.randomUUID().toString()
        val session = SharedRunSession.create(manifest(), sourceProjectId)

        assertEquals(
            session,
            SharedRunCodec.decodeSession(SharedRunCodec.encodeSession(session))
        )
        val legacySessionJson = JSONObject(
            String(SharedRunCodec.encodeSession(session), StandardCharsets.UTF_8)
        ).apply {
            remove("sourceProjectId")
        }
        assertEquals(
            session.copy(sourceProjectId = null),
            SharedRunCodec.decodeSession(legacySessionJson.toString().toByteArray(StandardCharsets.UTF_8))
        )
        assertFalse(
            String(
                SharedRunCodec.encodePacket(session.packet()),
                StandardCharsets.UTF_8
            ).contains(sourceProjectId)
        )
    }

    @Test
    fun sharingAnExistingProjectReusesItsSavedSession() {
        val projectId = UUID.randomUUID().toString()
        val existing = SharedRunSession.create(manifest(), projectId)
        val unrelated = SharedRunSession.create(manifest())

        assertEquals(existing, sharedRunForSourceProject(listOf(unrelated, existing), projectId))
        assertEquals(null, sharedRunForSourceProject(listOf(unrelated), projectId))
    }

    @Test
    fun sharingProjectImportsRatingsForCurrentCandidatesWithoutChangingProject() {
        val project = BabyNameProject().apply {
            nexts = listOf(14, 8, 14)
            scores = hashMapOf(14 to 7f, 8 to 0f, 99 to 5f)
        }
        val before = HashMap(project.scores)
        val sharedManifest = manifest(candidateCount = 2)

        val session = sharedRunSessionFromProject(project, sharedManifest, listOf(14, 8))

        assertEquals(2, session.localState.ratedCount)
        assertEquals(
            listOf(7f, 0f),
            sharedManifest.candidates.map { session.localState.ratings.getValue(it.id).value }
        )
        assertEquals(2L, session.localState.revision)
        assertEquals(before, project.scores)
    }

    @Test
    fun mergeIgnoresOldPacketsAndReportsConflictingRevisions() {
        val manifest = manifest()
        val creator = SharedRunSession.create(manifest)
        val partner = SharedRunSession.join(
            creator.invitationPacket(),
            "Parent 2",
            creator.pairingSecret
        )
        val joined = creator.merge(partner.packet(includeManifest = true)).session.markFinished()
        val candidateId = manifest.candidates.first().id
        val firstEdit = SharedRunPacket(
            sessionId = manifest.id,
            sender = partner.localState.copy(
                revision = 1,
                ratings = emptyMap()
            ),
            ratingsIncluded = false
        )
        val latest = SharedRunPacket(
            sessionId = manifest.id,
            sender = partner.localState.copy(
                revision = 2,
                finished = true,
                ratings = mapOf(candidateId to SharedRunRating(7f, Reaction.LOVE, 2))
            )
        )

        val received = joined.merge(latest).session
        val ignored = received.merge(firstEdit)
        assertFalse(ignored.changed)
        assertEquals(
            7f,
            requireNotNull(ignored.session.partnerState?.ratings?.get(candidateId)?.value),
            0f
        )

        val conflict = latest.copy(
            sender = latest.sender.copy(
                ratings = latest.sender.ratings + (
                    candidateId to SharedRunRating(6f, null, latest.sender.revision)
                    )
            )
        )
        assertFailsWith<IllegalArgumentException> { received.merge(conflict) }
    }

    @Test
    fun matchesSeparateMutualLikesMaybesAndOneSidedLikes() {
        val manifest = manifest(candidateCount = 4)
        val creator = SharedRunSession.create(manifest)
        val partner = SharedRunSession.join(
            creator.invitationPacket(),
            "Parent 2",
            creator.pairingSecret
        )
        val guest = partner
        var host = creator.merge(partner.packet(includeManifest = true)).session
        host = host.rate(manifest.candidates[0].id, 7f, Reaction.LOVE)
            .rate(manifest.candidates[1].id, 4f, Reaction.MAYBE)
            .rate(manifest.candidates[2].id, 6f)
            .rate(manifest.candidates[3].id, 2f)
            .markFinished()
        val guestState = guest.localState.copy(
            revision = 5,
            finished = true,
            ratings = mapOf(
                manifest.candidates[0].id to SharedRunRating(5f, null, 1),
                manifest.candidates[1].id to SharedRunRating(4f, Reaction.MAYBE, 2),
                manifest.candidates[2].id to SharedRunRating(1f, Reaction.PASS, 3),
                manifest.candidates[3].id to SharedRunRating(3f, null, 4)
            )
        )
        val merged = host.merge(
            SharedRunPacket(manifest.id, guestState)
        ).session

        assertTrue(merged.readyForResults())
        assertEquals(
            listOf(
                SharedMatchCategory.MUTUAL_LIKE,
                SharedMatchCategory.MUTUAL_MAYBE,
                SharedMatchCategory.ONE_SIDED
            ),
            merged.matches().map { it.category }
        )
    }

    private fun manifest(candidateCount: Int = 1): SharedRunManifest = SharedRunManifest(
        id = UUID.randomUUID().toString(),
        title = "Test run",
        createdAtMillis = 1,
        owner = SharedRunParticipant(UUID.randomUUID().toString(), "Parent 1"),
        candidates = (1..candidateCount).map { index ->
            SharedRunCandidate(
                id = UUID.randomUUID().toString(),
                name = "Name $index",
                origins = listOf(SharedRunOrigin("Origin", BabyName.Gender.UNISEX))
            )
        }
    )

    private inline fun <reified T : Throwable> assertFailsWith(block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            if (error is T) return
            throw AssertionError("Expected ${T::class.java.simpleName}, got ${error::class.java.simpleName}", error)
        }
        throw AssertionError("Expected ${T::class.java.simpleName}")
    }
}
