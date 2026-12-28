package com.simbiri.data.repository

import com.simbiri.data.database.entity.analytics.AnalyticsIdentityTable
import com.simbiri.data.database.entity.auth.AuthenticationCredentialTable
import com.simbiri.data.database.entity.auth.EmailVerificationCodeTable
import com.simbiri.data.database.entity.auth.PasswordResetCodeTable
import com.simbiri.data.database.entity.auth.RefreshSessionTable
import com.simbiri.data.database.entity.community.CommunityJoinRequestTable
import com.simbiri.data.database.entity.community.CommunityMemberTable
import com.simbiri.data.database.entity.community.CommunitySocialLinkTable
import com.simbiri.data.database.entity.community.CommunityTable
import com.simbiri.data.database.entity.preferences.ReminderSettingsTable
import com.simbiri.data.database.entity.preferences.UserAvoidedContentTable
import com.simbiri.data.database.entity.preferences.UserConsentTable
import com.simbiri.data.database.entity.progress.TherapySessionRunTable
import com.simbiri.data.database.entity.progress.WellbeingCheckTable
import com.simbiri.data.database.entity.safety.ContentReportTable
import com.simbiri.data.database.entity.social.SocialLinkTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.account.AccountDeletionPlan
import com.simbiri.domain.model.account.CommunityInvolvement
import com.simbiri.domain.model.account.OwnedCommunity
import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.community.CommunityParticipantRole
import com.simbiri.domain.model.user.UserType
import com.simbiri.domain.repository.AccountRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

class AccountRepoImpl(
    private val db: Database,
    private val clock: Clock,
) : AccountRepository {

    override suspend fun getDeletionPlan(
        userId: UserId,
    ): ResultType<AccountDeletionPlan, DataError> = query("getAccountDeletionPlan", userId) {
        ResultType.Success(loadPlan(userId.value))
    }

    override suspend fun deleteAccount(
        userId: UserId,
    ): ResultType<Unit, DataError> = query("deleteAccount", userId) {
        val id = userId.value

        UserTable.selectAll().where { UserTable.id eq id }.forUpdate().singleOrNull()
            ?: return@query ResultType.Failure(DataError.NotFound)

        val plan = loadPlan(id)
        if (!plan.canDelete) {
            return@query ResultType.Failure(
                DataError.Conflict(
                    "Transfer or delete the communities you own that have other members first: " +
                            plan.blockingCommunities.joinToString { it.name } + "."
                )
            )
        }

        deleteCommunities(plan.deletedCommunities.map { it.id.value })
        leaveCommunities(id)

        CommunityJoinRequestTable.deleteWhere { CommunityJoinRequestTable.userId eq id }
        SocialLinkTable.deleteWhere { SocialLinkTable.userId eq id }
        TherapySessionRunTable.deleteWhere { TherapySessionRunTable.userId eq id }
        AnalyticsIdentityTable.deleteWhere { AnalyticsIdentityTable.userId eq id }
        ContentReportTable.deleteWhere { ContentReportTable.reporterId eq id }
        WellbeingCheckTable.deleteWhere { WellbeingCheckTable.userId eq id }
        ReminderSettingsTable.deleteWhere { ReminderSettingsTable.userId eq id }
        UserConsentTable.deleteWhere { UserConsentTable.userId eq id }
        UserAvoidedContentTable.deleteWhere { UserAvoidedContentTable.userId eq id }
        RefreshSessionTable.deleteWhere { RefreshSessionTable.userId eq id }
        PasswordResetCodeTable.deleteWhere { PasswordResetCodeTable.userId eq id }
        EmailVerificationCodeTable.deleteWhere { EmailVerificationCodeTable.userId eq id }
        AuthenticationCredentialTable.deleteWhere { AuthenticationCredentialTable.userId eq id }

        if (plan.authoredContentCount == 0) {
            UserTable.deleteWhere { UserTable.id eq id }
        } else {
            removePersonalDetails(id)
        }

        ResultType.Success(Unit)
    }

    override suspend fun getCommunityInvolvement(
        userId: UserId,
    ): ResultType<List<CommunityInvolvement>, DataError> = query("getCommunityInvolvement", userId) {
        val memberships = (CommunityMemberTable innerJoin CommunityTable).selectAll()
            .where { CommunityMemberTable.userId eq userId.value }
            .map { row ->
                CommunityInvolvement(
                    communityId = CommunityId(row[CommunityMemberTable.communityId]),
                    communityName = row[CommunityTable.name],
                    role = CommunityParticipantRole.valueOf(row[CommunityMemberTable.commParticipantRole]),
                    since = row[CommunityMemberTable.joinedAt],
                )
            }
        val requests = (CommunityJoinRequestTable innerJoin CommunityTable).selectAll()
            .where { CommunityJoinRequestTable.userId eq userId.value }
            .map { row ->
                CommunityInvolvement(
                    communityId = CommunityId(row[CommunityJoinRequestTable.communityId]),
                    communityName = row[CommunityTable.name],
                    role = null,
                    since = row[CommunityJoinRequestTable.requestedAt],
                )
            }

        ResultType.Success(memberships + requests)
    }

    private fun loadPlan(
        userId: UUID,
    ): AccountDeletionPlan {
        val owned = CommunityTable.selectAll()
            .where { CommunityTable.ownerId eq userId }
            .orderBy(CommunityTable.name)
            .toList()
        val otherMembers = CommunityMemberTable.selectAll()
            .where {
                (CommunityMemberTable.communityId inList owned.map { it[CommunityTable.id].value }) and
                        (CommunityMemberTable.userId neq userId)
            }
            .groupingBy { it[CommunityMemberTable.communityId] }
            .eachCount()

        return AccountDeletionPlan(
            ownedCommunities = owned.map { row ->
                OwnedCommunity(
                    id = CommunityId(row[CommunityTable.id].value),
                    name = row[CommunityTable.name],
                    otherMemberCount = otherMembers[row[CommunityTable.id].value] ?: 0,
                )
            },
            authoredContentCount = TherapySessionTable.selectAll()
                .where { TherapySessionTable.authorId eq userId }
                .count()
                .toInt(),
        )
    }

    private fun deleteCommunities(
        communityIds: List<UUID>,
    ) {
        CommunityMemberTable.deleteWhere { communityId inList communityIds }
        CommunitySocialLinkTable.deleteWhere { communityId inList communityIds }
        CommunityTable.deleteWhere { CommunityTable.id inList communityIds }
    }

    private fun leaveCommunities(
        userId: UUID,
    ) {
        val communityIds = CommunityMemberTable.selectAll()
            .where { CommunityMemberTable.userId eq userId }
            .map { it[CommunityMemberTable.communityId] }
        CommunityMemberTable.deleteWhere { CommunityMemberTable.userId eq userId }

        communityIds.forEach { communityId ->
            val remaining = CommunityMemberTable.selectAll()
                .where { CommunityMemberTable.communityId eq communityId }
                .count()
                .toInt()
            CommunityTable.update({ CommunityTable.id eq communityId }) { row ->
                row[memberCount] = remaining
            }
        }
    }

    /**
     * Required columns get placeholders. The .invalid domain can never
     * receive email.
     */
    private fun removePersonalDetails(
        userId: UUID,
    ) {
        UserTable.update({ UserTable.id eq userId }) { row ->
            row[accountName] = "deleted-$userId"
            row[emailAddress] = "deleted-$userId@deleted.invalid"
            row[firstName] = "Deleted"
            row[lastName] = "User"
            row[birthDate] = LocalDate.EPOCH
            row[about] = null
            row[tagline] = null
            row[profileUrl] = null
            row[backgroundUrl] = null
            row[userType] = UserType.REGULAR.code
            row[emailVerifiedAt] = null
            row[emailOptIn] = false
            row[isPrivate] = true
            row[isAnonymous] = true
            row[showSocialLinks] = false
            row[isActive] = false
            row[updatedAt] = clock.instant()
        }
    }

    private suspend fun <T> query(
        operation: String,
        userId: UserId,
        block: () -> ResultType<T, DataError>,
    ): ResultType<T, DataError> =
        try {
            db.dbQuery { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResultType.Failure(databaseError(operation, e, details = "userId=${userId.value}"))
        }
}
