package org.dhis2.mobile.sync.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.dataset.DataSetCompleteRegistrationCollectionRepository
import org.hisp.dhis.android.core.datavalue.DataValueCollectionRepository
import org.mockito.Mockito
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncDataValueRepositoryImplTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val testDispatcher = StandardTestDispatcher()
    private val sdkFlow = TrackedFlow()
    private val repository = SyncDataValueRepositoryImpl(d2, mock<DomainErrorMapper>(), testDispatcherOf(testDispatcher))

    @Test
    fun `Should upload the data values of the data set instance`() =
        runTest(testDispatcher) {
            val dataValues = FilterableRepository(DataValueCollectionRepository::class.java)
            whenever(d2.dataValueModule().dataValues()) doReturn dataValues.mock
            whenever(dataValues.mock.flowUpload()) doReturn sdkFlow.flow()
            val categoryOptionCombos = listOf("coc1", "coc2")

            repository.uploadDataValues(DATA_SET_UID, ORG_UNIT_UID, PERIOD_ID, AOC_UID, categoryOptionCombos)

            assertEquals(
                listOf<Pair<String, Any?>>(
                    "byAttributeOptionComboUid.eq" to AOC_UID,
                    "byOrganisationUnitUid.eq" to ORG_UNIT_UID,
                    "byPeriod.eq" to PERIOD_ID,
                    "byCategoryOptionComboUid.in" to categoryOptionCombos,
                ),
                dataValues.filters,
            )
            assertEquals(listOf(1), sdkFlow.collections)
        }

    @Test
    fun `Should upload the complete registration of the data set instance`() =
        runTest(testDispatcher) {
            val registrations = FilterableRepository(DataSetCompleteRegistrationCollectionRepository::class.java)
            whenever(d2.dataSetModule().dataSetCompleteRegistrations()) doReturn registrations.mock
            whenever(registrations.mock.flowUpload()) doReturn sdkFlow.flow()

            repository.uploadCompleteRegistrations(DATA_SET_UID, ORG_UNIT_UID, PERIOD_ID, AOC_UID)

            assertEquals(
                listOf<Pair<String, Any?>>(
                    "byDataSetUid.eq" to DATA_SET_UID,
                    "byAttributeOptionComboUid.eq" to AOC_UID,
                    "byOrganisationUnitUid.eq" to ORG_UNIT_UID,
                    "byPeriod.eq" to PERIOD_ID,
                ),
                registrations.filters,
            )
            assertEquals(listOf(1), sdkFlow.collections)
        }

    private companion object {
        const val DATA_SET_UID = "dataSetUid"
        const val ORG_UNIT_UID = "orgUnitUid"
        const val PERIOD_ID = "202401"
        const val AOC_UID = "aocUid"
    }
}
