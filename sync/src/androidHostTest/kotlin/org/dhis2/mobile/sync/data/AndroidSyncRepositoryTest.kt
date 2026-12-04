package org.dhis2.mobile.sync.data

import io.reactivex.Observable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainError
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.providers.EVENT_MAX
import org.dhis2.mobile.commons.providers.EVENT_MAX_DEFAULT
import org.dhis2.mobile.commons.providers.PreferenceProvider
import org.dhis2.mobile.commons.providers.TEI_MAX
import org.dhis2.mobile.commons.providers.TEI_MAX_DEFAULT
import org.dhis2.mobile.commons.reporting.AnalyticActions
import org.dhis2.mobile.commons.resources.UserLanguageCache
import org.dhis2.mobile.sync.model.DataSyncProgressStatus
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.arch.call.BaseD2Progress
import org.hisp.dhis.android.core.arch.call.D2ProgressStatus
import org.hisp.dhis.android.core.arch.call.D2ProgressSyncStatus
import org.hisp.dhis.android.core.arch.repositories.filters.internal.EnumFilterConnector
import org.hisp.dhis.android.core.domain.aggregated.data.AggregatedD2Progress
import org.hisp.dhis.android.core.fileresource.FileResourceDomainType
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.maintenance.D2ErrorCode
import org.hisp.dhis.android.core.map.layer.MapLayerDownloader
import org.hisp.dhis.android.core.program.ProgramCollectionRepository
import org.hisp.dhis.android.core.program.ProgramType
import org.hisp.dhis.android.core.settings.GeneralSettings
import org.hisp.dhis.android.core.tracker.exporter.TrackerD2Progress
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AndroidSyncRepositoryTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val preferences: PreferenceProvider = mock()
    private val analyticsHelper: AnalyticActions = mock()
    private val domainErrorMapper: DomainErrorMapper = mock()
    private val userLanguageCache: UserLanguageCache = mock()

    private val testDispatcher = StandardTestDispatcher()

    internal val repository =
        AndroidSyncRepository(
            d2 = d2,
            preferences = preferences,
            analyticsHelper = analyticsHelper,
            domainErrorMapper = domainErrorMapper,
            userLanguageCache = userLanguageCache,
            dispatcher =
                Dispatcher(
                    testDispatcher,
                    testDispatcher,
                    testDispatcher,
                ),
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `Should configure secondary tracker if configuration exists`() =
        runTest {
            whenever(
                d2.settingModule().generalSetting().suspendGet(),
            ) doReturn
                GeneralSettings
                    .builder()
                    .encryptDB(false)
                    .matomoID(11111)
                    .matomoURL("MatomoURL")
                    .build()

            repository.updateProjectAnalytics()

            verify(analyticsHelper, times(1)).updateMatomoSecondaryTracker(any(), any())
        }

    @Test
    fun `Should not configure secondary tracker if matomo settings is missing`() =
        runTest {
            whenever(
                d2.settingModule().generalSetting().suspendGet(),
            ) doReturn
                GeneralSettings
                    .builder()
                    .encryptDB(false)
                    .build()

            repository.updateProjectAnalytics()

            verifyNoMoreInteractions(analyticsHelper)
        }

    @Test
    fun `Should not configure secondary tracker if no configuration exists`() =
        runTest {
            whenever(
                d2.settingModule().generalSetting().suspendGet(),
            ) doReturn null

            repository.updateProjectAnalytics()

            verify(analyticsHelper, times(0)).updateMatomoSecondaryTracker(any(), any())
        }

    @Test
    fun `Should clear secondary tracker`() =
        runTest {
            whenever(
                d2.settingModule().generalSetting().suspendGet(),
            ) doReturn null

            repository.updateProjectAnalytics()

            verify(analyticsHelper, times(0)).updateMatomoSecondaryTracker(any(), any())
            verify(analyticsHelper).clearMatomoSecondaryTracker()
        }

    @Test
    fun `Should report an expired session instead of an unavailable server`() =
        runTest {
            // GIVEN - once the tokens are discarded the SDK rejects every call, the ping included
            val d2Error =
                D2Error
                    .builder()
                    .errorCode(D2ErrorCode.OAUTH2_NO_VALID_TOKEN)
                    .errorDescription("There is no access token")
                    .build()
            val renewalRequired = DomainError.SessionRenewalRequiredError("Your session has expired")
            whenever(d2.systemInfoModule().ping().suspendGet())
                .thenAnswer { throw d2Error }
            whenever(domainErrorMapper.mapToDomainError(d2Error)) doReturn renewalRequired

            // WHEN & THEN - swallowing it as unavailability would hide the one problem only the
            // user can fix, so it travels on to the sync use case
            val thrown =
                try {
                    repository.isServerAvailable("SYNC_DATA")
                    null
                } catch (error: DomainError) {
                    error
                }
            assertEquals(renewalRequired, thrown)
        }

    @Test
    fun `Should report an unreachable server as unavailable`() =
        runTest {
            // GIVEN - a plain connectivity failure, which a later sync can retry
            whenever(d2.systemInfoModule().ping().suspendGet())
                .thenAnswer { throw RuntimeException("unreachable") }

            // WHEN & THEN
            assertFalse(repository.isServerAvailable("SYNC_DATA"))
        }

    @Test
    fun `Should refresh the cached user language after a metadata sync`() =
        runTest {
            // GIVEN - the UI language comes with the user settings in the metadata
            whenever(d2.metadataModule().download()) doReturn Observable.empty()

            // WHEN
            val result = repository.syncMetadata {}

            // THEN - the next screen reads the new language without touching the database
            assertTrue(result.isSuccess)
            verify(userLanguageCache).refresh()
        }

    @Test
    fun `Should not fail the metadata sync if the user language cannot be refreshed`() =
        runTest {
            // GIVEN
            whenever(d2.metadataModule().download()) doReturn Observable.empty()
            whenever(userLanguageCache.refresh()).thenAnswer { throw IllegalStateException("no database") }

            // WHEN & THEN - the cache keeps its last value; the sync itself succeeded
            assertTrue(repository.syncMetadata {}.isSuccess)
        }

    @Test
    fun `Should download the map layers through the suspend downloader`() =
        runTest {
            // GIVEN - the SDK hands out its MapLayerDownloader behind the untyped interface
            val mapLayerDownloader: MapLayerDownloader = mock(MapLayerDownloader::class.java)
            whenever(d2.mapsModule().mapLayersDownloader()) doReturn mapLayerDownloader

            // WHEN
            val result = repository.downloadMapMetadata()

            // THEN
            assertTrue(result.isSuccess)
            verify(mapLayerDownloader).suspendDownloadMetadata()
        }

    @Test
    fun `Should report the event download progress of event programs only`() =
        runTest {
            // GIVEN - no synchronization settings, so the limits come from the preferences
            // Deep stubs lose the generic type of eq(), so the filter chain is mocked by hand
            val programTypeFilter: EnumFilterConnector<ProgramCollectionRepository, ProgramType> = mock()
            val eventPrograms: ProgramCollectionRepository = mock()
            whenever(d2.programModule().programs().byProgramType()) doReturn programTypeFilter
            whenever(programTypeFilter.eq(ProgramType.WITHOUT_REGISTRATION)) doReturn eventPrograms
            whenever(eventPrograms.suspendGetUids()) doReturn listOf(EVENT_PROGRAM)
            whenever(d2.settingModule().synchronizationSettings().suspendGet()) doReturn null
            whenever(preferences.getInt(EVENT_MAX, EVENT_MAX_DEFAULT)) doReturn EVENT_LIMIT
            whenever(
                d2
                    .eventModule()
                    .eventDownloader()
                    .limit(EVENT_LIMIT)
                    .limitByOrgunit(false)
                    .limitByProgram(false)
                    .downloadFileResources(true)
                    .flowDownload(),
            ) doReturn
                flowOf(
                    TrackerD2Progress(
                        programs =
                            mapOf(
                                EVENT_PROGRAM to D2ProgressStatus(true, D2ProgressSyncStatus.SUCCESS),
                                TRACKER_PROGRAM to D2ProgressStatus(false),
                            ),
                    ),
                )
            val reported = mutableListOf<Map<String, DataSyncProgressStatus>>()

            // WHEN
            val result = repository.downloadEvents { reported += it }

            // THEN
            assertTrue(result.isSuccess)
            assertEquals(listOf(mapOf<String, DataSyncProgressStatus>(EVENT_PROGRAM to DataSyncProgressStatus.Success)), reported)
        }

    @Test
    fun `Should report the tracked entity download progress of tracker programs only`() =
        runTest {
            // GIVEN - no synchronization settings, so the limits come from the preferences
            val programTypeFilter: EnumFilterConnector<ProgramCollectionRepository, ProgramType> = mock()
            val trackerPrograms: ProgramCollectionRepository = mock()
            whenever(d2.programModule().programs().byProgramType()) doReturn programTypeFilter
            whenever(programTypeFilter.eq(ProgramType.WITH_REGISTRATION)) doReturn trackerPrograms
            whenever(trackerPrograms.suspendGetUids()) doReturn listOf(TRACKER_PROGRAM)
            whenever(d2.settingModule().synchronizationSettings().suspendGet()) doReturn null
            whenever(preferences.getInt(TEI_MAX, TEI_MAX_DEFAULT)) doReturn TEI_LIMIT
            whenever(
                d2
                    .trackedEntityModule()
                    .trackedEntityInstanceDownloader()
                    .limit(TEI_LIMIT)
                    .limitByOrgunit(false)
                    .downloadFileResources(true)
                    .limitByProgram(false)
                    .flowDownload(),
            ) doReturn
                flowOf(
                    TrackerD2Progress(
                        programs =
                            mapOf(
                                EVENT_PROGRAM to D2ProgressStatus(true, D2ProgressSyncStatus.SUCCESS),
                                TRACKER_PROGRAM to D2ProgressStatus(true, D2ProgressSyncStatus.ERROR),
                            ),
                    ),
                )
            val reported = mutableListOf<Map<String, DataSyncProgressStatus>>()

            // WHEN
            val result = repository.downloadTEIs { reported += it }

            // THEN
            assertTrue(result.isSuccess)
            assertEquals(listOf(mapOf<String, DataSyncProgressStatus>(TRACKER_PROGRAM to DataSyncProgressStatus.Failed)), reported)
        }

    @Test
    fun `Should report the data value download progress of every data set`() =
        runTest {
            // GIVEN
            whenever(d2.aggregatedModule().data().flowDownload()) doReturn
                flowOf(
                    AggregatedD2Progress(
                        dataSets =
                            mapOf(
                                "dataSet1" to D2ProgressStatus(true, D2ProgressSyncStatus.PARTIAL_ERROR),
                                "dataSet2" to D2ProgressStatus(false),
                            ),
                    ),
                )
            val reported = mutableListOf<Map<String, DataSyncProgressStatus>>()

            // WHEN
            val result = repository.downloadDataValues { reported += it }

            // THEN
            assertTrue(result.isSuccess)
            assertEquals(
                listOf(
                    mapOf<String, DataSyncProgressStatus>(
                        "dataSet1" to DataSyncProgressStatus.PartiallyFailed,
                        "dataSet2" to DataSyncProgressStatus.InProgress,
                    ),
                ),
                reported,
            )
        }

    @Test
    fun `Should report the file resource download progress`() =
        runTest {
            // GIVEN
            whenever(
                d2
                    .fileResourceModule()
                    .fileResourceDownloader()
                    .byDomainType()
                    .eq(FileResourceDomainType.DATA_VALUE)
                    .flowDownload(),
            ) doReturn flowOf(BaseD2Progress(isComplete = false, totalCalls = 2, doneCalls = listOf("call1")))
            val reported = mutableListOf<Double?>()

            // WHEN
            val result = repository.downloadDataFileResources { reported += it }

            // THEN
            assertTrue(result.isSuccess)
            assertEquals(listOf<Double?>(50.0), reported)
        }

    @Test
    fun `Should fill the reserved values up to the server setting`() =
        runTest {
            // GIVEN
            whenever(d2.settingModule().generalSetting().suspendGet()) doReturn
                GeneralSettings
                    .builder()
                    .encryptDB(false)
                    .reservedValues(RESERVED_VALUES)
                    .build()
            whenever(
                d2.trackedEntityModule().reservedValueManager().flowDownloadAllReservedValues(RESERVED_VALUES),
            ) doReturn flowOf(BaseD2Progress(isComplete = true, totalCalls = 1, doneCalls = listOf("call1")))
            val reported = mutableListOf<Double?>()

            // WHEN
            val result = repository.downloadReservedValues { reported += it }

            // THEN
            assertTrue(result.isSuccess)
            assertEquals(listOf<Double?>(100.0), reported)
        }

    @Test
    fun `Should map an SDK error thrown while downloading to a domain error`() =
        runTest {
            // GIVEN - the flow throws the D2Error itself, with no RuntimeException around it
            val d2Error =
                D2Error
                    .builder()
                    .errorCode(D2ErrorCode.API_RESPONSE_PROCESS_ERROR)
                    .errorDescription("Download failed")
                    .build()
            val domainError = DomainError.ServerError("Download failed")
            whenever(d2.aggregatedModule().data().flowDownload()) doReturn flow { throw d2Error }
            whenever(domainErrorMapper.mapToDomainError(d2Error)) doReturn domainError

            // WHEN
            val result = repository.downloadDataValues {}

            // THEN
            assertEquals(domainError, result.exceptionOrNull())
        }

    @Test
    fun `Should upload events, tracked entities, data values and complete registrations`() =
        runTest {
            // GIVEN
            val sdkFlow = TrackedFlow()
            whenever(d2.eventModule().events().flowUpload()) doReturn sdkFlow.flow()
            whenever(d2.trackedEntityModule().trackedEntityInstances().flowUpload()) doReturn sdkFlow.flow()
            whenever(d2.dataValueModule().dataValues().flowUpload()) doReturn sdkFlow.flow()
            whenever(d2.dataSetModule().dataSetCompleteRegistrations().flowUpload()) doReturn sdkFlow.flow()

            // WHEN
            val results = listOf(repository.uploadEvents(), repository.uploadTEIs(), repository.uploadDataValues())

            // THEN
            assertTrue(results.all { it.isSuccess })
            assertEquals(listOf(1, 1, 1, 1), sdkFlow.collections)
        }

    @Test
    fun `Should map an SDK error thrown while uploading to a domain error`() =
        runTest {
            // GIVEN
            val d2Error = d2Error()
            val domainError = DomainError.ServerError("Upload failed")
            whenever(d2.eventModule().events().flowUpload()) doReturn flow { throw d2Error }
            whenever(domainErrorMapper.mapToDomainError(d2Error)) doReturn domainError

            // WHEN & THEN
            assertEquals(domainError, repository.uploadEvents().exceptionOrNull())
        }

    @Test
    fun `Should not report a cancelled ping as an unavailable server`() =
        runTest(testDispatcher) {
            // GIVEN - the worker is stopped during the ping, which the SDK turns into a D2Error
            lateinit var sync: Job
            var availability: Boolean? = null
            whenever(d2.systemInfoModule().ping().suspendGet()).thenAnswer {
                sync.cancel()
                throw d2Error(D2ErrorCode.API_UNSUCCESSFUL_RESPONSE)
            }

            // WHEN
            sync = launch { availability = repository.isServerAvailable("SYNC_DATA") }
            sync.join()

            // THEN - the cancellation ends the sync instead of reporting the server as unavailable
            assertTrue(sync.isCancelled)
            assertEquals(null, availability)
        }

    @Test
    fun `Should flag, check and clear an unavailable periodic job`() =
        runTest {
            // GIVEN
            val value = d2.dataStoreModule().localDataStore().value("SYNC_DATA")
            whenever(value.suspendExists()) doReturn true

            // WHEN
            repository.setUnnavailableFlag("SYNC_DATA")
            val flagged = repository.isPeriodicJobFlagged("SYNC_DATA")
            repository.removeUnnavailableFlag("SYNC_DATA")

            // THEN
            assertTrue(flagged)
            verify(value).suspendSet("unavailable")
            verify(value).suspendDeleteIfExist()
        }

    private companion object {
        const val EVENT_PROGRAM = "eventProgram"
        const val TRACKER_PROGRAM = "trackerProgram"
        const val EVENT_LIMIT = 50
        const val TEI_LIMIT = 30
        const val RESERVED_VALUES = 20
    }
}
