package org.dhis2.mobile.sync.data

import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.error.withDomainErrors
import org.dhis2.mobile.sync.domain.DataSetUid
import org.hisp.dhis.android.core.D2

internal class SyncDataSetRepositoryImpl(
    private val d2: D2,
    private val domainErrorMapper: DomainErrorMapper,
    private val dispatcher: Dispatcher,
) : SyncDataSetRepository {
    private suspend fun <T> execute(block: suspend () -> T): T = withContext(dispatcher.io) { domainErrorMapper.withDomainErrors(block) }

    override suspend fun uploadDataSet(dataSetUid: DataSetUid) {
        execute {
            d2
                .dataSetModule()
                .dataSetInstances()
                .byDataSetUid()
                .eq(dataSetUid)
                .suspendGet()
                .forEach { dataSetInstance ->
                    d2
                        .dataValueModule()
                        .dataValues()
                        .byOrganisationUnitUid()
                        .eq(dataSetInstance.organisationUnitUid())
                        .byPeriod()
                        .eq(dataSetInstance.period())
                        .byAttributeOptionComboUid()
                        .eq(dataSetInstance.attributeOptionComboUid())
                        .flowUpload()
                        .collect()
                }
        }
    }

    override suspend fun uploadCompleteRegistration(dataSetUid: DataSetUid) {
        execute {
            d2
                .dataSetModule()
                .dataSetCompleteRegistrations()
                .byDataSetUid()
                .eq(dataSetUid)
                .flowUpload()
                .collect()
        }
    }

    // TODO: The sdk does not provide methods to download data values for a given dataset
    override suspend fun downloadDataSet(dataSetUid: DataSetUid) {
        // Do nothing
    }
}
