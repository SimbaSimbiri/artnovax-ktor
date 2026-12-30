package com.simbiri.domain.policy.user

import com.simbiri.domain.model.user.User
import com.simbiri.domain.model.user.UserType
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UserPolicyTest {

    @Test
    fun `users may join from their 18th birthday`() {
        assertNull(problem(born = "2008-12-30", today = "2026-12-30"))
        assertContains(assertNotNull(problem(born = "2008-12-31", today = "2026-12-30")), "at least 18")
    }

    @Test
    fun `someone born on a leap day turns 18 on the first of March`() {
        assertNotNull(problem(born = "2008-02-29", today = "2026-02-28"))
        assertNull(problem(born = "2008-02-29", today = "2026-03-01"))
    }

    @Test
    fun `dates in the future keep their own explanation`() {
        assertContains(assertNotNull(problem(born = "2027-01-01", today = "2026-12-30")), "future")
    }

    private fun problem(
        born: String,
        today: String,
    ): String? = UserPolicy.validateForUpsert(
        user = User(
            accountName = "quietpainter",
            emailAddress = "ada@example.org",
            firstName = "Ada",
            lastName = "Example",
            birthDate = LocalDate.parse(born),
            about = null,
            tagline = null,
            profileUrl = null,
            backgroundUrl = null,
            type = UserType.REGULAR,
            emailOptIn = false,
            isPrivate = false,
            isAnonymous = false,
            isActive = true,
            socialLinks = emptyList(),
        ),
        today = LocalDate.parse(today),
    )?.message
}
