package org.dhis2.mobile.aggregates.domain

import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.aggregates.data.DataSetInstanceRepository
import org.dhis2.mobile.aggregates.data.OptionRepository
import org.dhis2.mobile.aggregates.model.CellElement
import org.dhis2.mobile.aggregates.model.DataSetInstanceConfiguration
import org.dhis2.mobile.aggregates.model.OptionData
import org.dhis2.mobile.aggregates.ui.constants.NO_SECTION_UID
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

internal class SetDataValueTest {
    private val repository: DataSetInstanceRepository = mock()
    private val optionRepository: OptionRepository = mock()
    private val setDataValue =
        SetDataValue(
            dataSetUid = "dataSetUid",
            periodId = "202612",
            orgUnitUid = "orgUnitUid",
            attrOptionComboUid = "attrOptionComboUid",
            repository = repository,
            optionRepository = optionRepository,
        )

    @Test
    fun `a field of the data set is saved as a table cell saves it`() =
        runTest {
            givenConfiguration()
            whenever(repository.updateValue(any(), any(), any(), any(), any(), anyOrNull(), any()))
                .thenReturn(Result.success(Unit))

            val result = setDataValue("dataElementUid", "cocUid", "12")

            assertTrue(result.isSuccess)
            verify(repository).updateValue(
                periodId = "202612",
                orgUnitUid = "orgUnitUid",
                attrOptionComboUid = "attrOptionComboUid",
                dataElementUid = "dataElementUid",
                categoryOptionComboUid = "cocUid",
                value = "12",
                sourceDataSetUid = "dataSetUid",
            )
        }

    @Test
    fun `a data element that is not in the data set is refused`() =
        runTest {
            givenConfiguration()

            val result = setDataValue("otherDataElementUid", "cocUid", "12")

            assertIs<FieldNotEditableException>(result.exceptionOrNull())
            verifyNothingSaved()
        }

    @Test
    fun `a category option combo of another category combo is refused`() =
        runTest {
            givenConfiguration()

            val result = setDataValue("dataElementUid", "otherCocUid", "12")

            assertIs<FieldNotEditableException>(result.exceptionOrNull())
            verifyNothingSaved()
        }

    @Test
    fun `a field of an instance that cannot be edited is refused`() =
        runTest {
            givenConfiguration(editable = false)

            val result = setDataValue("dataElementUid", "cocUid", "12")

            assertIs<FieldNotEditableException>(result.exceptionOrNull())
            verifyNothingSaved()
        }

    @Test
    fun `a category option combo the user cannot write is refused`() =
        runTest {
            givenConfiguration(blockedCategoryOptionCombos = listOf("cocUid"))

            val result = setDataValue("dataElementUid", "cocUid", "12")

            assertIs<FieldNotEditableException>(result.exceptionOrNull())
            verifyNothingSaved()
        }

    @Test
    fun `an option of the data element's option set is saved`() =
        runTest {
            givenConfiguration(options = listOf("1", "2"))
            whenever(repository.updateValue(any(), any(), any(), any(), any(), anyOrNull(), any()))
                .thenReturn(Result.success(Unit))

            assertTrue(setDataValue("dataElementUid", "cocUid", "2").isSuccess)
            assertTrue(setDataValue("dataElementUid", "cocUid", null).isSuccess)
        }

    @Test
    fun `a value outside the data element's option set is refused`() =
        runTest {
            givenConfiguration(options = listOf("1", "2"))

            val result = setDataValue("dataElementUid", "cocUid", "7")

            assertIs<ValueNotInOptionSetException>(result.exceptionOrNull())
            verifyNothingSaved()
        }

    @Test
    fun `a multi text value is saved only when every value is an option`() =
        runTest {
            givenConfiguration(options = listOf("SULFA", "NSAIDS"), isMultiText = true)
            whenever(repository.updateValue(any(), any(), any(), any(), any(), anyOrNull(), any()))
                .thenReturn(Result.success(Unit))

            assertTrue(setDataValue("dataElementUid", "cocUid", "SULFA,NSAIDS").isSuccess)
            assertIs<ValueNotInOptionSetException>(setDataValue("dataElementUid", "cocUid", "SULFA,OTHER").exceptionOrNull())
        }

    @Test
    fun `a failure reading the configuration is returned and nothing is saved`() =
        runTest {
            val error = IllegalStateException("db")
            whenever(repository.dataSetInstanceConfiguration(any(), any(), any(), any(), any()))
                .thenAnswer { throw error }

            val result = setDataValue("dataElementUid", "cocUid", "12")

            assertEquals(error, result.exceptionOrNull())
            verifyNothingSaved()
        }

    private suspend fun givenConfiguration(
        editable: Boolean = true,
        blockedCategoryOptionCombos: List<String> = emptyList(),
        options: List<String> = emptyList(),
        isMultiText: Boolean = false,
    ) {
        whenever(optionRepository.options("dataElementUid"))
            .thenReturn(options.map { OptionData(uid = it, code = it, label = it) })
        whenever(
            repository.dataSetInstanceConfiguration(
                dataSetUid = "dataSetUid",
                periodId = "202612",
                orgUnitUid = "orgUnitUid",
                attrOptionComboUid = "attrOptionComboUid",
                sectionUid = NO_SECTION_UID,
            ),
        ).thenReturn(
            DataSetInstanceConfiguration(
                hasDataElementDecoration = false,
                compulsoryDataElements = emptyList(),
                allDataSetElements =
                    listOf(
                        CellElement(
                            uid = "dataElementUid",
                            categoryComboUid = "categoryComboUid",
                            label = "Doses",
                            description = null,
                            isMultiText = isMultiText,
                        ),
                    ),
                greyedOutFields = emptyList(),
                blockedCategoryOptionCombos = blockedCategoryOptionCombos,
                editable = editable,
                categoryOptionCombosByCategoryCombo = mapOf("categoryComboUid" to listOf("cocUid")),
            ),
        )
    }

    private suspend fun verifyNothingSaved() {
        verify(repository, never()).updateValue(any(), any(), any(), any(), any(), anyOrNull(), any())
    }
}
