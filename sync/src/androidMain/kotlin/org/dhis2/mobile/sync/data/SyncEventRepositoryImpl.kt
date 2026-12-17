package org.dhis2.mobile.sync.data

import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.error.withDomainErrors
import org.hisp.dhis.android.core.D2

internal class SyncEventRepositoryImpl(
    private val d2: D2,
    private val domainErrorMapper: DomainErrorMapper,
    private val dispatcher: Dispatcher,
) : SyncEventRepository {
    private suspend fun <T> execute(block: suspend () -> T): T = withContext(dispatcher.io) { domainErrorMapper.withDomainErrors(block) }

    override suspend fun uploadEvent(eventUid: String) {
        execute {
            d2
                .eventModule()
                .events()
                .byUid()
                .eq(eventUid)
                .flowUpload()
                .collect()
        }
    }

    override suspend fun downloadEvent(eventUid: String) {
        execute {
            d2
                .eventModule()
                .eventDownloader()
                .byUid()
                .eq(eventUid)
                .downloadFileResources(true)
                .flowDownload()
                .collect()
        }
    }

    override suspend fun downloadFileResources(eventUid: String) {
        execute {
            d2
                .fileResourceModule()
                .fileResourceDownloader()
                .byEventUid()
                .eq(eventUid)
                .flowDownload()
                .collect()
        }
    }
}
