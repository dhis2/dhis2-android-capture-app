package org.dhis2.mobile.about.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.about.domain.model.AppBuildInfo
import org.dhis2.mobile.about.domain.model.AppVersion
import org.dhis2.mobile.about.domain.model.SDKVersion
import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainError
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.maintenance.D2ErrorCode
import org.hisp.dhis.android.core.organisationunit.OrganisationUnit
import org.hisp.dhis.android.core.systeminfo.SystemInfo
import org.hisp.dhis.android.core.user.User
import org.mockito.Mockito
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AboutRepositoryImplTest {
    private val d2: D2 = mock(defaultAnswer = Mockito.RETURNS_DEEP_STUBS)
    private val domainErrorMapper: DomainErrorMapper = mock()
    private val testDispatcher = StandardTestDispatcher()

    private fun repository(appBuildInfo: AppBuildInfo = snapshotBuildInfo) =
        AboutRepositoryImpl(
            d2 = d2,
            appBuildInfo = appBuildInfo,
            domainErrorMapper = domainErrorMapper,
            dispatcher = Dispatcher(io = testDispatcher, main = testDispatcher, default = testDispatcher),
        )

    private suspend fun stubSdk(user: User? = defaultUser) {
        whenever(d2.systemInfoModule().systemInfo().suspendGet()) doReturn
            SystemInfo.builder().contextPath(SERVER).build()
        whenever(d2.userModule().user().suspendGet()) doReturn user
        whenever(d2.programModule().programs().suspendCount()) doReturn 6
        whenever(d2.dataSetModule().dataSets().suspendCount()) doReturn 3
        whenever(
            d2
                .organisationUnitModule()
                .organisationUnits()
                .byOrganisationUnitScope(OrganisationUnit.Scope.SCOPE_DATA_CAPTURE)
                .suspendCount(),
        ) doReturn 20
    }

    @Test
    fun `should map build info and SDK data to server details`() =
        runTest(testDispatcher) {
            stubSdk()

            val result = repository().serverDetails()

            assertEquals(
                ServerDetails(
                    appVersion = AppVersion(versionNumber = "3.5.0", commitHash = "b32225cee"),
                    sdkVersion = SDKVersion(versionNumber = "1.15.0", snapshot = "20260807.131307-73"),
                    build = "Training",
                    server = SERVER,
                    user = "Tracker demo User (android2)",
                    availablePrograms = 6,
                    availableDataSets = 3,
                    availableOrgUnits = 20,
                ),
                result,
            )
        }

    @Test
    fun `should leave out the snapshot of a release SDK and a blank commit hash`() =
        runTest(testDispatcher) {
            stubSdk()

            val result =
                repository(
                    snapshotBuildInfo.copy(commitHash = " ", sdkVersion = "1.15.0"),
                ).serverDetails()

            assertEquals(AppVersion(versionNumber = "3.5.0", commitHash = null), result.appVersion)
            assertEquals(SDKVersion(versionNumber = "1.15.0", snapshot = null), result.sdkVersion)
        }

    @Test
    fun `should build the user name from first name and surname when there is no display name`() =
        runTest(testDispatcher) {
            stubSdk(
                user =
                    User
                        .builder()
                        .uid("userUid")
                        .firstName("Tracker")
                        .surname("Demo")
                        .username("android2")
                        .build(),
            )

            val result = repository().serverDetails()

            assertEquals("Tracker Demo (android2)", result.user)
        }

    @Test
    fun `should fall back to first name and surname when the display name is blank`() =
        runTest(testDispatcher) {
            stubSdk(
                user =
                    User
                        .builder()
                        .uid("userUid")
                        .displayName(" ")
                        .firstName("Tracker")
                        .surname("Demo")
                        .username("android2")
                        .build(),
            )

            val result = repository().serverDetails()

            assertEquals("Tracker Demo (android2)", result.user)
        }

    @Test
    fun `should return empty server and user when the SDK has none`() =
        runTest(testDispatcher) {
            stubSdk(user = null)
            whenever(d2.systemInfoModule().systemInfo().suspendGet()) doReturn null

            val result = repository().serverDetails()

            assertEquals("", result.server)
            assertEquals("", result.user)
        }

    @Test
    fun `should map a D2Error to a domain error`() =
        runTest(testDispatcher) {
            stubSdk()
            // errorDescription is required: build() throws without it.
            val d2Error =
                D2Error
                    .builder()
                    .errorCode(D2ErrorCode.API_RESPONSE_PROCESS_ERROR)
                    .errorDescription("Could not count programs")
                    .build()
            val domainError = DomainError.DatabaseError("error")
            whenever(d2.programModule().programs().suspendCount()).thenAnswer { throw d2Error }
            whenever(domainErrorMapper.mapToDomainError(d2Error)) doReturn domainError

            val thrown = assertFailsWith<DomainError> { repository().serverDetails() }

            assertEquals(domainError, thrown)
        }

    private companion object {
        const val SERVER = "https://android.im.dhis2.org/oauth43dev"

        val snapshotBuildInfo =
            AppBuildInfo(
                versionName = "3.5.0",
                commitHash = "b32225cee",
                sdkVersion = "1.15.0-20260807.131307-73",
                build = "Training",
            )

        val defaultUser: User =
            User
                .builder()
                .uid("userUid")
                .displayName("Tracker demo User")
                .username("android2")
                .build()
    }
}
