package com.simbiri.domain.policy.community

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.community.Community
import com.simbiri.domain.model.community.CommunityMemberAssignment
import com.simbiri.domain.model.community.CommunityParticipantRole
import com.simbiri.domain.model.community.JoinPermission
import com.simbiri.domain.model.user.User
import com.simbiri.domain.util.DataError

/**
 * Pure authorization rules for changing communities and their memberships.
 *
 * The actor is an already-authenticated, persisted User. Community
 * administrators may perform every operation.
 *
 * Creating and joining communities requires a verified email address, because
 * that is where throwaway accounts could bother other people.
 */
object CommunityAccessPolicy {

    /**
     * Regular users may only create communities they will own.
     */
    fun validateCanCreate(
        actor: User,
        ownerId: UserId,
    ): DataError.Forbidden? {
        validateActiveActor(actor)?.let { return it }
        validateVerifiedEmail(actor)?.let { return it }

        return if (actor.canManageAnyCommunity || actor.id == ownerId) {
            null
        } else {
            forbidden("A community can only be created on behalf of the authenticated user.")
        }
    }

    /**
     * Covers settings, ownership transfer, deletion, and member roles.
     */
    fun validateCanManage(
        actor: User,
        community: Community,
    ): DataError.Forbidden? {
        validateActiveActor(actor)?.let { return it }

        return if (actor.canManageAnyCommunity || actor.id == community.ownerId) {
            null
        } else {
            forbidden("Only the community owner may perform this operation.")
        }
    }

    /**
     * - Owners may add any role.
     * - Moderators may add ordinary members.
     * - Anyone may join an AUTO community as an ordinary member.
     */
    fun validateCanAddMember(
        actor: User,
        community: Community,
        actorRole: CommunityParticipantRole?,
        assignment: CommunityMemberAssignment,
    ): DataError.Forbidden? {
        validateActiveActor(actor)?.let { return it }

        if (validateCanManage(actor, community) == null) {
            return null
        }

        if (assignment.role != CommunityParticipantRole.MEMBER) {
            return forbidden("Only the community owner may assign the ${assignment.role} role.")
        }

        if (assignment.userId == actor.id) {
            validateVerifiedEmail(actor)?.let { return it }
        }

        val isJoiningOpenCommunity = assignment.userId == actor.id &&
                community.joinPermission == JoinPermission.AUTO

        return if (actorRole == CommunityParticipantRole.MODERATOR || isJoiningOpenCommunity) {
            null
        } else {
            forbidden("Adding this member requires the community owner or a moderator.")
        }
    }

    /**
     * - Owners may remove anyone.
     * - Moderators may remove ordinary members.
     * - Anyone may leave.
     *
     * Removal of the recorded owner is rejected by the repository.
     */
    fun validateCanRemoveMember(
        actor: User,
        community: Community,
        actorRole: CommunityParticipantRole?,
        targetUserId: UserId,
        targetRole: CommunityParticipantRole,
    ): DataError.Forbidden? {
        validateActiveActor(actor)?.let { return it }

        val isLeaving = actor.id == targetUserId
        val isModeratingMember = actorRole == CommunityParticipantRole.MODERATOR &&
                targetRole == CommunityParticipantRole.MEMBER

        return if (isLeaving || isModeratingMember || validateCanManage(actor, community) == null) {
            null
        } else {
            forbidden("Removing this member requires the community owner or a suitable moderator.")
        }
    }

    /**
     * Open communities are joined directly, so only APPROVAL communities
     * accept requests.
     */
    fun validateCanRequestToJoin(
        actor: User,
        community: Community,
        actorRole: CommunityParticipantRole?,
    ): DataError? =
        validateActiveActor(actor) ?: validateVerifiedEmail(actor) ?: when {
            actorRole != null || actor.id == community.ownerId ->
                DataError.Conflict("The user is already a member of this community.")

            community.joinPermission != JoinPermission.APPROVAL ->
                DataError.Conflict("This community does not require approval. Join it directly.")

            else -> null
        }

    /**
     * Owners and moderators see, approve, and reject join requests.
     */
    fun validateCanReviewJoinRequests(
        actor: User,
        community: Community,
        actorRole: CommunityParticipantRole?,
    ): DataError.Forbidden? {
        validateActiveActor(actor)?.let { return it }

        return if (
            actorRole == CommunityParticipantRole.MODERATOR ||
            validateCanManage(actor, community) == null
        ) {
            null
        } else {
            forbidden("Reviewing join requests requires the community owner or a moderator.")
        }
    }

    private fun validateActiveActor(
        actor: User,
    ): DataError.Forbidden? =
        if (actor.id != null && actor.isActive) {
            null
        } else {
            forbidden("An active user account is required.")
        }

    private fun validateVerifiedEmail(
        actor: User,
    ): DataError.Forbidden? =
        if (actor.isEmailVerified) {
            null
        } else {
            DataError.Forbidden(
                message = "Confirm your email address before creating or joining communities.",
                code = "EMAIL_NOT_VERIFIED",
            )
        }

    private fun forbidden(
        reason: String,
    ): DataError.Forbidden =
        DataError.Forbidden(message = "Community authorization failed. $reason")
}
