package org.dhis2.mobile.about.domain.usecase

import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.about.data.TestAboutRepository
import org.dhis2.mobile.about.data.testOrgUnits
import org.dhis2.mobile.commons.domain.invoke
import org.dhis2.mobile.commons.error.DomainError
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GetAvailableOrgUnitsTest {
    private val repository = TestAboutRepository()
    private val getAvailableOrgUnits = GetAvailableOrgUnits(repository)

    @Test
    fun mapsEachOrgUnitToATreeItemInTheRepositoryOrder() =
        runTest {
            val result = getAvailableOrgUnits().getOrThrow()

            assertEquals(testOrgUnits.map { it.uid }, result.map { it.uid })
            assertEquals(testOrgUnits.map { it.label }, result.map { it.label })
            assertEquals(testOrgUnits.map { it.level }, result.map { it.level })
        }

    @Test
    fun noOrgUnitCanBeSelected() =
        runTest {
            val result = getAvailableOrgUnits().getOrThrow()

            assertTrue(result.none { it.canBeSelected })
        }

    @Test
    fun returnsAnEmptyListWhenThereAreNoOrgUnits() =
        runTest {
            repository.orgUnits = emptyList()

            val result = getAvailableOrgUnits()

            assertEquals(emptyList(), result.getOrNull())
        }

    @Test
    fun returnsFailureWhenTheRepositoryThrowsADomainError() =
        runTest {
            val error = DomainError.DatabaseError("error")
            repository.orgUnitsFailure = error

            val result = getAvailableOrgUnits()

            assertEquals(error, result.exceptionOrNull())
        }

    @Test
    fun rethrowsCancellation() =
        runTest {
            repository.orgUnitsFailure = CancellationException("cancelled")

            assertFailsWith<CancellationException> { getAvailableOrgUnits() }
        }
}
