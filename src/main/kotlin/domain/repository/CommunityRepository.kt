package com.simbiri.domain.repository

import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.Page
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.community.Community
import com.simbiri.domain.model.community.CommunityJoinRequest
import com.simbiri.domain.model.community.CommunityMember
import com.simbiri.domain.model.community.CommunityMemberAssignment
import com.simbiri.domain.model.community.CommunityParticipantRole
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Defines persistence operations for the Community aggregate and its
 * memberships.
 *
 * The repository accepts typed domain values only. HTTP strings, DTOs,
 * request parsing, and response behavior belong to presentation.
 */
interface CommunityRepository {

    // Community operations

    suspend fun getCommunities(
        approved: Boolean? = null,
        ownerId: UserId? = null,
        page: Page,
    ): ResultType<List<Community>, DataError>

    suspend fun getCommunityById(
        communityId: CommunityId,
    ): ResultType<Community, DataError>

    suspend fun createCommunity(
        community: Community,
    ): ResultType<Unit, DataError>

    suspend fun updateCommunity(
        community: Community,
    ): ResultType<Unit, DataError>

    suspend fun createCommunities(
        communities: List<Community>,
    ): ResultType<Unit, DataError>

    suspend fun deleteCommunityById(
        communityId: CommunityId,
    ): ResultType<Unit, DataError>

    // Membership operations

    suspend fun getMembers(
        communityId: CommunityId,
        page: Page,
    ): ResultType<List<CommunityMember>, DataError>

    /**
     * Returns NotFound when the user is not a member of the community.
     */
    suspend fun getMember(
        communityId: CommunityId,
        userId: UserId,
    ): ResultType<CommunityMember, DataError>

    suspend fun addMember(
        communityId: CommunityId,
        userId: UserId,
        role: CommunityParticipantRole,
    ): ResultType<Unit, DataError>

    suspend fun updateMemberRole(
        communityId: CommunityId,
        userId: UserId,
        role: CommunityParticipantRole,
    ): ResultType<Unit, DataError>

    suspend fun addMembers(
        communityId: CommunityId,
        assignments: List<CommunityMemberAssignment>,
    ): ResultType<Unit, DataError>

    suspend fun removeMember(
        communityId: CommunityId,
        userId: UserId,
    ): ResultType<Unit, DataError>

    // Join requests

    /**
     * Returns DuplicateResource when the user already has a pending request.
     */
    suspend fun createJoinRequest(
        communityId: CommunityId,
        userId: UserId,
    ): ResultType<Unit, DataError>

    /**
     * Returns pending requests, oldest first.
     */
    suspend fun getJoinRequests(
        communityId: CommunityId,
    ): ResultType<List<CommunityJoinRequest>, DataError>

    /**
     * Atomically replaces a pending request with a MEMBER membership.
     */
    suspend fun approveJoinRequest(
        communityId: CommunityId,
        userId: UserId,
    ): ResultType<Unit, DataError>

    suspend fun deleteJoinRequest(
        communityId: CommunityId,
        userId: UserId,
    ): ResultType<Unit, DataError>
}
