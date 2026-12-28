package com.simbiri.domain.policy.community

import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.community.Community
import com.simbiri.domain.model.community.CommunityMemberAssignment
import com.simbiri.domain.model.community.CommunityParticipantRole
import com.simbiri.domain.model.community.CommunityParticipantRole.MEMBER
import com.simbiri.domain.model.community.CommunityParticipantRole.MODERATOR
import com.simbiri.domain.model.community.CommunityParticipantRole.OWNER
import com.simbiri.domain.model.community.JoinPermission
import com.simbiri.domain.model.user.User
import com.simbiri.domain.model.user.UserType
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CommunityAccessPolicyTest {

    private val owner = user()
    private val outsider = user()
    private val otherId = UserId(UUID.randomUUID())

    @Test
    fun `only the owner and administrators manage a community`() {
        val community = community()

        assertNull(CommunityAccessPolicy.validateCanManage(owner, community))
        assertNotNull(CommunityAccessPolicy.validateCanManage(owner.copy(isActive = false), community))

        UserType.entries.forEach { type ->
            val allowed = CommunityAccessPolicy.validateCanManage(outsider.copy(type = type), community) == null
            assertEquals(type == UserType.ADMIN_EXEC || type == UserType.DEV, allowed, "type=$type")
        }
    }

    @Test
    fun `regular users only create communities for themselves`() {
        assertNull(CommunityAccessPolicy.validateCanCreate(outsider, requireNotNull(outsider.id)))
        assertNotNull(CommunityAccessPolicy.validateCanCreate(outsider, otherId))
        assertNull(CommunityAccessPolicy.validateCanCreate(outsider.copy(type = UserType.DEV), otherId))
    }

    @Test
    fun `users may join only open communities and only as members`() {
        val self = requireNotNull(outsider.id)

        assertEquals(true, canAdd(JoinPermission.AUTO, null, self, MEMBER))
        assertEquals(false, canAdd(JoinPermission.AUTO, null, self, MODERATOR))
        assertEquals(false, canAdd(JoinPermission.AUTO, null, self, OWNER))
        assertEquals(false, canAdd(JoinPermission.AUTO, null, otherId, MEMBER))
        assertEquals(false, canAdd(JoinPermission.AUTO, MEMBER, otherId, MEMBER))
        assertEquals(false, canAdd(JoinPermission.APPROVAL, null, self, MEMBER))
    }

    @Test
    fun `moderators add and remove only ordinary members`() {
        assertEquals(true, canAdd(JoinPermission.APPROVAL, MODERATOR, otherId, MEMBER))
        assertEquals(false, canAdd(JoinPermission.APPROVAL, MODERATOR, otherId, MODERATOR))

        assertEquals(true, canRemove(MODERATOR, otherId, MEMBER))
        assertEquals(false, canRemove(MODERATOR, otherId, MODERATOR))
        assertEquals(false, canRemove(MODERATOR, otherId, OWNER))
    }

    @Test
    fun `members may leave but not remove others`() {
        assertEquals(true, canRemove(MEMBER, requireNotNull(outsider.id), MEMBER))
        assertEquals(false, canRemove(MEMBER, otherId, MEMBER))
        assertEquals(false, canRemove(null, otherId, MEMBER))
    }

    private fun canAdd(
        joinPermission: JoinPermission,
        actorRole: CommunityParticipantRole?,
        userId: UserId,
        role: CommunityParticipantRole,
    ): Boolean = CommunityAccessPolicy.validateCanAddMember(
        actor = outsider,
        community = community(joinPermission),
        actorRole = actorRole,
        assignment = CommunityMemberAssignment(userId, role),
    ) == null

    private fun canRemove(
        actorRole: CommunityParticipantRole?,
        targetUserId: UserId,
        targetRole: CommunityParticipantRole,
    ): Boolean = CommunityAccessPolicy.validateCanRemoveMember(
        actor = outsider,
        community = community(),
        actorRole = actorRole,
        targetUserId = targetUserId,
        targetRole = targetRole,
    ) == null

    private fun community(
        joinPermission: JoinPermission = JoinPermission.AUTO,
    ): Community = Community(
        id = CommunityId(UUID.randomUUID()),
        ownerId = requireNotNull(owner.id),
        name = "Quiet Sketchers",
        description = "A calm drawing group.",
        profileUrl = null,
        memberCount = 1,
        joinPermission = joinPermission,
        chatBackgroundUrl = null,
        tagline = "Draw slowly",
        privateEvents = true,
        privatePosts = true,
        category = null,
        approved = false,
        socialLinks = emptyList(),
    )

    private fun user(): User = User(
        id = UserId(UUID.randomUUID()),
        accountName = "community-user",
        emailAddress = "community-user@example.com",
        birthDate = LocalDate.parse("1990-01-01"),
        about = null,
        tagline = null,
        firstName = "Community",
        lastName = "User",
        profileUrl = null,
        backgroundUrl = null,
        type = UserType.REGULAR,
        emailOptIn = false,
        isPrivate = true,
        isAnonymous = false,
        isActive = true,
        socialLinks = emptyList(),
        emailVerifiedAt = java.time.Instant.EPOCH,
    )
}
