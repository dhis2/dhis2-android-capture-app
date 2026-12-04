package org.dhis2.mobile.sync.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.sync.model.EnrollmentInfo
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.enrollment.Enrollment
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstanceCollectionRepository
import org.mockito.Mockito
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SyncTeiRepositoryImplTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val testDispatcher = StandardTestDispatcher()
    private val sdkFlow = TrackedFlow()
    private val repository = SyncTeiRepositoryImpl(d2, mock<DomainErrorMapper>(), testDispatcherOf(testDispatcher))
    private val enrollmentInfo = EnrollmentInfo(uid = "enrollmentUid", teiUid = "teiUid", programUid = "programUid")

    @Test
    fun `Should read the tracked entity and program of the enrollment`() =
        runTest(testDispatcher) {
            val enrollment: Enrollment = mock()
            whenever(enrollment.trackedEntityInstance()) doReturn enrollmentInfo.teiUid
            whenever(enrollment.program()) doReturn enrollmentInfo.programUid
            whenever(
                d2
                    .enrollmentModule()
                    .enrollments()
                    .uid(enrollmentInfo.uid)
                    .suspendGet(),
            ) doReturn enrollment

            assertEquals(enrollmentInfo, repository.getEnrollmentInfo(enrollmentInfo.uid))
        }

    @Test
    fun `Should fail for an enrollment that does not exist`() =
        runTest(testDispatcher) {
            whenever(
                d2
                    .enrollmentModule()
                    .enrollments()
                    .uid(enrollmentInfo.uid)
                    .suspendGet(),
            ) doReturn null

            assertFailsWith<IllegalStateException> { repository.getEnrollmentInfo(enrollmentInfo.uid) }
        }

    @Test
    fun `Should upload and download the tracked entity of the enrollment and its file resources`() =
        runTest(testDispatcher) {
            val teis = FilterableRepository(TrackedEntityInstanceCollectionRepository::class.java)
            whenever(d2.trackedEntityModule().trackedEntityInstances()) doReturn teis.mock
            whenever(teis.mock.flowUpload()) doReturn sdkFlow.flow()
            whenever(
                d2
                    .trackedEntityModule()
                    .trackedEntityInstanceDownloader()
                    .byUid()
                    .eq(enrollmentInfo.teiUid)
                    .byProgramUid(enrollmentInfo.programUid)
                    .downloadFileResources(true)
                    .flowDownload(),
            ) doReturn sdkFlow.flow()
            whenever(
                d2
                    .fileResourceModule()
                    .fileResourceDownloader()
                    .byTrackedEntityUid()
                    .eq(enrollmentInfo.teiUid)
                    .byProgramUid()
                    .eq(enrollmentInfo.programUid)
                    .flowDownload(),
            ) doReturn sdkFlow.flow()

            repository.uploadTei(enrollmentInfo)
            repository.downloadTei(enrollmentInfo)
            repository.downloadFileResources(enrollmentInfo)

            assertEquals(
                listOf<Pair<String, Any?>>(
                    "byUid.eq" to enrollmentInfo.teiUid,
                    "byProgramUids" to listOf(enrollmentInfo.programUid),
                ),
                teis.filters,
            )
            assertEquals(listOf(1, 1, 1), sdkFlow.collections)
        }
}
