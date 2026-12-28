package com.simbiri.application.safety

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.safety.CrisisResource
import com.simbiri.domain.model.user.User
import com.simbiri.domain.repository.CrisisResourceRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.util.UUID

/**
 * Returns contacts for one country followed by those available everywhere.
 */
class GetCrisisResourcesUseCase(
    private val crisisResourceRepository: CrisisResourceRepository,
) {

    suspend operator fun invoke(
        countryCode: String?,
    ): ResultType<List<CrisisResource>, DataError> {
        if (countryCode != null && !CrisisResource.isCountryCode(countryCode)) {
            return ResultType.Failure(DataError.ValidationError("country must be an ISO code such as KE."))
        }

        return when (val result = crisisResourceRepository.getAll()) {
            is ResultType.Success -> {
                val (everywhere, local) = result.data.partition { it.countryCode == null }

                ResultType.Success(local.filter { it.countryCode == countryCode } + everywhere)
            }

            is ResultType.Failure -> result
        }
    }
}

/**
 * Lets qualified staff maintain the contacts. Saving one confirms that its
 * details were checked.
 */
class ManageCrisisResourcesUseCase(
    private val userRepository: UserRepository,
    private val crisisResourceRepository: CrisisResourceRepository,
) {

    suspend fun getAll(
        actorId: UserId,
    ): ResultType<List<CrisisResource>, DataError> =
        authorized(actorId) { crisisResourceRepository.getAll() }

    suspend fun create(
        actorId: UserId,
        resource: CrisisResource,
    ): ResultType<CrisisResource, DataError> = save(actorId, resource) { crisisResourceRepository.create(resource) }

    suspend fun update(
        actorId: UserId,
        resource: CrisisResource,
    ): ResultType<CrisisResource, DataError> = save(actorId, resource) { crisisResourceRepository.update(resource) }

    suspend fun delete(
        actorId: UserId,
        id: UUID,
    ): ResultType<Unit, DataError> = authorized(actorId) { crisisResourceRepository.delete(id) }

    private suspend fun save(
        actorId: UserId,
        resource: CrisisResource,
        write: suspend () -> ResultType<Unit, DataError>,
    ): ResultType<CrisisResource, DataError> = authorized(actorId) {
        val problem = resource.problem()

        if (problem != null) {
            ResultType.Failure(DataError.ValidationError(problem))
        } else {
            when (val result = write()) {
                is ResultType.Success -> ResultType.Success(resource)
                is ResultType.Failure -> result
            }
        }
    }

    private suspend fun <T> authorized(
        actorId: UserId,
        action: suspend () -> ResultType<T, DataError>,
    ): ResultType<T, DataError> =
        when (val result = userRepository.getUserById(actorId)) {
            is ResultType.Success -> if (result.data.mayManageCrisisResources()) {
                action()
            } else {
                ResultType.Failure(
                    DataError.Forbidden("Only psychologists and administrators may manage crisis resources.")
                )
            }

            is ResultType.Failure -> result
        }

    private fun User.mayManageCrisisResources(): Boolean = isActive && type.canManageCrisisResources
}
