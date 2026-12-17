package org.dhis2.usescases.programEventDetail.usecase

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.dhis2.commons.date.DateUtils
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainError
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.tracker.events.CreateEventUseCase
import org.dhis2.tracker.events.CreateEventUseCaseRepositoryImpl
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.arch.repositories.filters.internal.StringFilterConnector
import org.hisp.dhis.android.core.arch.repositories.scope.RepositoryScope
import org.hisp.dhis.android.core.event.EventCollectionRepository
import org.hisp.dhis.android.core.event.EventCreateProjection
import org.hisp.dhis.android.core.event.EventModule
import org.hisp.dhis.android.core.event.EventObjectRepository
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.maintenance.D2ErrorCode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

class CreateEventUseCaseTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)

    private val eventRepository: EventObjectRepository = mock()

    private val eventCollectionRepository: EventCollectionRepository = mock()

    private val stringFilterConnector: StringFilterConnector<EventCollectionRepository> = mock()

    val eventModule: EventModule =
        mock {
            on { events() } doReturn mock()
            on { events().uid(EVENT_ID) } doReturn eventRepository
            on { events().uid(EVENT_ID) } doReturn eventRepository
        }

    private val dateUtils: DateUtils = DateUtils.getInstance()

    private val domainErrorMapper: DomainErrorMapper = mock()

    private lateinit var repository: CreateEventUseCaseRepositoryImpl

    private lateinit var createEventUseCase: CreateEventUseCase

    @Before
    fun setUp() {
        repository =
            CreateEventUseCaseRepositoryImpl(
                d2,
                dateUtils,
                domainErrorMapper,
                Dispatcher(UnconfinedTestDispatcher(), UnconfinedTestDispatcher(), UnconfinedTestDispatcher()),
            )
        createEventUseCase = CreateEventUseCase(repository)
        runBlocking { mockD2Resources() }
    }

    @Test
    fun `create event with enrollment`() {
        var result: Result<String>

        runBlocking {
            result = createEventUseCase(PROGRAM_ID, ORG_UNIT_ID, PROGRAM_STAGE_ID, ENROLLMENT_ID)
            assertEquals(Result.success(EVENT_ID), result)
        }
        verify(eventRepository).setEventDate(any<Date>())
    }

    @Test
    fun `create event without enrollment`() {
        var result: Result<String>

        runBlocking {
            result = createEventUseCase(PROGRAM_ID, ORG_UNIT_ID, PROGRAM_STAGE_ID, null)
            assertEquals(Result.success(EVENT_ID), result)
        }
        verify(eventRepository).setEventDate(any<Date>())
    }

    @Test
    fun `create event with error`() {
        val error =
            D2Error
                .builder()
                .errorCode(D2ErrorCode.UNEXPECTED)
                .errorDescription("Error creating the event")
                .build()

        runBlocking {
            // D2Error is checked: Mockito only throws it from a suspend function through an answer
            whenever(
                d2.eventModule().events().suspendAdd(any<EventCreateProjection>()),
            ).thenAnswer { throw error }
            val domainError = DomainError.ServerError("Error creating the event")
            whenever(domainErrorMapper.mapToDomainError(error)) doReturn domainError

            val result = createEventUseCase(PROGRAM_ID, ORG_UNIT_ID, PROGRAM_STAGE_ID, ENROLLMENT_ID)
            assertEquals(domainError, result.exceptionOrNull())
        }
    }

    private suspend fun mockD2Resources() {
        // A suspend call on a bare mock returns null, not the empty list a blocking one did
        val noEvents: EventCollectionRepository = mock()
        whenever(noEvents.suspendGet()) doReturn emptyList()

        whenever(
            d2.eventModule().events().suspendAdd(any<EventCreateProjection>()),
        ) doReturn EVENT_ID

        whenever(
            d2.eventModule().events().uid(EVENT_ID),
        ) doReturn eventRepository

        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(ENROLLMENT_ID),
        ) doReturn eventCollectionRepository

        whenever(
            eventCollectionRepository.byProgramStageUid(),
        ) doReturn stringFilterConnector

        whenever(
            stringFilterConnector.eq(any()),
        ) doReturn eventCollectionRepository

        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(ENROLLMENT_ID)
                .byProgramStageUid()
                .eq(PROGRAM_STAGE_ID)
                .byDeleted(),
        ) doReturn mock()

        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(ENROLLMENT_ID)
                .byProgramStageUid()
                .eq(PROGRAM_STAGE_ID)
                .byDeleted()
                .isFalse,
        ) doReturn mock()
        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(ENROLLMENT_ID)
                .byProgramStageUid()
                .eq(PROGRAM_STAGE_ID)
                .byDeleted()
                .isFalse
                .orderByEventDate(RepositoryScope.OrderByDirection.DESC),
        ) doReturn noEvents
        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(ENROLLMENT_ID)
                .byProgramStageUid()
                .eq(PROGRAM_STAGE_ID)
                .byDeleted()
                .isFalse
                .orderByDueDate(RepositoryScope.OrderByDirection.DESC),
        ) doReturn noEvents

        whenever(
            d2.eventModule().events().uid(EVENT_ID),
        ) doReturn eventRepository

        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(null),
        ) doReturn eventCollectionRepository
        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(null)
                .byProgramStageUid()
                .eq(PROGRAM_STAGE_ID)
                .byDeleted(),
        ) doReturn mock()

        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(null)
                .byProgramStageUid()
                .eq(PROGRAM_STAGE_ID)
                .byDeleted()
                .isFalse,
        ) doReturn mock()
        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(null)
                .byProgramStageUid()
                .eq(PROGRAM_STAGE_ID)
                .byDeleted()
                .isFalse
                .orderByEventDate(RepositoryScope.OrderByDirection.DESC),
        ) doReturn noEvents
        whenever(
            d2
                .eventModule()
                .events()
                .byEnrollmentUid()
                .eq(null)
                .byProgramStageUid()
                .eq(PROGRAM_STAGE_ID)
                .byDeleted()
                .isFalse
                .orderByDueDate(RepositoryScope.OrderByDirection.DESC),
        ) doReturn noEvents
    }

    companion object {
        const val PROGRAM_STAGE_ID = "programStageId"
        const val ENROLLMENT_ID = "enrollmentId"
        const val PROGRAM_ID = "programId"
        const val EVENT_ID = "eventId"
        const val ORG_UNIT_ID = "orgUnitId"
    }
}
