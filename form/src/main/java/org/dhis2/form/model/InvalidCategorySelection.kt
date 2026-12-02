package org.dhis2.form.model

/**
 * The selection of an event attribute option combo that was cleared because some of its options
 * are no longer valid for the event date or org unit.
 *
 * @param categoryErrors why the option of each invalid category was cleared, by category uid.
 * @param validOptionUids the options that are still valid. They stay selected so the user only
 * has to pick the invalid categories again.
 */
data class InvalidCategorySelection(
    val categoryErrors: Map<String, String>,
    val validOptionUids: List<String>,
)
