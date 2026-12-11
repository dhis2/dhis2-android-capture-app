package org.dhis2.mobile.sync.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.dataset.DataSetCompleteRegistrationCollectionRepository
import org.hisp.dhis.android.core.dataset.DataSetInstance
import org.hisp.dhis.android.core.dataset.DataSetInstanceCollectionRepository
import org.hisp.dhis.android.core.datavalue.DataValueCollectionRepository
import org.mockito.Mockito
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncDataSetRepositoryImplTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val testDispatcher = StandardTestDispatcher()
    private val sdkFlow = TrackedFlow()
    private val repository = SyncDataSetRepositoryImpl(d2, mock<DomainErrorMapper>(), testDispatcherOf(testDispatcher))

    @Test
    fun `Should upload the data values of every instance of the data set`() =
        runTest(testDispatcher) {
            val instances = FilterableRepository(DataSetInstanceCollectionRepository::class.java)
            val dataValues = FilterableRepository(DataValueCollectionRepository::class.java)
            whenever(d2.dataSetModule().dataSetInstances()) doReturn instances.mock
            whenever(d2.dataValueModule().dataValues()) doReturn dataValues.mock
            val dataSetInstances = listOf(instance("ou1", "202401", "aoc1"), instance("ou2", "202402", "aoc2"))
            whenever(instances.mock.suspendGet()) doReturn dataSetInstances
            whenever(dataValues.mock.flowUpload()) doReturn sdkFlow.flow()

            repository.uploadDataSet(DATA_SET_UID)

            assertEquals(listOf<Pair<String, Any?>>("byDataSetUid.eq" to DATA_SET_UID), instances.filters)
            assertEquals(
                listOf<Pair<String, Any?>>(
                    "byOrganisationUnitUid.eq" to "ou1",
                    "byPeriod.eq" to "202401",
                    "byAttributeOptionComboUid.eq" to "aoc1",
                    "byOrganisationUnitUid.eq" to "ou2",
                    "byPeriod.eq" to "202402",
                    "byAttributeOptionComboUid.eq" to "aoc2",
                ),
                dataValues.filters,
            )
            assertEquals(listOf(2), sdkFlow.collections)
        }

    @Test
    fun `Should upload the complete registrations of the data set`() =
        runTest(testDispatcher) {
            val registrations = FilterableRepository(DataSetCompleteRegistrationCollectionRepository::class.java)
            whenever(d2.dataSetModule().dataSetCompleteRegistrations()) doReturn registrations.mock
            whenever(registrations.mock.flowUpload()) doReturn sdkFlow.flow()

            repository.uploadCompleteRegistration(DATA_SET_UID)

            assertEquals(listOf<Pair<String, Any?>>("byDataSetUid.eq" to DATA_SET_UID), registrations.filters)
            assertEquals(listOf(1), sdkFlow.collections)
        }

    private fun instance(
        orgUnit: String,
        period: String,
        attributeOptionCombo: String,
    ): DataSetInstance =
        mock {
            on { organisationUnitUid() } doReturn orgUnit
            on { period() } doReturn period
            on { attributeOptionComboUid() } doReturn attributeOptionCombo
        }

    private companion object {
        const val DATA_SET_UID = "dataSetUid"
    }
}
