package org.dhis2.mobile.aggregates.domain

import kotlinx.coroutines.CancellationException
import org.dhis2.mobile.aggregates.data.DataSetInstanceRepository
import org.dhis2.mobile.aggregates.data.OptionRepository
import org.dhis2.mobile.aggregates.model.DataSetInstanceConfiguration
import org.dhis2.mobile.aggregates.ui.constants.NO_SECTION_UID
import org.dhis2.mobile.aggregates.ui.inputs.TableId

internal class SetDataValue(
    val dataSetUid: String,
    val periodId: String,
    val orgUnitUid: String,
    val attrOptionComboUid: String,
    val repository: DataSetInstanceRepository,
    private val optionRepository: OptionRepository,
) : ValueValidator(repository) {
    suspend operator fun invoke(
        rowIds: List<TableId>,
        columnIds: List<TableId>,
        value: String?,
    ): Result<Unit> {
        val dataElementUid = checkOnlyOneDataElementIsProvided(rowIds, columnIds)
        val categoryOptionComboUid = checkedCategoryOptionCombos(dataSetUid, dataElementUid, rowIds, columnIds)

        return save(dataElementUid, categoryOptionComboUid, value)
    }

    /**
     * Saves a field that does not come from a table cell, such as one of a custom form. A table only
     * lets the user edit the cells [DataSetInstanceConfiguration.isCellEditable] allows; a field from
     * elsewhere is checked against the same rule first: its data element must be in the data set, its
     * category option combo one of the data element's category combo, the instance editable and the
     * category option combo writable. A table cell of a data element with an option set only offers
     * its options, so a value outside them is refused too. The configuration is read without a
     * section, so section-only settings (greyed fields) do not apply. Never throws.
     */
    suspend operator fun invoke(
        dataElementUid: String,
        categoryOptionComboUid: String,
        value: String?,
    ): Result<Unit> =
        try {
            val configuration =
                repository.dataSetInstanceConfiguration(
                    dataSetUid = dataSetUid,
                    periodId = periodId,
                    orgUnitUid = orgUnitUid,
                    attrOptionComboUid = attrOptionComboUid,
                    sectionUid = NO_SECTION_UID,
                )
            val editable =
                configuration.isFieldOfDataSet(dataElementUid, categoryOptionComboUid) &&
                    configuration.isCellEditable(dataElementUid, categoryOptionComboUid, null)
            when {
                !editable -> Result.failure(FieldNotEditableException(dataElementUid, categoryOptionComboUid))
                !isOption(configuration, dataElementUid, value) -> Result.failure(ValueNotInOptionSetException(dataElementUid))
                else -> save(dataElementUid, categoryOptionComboUid, value)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    /** True when the data element has no option set, or every value is one of its options. */
    private suspend fun isOption(
        configuration: DataSetInstanceConfiguration,
        dataElementUid: String,
        value: String?,
    ): Boolean {
        val options = optionRepository.options(dataElementUid).map { it.uid }
        if (value == null || options.isEmpty()) return true
        val isMultiText = configuration.allDataSetElements.first { it.uid == dataElementUid }.isMultiText
        val values = if (isMultiText) value.split(",") else listOf(value)
        return options.containsAll(values)
    }

    private suspend fun save(
        dataElementUid: String,
        categoryOptionComboUid: String,
        value: String?,
    ): Result<Unit> =
        repository.updateValue(
            periodId = periodId,
            orgUnitUid = orgUnitUid,
            attrOptionComboUid = attrOptionComboUid,
            dataElementUid = dataElementUid,
            categoryOptionComboUid = categoryOptionComboUid,
            value = value,
            sourceDataSetUid = dataSetUid,
        )
}

/** A value a table cell would not let the user save. */
internal sealed class FieldRefusedException(
    message: String,
) : IllegalStateException(message)

/** The field cannot be edited here, as a table cell for it would not be editable. */
internal class FieldNotEditableException(
    dataElementUid: String,
    categoryOptionComboUid: String,
) : FieldRefusedException("Field $dataElementUid.$categoryOptionComboUid cannot be edited")

/** The value is not one of the options a table cell of the data element offers. */
internal class ValueNotInOptionSetException(
    dataElementUid: String,
) : FieldRefusedException("The value is not an option of $dataElementUid")
