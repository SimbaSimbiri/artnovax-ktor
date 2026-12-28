package com.simbiri.presentation.routes

import com.simbiri.application.account.DeleteAccountUseCase
import com.simbiri.application.account.ExportAccountUseCase
import com.simbiri.application.account.GetAccountDeletionPlanUseCase
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.account.DeleteAccountRequestDto
import com.simbiri.presentation.routes.dto.account.toResponseDto
import com.simbiri.presentation.routes.path.AccountDeletionRoutesPath
import com.simbiri.presentation.routes.path.AccountExportRoutesPath
import com.simbiri.presentation.utils.respondPrivately
import com.simbiri.presentation.utils.respondWithPasswordChangeError
import io.ktor.http.ContentDisposition
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

/**
 * Export and deletion of the authenticated user's own data. Must be mounted
 * inside authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.accountRoutes(
    exportAccountUseCase: ExportAccountUseCase,
    getAccountDeletionPlanUseCase: GetAccountDeletionPlanUseCase,
    deleteAccountUseCase: DeleteAccountUseCase,
) {

    // GET /me/export
    get<AccountExportRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        call.response.header(
            HttpHeaders.ContentDisposition,
            ContentDisposition.Attachment
                .withParameter(ContentDisposition.Parameters.FileName, "artnovax-data.json")
                .toString(),
        )
        respondPrivately(exportAccountUseCase(userId)) { it.toResponseDto() }
    }

    // GET /me/deletion, which describes the consequences without deleting
    get<AccountDeletionRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(getAccountDeletionPlanUseCase(userId)) { it.toResponseDto() }
    }

    // POST /me/deletion, because request bodies on DELETE are unreliable
    post<AccountDeletionRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@post
        val currentPassword = call.receive<DeleteAccountRequestDto>().currentPassword.toCharArray()

        try {
            when (val result = deleteAccountUseCase(userId, currentPassword)) {
                is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
                is ResultType.Failure -> respondWithPasswordChangeError(result.error)
            }
        } finally {
            currentPassword.fill('\u0000')
        }
    }
}
