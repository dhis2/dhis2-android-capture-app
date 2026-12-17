package org.dhis2.form.ui.provider

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import org.dhis2.commons.dialogs.bottomsheet.BottomSheetDialogUiModel
import org.dhis2.commons.dialogs.bottomsheet.DialogButtonStyle
import org.dhis2.commons.dialogs.bottomsheet.FieldWithIssue
import org.dhis2.commons.dialogs.bottomsheet.IssueType
import org.dhis2.form.R
import org.dhis2.form.data.EventRepository
import org.dhis2.form.data.EventResultDetails
import org.dhis2.form.data.FieldsWithErrorResult
import org.dhis2.form.data.MissingMandatoryResult
import org.dhis2.form.data.SuccessfulResult
import org.dhis2.form.model.EventMode
import org.hisp.dhis.android.core.common.ValidationStrategy
import org.hisp.dhis.android.core.event.EventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

class FormResultDialogProviderTest {
    @get:Rule
    val rule = InstantTaskExecutorRule()

    private val resourceProvider: FormResultDialogResourcesProvider =
        mock {
            on { provideNotSavedText() } doReturn "not_saved"
            on { provideSavedText() } doReturn "saved"
            on { provideErrorInfo() } doReturn "missing_error_fields_events"
            on { provideErrorWithDiscard() } doReturn "missing_error_fields_discard"
            on { provideMandatoryInfo() } doReturn "missing_mandatory_fields_events"
            on { provideMandatoryField() } doReturn "field_is_mandatory"
            on { provideWarningInfo() } doReturn "missing_warning_fields_events"
            on { provideCompleteInfo() } doReturn "event_can_be_completed"
            on { provideOnCompleteErrorInfo() } doReturn "event_error_on_complete"
        }

    private val formResultDialogProvider =
        FormResultDialogProvider(resourceProvider)

    @Test
    fun `Should not allow to save with missing mandatory fields  in completed events`() {
        val mandatoryFields = mapOf("uid" to "uid")
        val completedEventWithMissingMandatoryFields =
            MissingMandatoryResult(
                mandatoryFields = mandatoryFields,
                errorFields = listOf(),
                warningFields = listOf(),
                canComplete = false,
                onCompleteMessage = null,
                allowDiscard = false,
                eventResultDetails =
                    EventResultDetails(
                        eventStatus = EventStatus.COMPLETED,
                        eventMode = EventMode.CHECK,
                        validationStrategy = ValidationStrategy.ON_COMPLETE,
                    ),
            )
        val canOnlyReviewModel =
            formResultDialogProvider.invoke(
                canComplete = completedEventWithMissingMandatoryFields.canComplete,
                onCompleteMessage = completedEventWithMissingMandatoryFields.onCompleteMessage,
                errorFields = completedEventWithMissingMandatoryFields.errorFields,
                emptyMandatoryFields = completedEventWithMissingMandatoryFields.mandatoryFields,
                warningFields = completedEventWithMissingMandatoryFields.warningFields,
                eventMode = completedEventWithMissingMandatoryFields.eventResultDetails.eventMode ?: EventMode.NEW,
                eventState = completedEventWithMissingMandatoryFields.eventResultDetails.eventStatus ?: EventStatus.ACTIVE,
                result = completedEventWithMissingMandatoryFields,
            )

        val completedEventWithNoErrors =
            SuccessfulResult(
                canComplete = false,
                onCompleteMessage = null,
                eventResultDetails =
                    EventResultDetails(
                        eventStatus = EventStatus.COMPLETED,
                        eventMode = EventMode.CHECK,
                        validationStrategy = ValidationStrategy.ON_COMPLETE,
                    ),
            )
        assertTrue(canOnlyReviewModel.first.mainButton == DialogButtonStyle.MainButton(R.string.review))
        assertTrue(canOnlyReviewModel.first.secondaryButton == null)
    }

    @Test
    fun `Should show complete button if event can be completed`() {
        val completedEventWithNoErrors =
            SuccessfulResult(
                canComplete = true,
                onCompleteMessage = null,
                eventResultDetails =
                    EventResultDetails(
                        eventStatus = EventStatus.ACTIVE,
                        eventMode = EventMode.CHECK,
                        validationStrategy = ValidationStrategy.ON_COMPLETE,
                    ),
            )
        val noErrorsInFormModel =
            formResultDialogProvider.invoke(
                canComplete = completedEventWithNoErrors.canComplete,
                onCompleteMessage = completedEventWithNoErrors.onCompleteMessage,
                errorFields = emptyList(),
                emptyMandatoryFields = emptyMap(),
                warningFields = emptyList(),
                eventMode = completedEventWithNoErrors.eventResultDetails.eventMode ?: EventMode.NEW,
                eventState = completedEventWithNoErrors.eventResultDetails.eventStatus ?: EventStatus.ACTIVE,
                result = completedEventWithNoErrors,
            )
        assertTrue(noErrorsInFormModel.first.mainButton == DialogButtonStyle.CompleteButton)
    }

    @Test
    fun `Should configure to show warning on complete message`() {
        val completedEventWithNoErrors =
            SuccessfulResult(
                canComplete = true,
                onCompleteMessage = "Warning on complete",
                eventResultDetails =
                    EventResultDetails(
                        eventStatus = EventStatus.ACTIVE,
                        eventMode = EventMode.CHECK,
                        validationStrategy = ValidationStrategy.ON_COMPLETE,
                    ),
            )
        val noErrorsInFormModel =
            formResultDialogProvider.invoke(
                canComplete = completedEventWithNoErrors.canComplete,
                onCompleteMessage = completedEventWithNoErrors.onCompleteMessage,
                errorFields = emptyList(),
                emptyMandatoryFields = emptyMap(),
                warningFields = emptyList(),
                eventMode = completedEventWithNoErrors.eventResultDetails.eventMode ?: EventMode.NEW,
                eventState = completedEventWithNoErrors.eventResultDetails.eventStatus ?: EventStatus.ACTIVE,
                result = completedEventWithNoErrors,
            )
        assertTrue(noErrorsInFormModel.second.first().issueType == IssueType.WARNING_ON_COMPLETE)
    }

    @Test
    fun `Should configure to show error on complete message`() {
        val completedEventWithNoErrors =
            SuccessfulResult(
                canComplete = false,
                onCompleteMessage = "error on complete",
                eventResultDetails =
                    EventResultDetails(
                        eventStatus = EventStatus.ACTIVE,
                        eventMode = EventMode.NEW,
                        validationStrategy = ValidationStrategy.ON_COMPLETE,
                    ),
            )
        val noErrorsInFormModel =
            formResultDialogProvider.invoke(
                canComplete = completedEventWithNoErrors.canComplete,
                onCompleteMessage = completedEventWithNoErrors.onCompleteMessage,
                errorFields = emptyList(),
                emptyMandatoryFields = emptyMap(),
                warningFields = emptyList(),
                eventMode = completedEventWithNoErrors.eventResultDetails.eventMode ?: EventMode.NEW,
                eventState = completedEventWithNoErrors.eventResultDetails.eventStatus ?: EventStatus.ACTIVE,
                result = completedEventWithNoErrors,
            )
        assertTrue(noErrorsInFormModel.second.first().issueType == IssueType.ERROR_ON_COMPLETE)
    }

    @Test
    fun `Should follow validation strategy when trying to save the form with errors`() {
        val completedEventWithNoErrors =
            SuccessfulResult(
                canComplete = true,
                onCompleteMessage = null,
                eventResultDetails =
                    EventResultDetails(
                        eventStatus = EventStatus.ACTIVE,
                        eventMode = EventMode.CHECK,
                        validationStrategy = ValidationStrategy.ON_COMPLETE,
                    ),
            )
        val mandatoryFields = mapOf("uid" to "uid")
        val resultWithErrorsButCanSave =
            MissingMandatoryResult(
                mandatoryFields = mandatoryFields,
                errorFields = listOf(),
                warningFields = listOf(),
                canComplete = true,
                onCompleteMessage = null,
                allowDiscard = false,
                eventResultDetails =
                    EventResultDetails(
                        eventStatus = EventStatus.ACTIVE,
                        eventMode = EventMode.CHECK,
                        validationStrategy = ValidationStrategy.ON_COMPLETE,
                    ),
            )
        val resultWithErrorsButCanNotSave =
            MissingMandatoryResult(
                mandatoryFields = mandatoryFields,
                errorFields = listOf(),
                warningFields = listOf(),
                canComplete = true,
                onCompleteMessage = null,
                allowDiscard = false,
                eventResultDetails =
                    EventResultDetails(
                        eventStatus = EventStatus.ACTIVE,
                        eventMode = EventMode.CHECK,
                        validationStrategy = ValidationStrategy.ON_UPDATE_AND_INSERT,
                    ),
            )

        val noErrorsInFormModel =
            formResultDialogProvider.invoke(
                canComplete = completedEventWithNoErrors.canComplete,
                onCompleteMessage = completedEventWithNoErrors.onCompleteMessage,
                errorFields = emptyList(),
                emptyMandatoryFields = emptyMap(),
                warningFields = emptyList(),
                eventMode = completedEventWithNoErrors.eventResultDetails.eventMode ?: EventMode.NEW,
                eventState = completedEventWithNoErrors.eventResultDetails.eventStatus ?: EventStatus.ACTIVE,
                result = completedEventWithNoErrors,
            )
        assertTrue(noErrorsInFormModel.first.mainButton == DialogButtonStyle.CompleteButton)

        val validationStrategyOnUpdateModel =
            formResultDialogProvider.invoke(
                canComplete = resultWithErrorsButCanNotSave.canComplete,
                onCompleteMessage = resultWithErrorsButCanNotSave.onCompleteMessage,
                errorFields = emptyList(),
                emptyMandatoryFields = mandatoryFields,
                warningFields = emptyList(),
                eventMode = resultWithErrorsButCanNotSave.eventResultDetails.eventMode ?: EventMode.NEW,
                eventState = resultWithErrorsButCanNotSave.eventResultDetails.eventStatus ?: EventStatus.ACTIVE,
                result = resultWithErrorsButCanNotSave,
            )

        assertTrue(validationStrategyOnUpdateModel.first.mainButton == DialogButtonStyle.MainButton(R.string.review))

        val validationStrategyOnCompleteModel =
            formResultDialogProvider.invoke(
                canComplete = resultWithErrorsButCanSave.canComplete,
                onCompleteMessage = resultWithErrorsButCanSave.onCompleteMessage,
                errorFields = emptyList(),
                emptyMandatoryFields = mandatoryFields,
                warningFields = emptyList(),
                eventMode = resultWithErrorsButCanSave.eventResultDetails.eventMode ?: EventMode.NEW,
                eventState = resultWithErrorsButCanSave.eventResultDetails.eventStatus ?: EventStatus.ACTIVE,
                result = resultWithErrorsButCanSave,
            )
        assertTrue(validationStrategyOnCompleteModel.first.mainButton == DialogButtonStyle.MainButton(R.string.review))
        assertTrue(validationStrategyOnCompleteModel.first.secondaryButton == DialogButtonStyle.SecondaryButton(R.string.not_now))
    }

    @Test
    fun `Should not save an existing event with an incomplete category combo`() {
        val (model, fieldsWithIssues) = categoryComboDialog(allowDiscard = false)

        assertEquals("not_saved", model.title)
        assertEquals("missing_error_fields_events", model.message)
        assertEquals(DialogButtonStyle.MainButton(R.string.review), model.mainButton)
        assertNull(model.secondaryButton)
        assertEquals(listOf(CATEGORY_COMBO_LABEL), fieldsWithIssues.map { it.fieldName })
    }

    @Test
    fun `Should offer to discard the changes of an event with an incomplete category combo when leaving`() {
        val (model, _) = categoryComboDialog(allowDiscard = true)

        assertEquals("not_saved", model.title)
        assertEquals("missing_error_fields_discard", model.message)
        assertTrue(model.secondaryButton is DialogButtonStyle.DiscardButton)
    }

    @Test
    fun `Should not save a new event with an incomplete category combo`() {
        val (model, _) = categoryComboDialog(allowDiscard = false, eventMode = EventMode.NEW)

        assertEquals("not_saved", model.title)
        assertNull(model.secondaryButton)
    }

    @Test
    fun `Should not save an event with an incomplete category combo when validating on update and insert`() {
        val (model, _) =
            categoryComboDialog(allowDiscard = false, validationStrategy = ValidationStrategy.ON_UPDATE_AND_INSERT)

        assertEquals("not_saved", model.title)
        assertNull(model.secondaryButton)
    }

    @Test
    fun `Should not save a completed event with an incomplete category combo`() {
        val (model, _) = categoryComboDialog(allowDiscard = false, eventStatus = EventStatus.COMPLETED)

        assertEquals("not_saved", model.title)
        assertEquals(DialogButtonStyle.MainButton(R.string.review), model.mainButton)
        assertNull(model.secondaryButton)
    }

    @Test
    fun `Should not save an event with an incomplete category combo when a rule also blocks completing it`() {
        val (model, _) =
            categoryComboDialog(allowDiscard = false, canComplete = false, onCompleteMessage = "error on complete")

        assertEquals("not_saved", model.title)
        assertNull(model.secondaryButton)
    }

    @Test
    fun `Should not save an event with an incomplete category combo and fields with errors`() {
        val errorField = FieldWithIssue("uid", "Weight", IssueType.ERROR, "Not a number")

        val (model, fieldsWithIssues) = categoryComboDialog(allowDiscard = false, errorFields = listOf(errorField))

        assertEquals("not_saved", model.title)
        assertNull(model.secondaryButton)
        assertEquals(listOf("Weight", CATEGORY_COMBO_LABEL), fieldsWithIssues.map { it.fieldName })
    }

    private fun categoryComboDialog(
        allowDiscard: Boolean,
        eventMode: EventMode = EventMode.CHECK,
        eventStatus: EventStatus = EventStatus.ACTIVE,
        validationStrategy: ValidationStrategy = ValidationStrategy.ON_COMPLETE,
        canComplete: Boolean = true,
        onCompleteMessage: String? = null,
        errorFields: List<FieldWithIssue> = emptyList(),
    ): Pair<BottomSheetDialogUiModel, List<FieldWithIssue>> {
        val mandatoryFields = mapOf(CATEGORY_COMBO_LABEL to EventRepository.EVENT_CATEGORY_COMBO_SECTION_UID)
        val details = EventResultDetails(eventStatus, eventMode, validationStrategy)
        val result =
            if (errorFields.isEmpty()) {
                MissingMandatoryResult(mandatoryFields, emptyList(), emptyList(), canComplete, onCompleteMessage, allowDiscard, details)
            } else {
                FieldsWithErrorResult(mandatoryFields, errorFields, emptyList(), canComplete, onCompleteMessage, allowDiscard, details)
            }
        return formResultDialogProvider.invoke(
            canComplete = canComplete,
            onCompleteMessage = onCompleteMessage,
            errorFields = errorFields,
            emptyMandatoryFields = mandatoryFields,
            warningFields = emptyList(),
            eventMode = eventMode,
            eventState = eventStatus,
            result = result,
        )
    }

    private companion object {
        const val CATEGORY_COMBO_LABEL = "Case type x Funding"
    }
}
