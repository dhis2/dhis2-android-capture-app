package org.dhis2.mobile.sync.data

import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.error.withDomainErrors
import org.dhis2.mobile.sync.domain.DataSetUid
import org.dhis2.mobile.sync.model.CategoryOptionComboUid
import org.dhis2.mobile.sync.model.OrgUnitUid
import org.dhis2.mobile.sync.model.PeriodId
import org.hisp.dhis.android.core.D2

internal class SyncDataValueRepositoryImpl(
    private val d2: D2,
    private val domainErrorMapper: DomainErrorMapper,
    private val dispatcher: Dispatcher,
) : SyncDataValueRepository {
    private suspend fun <T> execute(block: suspend () -> T): T = withContext(dispatcher.io) { domainErrorMapper.withDomainErrors(block) }

    override suspend fun uploadDataValues(
        dataSetUid: DataSetUid,
        orgUnitUid: OrgUnitUid,
        periodId: PeriodId,
        attributeOptionComboUid: CategoryOptionComboUid,
        categoryOptionComboUids: List<CategoryOptionComboUid>,
    ) {
        execute {
            d2
                .dataValueModule()
                .dataValues()
                .byAttributeOptionComboUid()
                .eq(attributeOptionComboUid)
                .byOrganisationUnitUid()
                .eq(orgUnitUid)
                .byPeriod()
                .eq(periodId)
                .byCategoryOptionComboUid()
                .`in`(categoryOptionComboUids)
                .flowUpload()
                .collect()
        }
    }

    override suspend fun uploadCompleteRegistrations(
        dataSetUid: DataSetUid,
        orgUnitUid: OrgUnitUid,
        periodId: PeriodId,
        attributeOptionComboUid: CategoryOptionComboUid,
    ) {
        execute {
            d2
                .dataSetModule()
                .dataSetCompleteRegistrations()
                .byDataSetUid()
                .eq(dataSetUid)
                .byAttributeOptionComboUid()
                .eq(attributeOptionComboUid)
                .byOrganisationUnitUid()
                .eq(orgUnitUid)
                .byPeriod()
                .eq(periodId)
                .flowUpload()
                .collect()
        }
    }

    // TODO: The sdk does not provide methods to download data values for a given data set instance
    override suspend fun downloadDataValues(
        dataSetUid: DataSetUid,
        orgUnitUid: OrgUnitUid,
        periodId: PeriodId,
        attributeOptionComboUid: CategoryOptionComboUid,
    ) {
        // Do nothing
    }
}
