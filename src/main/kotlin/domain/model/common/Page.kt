package com.simbiri.domain.model.common

import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * A slice of an ordered list. The last page has fewer than limit items.
 */
@ConsistentCopyVisibility
data class Page private constructor(
    val limit: Int,
    val offset: Long,
) {
    companion object {
        const val DEFAULT_LIMIT = 50
        const val MAX_LIMIT = 100

        fun ofOrFailure(
            limit: Int,
            offset: Long,
        ): ResultType<Page, DataError> = when {
            limit !in 1..MAX_LIMIT ->
                ResultType.Failure(DataError.ValidationError("limit must be between 1 and $MAX_LIMIT."))

            offset < 0 ->
                ResultType.Failure(DataError.ValidationError("offset cannot be negative."))

            else -> ResultType.Success(Page(limit, offset))
        }
    }
}
