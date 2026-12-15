package org.dhis2.mobile.about.domain.usecase

import org.dhis2.mobile.about.data.AboutRepository
import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.commons.domain.UseCase
import kotlin.coroutines.cancellation.CancellationException

/** Returns the details of this install shown on the About screen. */
class GetAboutDetails(
    private val aboutRepository: AboutRepository,
) : UseCase<Unit, ServerDetails> {
    override suspend fun invoke(input: Unit): Result<ServerDetails> =
        try {
            Result.success(aboutRepository.serverDetails())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Result.failure(error)
        }
}
