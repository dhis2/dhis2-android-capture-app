package org.dhis2.form.data

import io.reactivex.Flowable
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.dhis2.bindings.blockingSetCheck
import org.dhis2.bindings.withValueTypeCheck
import org.dhis2.commons.data.EntryMode
import org.dhis2.commons.extensions.toDate
import org.dhis2.commons.network.NetworkUtils
import org.dhis2.commons.resources.ResourceManager
import org.dhis2.form.R
import org.dhis2.form.data.EnrollmentRepository.Companion.ENROLLMENT_CATEGORY_COMBO_UID
import org.dhis2.form.data.EventRepository.Companion.EVENT_CATEGORY_COMBO_UID
import org.dhis2.form.data.EventRepository.Companion.EVENT_COORDINATE_UID
import org.dhis2.form.data.EventRepository.Companion.EVENT_ORG_UNIT_UID
import org.dhis2.form.data.EventRepository.Companion.EVENT_REPORT_DATE_UID
import org.dhis2.form.model.EnrollmentDetail
import org.dhis2.form.model.InvalidCategorySelection
import org.dhis2.form.model.StoreResult
import org.dhis2.form.model.ValueStoreResult
import org.dhis2.mobile.commons.category.data.toDomain
import org.dhis2.mobile.commons.category.data.toLocalDate
import org.dhis2.mobile.commons.category.domain.isReadOnlySelection
import org.dhis2.mobile.commons.category.domain.model.Category
import org.dhis2.mobile.commons.category.domain.model.CategoryOption
import org.dhis2.mobile.commons.category.domain.model.CategorySelectionError
import org.dhis2.mobile.commons.category.domain.selectionError
import org.dhis2.mobile.commons.files.deleteStagedFile
import org.dhis2.mobile.commons.reporting.CrashReportController
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.arch.helpers.ResourceContext
import org.hisp.dhis.android.core.common.FeatureType
import org.hisp.dhis.android.core.common.Geometry
import org.hisp.dhis.android.core.common.ValueType
import org.hisp.dhis.android.core.enrollment.EnrollmentObjectRepository
import org.hisp.dhis.android.core.event.Event
import org.hisp.dhis.android.core.event.EventEditableStatus
import org.hisp.dhis.android.core.event.EventNonEditableReason
import org.hisp.dhis.android.core.event.EventObjectRepository
import org.hisp.dhis.android.core.event.EventStatus
import org.hisp.dhis.android.core.maintenance.D2Error
import timber.log.Timber
import java.util.Date

private const val CLEARED_ATTRIBUTE_OPTION_COMBO_KEY = "cleared_attribute_option_combo_"
private const val RECORD_SEPARATOR = ";"

class FormValueStore(
    private val d2: D2,
    private val recordUid: String,
    private val entryMode: EntryMode,
    private val enrollmentRepository: EnrollmentObjectRepository?,
    private val eventRepository: EventObjectRepository?,
    private val crashReportController: CrashReportController,
    private val networkUtils: NetworkUtils,
    private val resourceManager: ResourceManager,
    private val uniqueAttributeController: UniqueAttributeController =
        UniqueAttributeController(
            d2,
            crashReportController,
        ),
) {
    /**
     * The attribute option combo this store cleared because some of its options were no longer
     * valid. It is checked again when the date or org unit change, and restored if it is valid.
     */
    private var clearedAttributeOptionComboUid: String? = null

    /** The options the user picked for the cleared attribute option combo, until they complete it. */
    private var pickedCategoryOptionUids: List<String>? = null

    fun save(
        uid: String,
        value: String?,
        extraData: String?,
    ): StoreResult =
        when (entryMode) {
            EntryMode.DE ->
                checkStoreEventDetail(uid, value, extraData).blockingSingle()

            EntryMode.ATTR ->
                checkStoreEnrollmentDetail(uid, value, extraData).blockingSingle()

            EntryMode.DV ->
                throw IllegalArgumentException(
                    resourceManager.getString(R.string.data_values_save_error),
                )
        }

    private fun checkStoreEventDetail(
        uid: String,
        value: String?,
        extraData: String?,
    ): Flowable<StoreResult> =
        when (uid) {
            EVENT_REPORT_DATE_UID -> {
                val storeResult =
                    value?.toDate()?.let {
                        val previousEvent = runBlocking { eventRepository?.suspendGet() }
                        eventRepository?.setEventDate(it)
                        StoreResult(
                            EVENT_REPORT_DATE_UID,
                            ValueStoreResult.VALUE_CHANGED,
                            invalidCategorySelections = runBlocking { clearInvalidAttributeOptionCombo(previousEvent) },
                        )
                    } ?: StoreResult(
                        EVENT_REPORT_DATE_UID,
                        ValueStoreResult.VALUE_HAS_NOT_CHANGED,
                    )

                Flowable.just(storeResult)
            }

            EVENT_ORG_UNIT_UID -> {
                val storeResult =
                    value?.takeIf { it.isNotEmpty() }?.let {
                        val previousEvent = runBlocking { eventRepository?.suspendGet() }
                        eventRepository?.setOrganisationUnitUid(it)
                        StoreResult(
                            EVENT_ORG_UNIT_UID,
                            ValueStoreResult.VALUE_CHANGED,
                            invalidCategorySelections = runBlocking { clearInvalidAttributeOptionCombo(previousEvent) },
                        )
                    } ?: StoreResult(
                        EVENT_ORG_UNIT_UID,
                        ValueStoreResult.VALUE_HAS_NOT_CHANGED,
                    )

                Flowable.just(storeResult)
            }

            EVENT_COORDINATE_UID -> {
                storeEventCoordinateAttribute(value, extraData)
            }

            else -> {
                if (uid.contains(EVENT_CATEGORY_COMBO_UID)) {
                    storeEventCategoryComboAttribute(uid, value)
                } else {
                    saveDataElement(uid, value)
                }
            }
        }

    /**
     * Clears the attribute option combo of the event when any of its options is no longer valid
     * for the event date or org unit. An attribute option combo cleared before is checked again:
     * it is restored when all its options are valid, and otherwise the options the user picked
     * since, if any, are checked in place of its own.
     *
     * Options of a read-only selection (one the user can't write to) are never reported, so their
     * attribute option combo is kept.
     *
     * The cleared attribute option combo is also stored with the date and org unit of
     * [previousEvent], the event before this change, so [restoreClearedAttributeOptionCombo] can
     * put them back if the user leaves without a valid selection.
     *
     * @return the invalid selection of the category combo field, by field uid.
     */
    private suspend fun clearInvalidAttributeOptionCombo(previousEvent: Event? = null): Map<String, InvalidCategorySelection> {
        val event = eventRepository?.suspendGet() ?: return emptyMap()
        val attributeOptionComboUid =
            event.attributeOptionCombo() ?: clearedAttributeOptionComboUid ?: return emptyMap()
        val categoryComboUid =
            d2
                .categoryModule()
                .categoryOptionCombos()
                .uid(attributeOptionComboUid)
                .suspendGet()
                ?.categoryCombo()
                ?.uid() ?: return emptyMap()
        val options =
            d2
                .categoryModule()
                .categoryOptions()
                .withOrganisationUnits()
                .byCategoryOptionComboUid(attributeOptionComboUid)
                .suspendGet()
                .map { it.toDomain() }
        val categoryOptionUids = categoryOptionUids(categoryComboUid)
        val errors = options.selectionErrors(event, categoryOptionUids)

        if (errors.isEmpty()) {
            if (event.attributeOptionCombo() == null) {
                eventRepository.setAttributeOptionComboUid(attributeOptionComboUid)
            }
            forgetClearedAttributeOptionCombo()
            return emptyMap()
        }
        if (event.attributeOptionCombo() != null) {
            eventRepository.setAttributeOptionComboUid(null)
            pickedCategoryOptionUids = null
            val before = previousEvent ?: event
            clearedAttributeOptionComboRecord().suspendSet(
                listOf(
                    attributeOptionComboUid,
                    before
                        .eventDate()
                        ?.time
                        ?.toString()
                        .orEmpty(),
                    before.organisationUnit().orEmpty(),
                ).joinToString(RECORD_SEPARATOR),
            )
        }
        clearedAttributeOptionComboUid = attributeOptionComboUid

        val selectedOptions = pickedCategoryOptionUids?.let { categoryOptions(it) } ?: options
        val selectedErrors =
            if (selectedOptions === options) errors else selectedOptions.selectionErrors(event, categoryOptionUids)
        val validOptionUids =
            selectedOptions.map { it.uid }.filterNot { uid -> selectedErrors.any { it.optionUid == uid } }
        val categoriesWithOption =
            categoryOptionUids.filterValues { uids -> uids.any { it in validOptionUids } }.keys
        // A category keeps the error of the option it lost until the user picks a valid one.
        val categoryErrors =
            (errors.filter { it.categoryUid !in categoriesWithOption } + selectedErrors)
                .filter { it.categoryUid.isNotEmpty() }
                .associate { it.categoryUid to it.message }
        val unplacedErrors = (errors + selectedErrors).filter { it.categoryUid.isEmpty() }.map { it.message }
        return mapOf(
            "$EVENT_CATEGORY_COMBO_UID-$categoryComboUid" to
                InvalidCategorySelection(
                    categoryErrors = categoryErrors,
                    validOptionUids = validOptionUids,
                    fieldError = unplacedErrors.distinct().joinToString("\n").ifEmpty { null },
                ),
        )
    }

    /** Why a selected option is no longer valid. [categoryUid] is empty when no category has it. */
    private data class OptionSelectionError(
        val categoryUid: String,
        val optionUid: String,
        val message: String,
    )

    /**
     * The options that are no longer valid for the event date or org unit, each checked as the
     * selection of its category.
     */
    private fun List<CategoryOption>.selectionErrors(
        event: Event,
        categoryOptionUids: Map<String, List<String>>,
    ): List<OptionSelectionError> {
        val eventDate = event.eventDate()?.toLocalDate()
        val isReadOnly = isReadOnlySelection()
        return mapNotNull { option ->
            val categoryUid =
                categoryOptionUids
                    .filterValues { option.uid in it }
                    .keys
                    .firstOrNull()
                    .orEmpty()
            Category(uid = categoryUid, name = "", options = listOf(option), selectedOptionUid = option.uid)
                .selectionError(event.organisationUnit(), eventDate, isReadOnly)
                ?.let { error -> OptionSelectionError(categoryUid, option.uid, error.message(option.name)) }
        }
    }

    private suspend fun categoryOptions(uids: List<String>): List<CategoryOption> =
        if (uids.isEmpty()) {
            emptyList()
        } else {
            d2
                .categoryModule()
                .categoryOptions()
                .withOrganisationUnits()
                .byUid()
                .`in`(uids)
                .suspendGet()
                .map { it.toDomain() }
        }

    private fun CategorySelectionError.message(optionName: String): String =
        when (this) {
            CategorySelectionError.OUT_OF_DATE_RANGE ->
                resourceManager.getString(R.string.event_category_option_not_valid_for_date, optionName)

            CategorySelectionError.NOT_IN_ORG_UNIT ->
                resourceManager.getString(R.string.category_option_not_in_org_unit, optionName)
        }

    /**
     * The option uids of each category of the category combo, by category uid.
     */
    private suspend fun categoryOptionUids(categoryComboUid: String): Map<String, List<String>> =
        d2
            .categoryModule()
            .categoryCombos()
            .withCategories()
            .uid(categoryComboUid)
            .suspendGet()
            ?.categories()
            .orEmpty()
            .associate { category ->
                category.uid() to
                    d2
                        .categoryModule()
                        .categoryOptions()
                        .byCategoryUid(category.uid())
                        .suspendGet()
                        .map { it.uid() }
            }

    /**
     * Clears the attribute option combo of an event that is locked only because its category
     * options are no longer valid for its date or org unit, so the user can select new ones.
     * Events locked for any other reason are left untouched.
     *
     * @return the invalid selection of the category combo field, by field uid.
     */
    suspend fun recoverInvalidAttributeOptionCombo(): Map<String, InvalidCategorySelection> {
        if (entryMode != EntryMode.DE) return emptyMap()
        val status = d2.eventModule().eventService().suspendGetEditableStatus(recordUid)
        val lockedByCategoryCombo =
            (status as? EventEditableStatus.NonEditable)?.reason ==
                EventNonEditableReason.NO_CATEGORY_COMBO_ACCESS
        return if (lockedByCategoryCombo) clearInvalidAttributeOptionCombo() else emptyMap()
    }

    /**
     * Puts back the attribute option combo this store cleared, with the date and org unit the event
     * had before, when the event still has no attribute option combo: the user left the form, or
     * the app was closed, without selecting a valid one.
     */
    suspend fun restoreClearedAttributeOptionCombo() {
        if (entryMode != EntryMode.DE) return
        val record =
            clearedAttributeOptionComboRecord()
                .suspendGet()
                ?.value()
                ?.split(RECORD_SEPARATOR)
                ?.takeIf { it.size == 3 }
        if (record != null && eventRepository?.suspendGet()?.attributeOptionCombo() == null) {
            val (attributeOptionComboUid, eventDate, orgUnitUid) = record
            eventDate.toLongOrNull()?.let { eventRepository?.setEventDate(Date(it)) }
            orgUnitUid.takeIf { it.isNotEmpty() }?.let { eventRepository?.setOrganisationUnitUid(it) }
            eventRepository?.setAttributeOptionComboUid(attributeOptionComboUid)
        }
        forgetClearedAttributeOptionCombo()
    }

    private suspend fun forgetClearedAttributeOptionCombo() {
        clearedAttributeOptionComboUid = null
        pickedCategoryOptionUids = null
        clearedAttributeOptionComboRecord().suspendDeleteIfExist()
    }

    /** Outlives the form, so a cleared attribute option combo can be restored after the app is closed. */
    private fun clearedAttributeOptionComboRecord() =
        d2
            .dataStoreModule()
            .localDataStore()
            .value("$CLEARED_ATTRIBUTE_OPTION_COMBO_KEY$recordUid")

    fun eventState(): EventStatus? =
        d2
            .eventModule()
            .events()
            .uid(recordUid)
            .blockingGet()
            ?.status()

    fun recordUid(): String = recordUid

    fun completeEvent() {
        try {
            d2
                .eventModule()
                .events()
                .uid(recordUid)
                .setStatus(EventStatus.COMPLETED)
        } catch (d2Error: D2Error) {
            Timber.e(d2Error)
        }
    }

    fun activateEvent() {
        try {
            d2
                .eventModule()
                .events()
                .uid(recordUid)
                .setStatus(EventStatus.ACTIVE)
        } catch (d2Error: D2Error) {
            Timber.e(d2Error)
        }
    }

    /**
     * The option combo of the category combo in [uid] ("<prefix>-<categoryComboUid>") made of
     * exactly the comma-separated option uids in [value]. `null` for a partial selection.
     */
    private fun findCategoryOptionCombo(
        uid: String,
        value: String?,
    ): String? =
        if (value.isNullOrEmpty()) {
            null
        } else {
            val categoryComboUid = uid.split("-")[1]
            val categoryOptionsUids = value.split(",")
            if (categoryOptionsUids.isNotEmpty()) {
                d2
                    .categoryModule()
                    .categoryOptionCombos()
                    .byCategoryComboUid()
                    .eq(categoryComboUid)
                    .byCategoryOptions(categoryOptionsUids)
                    .one()
                    .blockingGet()
                    ?.uid()
            } else {
                null
            }
        }

    private fun storeEventCategoryComboAttribute(
        uid: String,
        value: String?,
    ): Flowable<StoreResult> {
        val categoryOptionComboUid = findCategoryOptionCombo(uid, value)

        if (categoryOptionComboUid == null && clearedAttributeOptionComboUid != null) {
            pickedCategoryOptionUids = value.orEmpty().split(",").filter { it.isNotBlank() }
        }
        val storeResult =
            categoryOptionComboUid?.let {
                eventRepository?.setAttributeOptionComboUid(categoryOptionComboUid)
                runBlocking { forgetClearedAttributeOptionCombo() }
                StoreResult(
                    EVENT_CATEGORY_COMBO_UID,
                    ValueStoreResult.VALUE_CHANGED,
                )
            } ?: StoreResult(
                EVENT_CATEGORY_COMBO_UID,
                ValueStoreResult.VALUE_HAS_NOT_CHANGED,
            )

        return Flowable.just(storeResult)
    }

    private fun storeEventCoordinateAttribute(
        value: String?,
        extraData: String?,
    ): Flowable<StoreResult> {
        val featureType =
            d2
                .programModule()
                .programStages()
                .uid(eventRepository?.blockingGet()?.programStage())
                .blockingGet()
                ?.featureType()
        return featureType?.let { type ->
            when (type) {
                FeatureType.POINT,
                FeatureType.POLYGON,
                FeatureType.MULTI_POLYGON,
                -> {
                    val geometry =
                        value?.let {
                            extraData?.let {
                                Geometry
                                    .builder()
                                    .coordinates(value)
                                    .type(FeatureType.valueOf(it))
                                    .build()
                            }
                        }
                    eventRepository?.setGeometry(geometry)

                    Flowable.just(
                        StoreResult(
                            EVENT_COORDINATE_UID,
                            ValueStoreResult.VALUE_CHANGED,
                        ),
                    )
                }

                else -> {
                    Flowable.just(
                        StoreResult(
                            EVENT_COORDINATE_UID,
                            ValueStoreResult.VALUE_HAS_NOT_CHANGED,
                        ),
                    )
                }
            }
        } ?: Flowable.just(
            StoreResult(
                EVENT_COORDINATE_UID,
                ValueStoreResult.VALUE_HAS_NOT_CHANGED,
            ),
        )
    }

    fun storeFile(
        uid: String,
        filePath: String?,
    ): StoreResult {
        val valueType =
            when (entryMode) {
                EntryMode.DE ->
                    d2
                        .dataElementModule()
                        .dataElements()
                        .uid(uid)
                        .blockingGet()
                        ?.valueType()

                EntryMode.ATTR ->
                    d2
                        .trackedEntityModule()
                        .trackedEntityAttributes()
                        .uid(uid)
                        .blockingGet()
                        ?.valueType()

                EntryMode.DV ->
                    throw IllegalArgumentException(
                        resourceManager.getString(R.string.data_values_save_error),
                    )
            }
        return filePath
            ?.let {
                try {
                    saveFileResource(
                        path = filePath,
                        uid = uid,
                        isImage = valueType == ValueType.IMAGE,
                    )
                } catch (e: Exception) {
                    return StoreResult(
                        uid = uid,
                        valueStoreResult = ValueStoreResult.ERROR_UPDATING_VALUE,
                        valueStoreResultMessage = e.localizedMessage,
                    )
                }
            }?.let { fileResourceUid ->
                StoreResult(
                    uid = fileResourceUid,
                    valueStoreResult = ValueStoreResult.FILE_SAVED,
                )
            } ?: StoreResult(
            uid = uid,
            valueStoreResult = ValueStoreResult.ERROR_UPDATING_VALUE,
        )
    }

    private fun checkStoreEnrollmentDetail(
        uid: String,
        value: String?,
        extraData: String?,
    ): Flowable<StoreResult> {
        return when (uid) {
            EnrollmentDetail.ENROLLMENT_DATE_UID.name -> {
                enrollmentRepository?.setEnrollmentDate(
                    value?.toDate(),
                )

                Flowable.just(
                    StoreResult(
                        EnrollmentDetail.ENROLLMENT_DATE_UID.name,
                        ValueStoreResult.VALUE_CHANGED,
                    ),
                )
            }

            EnrollmentDetail.INCIDENT_DATE_UID.name -> {
                enrollmentRepository?.setIncidentDate(
                    value?.toDate(),
                )

                Flowable.just(
                    StoreResult(
                        EnrollmentDetail.INCIDENT_DATE_UID.name,
                        ValueStoreResult.VALUE_CHANGED,
                    ),
                )
            }

            EnrollmentDetail.ORG_UNIT_UID.name -> {
                try {
                    enrollmentRepository?.setOrganisationUnitUid(value)
                    Flowable.just(
                        StoreResult(
                            EnrollmentDetail.ORG_UNIT_UID.name,
                            ValueStoreResult.VALUE_CHANGED,
                        ),
                    )
                } catch (e: Exception) {
                    Flowable.just(
                        StoreResult(
                            EnrollmentDetail.ORG_UNIT_UID.name,
                            ValueStoreResult.ERROR_UPDATING_VALUE,
                        ),
                    )
                }
            }

            EnrollmentDetail.TEI_COORDINATES_UID.name -> {
                val geometry =
                    value?.let {
                        extraData?.let {
                            Geometry
                                .builder()
                                .coordinates(value)
                                .type(FeatureType.valueOf(it))
                                .build()
                        }
                    }
                saveTeiGeometry(geometry)
                Flowable.just(
                    StoreResult(
                        "",
                        ValueStoreResult.VALUE_CHANGED,
                    ),
                )
            }

            EnrollmentDetail.ENROLLMENT_COORDINATES_UID.name -> {
                val geometry =
                    value?.let {
                        extraData?.let {
                            Geometry
                                .builder()
                                .coordinates(value)
                                .type(FeatureType.valueOf(it))
                                .build()
                        }
                    }
                try {
                    saveEnrollmentGeometry(geometry)
                    return Flowable.just(
                        StoreResult(
                            "",
                            ValueStoreResult.VALUE_CHANGED,
                        ),
                    )
                } catch (d2Error: D2Error) {
                    val errorMessage = d2Error.errorDescription() + ": $geometry"
                    crashReportController.trackError(d2Error, errorMessage)
                    Flowable.just(
                        StoreResult(
                            "",
                            ValueStoreResult.ERROR_UPDATING_VALUE,
                        ),
                    )
                }
            }

            else -> {
                if (uid.contains(ENROLLMENT_CATEGORY_COMBO_UID)) {
                    storeEnrollmentCategoryComboAttribute(uid, value)
                } else {
                    saveAttribute(uid, value)
                }
            }
        }
    }

    private fun storeEnrollmentCategoryComboAttribute(
        uid: String,
        value: String?,
    ): Flowable<StoreResult> {
        val storeResult =
            findCategoryOptionCombo(uid, value)?.let { categoryOptionComboUid ->
                enrollmentRepository?.setAttributeOptionComboUid(categoryOptionComboUid)
                StoreResult(
                    ENROLLMENT_CATEGORY_COMBO_UID,
                    ValueStoreResult.VALUE_CHANGED,
                )
            } ?: StoreResult(
                ENROLLMENT_CATEGORY_COMBO_UID,
                ValueStoreResult.VALUE_HAS_NOT_CHANGED,
            )

        return Flowable.just(storeResult)
    }

    private fun saveTeiGeometry(geometry: Geometry?) {
        val teiRepository =
            d2
                .trackedEntityModule()
                .trackedEntityInstances()
                .uid(enrollmentRepository?.blockingGet()?.trackedEntityInstance())
        teiRepository.setGeometry(geometry)
    }

    private fun saveEnrollmentGeometry(geometry: Geometry?) {
        enrollmentRepository?.setGeometry(geometry)
    }

    private fun saveAttribute(
        uid: String,
        value: String?,
    ): Flowable<StoreResult> {
        val teiUid =
            when (entryMode) {
                EntryMode.DE -> {
                    val event =
                        d2
                            .eventModule()
                            .events()
                            .uid(recordUid)
                            .blockingGet()
                    val enrollment =
                        d2
                            .enrollmentModule()
                            .enrollments()
                            .uid(event?.enrollment())
                            .blockingGet()
                    enrollment?.trackedEntityInstance()
                }

                EntryMode.ATTR -> recordUid
                EntryMode.DV -> null
            }
                ?: return Flowable.just(
                    StoreResult(
                        uid,
                        ValueStoreResult.VALUE_HAS_NOT_CHANGED,
                    ),
                )

        if (!checkUniqueFilter(uid, value, teiUid)) {
            return Flowable.just(StoreResult(uid, ValueStoreResult.VALUE_NOT_UNIQUE))
        }

        val valueRepository =
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .value(uid, teiUid)
        val attribute =
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(uid)
                .blockingGet()
        val valueType = attribute?.valueType()
        val newValue = value.withValueTypeCheck(valueType) ?: ""

        val currentValue =
            if (valueRepository.blockingExists()) {
                valueRepository.blockingGet()?.value().withValueTypeCheck(valueType)
            } else {
                ""
            }
        return if (currentValue != newValue) {
            if (!value.isNullOrEmpty()) {
                valueRepository.blockingSetCheck(d2, uid, newValue) { _attrUid, _value ->
                    crashReportController.addBreadCrumb(
                        "blockingSetCheck Crash",
                        "Attribute: $_attrUid," +
                            "" + " value: $_value",
                    )
                }
            } else {
                valueRepository.blockingDeleteIfExist()
            }
            Flowable.just(StoreResult(uid, ValueStoreResult.VALUE_CHANGED))
        } else {
            Flowable.just(StoreResult(uid, ValueStoreResult.VALUE_HAS_NOT_CHANGED))
        }
    }

    private fun checkUniqueFilter(
        uid: String,
        value: String?,
        teiUid: String,
    ): Boolean =
        if (!networkUtils.isOnline()) {
            isTrackedEntityAttributeValueUnique(uid, value, teiUid)
        } else {
            val programUid = enrollmentRepository?.blockingGet()?.program()
            isUniqueTEIAttributeOnline(uid, value, teiUid, programUid)
        }

    private fun isUniqueTEIAttributeOnline(
        uid: String,
        value: String?,
        teiUid: String,
        programUid: String?,
    ): Boolean {
        if (value == null || programUid == null) {
            return true
        }

        val attribute =
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(uid)
                .blockingGet()!!
        val isUnique = attribute.unique() ?: false
        val orgUnitScope = attribute.orgUnitScope() ?: false

        if (isUnique) {
            return uniqueAttributeController.checkAttributeOnline(
                orgUnitScope,
                programUid,
                teiUid,
                attribute.uid(),
                value,
            )
        }

        return true
    }

    private fun isTrackedEntityAttributeValueUnique(
        uid: String,
        value: String?,
        teiUid: String,
    ): Boolean {
        if (value == null) {
            return true
        }

        val localUid =
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(uid)
                .blockingGet()!!
        val isUnique = localUid.unique() ?: false
        val orgUnitScope = localUid.orgUnitScope() ?: false

        if (!isUnique) {
            return true
        }

        return uniqueAttributeController.checkAttributeLocal(orgUnitScope, teiUid, uid, value)
    }

    private fun saveFileResource(
        path: String,
        uid: String,
        isImage: Boolean,
    ): String {
        val fileContext =
            if (isImage) {
                ResourceContext.ImageContext.ProgramImageContext(
                    programUid = resolveProgramUid().orEmpty(),
                    resourceUid = uid,
                )
            } else {
                ResourceContext.FileContext
            }

        val fileResourceUid =
            d2.fileResourceModule().fileResources().blockingProcessAndAdd(path.toPath(), fileContext)

        deleteStagedFile(path)

        return fileResourceUid
    }

    private fun resolveProgramUid(): String? =
        enrollmentRepository?.blockingGet()?.program()
            ?: eventRepository?.blockingGet()?.program()

    private fun saveDataElement(
        uid: String,
        value: String?,
    ): Flowable<StoreResult> {
        val valueRepository =
            d2
                .trackedEntityModule()
                .trackedEntityDataValues()
                .value(recordUid, uid)
        val dataElement =
            d2
                .dataElementModule()
                .dataElements()
                .uid(uid)
                .blockingGet()
        val valueType = dataElement?.valueType()
        val newValue = value.withValueTypeCheck(valueType) ?: ""

        val currentValue =
            if (valueRepository.blockingExists()) {
                valueRepository.blockingGet()?.value().withValueTypeCheck(valueType)
            } else {
                ""
            }

        return if (currentValue != newValue) {
            if (!value.isNullOrEmpty()) {
                if (valueRepository.blockingSetCheck(d2, uid, newValue)) {
                    Flowable.just(StoreResult(uid, ValueStoreResult.VALUE_CHANGED))
                } else {
                    Flowable.just(StoreResult(uid, ValueStoreResult.VALUE_HAS_NOT_CHANGED))
                }
            } else {
                valueRepository.blockingDeleteIfExist()
                Flowable.just(StoreResult(uid, ValueStoreResult.VALUE_CHANGED))
            }
        } else {
            Flowable.just(StoreResult(uid, ValueStoreResult.VALUE_HAS_NOT_CHANGED))
        }
    }

    fun saveWithTypeCheck(
        uid: String,
        value: String?,
    ): Flowable<StoreResult> =
        when {
            d2
                .dataElementModule()
                .dataElements()
                .uid(uid)
                .blockingExists() ->
                saveDataElement(uid, value)

            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(uid)
                .blockingExists() ->
                saveAttribute(uid, value)

            else -> Flowable.just(StoreResult(uid, ValueStoreResult.UID_IS_NOT_DE_OR_ATTR))
        }

    fun deleteOptionValueIfSelected(
        field: String,
        optionUid: String,
    ): StoreResult =
        when (entryMode) {
            EntryMode.DE -> deleteDataElementValue(field, optionUid)
            EntryMode.ATTR -> deleteAttributeValue(field, optionUid)
            EntryMode.DV,
            -> throw IllegalArgumentException(
                resourceManager.getString(R.string.data_values_save_error),
            )
        }

    private fun deleteDataElementValue(
        field: String,
        optionUid: String,
    ): StoreResult {
        val option =
            d2
                .optionModule()
                .options()
                .uid(optionUid)
                .blockingGet()
        val possibleValues = arrayListOf(option?.name(), option?.code()).filterNotNull()
        val valueRepository =
            d2.trackedEntityModule().trackedEntityDataValues().value(recordUid, field)
        return if (valueRepository.blockingExists() &&
            possibleValues.contains(valueRepository.blockingGet()?.value())
        ) {
            saveDataElement(field, null).blockingFirst()
        } else {
            StoreResult(field, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
        }
    }

    private fun deleteAttributeValue(
        field: String,
        optionUid: String,
    ): StoreResult {
        val option =
            d2
                .optionModule()
                .options()
                .uid(optionUid)
                .blockingGet()
        val possibleValues = arrayListOf(option?.name(), option?.code()).filterNotNull()
        val valueRepository =
            d2.trackedEntityModule().trackedEntityAttributeValues().value(field, recordUid)
        return if (valueRepository.blockingExists() &&
            possibleValues.contains(valueRepository.blockingGet()?.value())
        ) {
            saveAttribute(field, null).blockingFirst()
        } else {
            StoreResult(field, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
        }
    }

    fun deleteOptionValueIfSelectedInGroup(
        field: String,
        optionGroupUid: String,
        isInGroup: Boolean,
    ): StoreResult {
        val optionsInGroup =
            d2
                .optionModule()
                .optionGroups()
                .withOptions()
                .uid(optionGroupUid)
                .blockingGet()
                ?.options()
                ?.mapNotNull {
                    d2
                        .optionModule()
                        .options()
                        .uid(it.uid())
                        .blockingGet()
                        ?.code()
                }
                ?: arrayListOf()
        return when (entryMode) {
            EntryMode.DE ->
                deleteDataElementValueIfNotInGroup(
                    field,
                    optionsInGroup,
                    isInGroup,
                )

            EntryMode.ATTR ->
                deleteAttributeValueIfNotInGroup(
                    field,
                    optionsInGroup,
                    isInGroup,
                )

            EntryMode.DV,
            -> throw IllegalArgumentException(
                "DataValues can't be saved using these arguments. Use the other one.",
            )
        }
    }

    private fun deleteAttributeValueIfNotInGroup(
        field: String,
        optionCodesToShow: List<String>,
        isInGroup: Boolean,
    ): StoreResult {
        val valueRepository =
            d2.trackedEntityModule().trackedEntityAttributeValues().value(field, recordUid)
        return if (valueRepository.blockingExists() &&
            optionCodesToShow.contains(valueRepository.blockingGet()?.value()) == isInGroup
        ) {
            saveAttribute(field, null).blockingFirst()
        } else {
            StoreResult(field, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
        }
    }

    private fun deleteDataElementValueIfNotInGroup(
        field: String,
        optionCodesToShow: List<String>,
        isInGroup: Boolean,
    ): StoreResult {
        val valueRepository =
            d2.trackedEntityModule().trackedEntityDataValues().value(recordUid, field)
        return if (valueRepository.blockingExists() &&
            optionCodesToShow.contains(valueRepository.blockingGet()?.value()) == isInGroup
        ) {
            saveDataElement(field, null).blockingFirst()
        } else {
            StoreResult(field, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
        }
    }
}
