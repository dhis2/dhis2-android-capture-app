package org.dhis2.mobile.sync.data

import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.commons.error.DomainError
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.event.EventCollectionRepository
import org.mockito.Mockito
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SyncEventRepositoryImplTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val domainErrorMapper: DomainErrorMapper = mock()
    private val testDispatcher = StandardTestDispatcher()
    private val sdkFlow = TrackedFlow()
    private val repository = SyncEventRepositoryImpl(d2, domainErrorMapper, testDispatcherOf(testDispatcher))
    private val events = FilterableRepository(EventCollectionRepository::class.java)

    init {
        whenever(d2.eventModule().events()) doReturn events.mock
    }

    @Test
    fun `Should upload the event`() =
        runTest(testDispatcher) {
            whenever(events.mock.flowUpload()) doReturn sdkFlow.flow()

            repository.uploadEvent(EVENT_UID)

            assertEquals(listOf<Pair<String, Any?>>("byUid.eq" to EVENT_UID), events.filters)
            assertEquals(listOf(1), sdkFlow.collections)
        }

    @Test
    fun `Should download the event with its file resources`() =
        runTest(testDispatcher) {
            whenever(
                d2
                    .eventModule()
                    .eventDownloader()
                    .byUid()
                    .eq(EVENT_UID)
                    .downloadFileResources(true)
                    .flowDownload(),
            ) doReturn sdkFlow.flow()

            repository.downloadEvent(EVENT_UID)

            assertEquals(listOf(1), sdkFlow.collections)
        }

    @Test
    fun `Should download the file resources of the event`() =
        runTest(testDispatcher) {
            whenever(
                d2
                    .fileResourceModule()
                    .fileResourceDownloader()
                    .byEventUid()
                    .eq(EVENT_UID)
                    .flowDownload(),
            ) doReturn sdkFlow.flow()

            repository.downloadFileResources(EVENT_UID)

            assertEquals(listOf(1), sdkFlow.collections)
        }

    @Test
    fun `Should map an SDK error thrown while uploading to a domain error`() =
        runTest(testDispatcher) {
            val d2Error = d2Error()
            val domainError = DomainError.ServerError("Upload failed")
            whenever(events.mock.flowUpload()) doReturn flow { throw d2Error }
            whenever(domainErrorMapper.mapToDomainError(d2Error)) doReturn domainError

            val thrown = assertFailsWith<DomainError> { repository.uploadEvent(EVENT_UID) }

            assertEquals(domainError, thrown)
        }

    private companion object {
        const val EVENT_UID = "eventUid"
    }
}
