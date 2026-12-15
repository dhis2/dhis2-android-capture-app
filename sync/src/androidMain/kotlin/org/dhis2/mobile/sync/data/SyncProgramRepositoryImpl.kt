package org.dhis2.mobile.sync.data

import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.error.withDomainErrors
import org.dhis2.mobile.sync.model.ProgramType
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.program.ProgramType as CoreProgramType

internal class SyncProgramRepositoryImpl(
    private val d2: D2,
    private val domainErrorMapper: DomainErrorMapper,
    private val dispatcher: Dispatcher,
) : SyncProgramRepository {
    private suspend fun <T> execute(block: suspend () -> T): T = withContext(dispatcher.io) { domainErrorMapper.withDomainErrors(block) }

    override suspend fun getProgramType(programUid: String): ProgramType =
        execute {
            when (
                d2
                    .programModule()
                    .programs()
                    .uid(programUid)
                    .suspendGet()
                    ?.programType
            ) {
                CoreProgramType.WITH_REGISTRATION -> ProgramType.Tracker
                CoreProgramType.WITHOUT_REGISTRATION -> ProgramType.Event
                null -> ProgramType.None
            }
        }

    override suspend fun uploadTrackerProgram(programUid: String) {
        execute {
            d2
                .trackedEntityModule()
                .trackedEntityInstances()
                .byProgramUids(listOf(programUid))
                .flowUpload()
                .collect()
        }
    }

    override suspend fun downloadTrackerProgram(programUid: String) {
        execute {
            d2
                .trackedEntityModule()
                .trackedEntityInstanceDownloader()
                .byProgramUid(programUid)
                .downloadFileResources(true)
                .flowDownload()
                .collect()
        }
    }

    override suspend fun uploadEventProgram(programUid: String) {
        execute {
            d2
                .eventModule()
                .events()
                .byProgramUid()
                .eq(programUid)
                .flowUpload()
                .collect()
        }
    }

    override suspend fun downloadEventProgram(programUid: String) {
        execute {
            d2
                .eventModule()
                .eventDownloader()
                .byProgramUid(programUid)
                .downloadFileResources(true)
                .flowDownload()
                .collect()
        }
    }

    override suspend fun downloadFileResources(programUid: String) {
        execute {
            d2
                .fileResourceModule()
                .fileResourceDownloader()
                .byProgramUid()
                .eq(programUid)
                .flowDownload()
                .collect()
        }
    }

    override suspend fun allTeisAreSynced(programUid: String) =
        execute {
            d2
                .trackedEntityModule()
                .trackedEntityInstances()
                .byProgramUids(listOf(programUid))
                .byAggregatedSyncState()
                .notIn(State.SYNCED, State.RELATIONSHIP)
                .suspendGet()
                .isEmpty()
        }

    override suspend fun allEventsAreSynced(programUid: String) =
        execute {
            d2
                .eventModule()
                .events()
                .byProgramUid()
                .eq(programUid)
                .byAggregatedSyncState()
                .notIn(State.SYNCED)
                .suspendGet()
                .isEmpty()
        }
}
