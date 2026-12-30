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
    fun `users may join until the day before their 31st birthday`() {
        assertNull(problemWhenJoining(born = "1995-12-31", today = "2026-12-30"))
        assertContains(assertNotNull(problemWhenJoining(born = "1995-12-30", today = "2026-12-30")), "at most 30")
        assertNull(problemWhenJoining(born = "1996-02-29", today = "2027-02-28"))
        assertNotNull(problemWhenJoining(born = "1996-02-29", today = "2027-03-01"))
    }

    @Test
    fun `nobody under 18 can join`() {
        assertContains(assertNotNull(problemWhenJoining(born = "2008-12-31", today = "2026-12-30")), "at least 18")
    }

    @Test
    fun `users keep their account when they turn 31`() {
        assertNull(problem(born = "1990-01-01", today = "2026-12-30"))
    }

    @Test
    fun `staff may be older than 30`() {
        assertNull(problemWhenJoining(born = "1970-01-01", today = "2026-12-30", type = UserType.PSYCHOLOGIST))
    }

    @Test
    fun `dates in the future keep their own explanation`() {
        assertContains(assertNotNull(problem(born = "2027-01-01", today = "2026-12-30")), "future")
    }

    private fun problem(
        born: String,
        today: String,
    ): String? = UserPolicy.validateForUpsert(user(born), LocalDate.parse(today))?.message

    private fun problemWhenJoining(
        born: String,
        today: String,
        type: UserType = UserType.REGULAR,
    ): String? = UserPolicy.validateForCreation(user(born, type), LocalDate.parse(today))?.message

    private fun user(
        born: String,
        type: UserType = UserType.REGULAR,
    ) = User(
        accountName = "quietpainter",
        emailAddress = "ada@example.org",
        firstName = "Ada",
        lastName = "Example",
        birthDate = LocalDate.parse(born),
        about = null,
        tagline = null,
        profileUrl = null,
        backgroundUrl = null,
        type = type,
        emailOptIn = false,
        isPrivate = false,
        isAnonymous = false,
        isActive = true,
        socialLinks = emptyList(),
    )
}
