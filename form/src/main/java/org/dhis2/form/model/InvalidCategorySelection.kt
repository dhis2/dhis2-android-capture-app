package org.dhis2.form.model

/**
 * The selection of an event attribute option combo that was cleared because some of its options
 * are no longer valid for the event date or org unit.
 *
 * @param categoryErrors why the option of each invalid category was cleared, by category uid.
 * @param validOptionUids the options that stay selected: the ones still valid, then the ones the
 * user picks. The user only has to pick the invalid categories again.
 * @param fieldError why an option that is in no category of the combo was cleared, shown on the
 * whole field.
 */
data class InvalidCategorySelection(
    val categoryErrors: Map<String, String>,
    val validOptionUids: List<String>,
    val fieldError: String? = null,
)
