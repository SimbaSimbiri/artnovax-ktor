package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.domain.model.user.UserType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class UserTypeAssignmentIntegrationTest : ApiPostgresTest() {

    @Test
    fun `administrators assign types and the change applies immediately`() = api {
        val admin = insertUser(UserType.ADMIN_EXEC)
        val user = insertUser()
        val other = insertUser()

        assign(HttpStatusCode.Forbidden, actor = user, target = other, UserType.PSYCHOLOGIST)
        assign(HttpStatusCode.NoContent, actor = admin, target = user, UserType.ADMIN_EXEC)
        assign(HttpStatusCode.NoContent, actor = user, target = other, UserType.PSYCHOLOGIST)

        assertEquals(UserType.PSYCHOLOGIST, typeOf(other))
    }

    @Test
    fun `invalid assignments are rejected`() = api {
        val admin = insertUser(UserType.ADMIN_EXEC)
        val path = "/management/users/$admin/type"

        assign(HttpStatusCode.Forbidden, actor = admin, target = admin, UserType.REGULAR)
        assign(HttpStatusCode.NotFound, actor = admin, target = UUID.randomUUID(), UserType.REGULAR)
        expect(HttpStatusCode.BadRequest, HttpMethod.Put, path, admin, """{"userType":99}""")
        expect(HttpStatusCode.Unauthorized, HttpMethod.Put, path, actor = null, """{"userType":4}""")

        assertEquals(UserType.ADMIN_EXEC, typeOf(admin))
    }

    private suspend fun io.ktor.server.testing.ApplicationTestBuilder.assign(
        status: HttpStatusCode,
        actor: UUID,
        target: UUID,
        type: UserType,
    ) {
        expect(status, HttpMethod.Put, "/management/users/$target/type", actor, """{"userType":${type.code}}""")
    }

    private fun typeOf(
        userId: UUID,
    ): UserType = transaction(database) {
        UserType.fromCode(
            UserTable.selectAll().where { UserTable.id eq userId }.single()[UserTable.userType]
        )
    }
}
