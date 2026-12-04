package org.dhis2.mobile.sync.data

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.dates.dateTimeFormat
import org.dhis2.mobile.commons.error.DomainError
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.error.asD2Error
import org.dhis2.mobile.commons.error.withDomainErrorsAsResult
import org.dhis2.mobile.commons.providers.EVENT_MAX
import org.dhis2.mobile.commons.providers.EVENT_MAX_DEFAULT
import org.dhis2.mobile.commons.providers.LAST_DATA_SYNC
import org.dhis2.mobile.commons.providers.LAST_DATA_SYNC_STATUS
import org.dhis2.mobile.commons.providers.LAST_META_SYNC
import org.dhis2.mobile.commons.providers.LAST_META_SYNC_STATUS
import org.dhis2.mobile.commons.providers.LIMIT_BY_ORG_UNIT
import org.dhis2.mobile.commons.providers.LIMIT_BY_PROGRAM
import org.dhis2.mobile.commons.providers.MAX_RESERVED_VALUES
import org.dhis2.mobile.commons.providers.PreferenceProvider
import org.dhis2.mobile.commons.providers.SYNC_RESULT
import org.dhis2.mobile.commons.providers.TEI_MAX
import org.dhis2.mobile.commons.providers.TEI_MAX_DEFAULT
import org.dhis2.mobile.commons.reporting.AnalyticActions
import org.dhis2.mobile.commons.resources.UserLanguageCache
import org.dhis2.mobile.sync.model.DataSyncProgressStatus
import org.dhis2.mobile.sync.model.SMSConfigResult
import org.dhis2.mobile.sync.model.SyncResult
import org.dhis2.mobile.sync.model.toSyncPeriod
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.D2Manager
import org.hisp.dhis.android.core.arch.call.D2ProgressStatus
import org.hisp.dhis.android.core.arch.call.D2ProgressSyncStatus
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.fileresource.FileResourceDomainType
import org.hisp.dhis.android.core.map.layer.MapLayerDownloader
import org.hisp.dhis.android.core.program.ProgramType
import org.hisp.dhis.android.core.settings.LimitScope
import timber.log.Timber
import kotlin.math.ceil
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

internal class AndroidSyncRepository(
    private val d2: D2,
    private val preferences: PreferenceProvider,
    private val analyticsHelper: AnalyticActions,
    private val domainErrorMapper: DomainErrorMapper,
    private val dispatcher: Dispatcher,
    private val userLanguageCache: UserLanguageCache,
) : SyncRepository {
    private suspend fun <T> execute(block: suspend () -> Result<T>): Result<T> =
        withContext(dispatcher.io) {
            domainErrorMapper.withDomainErrorsAsResult(block)
        }

    override suspend fun currentMetadataSyncPeriod() =
        withContext(dispatcher.io) {
            d2
                .settingModule()
                .synchronizationSettings()
                .suspendGet()
                ?.metadataSync()
                ?.toSyncPeriod()
                ?: preferences
                    .getMetadataSyncPeriod()
                    .toLong()
                    .toSyncPeriod()
        }

    override suspend fun currentDataSyncPeriod() =
        withContext(dispatcher.io) {
            d2
                .settingModule()
                .synchronizationSettings()
                .suspendGet()
                ?.dataSync()
                ?.toSyncPeriod()
                ?: preferences
                    .getDataSyncPeriod()
                    .toLong()
                    .toSyncPeriod()
        }

    override suspend fun downloadFileResources(): Result<Unit> =
        execute {
            d2
                .fileResourceModule()
                .fileResourceDownloader()
                .byDomainType()
                .eq(FileResourceDomainType.ICON)
                .flowDownload()
                .collect()
            Result.success(Unit)
        }

    @OptIn(ExperimentalTime::class)
    override suspend fun saveMetadataSyncState(isSuccess: Boolean) {
        preferences.setValue(
            LAST_META_SYNC,
            Clock.System
                .now()
                .toLocalDateTime(TimeZone.currentSystemDefault())
                .format(dateTimeFormat),
        )
        preferences.setValue(LAST_META_SYNC_STATUS, isSuccess)
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun saveDataSyncState(isSuccess: Boolean) =
        execute {
            preferences.setValue(
                LAST_DATA_SYNC,
                Clock.System
                    .now()
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                    .format(dateTimeFormat),
            )
            val syncResult = syncResult()
            preferences.setValue(
                LAST_DATA_SYNC_STATUS,
                isSuccess && syncResult == SyncResult.Sync,
            )
            preferences.setValue(
                SYNC_RESULT,
                syncResult.name,
            )
            Result.success(Unit)
        }

    override suspend fun getAllProgramsInitialStatus() =
        execute {
            val programMap =
                d2
                    .programModule()
                    .programs()
                    .suspendGetUids()
                    .associateWith {
                        DataSyncProgressStatus.None
                    }
            val aggregateMap =
                d2.dataSetModule().dataSets().suspendGetUids().associateWith {
                    DataSyncProgressStatus.None
                }

            Result.success(programMap + aggregateMap)
        }

    override suspend fun getAllEventPrograms() =
        execute {
            val uids =
                d2
                    .programModule()
                    .programs()
                    .byProgramType()
                    .eq(ProgramType.WITHOUT_REGISTRATION)
                    .suspendGetUids()
            Result.success(uids)
        }

    override suspend fun getAllTrackerPrograms() =
        execute {
            val uids =
                d2
                    .programModule()
                    .programs()
                    .byProgramType()
                    .eq(ProgramType.WITH_REGISTRATION)
                    .suspendGetUids()
            Result.success(uids)
        }

    override suspend fun getAllDataSets() =
        execute {
            val uids =
                d2
                    .dataSetModule()
                    .dataSets()
                    .suspendGetUids()
            Result.success(uids)
        }

    override suspend fun saveDataSyncError(stackTrace: String) {
        withContext(dispatcher.io) {
            d2
                .dataStoreModule()
                .localDataStore()
                .value("DATASYNCERROR")
                .suspendSet(stackTrace)
        }
    }

    override suspend fun isLoggedIn() =
        withContext(dispatcher.io) {
            D2Manager.isD2Instantiated() && d2.userModule().suspendIsLogged()
        }

    override suspend fun isServerAvailable(syncJobName: String): Boolean =
        withContext(dispatcher.io) {
            try {
                d2.systemInfoModule().ping().suspendGet()
                true
            } catch (error: Exception) {
                // The SDK turns a cancelled ping into a D2Error: do not report it as an unavailable server
                ensureActive()
                val domainError = error.asD2Error()?.let { domainErrorMapper.mapToDomainError(it) }
                if (domainError is DomainError.SessionRenewalRequiredError) {
                    throw domainError
                }
                false
            }
        }

    override suspend fun setUnnavailableFlag(syncJobName: String) {
        withContext(dispatcher.io) {
            d2
                .dataStoreModule()
                .localDataStore()
                .value(syncJobName)
                .suspendSet("unavailable")
        }
    }

    override suspend fun removeUnnavailableFlag(syncJobName: String) {
        withContext(dispatcher.io) {
            d2
                .dataStoreModule()
                .localDataStore()
                .value(syncJobName)
                .suspendDeleteIfExist()
        }
    }

    override suspend fun isPeriodicJobFlagged(syncJobName: String): Boolean =
        withContext(dispatcher.io) {
            d2
                .dataStoreModule()
                .localDataStore()
                .value(syncJobName)
                .suspendExists()
        }

    private suspend fun syncResult(): SyncResult {
        val eventsOk =
            d2
                .eventModule()
                .events()
                .byAggregatedSyncState()
                .notIn(State.SYNCED)
                .suspendGet()
                .isEmpty()
        val teiOk =
            d2
                .trackedEntityModule()
                .trackedEntityInstances()
                .byAggregatedSyncState()
                .notIn(
                    State.SYNCED,
                    State.RELATIONSHIP,
                ).suspendGet()
                .isEmpty()

        if (eventsOk && teiOk) {
            return SyncResult.Sync
        }

        val anyEventsToPostOrToUpdate =
            d2
                .eventModule()
                .events()
                .byAggregatedSyncState()
                .`in`(
                    State.TO_POST,
                    State.TO_UPDATE,
                ).suspendGet()
                .isNotEmpty()
        val anyTeiToPostOrToUpdate =
            d2
                .trackedEntityModule()
                .trackedEntityInstances()
                .byAggregatedSyncState()
                .`in`(State.TO_POST, State.TO_UPDATE)
                .suspendGet()
                .isNotEmpty()

        if (anyEventsToPostOrToUpdate || anyTeiToPostOrToUpdate) {
            return SyncResult.Incomplete
        }

        return SyncResult.Error
    }

    override suspend fun downloadMapMetadata(): Result<Unit> =
        execute {
            // MapModule declares the downloader as UntypedModuleDownloader, which only has the Rx
            // form. Its implementation always returns the MapLayerDownloader, which has the
            // suspend one: the cast holds for every SDK version that keeps that implementation.
            (d2.mapsModule().mapLayersDownloader() as MapLayerDownloader).suspendDownloadMetadata()
            Result.success(Unit)
        }

    override suspend fun refreshSyncSettings() =
        execute {
            d2.settingModule().synchronizationSettings().suspendDownload()
            Result.success(Unit)
        }

    override suspend fun syncMetadata(onProgressUpdate: (Int) -> Unit) =
        execute {
            d2.metadataModule().download().blockingForEach { progress ->
                onProgressUpdate(ceil(progress.percentage() ?: 0.0).toInt())
            }
            refreshUserLanguage()
            Result.success(Unit)
        }

    override suspend fun updateProjectAnalytics(): Result<Unit> =
        execute {
            d2.settingModule().generalSetting().suspendGet()?.let { globalSettings ->
                if (globalSettings.matomoID() != null && globalSettings.matomoURL() != null) {
                    analyticsHelper.updateMatomoSecondaryTracker(
                        globalSettings.matomoURL()!!,
                        globalSettings.matomoID()!!,
                    )
                }
            } ?: analyticsHelper.clearMatomoSecondaryTracker()
            Result.success(Unit)
        }

    override suspend fun setUpSMS(): Result<SMSConfigResult> =
        execute {
            val smsConfig =
                d2
                    .smsModule()
                    .configCase()
                    .getSmsModuleConfig()
                    .blockingGet()
            val isEnabled = smsConfig.isModuleEnabled

            var result: SMSConfigResult = SMSConfigResult.DoNothing
            d2.settingModule().generalSetting().suspendGet()?.let { globalSettings ->
                val gateway = globalSettings.smsGateway()

                if (gateway.isNullOrEmpty().not()) {
                    d2
                        .smsModule()
                        .configCase()
                        .setGatewayNumber(gateway)
                        .blockingAwait()
                    if (!isEnabled) {
                        result = SMSConfigResult.EnableModule
                    }
                } else {
                    d2
                        .smsModule()
                        .configCase()
                        .deleteGatewayNumber()
                        .blockingAwait()
                    if (isEnabled) {
                        result = SMSConfigResult.DisableModule
                    }
                }

                d2
                    .smsModule()
                    .configCase()
                    .setConfirmationSenderNumber(globalSettings.smsResultSender())
                    .blockingAwait()
            }
            Result.success(result)
        }

    override suspend fun toggleSMS(enable: Boolean): Result<Unit> =
        execute {
            val currentStatus =
                d2
                    .smsModule()
                    .configCase()
                    .getSmsModuleConfig()
                    .blockingGet()
                    .isModuleEnabled
            if (currentStatus != enable) {
                d2
                    .smsModule()
                    .configCase()
                    .setModuleEnabled(enable)
                    .blockingAwait()
            }

            if (currentStatus.not() && enable) {
                d2
                    .smsModule()
                    .configCase()
                    .refreshMetadataIds()
                    .blockingAwait()
            }

            Result.success(Unit)
        }

    override suspend fun uploadEvents(): Result<Unit> =
        execute {
            d2
                .eventModule()
                .events()
                .flowUpload()
                .collect()
            Result.success(Unit)
        }

    override suspend fun uploadTEIs(): Result<Unit> =
        execute {
            d2
                .trackedEntityModule()
                .trackedEntityInstances()
                .flowUpload()
                .collect()
            Result.success(Unit)
        }

    override suspend fun uploadDataValues(): Result<Unit> =
        execute {
            d2
                .dataValueModule()
                .dataValues()
                .flowUpload()
                .collect()
            d2
                .dataSetModule()
                .dataSetCompleteRegistrations()
                .flowUpload()
                .collect()
            Result.success(Unit)
        }

    override suspend fun downloadEvents(
        onProgressUpdate: suspend (progressData: Map<String, DataSyncProgressStatus>) -> Unit,
    ): Result<Unit> =
        execute {
            val eventProgramUids =
                d2
                    .programModule()
                    .programs()
                    .byProgramType()
                    .eq(ProgramType.WITHOUT_REGISTRATION)
                    .suspendGetUids()

            val globalSettings =
                d2
                    .settingModule()
                    .synchronizationSettings()
                    .suspendGet()
                    ?.programSettings()
                    ?.globalSettings()

            val eventLimit =
                globalSettings?.eventsDownload() ?: preferences.getInt(
                    EVENT_MAX,
                    EVENT_MAX_DEFAULT,
                )

            val limitByOrgUnit =
                globalSettings?.settingDownload()?.let {
                    it == LimitScope.PER_ORG_UNIT || it == LimitScope.PER_OU_AND_PROGRAM
                } ?: preferences.getBoolean(
                    LIMIT_BY_ORG_UNIT,
                    false,
                )

            val limitByProgram =
                globalSettings?.settingDownload()?.let {
                    it == LimitScope.PER_PROGRAM || it == LimitScope.PER_OU_AND_PROGRAM
                } ?: preferences.getBoolean(
                    LIMIT_BY_PROGRAM,
                    false,
                )

            d2
                .eventModule()
                .eventDownloader()
                .limit(eventLimit)
                .limitByOrgunit(limitByOrgUnit)
                .limitByProgram(limitByProgram)
                .downloadFileResources(true)
                .flowDownload()
                .collect { progress ->
                    val progressData =
                        progress
                            .programs()
                            .filter { entry ->
                                eventProgramUids.contains(entry.key)
                            }.mapValues { (_, programProgress) ->
                                programProgress.toSycStatus()
                            }
                    onProgressUpdate(progressData)
                }

            Result.success(Unit)
        }

    override suspend fun downloadTEIs(onProgressUpdate: suspend (progressData: Map<String, DataSyncProgressStatus>) -> Unit): Result<Unit> =
        execute {
            val trackerProgramUids =
                d2
                    .programModule()
                    .programs()
                    .byProgramType()
                    .eq(ProgramType.WITH_REGISTRATION)
                    .suspendGetUids()

            val globalSettings =
                d2
                    .settingModule()
                    .synchronizationSettings()
                    .suspendGet()
                    ?.programSettings()
                    ?.globalSettings()

            val teiLimit =
                globalSettings?.teiDownload() ?: preferences.getInt(
                    TEI_MAX,
                    TEI_MAX_DEFAULT,
                )

            val limitByOrgUnit =
                globalSettings?.settingDownload()?.let {
                    it == LimitScope.PER_ORG_UNIT || it == LimitScope.PER_OU_AND_PROGRAM
                } ?: preferences.getBoolean(
                    LIMIT_BY_ORG_UNIT,
                    false,
                )

            val limitByProgram =
                globalSettings?.settingDownload()?.let {
                    it == LimitScope.PER_PROGRAM || it == LimitScope.PER_OU_AND_PROGRAM
                } ?: preferences.getBoolean(
                    LIMIT_BY_PROGRAM,
                    false,
                )

            d2
                .trackedEntityModule()
                .trackedEntityInstanceDownloader()
                .limit(teiLimit)
                .limitByOrgunit(limitByOrgUnit)
                .downloadFileResources(true)
                .limitByProgram(limitByProgram)
                .flowDownload()
                .collect { progress ->
                    val progressData =
                        progress
                            .programs()
                            .filter { entry ->
                                trackerProgramUids.contains(entry.key)
                            }.mapValues { (_, programProgress) ->
                                programProgress.toSycStatus()
                            }
                    onProgressUpdate(progressData)
                }
            Result.success(Unit)
        }

    override suspend fun downloadDataValues(onProgressUpdate: (progressData: Map<String, DataSyncProgressStatus>) -> Unit): Result<Unit> =
        execute {
            d2
                .aggregatedModule()
                .data()
                .flowDownload()
                .collect { progress ->
                    val progressData =
                        progress.dataSets().mapValues { (_, dataSetProgress) ->
                            dataSetProgress.toSycStatus()
                        }
                    onProgressUpdate(progressData)
                }
            Result.success(Unit)
        }

    override suspend fun downloadDataFileResources(onProgressUpdate: (progress: Double?) -> Unit): Result<Unit> =
        execute {
            d2
                .fileResourceModule()
                .fileResourceDownloader()
                .byDomainType()
                .eq(FileResourceDomainType.DATA_VALUE)
                .flowDownload()
                .collect { progress ->
                    onProgressUpdate(progress.percentage())
                }
            Result.success(Unit)
        }

    override suspend fun downloadReservedValues(onProgressUpdate: (progress: Double?) -> Unit): Result<Unit> =
        execute {
            val maxNumberOfValuesToFillUp =
                d2
                    .settingModule()
                    .generalSetting()
                    .suspendGet()
                    ?.reservedValues() ?: MAX_RESERVED_VALUES

            d2
                .trackedEntityModule()
                .reservedValueManager()
                .flowDownloadAllReservedValues(maxNumberOfValuesToFillUp)
                .collect { progress ->
                    onProgressUpdate(progress.percentage())
                }
            Result.success(Unit)
        }

    private fun D2ProgressStatus.toSycStatus() =
        when {
            isComplete.not() -> DataSyncProgressStatus.InProgress
            syncStatus == D2ProgressSyncStatus.SUCCESS -> DataSyncProgressStatus.Success
            syncStatus == D2ProgressSyncStatus.ERROR -> DataSyncProgressStatus.Failed
            syncStatus == D2ProgressSyncStatus.PARTIAL_ERROR -> DataSyncProgressStatus.PartiallyFailed
            else -> DataSyncProgressStatus.None
        }

    private fun refreshUserLanguage() {
        try {
            userLanguageCache.refresh()
        } catch (e: Exception) {
            Timber.w(e, "Could not refresh the cached user language after metadata sync")
        }
    }
}
