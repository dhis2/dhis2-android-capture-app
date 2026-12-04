package org.dhis2.mobile.about.domain.usecase

import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.about.data.TestAboutRepository
import org.dhis2.mobile.about.data.testServerDetails
import org.dhis2.mobile.commons.domain.invoke
import org.dhis2.mobile.commons.error.DomainError
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GetAboutDetailsTest {
    private val repository = TestAboutRepository()
    private val getAboutDetails = GetAboutDetails(repository)

    @Test
    fun returnsTheServerDetails() =
        runTest {
            val result = getAboutDetails()

            assertEquals(testServerDetails, result.getOrNull())
        }

    @Test
    fun returnsFailureWhenTheRepositoryThrowsADomainError() =
        runTest {
            val error = DomainError.DatabaseError("error")
            repository.failure = error

            val result = getAboutDetails()

            assertEquals(error, result.exceptionOrNull())
        }

    @Test
    fun returnsFailureWhenTheRepositoryThrowsAnUnexpectedException() =
        runTest {
            val error = IllegalStateException("error")
            repository.failure = error

            val result = getAboutDetails()

            assertEquals(error, result.exceptionOrNull())
        }

    @Test
    fun rethrowsCancellation() =
        runTest {
            repository.failure = CancellationException("cancelled")

            assertFailsWith<CancellationException> { getAboutDetails() }
        }
}
