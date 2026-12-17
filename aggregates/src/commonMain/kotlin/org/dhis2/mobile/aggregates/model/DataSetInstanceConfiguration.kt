package org.dhis2.mobile.aggregates.model

internal data class DataSetInstanceConfiguration(
    val hasDataElementDecoration: Boolean,
    val compulsoryDataElements: List<MandatoryCellElements>,
    val allDataSetElements: List<CellElement>,
    val greyedOutFields: List<GreyedOutField>,
    val blockedCategoryOptionCombos: List<String>,
    val editable: Boolean,
    /** The category option combos of each category combo the data set's elements use. */
    val categoryOptionCombosByCategoryCombo: Map<String, List<String>> = emptyMap(),
) {
    /**
     * Whether the field belongs to this data set: its data element is in the data set and its
     * category option combo is one of the data element's category combo.
     */
    fun isFieldOfDataSet(
        dataElementUid: String,
        categoryOptionComboUid: String,
    ): Boolean {
        val categoryComboUid = allDataSetElements.find { it.uid == dataElementUid }?.categoryComboUid
        return categoryOptionCombosByCategoryCombo[categoryComboUid]?.contains(categoryOptionComboUid) == true
    }

    fun isCellEditable(
        dataElementUid: String,
        categoryOptionComboUid: String?,
        categoryOptionComboUids: List<String>?,
    ): Boolean {
        val isGreyedOut =
            greyedOutFields.any {
                if (categoryOptionComboUid != null) {
                    it.dataElementUid == dataElementUid && it.categoryOptionComboUid == categoryOptionComboUid
                } else {
                    it.dataElementUid == dataElementUid && it.categoryOptionUids == categoryOptionComboUids
                }
            }

        val categoryOptionEditable =
            !blockedCategoryOptionCombos.contains(categoryOptionComboUid)

        return editable && isGreyedOut.not() && categoryOptionEditable
    }

    fun isMandatory(
        rowId: String,
        columnId: String,
    ) = compulsoryDataElements.any {
        it.categoryOptionComboUid == columnId &&
            it.uid == rowId
    }
}

internal data class CellElement(
    val uid: String,
    val categoryComboUid: String?,
    val label: String,
    val description: String?,
    val isMultiText: Boolean,
    val disabled: Boolean = false,
    val cellType: CellType = CellType.TEXT,
)

internal enum class CellType {
    TEXT,
    CHECKBOX,
}

internal data class MandatoryCellElements(
    val uid: String?,
    val categoryOptionComboUid: String?,
)

internal data class GreyedOutField(
    val dataElementUid: String,
    val categoryOptionComboUid: String,
    val categoryOptionUids: List<String>,
)
