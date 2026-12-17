package org.dhis2.form.data

import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import org.dhis2.commons.dialogs.bottomsheet.FieldWithIssue
import org.dhis2.commons.dialogs.bottomsheet.IssueType
import org.dhis2.commons.periods.model.Period
import org.dhis2.commons.prefs.Preference
import org.dhis2.commons.prefs.PreferenceProvider
import org.dhis2.commons.resources.ResourceManager
import org.dhis2.form.R
import org.dhis2.form.data.EnrollmentRepository.Companion.ENROLLMENT_DATE_UID
import org.dhis2.form.model.ActionType
import org.dhis2.form.model.FieldUiModel
import org.dhis2.form.model.InvalidCategorySelection
import org.dhis2.form.model.OptionSetConfiguration
import org.dhis2.form.model.RowAction
import org.dhis2.form.model.SectionUiModelImpl
import org.dhis2.form.model.StoreResult
import org.dhis2.form.model.ValueStoreResult
import org.dhis2.form.ui.provider.LegendValueProvider
import org.dhis2.mobile.commons.extensions.userFriendlyValue
import org.dhis2.mobile.commons.model.CustomIntentRequestArgumentModel
import org.dhis2.mobile.commons.providers.FieldErrorMessageProvider
import org.dhis2.mobileProgramRules.RuleEngineHelper
import org.hisp.dhis.android.core.common.ValidationStrategy
import org.hisp.dhis.android.core.common.ValueType
import org.hisp.dhis.android.core.common.ValueType.LONG_TEXT
import org.hisp.dhis.android.core.event.EventStatus
import org.hisp.dhis.rules.models.RuleEffect

class FormRepositoryImpl(
    private val formValueStore: FormValueStore,
    private val fieldErrorMessageProvider: FieldErrorMessageProvider,
    private val dataEntryRepository: DataEntryRepository,
    private val ruleEngineRepository: RuleEngineHelper?,
    private val rulesUtilsProvider: RulesUtilsProvider,
    private val legendValueProvider: LegendValueProvider,
    private val useCompose: Boolean,
    private val preferenceProvider: PreferenceProvider,
    private val resourceManager: ResourceManager,
) : FormRepository {
    private var completionPercentage: Float = 0f
    private val itemsWithError: MutableList<RowAction> = mutableListOf()
    private val invalidCategorySelections: MutableMap<String, InvalidCategorySelection> = mutableMapOf()
    private val mandatoryItemsWithoutValue: MutableMap<String, String> = mutableMapOf()
    private var mandatoryFieldUids: Set<String> = emptySet()
    private var openedSectionUid: String? = null
    private var itemList: List<FieldUiModel> = emptyList()
    private var focusedItemId: String? = null
    private var ruleEffects: List<RuleEffect> = emptyList()
    private var ruleEffectsResult: RuleUtilsProviderResult? = null
    private var runDataIntegrity: Boolean = false
    private var backupList: List<FieldUiModel> = emptyList()
    private var isFirstLoad = true
    private val fieldsWithOptionEffects = mutableListOf<FieldUiModel>()

    private val disableCollapsableSections: Boolean? =
        dataEntryRepository.disableCollapsableSections()

    override suspend fun fetchFormItems(shouldOpenErrorLocation: Boolean): List<FieldUiModel> {
        if (isFirstLoad) {
            // The last session may have ended without a valid attribute option combo
            formValueStore.restoreClearedAttributeOptionCombo()
            isFirstLoad = false
        }
        invalidCategorySelections.putAll(formValueStore.recoverInvalidAttributeOptionCombo())
        itemList = dataEntryRepository.list().blockingFirst() ?: emptyList()
        itemList = itemList.withInvalidCategorySelections()
        openedSectionUid = getInitialOpenedSection(shouldOpenErrorLocation)
        backupList = itemList
        return composeList()
    }

    private fun getInitialOpenedSection(shouldOpenErrorLocation: Boolean) =
        when {
            disableCollapsableSections == true ->
                null

            shouldOpenErrorLocation ->
                itemList.firstOrNull { it.error != null || it.warning != null }?.programStageSection
                    ?: dataEntryRepository.firstSectionToOpen()

            else ->
                dataEntryRepository.firstSectionToOpen()
        }

    override suspend fun composeList(skipProgramRules: Boolean): List<FieldUiModel> =
        itemList
            .applyRuleEffects(skipProgramRules)
            .mergeListWithErrorFields(itemsWithError)
            .also {
                calculateCompletionPercentage(it)
            }.setOpenedSection()
            .setFocusedItem()
            .setLastItem()

    override fun completeEvent() {
        formValueStore.completeEvent()
        preferenceProvider.setValue(Preference.PREF_COMPLETED_EVENT, formValueStore.recordUid())
    }

    override fun activateEvent() {
        formValueStore.activateEvent()
    }

    override fun fetchPeriods(): Flow<PagingData<Period>> = dataEntryRepository.fetchPeriods()

    private fun List<FieldUiModel>.setLastItem(): List<FieldUiModel> {
        if (isEmpty()) {
            return this
        }
        return if (this.all { it is SectionUiModelImpl }) {
            val lastItem = getLastSectionItem(this)
            return if (usesKeyboard(lastItem.valueType) && lastItem.valueType != LONG_TEXT) {
                updated(indexOf(lastItem), lastItem.setKeyBoardActionDone())
            } else {
                this
            }
        } else {
            this
        }
    }

    private fun usesKeyboard(valueType: ValueType?): Boolean =
        valueType?.let {
            it.isText || it.isNumeric || it.isInteger
        } ?: false

    private fun getLastSectionItem(list: List<FieldUiModel>): FieldUiModel =
        if (list.all { it is SectionUiModelImpl }) {
            list.asReversed().first()
        } else {
            list.asReversed().first { it.valueType != null }
        }

    private fun ruleEffects() =
        try {
            ruleEngineRepository?.evaluate() ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }

    private fun calculateCompletionPercentage(list: List<FieldUiModel>) {
        val unsupportedValueTypes =
            listOf(
                ValueType.TRACKER_ASSOCIATE,
                ValueType.USERNAME,
            )
        val fields =
            list.filter {
                it.valueType != null &&
                    !unsupportedValueTypes.contains(it.valueType)
            }
        val totalFields = fields.size
        val fieldsWithValue = fields.filter { !it.value.isNullOrEmpty() }.size
        completionPercentage =
            if (totalFields == 0) {
                0f
            } else {
                fieldsWithValue.toFloat().div(totalFields.toFloat())
            }
    }

    override fun getConfigurationErrors(): List<RulesUtilsProviderConfigurationError>? = ruleEffectsResult?.configurationErrors

    override suspend fun runDataIntegrityCheck(backPressed: Boolean): DataIntegrityCheckResult {
        runDataIntegrity = true
        val itemsWithErrors = getFieldsWithError()
        val isEvent = dataEntryRepository.isEvent()
        val itemsWithWarning =
            ruleEffectsResult?.fieldsWithWarnings?.map { warningField ->
                FieldWithIssue(
                    fieldUid = warningField.fieldUid,
                    fieldName = itemList.find { it.uid == warningField.fieldUid }?.label ?: "",
                    IssueType.WARNING,
                    warningField.errorMessage,
                )
            } ?: emptyList()

        return if (isEvent) {
            getEventResult(itemsWithErrors, itemsWithWarning, backPressed)
        } else {
            getEnrollmentResult(itemsWithErrors, itemsWithWarning, backPressed)
        }
    }

    private fun getEnrollmentResult(
        itemsWithErrors: List<FieldWithIssue>,
        itemsWithWarning: List<FieldWithIssue>,
        allowDiscard: Boolean,
    ): DataIntegrityCheckResult {
        val result =
            when {
                itemsWithErrors.isNotEmpty() || ruleEffectsResult?.canComplete == false -> {
                    FieldsWithErrorResult(
                        mandatoryFields = mandatoryItemsWithoutValue,
                        fieldUidErrorList = itemsWithErrors,
                        warningFields = itemsWithWarning,
                        canComplete = ruleEffectsResult?.canComplete ?: true,
                        onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                        allowDiscard = allowDiscard,
                        eventResultDetails = EventResultDetails(null, null, null),
                    )
                }

                mandatoryItemsWithoutValue.isNotEmpty() -> {
                    MissingMandatoryResult(
                        mandatoryFields = mandatoryItemsWithoutValue,
                        errorFields = itemsWithErrors,
                        warningFields = itemsWithWarning,
                        canComplete = ruleEffectsResult?.canComplete ?: true,
                        onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                        allowDiscard = allowDiscard,
                        eventResultDetails = EventResultDetails(null, null, null),
                    )
                }

                itemsWithWarning.isNotEmpty() -> {
                    FieldsWithWarningResult(
                        fieldUidWarningList = itemsWithWarning,
                        canComplete = ruleEffectsResult?.canComplete ?: true,
                        onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                        eventResultDetails = EventResultDetails(null, null, null),
                    )
                }

                backupOfChangedItems().isNotEmpty() && allowDiscard -> NotSavedResult
                else -> {
                    SuccessfulResult(
                        canComplete = ruleEffectsResult?.canComplete ?: true,
                        onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                        eventResultDetails = EventResultDetails(null, null, null),
                    )
                }
            }
        return result
    }

    private fun getEventResult(
        itemsWithErrors: List<FieldWithIssue>,
        itemsWithWarning: List<FieldWithIssue>,
        backPressed: Boolean,
    ): DataIntegrityCheckResult {
        val eventStatus = formValueStore.eventState()
        val validationStrategy = dataEntryRepository.validationStrategy()

        return when {
            (itemsWithErrors.isEmpty() && itemsWithWarning.isEmpty() && mandatoryItemsWithoutValue.isEmpty()) -> {
                getSuccessfulResult()
            }

            (itemsWithErrors.isNotEmpty()) -> {
                getFieldWithErrorResult(
                    eventStatus,
                    itemsWithErrors,
                    itemsWithWarning,
                    validationStrategy,
                    backPressed,
                )
            }

            (mandatoryItemsWithoutValue.isNotEmpty()) -> {
                getMissingMandatoryResult(
                    eventStatus,
                    itemsWithErrors,
                    itemsWithWarning,
                    validationStrategy,
                    backPressed,
                )
            }

            else -> {
                getFieldWithWarningResult(eventStatus, itemsWithWarning, validationStrategy)
            }
        }
    }

    private fun getFieldWithWarningResult(
        eventStatus: EventStatus?,
        itemsWithWarning: List<FieldWithIssue>,
        validationStrategy: ValidationStrategy?,
    ): FieldsWithWarningResult =
        when (eventStatus) {
            EventStatus.ACTIVE -> {
                FieldsWithWarningResult(
                    fieldUidWarningList = itemsWithWarning,
                    canComplete = ruleEffectsResult?.canComplete ?: true,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            validationStrategy,
                        ),
                )
            }

            EventStatus.COMPLETED -> {
                FieldsWithWarningResult(
                    fieldUidWarningList = itemsWithWarning,
                    canComplete = ruleEffectsResult?.canComplete ?: false,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            null,
                        ),
                )
            }

            else -> {
                FieldsWithWarningResult(
                    fieldUidWarningList = itemsWithWarning,
                    canComplete = ruleEffectsResult?.canComplete ?: false,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            validationStrategy,
                        ),
                )
            }
        }

    private fun getMissingMandatoryResult(
        eventStatus: EventStatus?,
        itemsWithErrors: List<FieldWithIssue>,
        itemsWithWarning: List<FieldWithIssue>,
        validationStrategy: ValidationStrategy?,
        backPressed: Boolean,
    ): DataIntegrityCheckResult =
        when (eventStatus) {
            EventStatus.ACTIVE -> {
                MissingMandatoryResult(
                    mandatoryFields = mandatoryItemsWithoutValue,
                    errorFields = itemsWithErrors,
                    warningFields = itemsWithWarning,
                    canComplete = ruleEffectsResult?.canComplete ?: true,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    allowDiscard = backPressed,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            validationStrategy,
                        ),
                )
            }

            EventStatus.COMPLETED -> {
                MissingMandatoryResult(
                    mandatoryFields = mandatoryItemsWithoutValue,
                    errorFields = itemsWithErrors,
                    warningFields = itemsWithWarning,
                    canComplete = false,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    allowDiscard = backPressed,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            null,
                        ),
                )
            }

            else -> {
                MissingMandatoryResult(
                    mandatoryFields = mandatoryItemsWithoutValue,
                    errorFields = itemsWithErrors,
                    warningFields = itemsWithWarning,
                    canComplete = ruleEffectsResult?.canComplete ?: false,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    allowDiscard = backPressed,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            validationStrategy,
                        ),
                )
            }
        }

    private fun getFieldWithErrorResult(
        eventStatus: EventStatus?,
        itemsWithErrors: List<FieldWithIssue>,
        itemsWithWarning: List<FieldWithIssue>,
        validationStrategy: ValidationStrategy?,
        backPressed: Boolean,
    ): FieldsWithErrorResult =
        when (eventStatus) {
            EventStatus.ACTIVE -> {
                FieldsWithErrorResult(
                    mandatoryFields = mandatoryItemsWithoutValue,
                    fieldUidErrorList = itemsWithErrors,
                    warningFields = itemsWithWarning,
                    canComplete = ruleEffectsResult?.canComplete ?: true,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    allowDiscard = backPressed,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            validationStrategy,
                        ),
                )
            }

            EventStatus.COMPLETED -> {
                FieldsWithErrorResult(
                    mandatoryFields = mandatoryItemsWithoutValue,
                    fieldUidErrorList = itemsWithErrors,
                    warningFields = itemsWithWarning,
                    canComplete = false,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    allowDiscard = backPressed,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            dataEntryRepository.validationStrategy(),
                        ),
                )
            }

            else -> {
                FieldsWithErrorResult(
                    mandatoryFields = mandatoryItemsWithoutValue,
                    fieldUidErrorList = itemsWithErrors,
                    warningFields = itemsWithWarning,
                    canComplete = ruleEffectsResult?.canComplete ?: false,
                    onCompleteMessage = ruleEffectsResult?.messageOnComplete,
                    allowDiscard = backPressed,
                    eventResultDetails =
                        EventResultDetails(
                            formValueStore.eventState(),
                            dataEntryRepository.eventMode(),
                            validationStrategy,
                        ),
                )
            }
        }

    private fun getSuccessfulResult(): SuccessfulResult =
        SuccessfulResult(
            canComplete = ruleEffectsResult?.canComplete ?: true,
            onCompleteMessage = ruleEffectsResult?.messageOnComplete,
            eventResultDetails =
                EventResultDetails(
                    formValueStore.eventState(),
                    dataEntryRepository.eventMode(),
                    dataEntryRepository.validationStrategy(),
                ),
        )

    override fun completedFieldsPercentage(value: List<FieldUiModel>): Float = completionPercentage

    override fun backupOfChangedItems() = backupList.minus(itemList.applyRuleEffects())

    override suspend fun restoreClearedAttributeOptionCombo() { // conventions:allow no Dispatcher here yet; called on io
        formValueStore.restoreClearedAttributeOptionCombo()
    }

    private suspend fun getFieldsWithError() =
        itemsWithError
            .mapNotNull { errorItem ->
                itemList
                    .find { item ->
                        item.uid == errorItem.id
                    }?.let { item ->
                        FieldWithIssue(
                            fieldUid = item.uid,
                            fieldName = item.label,
                            issueType = IssueType.ERROR,
                            message =
                                errorItem.error?.let {
                                    fieldErrorMessageProvider.getFriendlyErrorMessage(it)
                                } ?: "",
                        )
                    }
            }.plus(
                ruleEffectsResult?.fieldsWithErrors?.map { errorField ->
                    FieldWithIssue(
                        fieldUid = errorField.fieldUid,
                        fieldName = itemList.find { it.uid == errorField.fieldUid }?.label ?: "",
                        issueType = IssueType.ERROR,
                        message = errorField.errorMessage,
                    )
                } ?: emptyList(),
            )

    @Synchronized
    private fun List<FieldUiModel>.applyRuleEffects(skipProgramRules: Boolean = false): List<FieldUiModel> {
        ruleEffects =
            if (skipProgramRules) {
                ruleEffects
            } else {
                ruleEffects()
            }
        val fieldMap = this.associateBy { it.uid }.toMutableMap()
        ruleEffectsResult =
            rulesUtilsProvider.applyRuleEffects(
                applyForEvent = dataEntryRepository.isEvent(),
                fieldViewModels = fieldMap,
                ruleEffects,
                valueStore = formValueStore,
            )
        ruleEffectsResult
            ?.fieldsToUpdate
            ?.takeIf { it.isNotEmpty() }
            ?.forEach { fieldWithNewValue ->
                itemList.find { it.uid == fieldWithNewValue.fieldUid }?.let { field ->
                    updateValueOnList(field.uid, fieldWithNewValue.newValue, field.valueType)
                }
            }

        fieldsWithOptionEffects.forEach { field ->
            field.optionSet?.let { optionSetUid ->
                fieldMap.refreshOptions(field.uid, optionSetUid)
            }
        }

        fieldsWithOptionEffects.clear()

        ruleEffectsResult?.fieldsWithOptionEffects()?.forEach { fieldWithOptionEffect ->
            val item = itemList.find { it.uid == fieldWithOptionEffect }

            item?.let { field ->
                field.optionSet?.let { optionSetUid ->
                    fieldMap.refreshOptions(field.uid, optionSetUid)
                }
                fieldsWithOptionEffects.add(field)
            }
        }

        return ArrayList(fieldMap.values)
    }

    /**
     * Reloads the options of [fieldUid] and applies them to the field already in the map, so the
     * other rule effects on it (warnings, errors, mandatory) are kept. A field hidden by a rule is
     * no longer in the map and must not be added back.
     */
    private fun MutableMap<String, FieldUiModel>.refreshOptions(
        fieldUid: String,
        optionSetUid: String,
    ) {
        fetchOptions(fieldUid, optionSetUid)
        val ruleField = this[fieldUid] ?: return
        itemList.first { it.uid == fieldUid }.optionSetConfiguration?.let { optionSetConfiguration ->
            this[fieldUid] = ruleField.setOptionSetConfiguration(optionSetConfiguration)
        }
    }

    private fun List<FieldUiModel>.setFocusedItem(): List<FieldUiModel> =
        focusedItemId?.let { uid ->
            find { item ->
                item.uid == uid
            }?.let { item ->
                updated(indexOf(item), item.setFocus())
            }
        } ?: this

    private suspend fun List<FieldUiModel>.setOpenedSection(): List<FieldUiModel> =
        map { field ->
            if (field.isSection()) {
                updateSection(field, this)
            } else {
                updateField(field)
            }
        }.filter { field ->
            when (field) {
                is SectionUiModelImpl ->
                    field.isSectionWithFields()

                else ->
                    useCompose ||
                        disableCollapsableSections == true ||
                        field.programStageSection == openedSectionUid
            }
        }

    private fun updateSection(
        sectionFieldUiModel: FieldUiModel,
        fields: List<FieldUiModel>,
    ): FieldUiModel {
        var total = 0
        var values = 0
        val isOpen =
            (sectionFieldUiModel.uid == openedSectionUid)
                .takeIf { disableCollapsableSections != true }
        fields
            .filter {
                it.programStageSection.equals(sectionFieldUiModel.uid) && it.valueType != null
            }.forEach {
                val categories = it.eventCategories
                if (categories != null) {
                    // A category combo counts each of its categories as a field.
                    val selectedOptionUids = it.value?.split(",").orEmpty()
                    total += categories.size
                    values +=
                        categories.count { category ->
                            category.options.any { option -> option.uid in selectedOptionUids }
                        }
                } else {
                    total++
                    if (!it.value.isNullOrEmpty()) {
                        values++
                    }
                }
            }

        val warningCount =
            ruleEffectsResult
                ?.warningMap()
                ?.filter { warning ->
                    fields.any { field ->
                        field.uid == warning.key && field.programStageSection == sectionFieldUiModel.uid
                    }
                }?.size ?: 0

        val mandatoryCount =
            mandatoryItemsWithoutValue
                .takeIf {
                    runDataIntegrity
                }?.filter { mandatory ->
                    mandatory.value == sectionFieldUiModel.uid
                }?.size ?: 0

        val errorCount =
            ruleEffectsResult
                ?.errorMap()
                ?.filter { error ->
                    fields.any { field ->
                        field.uid == error.key && field.programStageSection == sectionFieldUiModel.uid
                    }
                }?.size ?: 0

        val errorFields =
            fields.count {
                it.programStageSection == sectionFieldUiModel.uid && it.error != null
            }

        return dataEntryRepository.updateSection(
            sectionFieldUiModel,
            isOpen,
            total,
            values,
            errorCount + mandatoryCount + errorFields,
            warningCount,
        )
    }

    private suspend fun updateField(fieldUiModel: FieldUiModel): FieldUiModel {
        val needsMandatoryWarning = hasMandatoryWarnings(fieldUiModel)
        if (needsMandatoryWarning) {
            addMandatoryItemWithoutValue(fieldUiModel)
        }

        return dataEntryRepository.updateField(
            fieldUiModel,
            fieldErrorMessageProvider.mandatoryWarning().takeIf {
                needsMandatoryWarning && runDataIntegrity
            },
            ruleEffectsResult?.optionsToHide(fieldUiModel.uid) ?: emptyList(),
            ruleEffectsResult?.optionGroupsToHide(fieldUiModel.uid) ?: emptyList(),
            ruleEffectsResult?.optionGroupsToShow(fieldUiModel.uid) ?: emptyList(),
        )
    }

    /**
     * The map is keyed by label, so a field labelled like an event detail or the category combo
     * must not replace its section: the result dialog uses it to block saving.
     */
    private fun addMandatoryItemWithoutValue(item: FieldUiModel) {
        val eventSections =
            listOf(EventRepository.EVENT_DETAILS_SECTION_UID, EventRepository.EVENT_CATEGORY_COMBO_SECTION_UID)
        if (mandatoryItemsWithoutValue[item.label] !in eventSections) {
            mandatoryItemsWithoutValue[item.label] = item.programStageSection ?: ""
        }
    }

    /**
     * A category combo whose attribute option combo was cleared stays incomplete until the user
     * selects a new one, even if every category looks selected.
     */
    private fun hasMandatoryWarnings(fieldUiModel: FieldUiModel): Boolean =
        fieldUiModel.uid in invalidCategorySelections ||
            fieldUiModel.eventCategories?.let { categories ->
                val selectedOptionUids = fieldUiModel.value?.split(",").orEmpty()
                fieldUiModel.mandatory &&
                    categories.any { category ->
                        category.options.none { option -> option.uid in selectedOptionUids }
                    }
            } ?: (fieldUiModel.mandatory && fieldUiModel.value.isNullOrEmpty())

    private fun getNextItem(currentItemUid: String): String? {
        itemList.let { fields ->
            val oldItem = fields.find { it.uid == currentItemUid }
            val pos = fields.indexOf(oldItem)
            if (pos < fields.size - 1) {
                return fields[pos + 1].uid
            }
        }
        return null
    }

    override fun updateValueOnList(
        uid: String,
        value: String?,
        valueType: ValueType?,
    ) {
        val updatedEnrollmentDataList = dataEntryRepository.getSpecificDataEntryItems(uid)
        if (updatedEnrollmentDataList.isNotEmpty()) updateEnrollmentDate(updatedEnrollmentDataList)
        itemList.let { list ->

            list
                .find { item ->
                    item.uid == uid
                }?.let { item ->
                    itemList =
                        list.updated(
                            list.indexOf(item),
                            item
                                .setValue(value)
                                .setDisplayName(
                                    runBlocking {
                                        value?.userFriendlyValue(
                                            item.valueType,
                                            item.optionSet,
                                            item.valueType != ValueType.PERCENTAGE,
                                        )
                                    },
                                ).setLegend(
                                    legendValueProvider.provideLegendValue(
                                        item.uid,
                                        value,
                                    ),
                                ),
                        )
                }
        }
    }

    private fun updateEnrollmentDate(fieldUiModelList: List<FieldUiModel>) {
        for (element in fieldUiModelList) {
            itemList.let { list ->
                list
                    .find { item ->
                        item.uid == ENROLLMENT_DATE_UID
                    }?.let { item ->
                        itemList =
                            list.updated(
                                list.indexOf(item),
                                item.setSelectableDates(element.selectableDates),
                            )
                    }
            }
        }
    }

    override fun removeAllValues() {
        itemList =
            itemList.map { fieldUiModel ->
                fieldUiModel.setValue(null).setDisplayName(null)
            }
    }

    override fun setFieldLoading(
        uid: String,
        requestInProcess: Boolean,
    ) {
        itemList.let { list ->
            list
                .find { item ->
                    item.uid == uid
                }?.let { item ->
                    itemList =
                        list.updated(
                            list.indexOf(item),
                            item.setIsLoadingData(requestInProcess),
                        )
                }
        }
    }

    override fun setFieldAddingImage(
        uid: String,
        requestInProcess: Boolean,
    ) {
        itemList.let { list ->
            list
                .find { item ->
                    item.uid == uid
                }?.let { item ->
                    itemList =
                        list.updated(
                            list.indexOf(item),
                            item.setIsLoadingData(requestInProcess),
                        )
                }
        }
    }

    private suspend fun List<FieldUiModel>.mergeListWithErrorFields(fieldsWithError: List<RowAction>): List<FieldUiModel> {
        mandatoryItemsWithoutValue.clear()
        mandatoryFieldUids =
            filter {
                it.mandatory &&
                    it.programStageSection != EventRepository.EVENT_DETAILS_SECTION_UID &&
                    it.programStageSection != EventRepository.EVENT_CATEGORY_COMBO_SECTION_UID
            }.map { it.uid }.toSet()
        val mergedList =
            this.map { item ->
                if (hasMandatoryWarnings(item)) {
                    addMandatoryItemWithoutValue(item)
                }
                fieldsWithError.find { it.id == item.uid }?.let { action ->
                    val error =
                        action.error?.let {
                            fieldErrorMessageProvider.getFriendlyErrorMessage(it)
                        }
                    item
                        .setValue(action.value)
                        .setError(error)
                        .setDisplayName(
                            action.value?.userFriendlyValue(
                                item.valueType,
                                item.optionSet,
                                item.valueType != ValueType.PERCENTAGE,
                            ),
                        )
                } ?: item
            }
        return mergedList
    }

    override fun updateErrorList(action: RowAction) {
        if (action.error != null) {
            if (itemsWithError.none { it.id == action.id }) {
                itemsWithError.add(action)
            }
        } else {
            itemsWithError.find { it.id == action.id }?.let {
                itemsWithError.remove(it)
            }
        }
    }

    /**
     * An emptied mandatory field is only kept in memory when the stage validation strategy is
     * ON_UPDATE_AND_INSERT, so the stored event is never left without its mandatory values.
     */
    private fun keepsEmptyMandatoryValueInMemory(
        uid: String,
        value: String?,
    ): Boolean =
        value.isNullOrEmpty() &&
            uid in mandatoryFieldUids &&
            dataEntryRepository.isEvent() &&
            dataEntryRepository.validationStrategy() == ValidationStrategy.ON_UPDATE_AND_INSERT

    override fun save(
        id: String,
        value: String?,
        extraData: String?,
    ): StoreResult {
        invalidCategorySelections[id]?.let { selection ->
            // The options the user picks, even if they don't complete the combo yet, replace
            // the ones kept selected.
            invalidCategorySelections[id] =
                selection.copy(validOptionUids = value.orEmpty().split(",").filter { it.isNotBlank() })
        }
        if (keepsEmptyMandatoryValueInMemory(id, value)) {
            return StoreResult(id, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
        }
        val result = formValueStore.save(id, value, extraData)
        if (result.valueStoreResult == ValueStoreResult.VALUE_CHANGED) {
            invalidCategorySelections.remove(id)
            if (id == EventRepository.EVENT_REPORT_DATE_UID || id == EventRepository.EVENT_ORG_UNIT_UID) {
                invalidCategorySelections.keys.removeAll { it.startsWith(EventRepository.EVENT_CATEGORY_COMBO_UID) }
            }
        }
        invalidCategorySelections.putAll(result.invalidCategorySelections)
        if (result.contextDataChanged()) ruleEngineRepository?.refreshContext()
        return result
    }

    /**
     * Keeps selected the options of a cleared category combo that are still valid or that the
     * user picked, and shows the error only on the categories that have no option selected.
     */
    private fun List<FieldUiModel>.withInvalidCategorySelections(): List<FieldUiModel> =
        map { item ->
            invalidCategorySelections[item.uid]
                ?.takeIf { item.value.isNullOrEmpty() }
                ?.let { selection ->
                    val selectedOptionUids = selection.validOptionUids
                    item
                        .setValue(selectedOptionUids.joinToString(",").ifEmpty { null })
                        .setEventCategories(
                            item.eventCategories?.map { category ->
                                category.copy(
                                    error =
                                        selection.categoryErrors[category.uid]
                                            .takeIf { category.options.none { it.uid in selectedOptionUids } },
                                )
                            },
                        ).let { field -> selection.fieldError?.let { field.setError(it) } ?: field }
                } ?: item
        }

    override fun storeFile(
        id: String,
        filePath: String?,
    ): StoreResult = formValueStore.storeFile(id, filePath)

    override fun areSectionCollapsable(): Boolean = disableCollapsableSections ?: false

    override fun hasLegendSet(dataElementUid: String): Boolean = legendValueProvider.hasLegendSet(dataElementUid)

    override fun setFocusedItem(action: RowAction) {
        focusedItemId =
            when (action.type) {
                ActionType.ON_NEXT -> getNextItem(action.id)
                ActionType.ON_FINISH -> null
                else -> action.id.takeIf { it.isNotEmpty() }
            }
    }

    override fun fetchOptions(
        uid: String,
        optionSetUid: String,
    ) {
        val (searchEmitter, flow) =
            dataEntryRepository.options(
                optionSetUid = optionSetUid,
                optionsToHide = ruleEffectsResult?.optionsToHide(uid) ?: emptyList(),
                optionGroupsToHide = ruleEffectsResult?.optionGroupsToHide(uid) ?: emptyList(),
                optionGroupsToShow = ruleEffectsResult?.optionGroupsToShow(uid) ?: emptyList(),
            )

        val newConf =
            OptionSetConfiguration(
                searchEmitter = searchEmitter,
                onSearch = { query ->
                    searchEmitter.value = query
                },
                optionFlow = flow,
            )

        itemList.let { list ->
            list
                .find { item ->
                    item.uid == uid
                }?.let { item ->
                    itemList =
                        list.updated(
                            list.indexOf(item),
                            item.setOptionSetConfiguration(newConf),
                        )
                }
        }
    }

    override fun reEvaluateRequestParams(customIntentUid: String): List<CustomIntentRequestArgumentModel> {
        val requestParams = dataEntryRepository.evaluateCustomIntentRequestParameters(customIntentUid)
        val customIntentRequestsModel =
            requestParams.mapNotNull { param ->
                param.value?.let { value ->
                    CustomIntentRequestArgumentModel(
                        key = param.key,
                        value = value,
                    )
                }
            }
        return customIntentRequestsModel
    }

    override fun clearFocusItem() {
        focusedItemId = null
    }

    override fun currentFocusedItem(): FieldUiModel? = itemList.find { focusedItemId == it.uid }

    override fun updateSectionOpened(action: RowAction) {
        if (disableCollapsableSections != true) {
            openedSectionUid = action.id
        }
    }

    override fun getDateFormatConfiguration(): String = dataEntryRepository.dateFormatConfiguration() ?: "ddMMyyyy"

    fun <E> Iterable<E>.updated(
        index: Int,
        elem: E,
    ): List<E> = mapIndexed { i, existing -> if (i == index) elem else existing }

    override fun getListFromPreferences(uid: String): List<String> = preferenceProvider.getList(uid, emptyList())

    override fun saveListToPreferences(
        uid: String,
        list: List<String>,
    ) {
        preferenceProvider.saveAsJson(uid, list)
    }

    override fun isEvent(): Boolean = dataEntryRepository.isEvent()

    override fun isEventEditable(): Boolean? = dataEntryRepository.isEventEditable()

    override fun updateFieldIsUnique(fieldUid: String) {
        itemList
            .find { item ->
                item.uid == fieldUid
            }?.let { item ->
                if (item.error == resourceManager.getString(R.string.unique_warning)) {
                    itemList =
                        itemList.updated(
                            itemList.indexOf(item),
                            item.setError(null),
                        )
                }
            }
    }

    override fun updateFieldIsNotUnique(fieldUid: String) {
        itemList
            .find { item ->
                item.uid == fieldUid
            }?.let { item ->
                itemList =
                    itemList.updated(
                        itemList.indexOf(item),
                        item.setError(resourceManager.getString(R.string.unique_warning)),
                    )
            }
    }
}
