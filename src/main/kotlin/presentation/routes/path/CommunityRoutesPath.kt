package com.simbiri.presentation.routes.path

import com.simbiri.domain.model.common.Page
import io.ktor.resources.*

@Resource("/communities")
class CommunityRoutesPath(
    val approved: Boolean? = null,
    val ownerId: String? = null,
    val limit: Int = Page.DEFAULT_LIMIT,
    val offset: Long = 0,
) {

    @Resource("{communityId}")
    data class ById(
        val parent: CommunityRoutesPath = CommunityRoutesPath(),
        val communityId: String,
    )

    @Resource("bulk")
    data class Bulk(
        val parent: CommunityRoutesPath = CommunityRoutesPath(),
    )

    @Resource("{communityId}/members")
    data class Members(
        val parent: CommunityRoutesPath = CommunityRoutesPath(),
        val communityId: String,
    ){
        @Resource("{userId}")
        data class MemberById(
            val parent: Members,
            val userId: String,
        )

        @Resource("bulk")
        data class Bulk(
            val parent: Members,
        )
    }

    /**
     * Pending requests to join an APPROVAL community.
     */
    @Resource("{communityId}/join-requests")
    data class JoinRequests(
        val parent: CommunityRoutesPath = CommunityRoutesPath(),
        val communityId: String,
    ) {
        @Resource("{userId}")
        data class ByUser(
            val parent: JoinRequests,
            val userId: String,
        ) {
            @Resource("approve")
            data class Approve(
                val parent: ByUser,
            )
        }
    }
}
