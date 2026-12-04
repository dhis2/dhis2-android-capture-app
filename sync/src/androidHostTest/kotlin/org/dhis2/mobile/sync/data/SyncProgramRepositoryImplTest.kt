package org.dhis2.mobile.sync.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.sync.model.ProgramType
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.event.Event
import org.hisp.dhis.android.core.event.EventCollectionRepository
import org.hisp.dhis.android.core.program.Program
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstanceCollectionRepository
import org.mockito.Mockito
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.hisp.dhis.android.core.program.ProgramType as CoreProgramType

class SyncProgramRepositoryImplTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val testDispatcher = StandardTestDispatcher()
    private val sdkFlow = TrackedFlow()
    private val repository = SyncProgramRepositoryImpl(d2, mock<DomainErrorMapper>(), testDispatcherOf(testDispatcher))
    private val teis = FilterableRepository(TrackedEntityInstanceCollectionRepository::class.java)
    private val events = FilterableRepository(EventCollectionRepository::class.java)

    init {
        whenever(d2.trackedEntityModule().trackedEntityInstances()) doReturn teis.mock
        whenever(d2.eventModule().events()) doReturn events.mock
    }

    @Test
    fun `Should map the program type of the SDK`() =
        runTest(testDispatcher) {
            val program: Program = mock()
            whenever(
                d2
                    .programModule()
                    .programs()
                    .uid(PROGRAM_UID)
                    .suspendGet(),
            ) doReturn program

            whenever(program.programType) doReturn CoreProgramType.WITH_REGISTRATION
            assertEquals(ProgramType.Tracker, repository.getProgramType(PROGRAM_UID))
            whenever(program.programType) doReturn CoreProgramType.WITHOUT_REGISTRATION
            assertEquals(ProgramType.Event, repository.getProgramType(PROGRAM_UID))
        }

    @Test
    fun `Should report an unknown program as having no type`() =
        runTest(testDispatcher) {
            whenever(
                d2
                    .programModule()
                    .programs()
                    .uid(PROGRAM_UID)
                    .suspendGet(),
            ) doReturn null

            assertEquals(ProgramType.None, repository.getProgramType(PROGRAM_UID))
        }

    @Test
    fun `Should upload and download the tracked entities of a tracker program`() =
        runTest(testDispatcher) {
            whenever(teis.mock.flowUpload()) doReturn sdkFlow.flow()
            whenever(
                d2
                    .trackedEntityModule()
                    .trackedEntityInstanceDownloader()
                    .byProgramUid(PROGRAM_UID)
                    .downloadFileResources(true)
                    .flowDownload(),
            ) doReturn sdkFlow.flow()

            repository.uploadTrackerProgram(PROGRAM_UID)
            repository.downloadTrackerProgram(PROGRAM_UID)

            assertEquals(listOf<Pair<String, Any?>>("byProgramUids" to listOf(PROGRAM_UID)), teis.filters)
            assertEquals(listOf(1, 1), sdkFlow.collections)
        }

    @Test
    fun `Should upload and download the events of an event program and its file resources`() =
        runTest(testDispatcher) {
            whenever(events.mock.flowUpload()) doReturn sdkFlow.flow()
            whenever(
                d2
                    .eventModule()
                    .eventDownloader()
                    .byProgramUid(PROGRAM_UID)
                    .downloadFileResources(true)
                    .flowDownload(),
            ) doReturn sdkFlow.flow()
            whenever(
                d2
                    .fileResourceModule()
                    .fileResourceDownloader()
                    .byProgramUid()
                    .eq(PROGRAM_UID)
                    .flowDownload(),
            ) doReturn sdkFlow.flow()

            repository.uploadEventProgram(PROGRAM_UID)
            repository.downloadEventProgram(PROGRAM_UID)
            repository.downloadFileResources(PROGRAM_UID)

            assertEquals(listOf<Pair<String, Any?>>("byProgramUid.eq" to PROGRAM_UID), events.filters)
            assertEquals(listOf(1, 1, 1), sdkFlow.collections)
        }

    @Test
    fun `Should report whether every tracked entity and event of the program is synced`() =
        runTest(testDispatcher) {
            whenever(teis.mock.suspendGet()) doReturn emptyList()
            whenever(events.mock.suspendGet()) doReturn listOf(mock<Event>())

            assertTrue(repository.allTeisAreSynced(PROGRAM_UID))
            assertFalse(repository.allEventsAreSynced(PROGRAM_UID))
            assertEquals(
                listOf<Pair<String, Any?>>(
                    "byProgramUids" to listOf(PROGRAM_UID),
                    "byAggregatedSyncState.notIn" to listOf(State.SYNCED, State.RELATIONSHIP),
                ),
                teis.filters,
            )
            assertEquals(
                listOf<Pair<String, Any?>>("byProgramUid.eq" to PROGRAM_UID, "byAggregatedSyncState.notIn" to State.SYNCED),
                events.filters,
            )
        }

    private companion object {
        const val PROGRAM_UID = "programUid"
    }
}
