package com.simbiri.presentation.routes.path

import io.ktor.resources.Resource

@Resource("/management/invitations")
class StaffInvitationsRoutesPath {

    @Resource("{invitationId}")
    data class ById(
        val invitationId: String,
        val parent: StaffInvitationsRoutesPath = StaffInvitationsRoutesPath(),
    )
}
