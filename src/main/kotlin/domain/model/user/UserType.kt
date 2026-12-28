package com.simbiri.domain.model.user

enum class UserType(
    val code: Int,
) {
    REGULAR(0),
    POST_MODERATOR(1),
    EVENTS_MODERATOR(2),
    PSYCHOLOGIST(3),
    ADMIN_EXEC(4),
    DEV(5);

    /**
     * Whether this user type may publicly expose social links.
     */
    val canExposeSocialLinks: Boolean
        get() = this in SOCIAL_LINK_CAPABLE_TYPES

    /**
     * Whether this user type may create and edit therapy-content
     * drafts.
     */
    val canAuthorTherapyContent: Boolean
        get() = this in THERAPY_CONTENT_AUTHOR_TYPES

    /**
     * Whether this user type may review submitted therapy content.
     */
    val canReviewTherapyContent: Boolean
        get() = this in THERAPY_CONTENT_REVIEWER_TYPES

    /**
     * Whether this user type may make reviewed therapy content
     * available to users.
     */
    val canPublishTherapyContent: Boolean
        get() = this in THERAPY_CONTENT_PUBLISHER_TYPES

    /**
     * Whether this user type may approve communities and manage those
     * owned by other users.
     */
    val canManageAnyCommunity: Boolean
        get() = this in COMMUNITY_ADMINISTRATOR_TYPES

    /**
     * Whether this user type may change the type of other users.
     */
    val canAssignUserTypes: Boolean
        get() = this in USER_ADMINISTRATOR_TYPES

    /**
     * Whether this user type may maintain the contacts shown to people in
     * crisis.
     */
    val canManageCrisisResources: Boolean
        get() = this == PSYCHOLOGIST || this == ADMIN_EXEC || this == DEV

    /**
     * Whether this user type may see usage totals across all users.
     */
    val canViewAnalytics: Boolean
        get() = this == ADMIN_EXEC || this == DEV

    /**
     * Whether anyone may see that a user has this type. Other types are
     * reported as absent, so administrators and developers are not labelled
     * as such.
     */
    val isPubliclyIdentifiable: Boolean
        get() = this in PUBLICLY_IDENTIFIABLE_TYPES

    companion object {
        private val PUBLICLY_IDENTIFIABLE_TYPES: Set<UserType> =
            setOf(
                PSYCHOLOGIST,
                POST_MODERATOR,
                EVENTS_MODERATOR,
            )

        private val USER_ADMINISTRATOR_TYPES: Set<UserType> =
            setOf(
                ADMIN_EXEC,
                DEV,
            )

        private val COMMUNITY_ADMINISTRATOR_TYPES: Set<UserType> =
            setOf(
                ADMIN_EXEC,
                DEV,
            )

        private val SOCIAL_LINK_CAPABLE_TYPES: Set<UserType> =
            setOf(
                PSYCHOLOGIST,
                ADMIN_EXEC,
                DEV,
            )

        private val THERAPY_CONTENT_AUTHOR_TYPES: Set<UserType> =
            setOf(
                PSYCHOLOGIST,
                ADMIN_EXEC,
                DEV,
            )

        private val THERAPY_CONTENT_REVIEWER_TYPES: Set<UserType> =
            setOf(
                ADMIN_EXEC,
                DEV,
            )

        private val THERAPY_CONTENT_PUBLISHER_TYPES: Set<UserType> =
            setOf(
                ADMIN_EXEC,
                DEV,
            )

        /**
         * Returns the matching type or null when the code is unsupported.
         */
        fun fromCodeOrNull(
            code: Int,
        ): UserType? =
            entries.firstOrNull { userType ->
                userType.code == code
            }

        /**
         * Returns the matching type after the code has already been
         * validated.
         */
        fun fromCode(
            code: Int,
        ): UserType =
            fromCodeOrNull(code)
                ?: throw IllegalArgumentException(
                    "Unsupported user type code: $code"
                )
    }
}