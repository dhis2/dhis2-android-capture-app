package org.dhis2.tracker.search.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.customintents.CustomIntentRepository
import org.dhis2.mobile.commons.error.DomainError
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.maintenance.D2ErrorCode
import org.mockito.Mockito
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SearchParametersRepositoryImplTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val domainErrorMapper: DomainErrorMapper = mock()
    private val testDispatcher = StandardTestDispatcher()
    private val repository =
        SearchParametersRepositoryImpl(
            d2 = d2,
            customIntentRepository = mock<CustomIntentRepository>(),
            domainErrorMapper = domainErrorMapper,
            dispatcher = Dispatcher(testDispatcher, testDispatcher, testDispatcher),
        )

    private val d2Error =
        D2Error
            .builder()
            .errorCode(D2ErrorCode.UNEXPECTED)
            .errorDescription("Database not accessible")
            .build()
    private val domainError = DomainError.DatabaseError("Database not accessible")

    @Test
    fun `Should map an SDK error reading the program attributes to a domain error`() =
        runTest(testDispatcher) {
            whenever(d2.programModule().programTrackedEntityAttributes()).thenAnswer { throw d2Error }
            whenever(domainErrorMapper.mapToDomainError(d2Error)) doReturn domainError

            val thrown = assertFailsWith<DomainError> { repository.getSearchParametersByProgram("programUid") }

            assertEquals(domainError, thrown)
        }

    @Test
    fun `Should map a wrapped SDK error reading the tracked entity type attributes to a domain error`() =
        runTest(testDispatcher) {
            whenever(d2.trackedEntityModule().trackedEntityTypeAttributes()).thenAnswer { throw RuntimeException(d2Error) }
            whenever(domainErrorMapper.mapToDomainError(d2Error)) doReturn domainError

            val thrown = assertFailsWith<DomainError> { repository.getSearchParametersByTrackedEntityType("teTypeUid") }

            assertEquals(domainError, thrown)
        }
}
