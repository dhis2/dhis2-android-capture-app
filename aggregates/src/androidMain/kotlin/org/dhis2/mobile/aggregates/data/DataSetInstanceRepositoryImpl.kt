package org.dhis2.mobile.aggregates.data

import kotlinx.coroutines.CancellationException
import okio.Path.Companion.toPath
import org.dhis2.bindings.FILE_NOT_FOUND
import org.dhis2.commons.bindings.dataElement
import org.dhis2.commons.periods.data.PeriodLabelProvider
import org.dhis2.mobile.aggregates.data.mappers.toCustomTitle
import org.dhis2.mobile.aggregates.data.mappers.toDataSetDetails
import org.dhis2.mobile.aggregates.data.mappers.toDataSetSection
import org.dhis2.mobile.aggregates.data.mappers.toInputType
import org.dhis2.mobile.aggregates.model.CellElement
import org.dhis2.mobile.aggregates.model.CellType
import org.dhis2.mobile.aggregates.model.DataElementInfo
import org.dhis2.mobile.aggregates.model.DataSetDetails
import org.dhis2.mobile.aggregates.model.DataSetEdition
import org.dhis2.mobile.aggregates.model.DataSetInstanceConfiguration
import org.dhis2.mobile.aggregates.model.DataSetInstanceSectionConfiguration
import org.dhis2.mobile.aggregates.model.DataSetRenderingConfig
import org.dhis2.mobile.aggregates.model.DataToReview
import org.dhis2.mobile.aggregates.model.GreyedOutField
import org.dhis2.mobile.aggregates.model.MandatoryCellElements
import org.dhis2.mobile.aggregates.model.NonEditableReason
import org.dhis2.mobile.aggregates.model.PivoteMode
import org.dhis2.mobile.aggregates.model.TableGroup
import org.dhis2.mobile.aggregates.model.ValidationResultStatus
import org.dhis2.mobile.aggregates.model.ValidationRulesConfiguration
import org.dhis2.mobile.aggregates.model.ValidationRulesResult
import org.dhis2.mobile.aggregates.model.Violation
import org.dhis2.mobile.aggregates.ui.constants.NO_SECTION_UID
import org.dhis2.mobile.commons.files.deleteStagedFile
import org.dhis2.mobile.commons.input.InputType
import org.dhis2.mobile.commons.validation.validators.FieldMaskValidator
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.arch.helpers.GeometryHelper
import org.hisp.dhis.android.core.arch.helpers.ResourceContext
import org.hisp.dhis.android.core.arch.repositories.scope.RepositoryScope
import org.hisp.dhis.android.core.category.CategoryCombo
import org.hisp.dhis.android.core.category.CategoryOptionCombo
import org.hisp.dhis.android.core.common.FeatureType
import org.hisp.dhis.android.core.common.Geometry
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.common.ValueType
import org.hisp.dhis.android.core.dataelement.DataElement
import org.hisp.dhis.android.core.dataelement.DataElementOperand
import org.hisp.dhis.android.core.dataset.DataSetEditableStatus
import org.hisp.dhis.android.core.dataset.DataSetNonEditableReason
import org.hisp.dhis.android.core.dataset.DataSetValidationRulesConfiguration
import org.hisp.dhis.android.core.dataset.SectionPivotMode
import org.hisp.dhis.android.core.dataset.TabsDirection
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.validation.engine.ValidationResultViolation
import java.util.Locale

internal class DataSetInstanceRepositoryImpl(
    private val d2: D2,
    private val periodLabelProvider: PeriodLabelProvider,
) : DataSetInstanceRepository {
    override suspend fun getDataSetInstance(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
    ): DataSetDetails {
        val dataSet =
            d2
                .dataSetModule()
                .dataSets()
                .uid(dataSetUid)
                .suspendGet()

        val catComboUid = dataSet?.categoryCombo()?.uid()
        val isDefaultCatCombo =
            d2
                .categoryModule()
                .categoryCombos()
                .uid(catComboUid)
                .suspendGet()
                ?.isDefault

        val dataSetDTOCustomTitle = dataSet?.displayOptions()?.customText()

        val period =
            d2
                .periodModule()
                .periods()
                .byPeriodId()
                .eq(periodId)
                .one()
                .suspendGet() ?: d2
                .periodModule()
                .periodHelper()
                .suspendGetPeriodForPeriodId(periodId)

        val periodLabel =
            periodLabelProvider(
                periodType = period.periodType(),
                periodId = period.periodId()!!,
                periodStartDate = period.startDate()!!,
                periodEndDate = period.endDate()!!,
                locale = Locale.getDefault(),
                forTags = true,
            )

        val edition =
            d2
                .dataSetModule()
                .dataSetInstanceService()
                .suspendGetEditableStatus(
                    dataSetUid,
                    periodId,
                    orgUnitUid,
                    attrOptionComboUid,
                ).let {
                    DataSetEdition(
                        editable = it == DataSetEditableStatus.Editable,
                        nonEditableReason =
                            (it as? DataSetEditableStatus.NonEditable)?.reason?.let { reason ->
                                when (reason) {
                                    DataSetNonEditableReason.NO_DATASET_DATA_WRITE_ACCESS ->
                                        NonEditableReason.NoDataWriteAccess

                                    DataSetNonEditableReason.NO_ATTRIBUTE_OPTION_COMBO_ACCESS ->
                                        NonEditableReason.NoAttributeOptionComboAccess(
                                            d2
                                                .categoryModule()
                                                .categoryOptionCombos()
                                                .uid(attrOptionComboUid)
                                                .suspendGet()
                                                ?.displayName() ?: attrOptionComboUid,
                                        )

                                    DataSetNonEditableReason.ORGUNIT_IS_NOT_IN_CAPTURE_SCOPE ->
                                        NonEditableReason.OrgUnitNotInCaptureScope(
                                            d2
                                                .organisationUnitModule()
                                                .organisationUnits()
                                                .uid(orgUnitUid)
                                                .suspendGet()
                                                ?.displayName() ?: orgUnitUid,
                                        )

                                    DataSetNonEditableReason.ATTRIBUTE_OPTION_COMBO_NO_ASSIGN_TO_ORGUNIT ->
                                        NonEditableReason.AttributeOptionComboNotAssignedToOrgUnit(
                                            d2
                                                .categoryModule()
                                                .categoryOptionCombos()
                                                .uid(attrOptionComboUid)
                                                .suspendGet()
                                                ?.displayName() ?: attrOptionComboUid,
                                            d2
                                                .organisationUnitModule()
                                                .organisationUnits()
                                                .uid(orgUnitUid)
                                                .suspendGet()
                                                ?.displayName() ?: orgUnitUid,
                                        )

                                    DataSetNonEditableReason.PERIOD_IS_NOT_IN_ORGUNIT_RANGE ->
                                        NonEditableReason.PeriodIsNotInOrgUnitRange(
                                            periodLabel,
                                            d2
                                                .organisationUnitModule()
                                                .organisationUnits()
                                                .uid(orgUnitUid)
                                                .suspendGet()
                                                ?.displayName() ?: orgUnitUid,
                                        )

                                    DataSetNonEditableReason.PERIOD_IS_NOT_IN_ATTRIBUTE_OPTION_RANGE ->
                                        NonEditableReason.PeriodIsNotInAttributeOptionComboRange(
                                            periodLabel,
                                            d2
                                                .categoryModule()
                                                .categoryOptionCombos()
                                                .uid(attrOptionComboUid)
                                                .suspendGet()
                                                ?.displayName() ?: attrOptionComboUid,
                                        )

                                    DataSetNonEditableReason.CLOSED ->
                                        NonEditableReason.Closed

                                    DataSetNonEditableReason.EXPIRED ->
                                        NonEditableReason.Expired

                                    DataSetNonEditableReason.PERIOD_NOT_IN_DATA_INPUT_PERIODS ->
                                        NonEditableReason.PeriodNotInDataInputPeriods
                                }
                            } ?: NonEditableReason.None,
                    )
                }

        return d2
            .dataSetModule()
            .dataSetInstances()
            .dataSetInstance(
                dataSet = dataSetUid,
                period = periodId,
                organisationUnit = orgUnitUid,
                attributeOptionCombo = attrOptionComboUid,
            ).suspendGet()
            ?.toDataSetDetails(
                dataSetUid = dataSetUid,
                periodLabel = periodLabel,
                isDefaultCatCombo = isDefaultCatCombo == true,
                customText = dataSetDTOCustomTitle,
                isCompleted = isComplete(dataSetUid, periodId, orgUnitUid, attrOptionComboUid),
                edition = edition,
            ) ?: DataSetDetails(
            dataSetUid = dataSetUid,
            customTitle = dataSetDTOCustomTitle.toCustomTitle(),
            dataSetTitle = dataSet?.displayName()!!,
            dateLabel = periodLabel,
            orgUnitLabel =
                d2
                    .organisationUnitModule()
                    .organisationUnits()
                    .uid(orgUnitUid)
                    .suspendGet()
                    ?.displayName() ?: orgUnitUid,
            catOptionComboLabel =
                d2
                    .categoryModule()
                    .categoryOptionCombos()
                    .uid(attrOptionComboUid)
                    .suspendGet()
                    ?.displayName()
                    ?.takeIf { isDefaultCatCombo != true },
            isCompleted = isComplete(dataSetUid, periodId, orgUnitUid, attrOptionComboUid),
            edition = edition,
        )
    }

    override suspend fun getDataSetInstanceSections(dataSetUid: String) =
        d2
            .dataSetModule()
            .sections()
            .byDataSetUid()
            .eq(dataSetUid)
            .suspendGet()
            .map { section ->
                section.toDataSetSection(
                    misconfiguredRows(dataSetUid, section.uid()),
                )
            }

    private suspend fun misconfiguredRows(
        dataSetUid: String,
        sectionUid: String,
    ): List<String> {
        val dataSetElements =
            d2
                .dataSetModule()
                .dataSets()
                .withDataSetElements()
                .uid(dataSetUid)
                .suspendGet()
                ?.dataSetElements()
                ?.associate {
                    it.dataElement().uid() to it.categoryCombo()?.uid()
                } ?: emptyMap()

        return d2
            .dataSetModule()
            .sections()
            .withDataElements()
            .uid(sectionUid)
            .suspendGet()
            ?.dataElements()
            ?.mapNotNull {
                val catComboUid = dataSetElements[it.uid()] ?: it.categoryCombo().uid()
                val emptyCategory =
                    d2
                        .categoryModule()
                        .categoryCombos()
                        .withCategories()
                        .uid(catComboUid)
                        .suspendGet()
                        ?.categories()
                        .isNullOrEmpty()
                if (emptyCategory) {
                    it.displayFormName()
                } else {
                    null
                }
            } ?: emptyList()
    }

    override suspend fun isComplete(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
    ): Boolean =
        !d2
            .dataSetModule()
            .dataSetCompleteRegistrations()
            .byDataSetUid()
            .eq(dataSetUid)
            .byPeriod()
            .eq(periodId)
            .byOrganisationUnitUid()
            .eq(orgUnitUid)
            .byAttributeOptionComboUid()
            .eq(attrOptionComboUid)
            .byDeleted()
            .isFalse
            .suspendIsEmpty()

    override suspend fun isEditable(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
    ): Boolean =
        d2
            .dataSetModule()
            .dataSetInstanceService()
            .suspendGetEditableStatus(dataSetUid, periodId, orgUnitUid, attrOptionComboUid) == DataSetEditableStatus.Editable

    override suspend fun getValidationRulesConfiguration(dataSetUid: String): ValidationRulesConfiguration {
        val validationRulesConfiguration =
            d2
                .dataSetModule()
                .dataSetInstanceService()
                .suspendGetValidationRulesConfiguration(dataSetUid)
        return mapValidationRulesConfigurationToDomainModel(validationRulesConfiguration)
    }

    override suspend fun getRenderingConfig(dataSetUid: String) =
        d2
            .dataSetModule()
            .dataSets()
            .uid(dataSetUid)
            .suspendGet()
            ?.let {
                DataSetRenderingConfig(
                    useVerticalTabs =
                        it
                            .displayOptions()
                            ?.tabsDirection() == TabsDirection.VERTICAL,
                )
            } ?: DataSetRenderingConfig(
            useVerticalTabs = true,
        )

    private suspend fun categoryOptionCombinations(
        categoryCombinationUid: String,
        categoryUids: List<String>,
        pivotedCategoryUid: String?,
    ): List<String> {
        return categoryUids
            .mapNotNull { categoryUid ->
                if (categoryUid == pivotedCategoryUid) return@mapNotNull null
                val catOptions =
                    d2
                        .categoryModule()
                        .categories()
                        .withCategoryOptions()
                        .uid(categoryUid)
                        .suspendGet()
                        ?.categoryOptions()
                catOptions?.mapNotNull { it.uid() }
            }.fold(listOf(listOf<String>())) { acc, list ->
                acc.flatMap { existing ->
                    list.map { element ->
                        existing + element
                    }
                }
            }.mapNotNull { categoryOptions ->
                if (pivotedCategoryUid == null) {
                    d2
                        .categoryModule()
                        .categoryOptionCombos()
                        .byCategoryComboUid()
                        .eq(categoryCombinationUid)
                        .byCategoryOptions(categoryOptions)
                        .one()
                        .suspendGet()
                        ?.uid()
                } else {
                    categoryOptions.joinToString("_")
                }
            }
    }

    override suspend fun conflicts(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
        dataElementUid: String,
        categoryOptionComboUid: String,
    ): Pair<List<String>, List<String>> {
        val conflicts =
            d2
                .dataValueModule()
                .dataValueConflicts()
                .byDataSet(dataSetUid)
                .byPeriod()
                .eq(periodId)
                .byOrganisationUnitUid()
                .eq(orgUnitUid)
                .byAttributeOptionCombo()
                .eq(attrOptionComboUid)
                .byDataElement()
                .eq(dataElementUid)
                .byCategoryOptionCombo()
                .eq(categoryOptionComboUid)
                .suspendGet()
                .mapNotNull {
                    it.conflict()
                }

        val syncState =
            d2
                .dataValueModule()
                .dataValues()
                .value(
                    period = periodId,
                    organisationUnit = orgUnitUid,
                    dataElement = dataElementUid,
                    categoryOptionCombo = categoryOptionComboUid,
                    attributeOptionCombo = attrOptionComboUid,
                    sourceDataSet = dataSetUid,
                ).suspendGet()
                ?.syncState()

        return when (syncState) {
            State.ERROR -> Pair(conflicts, emptyList())
            State.WARNING -> Pair(emptyList(), conflicts)
            else -> Pair(emptyList(), emptyList())
        }
    }

    override suspend fun dataSetInstanceConfiguration(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
        sectionUid: String,
    ): DataSetInstanceConfiguration {
        val dataSet =
            d2
                .dataSetModule()
                .dataSets()
                .withDataSetElements()
                .withCompulsoryDataElementOperands()
                .uid(dataSetUid)
                .suspendGet()

        val compulsoryDataElements =
            dataSet
                ?.compulsoryDataElementOperands()
                ?.mapNotNull { dataElementOperand ->
                    MandatoryCellElements(
                        uid = dataElementOperand.dataElement()?.uid(),
                        categoryOptionComboUid = dataElementOperand.categoryOptionCombo()?.uid(),
                    )
                }

        val allDataSetElements =
            dataSet
                ?.dataSetElements()
                ?.mapNotNull { dataSetElement ->
                    d2
                        .dataElementModule()
                        .dataElements()
                        .uid(dataSetElement.dataElement().uid())
                        .suspendGet()
                        ?.let { dataElement ->
                            CellElement(
                                uid = dataElement.uid(),
                                categoryComboUid =
                                    dataSetElement.categoryCombo()?.uid()
                                        ?: dataElement.categoryCombo()?.uid(),
                                label = dataElement.displayFormName() ?: dataElement.uid(),
                                description = dataElement.displayDescription(),
                                isMultiText = dataElement.valueType() == ValueType.MULTI_TEXT,
                                cellType =
                                    when (dataElement.valueType()) {
                                        ValueType.TRUE_ONLY -> CellType.CHECKBOX
                                        else -> CellType.TEXT
                                    },
                            )
                        }
                }

        val greyedOutFields =
            d2
                .dataSetModule()
                .sections()
                .withGreyedFields()
                .withDataElements()
                .withIndicators()
                .uid(sectionUid)
                .suspendGet()
                ?.greyedFields()
                ?.mapNotNull {
                    val dataElementUid = it.dataElement()?.uid() ?: return@mapNotNull null
                    val categoryOptionComboUid =
                        it.categoryOptionCombo()?.uid() ?: return@mapNotNull null
                    val categoryOptionUids =
                        d2
                            .categoryModule()
                            .categoryOptionCombos()
                            .withCategoryOptions()
                            .uid(categoryOptionComboUid)
                            .suspendGet()
                            ?.categoryOptions()
                            ?.map { it.uid() } ?: emptyList()

                    GreyedOutField(
                        dataElementUid,
                        categoryOptionComboUid,
                        categoryOptionUids,
                    )
                }

        val isEditable =
            d2
                .dataSetModule()
                .dataSetInstanceService()
                .suspendGetEditableStatus(
                    dataSetUid,
                    periodId,
                    orgUnitUid,
                    attrOptionComboUid,
                ) == DataSetEditableStatus.Editable

        val categoryOptionCombosByCategoryCombo =
            allDataSetElements
                ?.mapNotNull { it.categoryComboUid }
                ?.distinct()
                ?.associateWith { categoryComboUid ->
                    d2
                        .categoryModule()
                        .categoryOptionCombos()
                        .withCategoryOptions()
                        .byCategoryComboUid()
                        .eq(categoryComboUid)
                        .suspendGet()
                }.orEmpty()

        val blockedCategoryOptionCombo =
            categoryOptionCombosByCategoryCombo.values.flatMap { categoryOptionCombos ->
                categoryOptionCombos.mapNotNull { categoryOptionCombo ->
                    val options =
                        d2
                            .categoryModule()
                            .categoryOptions()
                            .byUid()
                            .`in`(categoryOptionCombo.categoryOptions?.map { categoryOption -> categoryOption.uid })
                            .suspendGet()

                    if (options.any { option -> !option.access.data.write }) {
                        categoryOptionCombo.uid
                    } else {
                        null
                    }
                }
            }

        return DataSetInstanceConfiguration(
            hasDataElementDecoration = dataSet?.dataElementDecoration() == true,
            compulsoryDataElements = compulsoryDataElements ?: emptyList(),
            allDataSetElements = allDataSetElements ?: emptyList(),
            greyedOutFields = greyedOutFields ?: emptyList(),
            blockedCategoryOptionCombos = blockedCategoryOptionCombo,
            editable = isEditable,
            categoryOptionCombosByCategoryCombo =
                categoryOptionCombosByCategoryCombo.mapValues { (_, categoryOptionCombos) ->
                    categoryOptionCombos.map { it.uid }
                },
        )
    }

    override suspend fun dataSetInstanceSectionConfiguration(sectionUid: String) =
        d2
            .dataSetModule()
            .sections()
            .uid(sectionUid)
            .suspendGet()
            ?.let { section ->
                DataSetInstanceSectionConfiguration(
                    showRowTotals = section.showRowTotals() == true,
                    showColumnTotals = section.showColumnTotals() == true,
                    pivotedHeaderId = section.displayOptions()?.pivotedCategory(),
                )
            }

    override suspend fun getDataSetInstanceSectionCells(
        dataSetElements: List<CellElement>,
        dataSetUid: String,
        sectionUid: String,
    ): List<TableGroup> {
        var dataSetElementsInSection = dataSetElements

        val catComboUids =
            when (sectionUid) {
                NO_SECTION_UID -> {
                    dataSetElements
                        .mapNotNull { dataSetElement ->
                            dataSetElement.categoryComboUid ?: dataElementCategoryComboUid(
                                dataSetElement.uid,
                            )
                        }.distinct()
                }

                else -> {
                    val dataElementUidsInSection =
                        d2
                            .dataSetModule()
                            .sections()
                            .withDataElements()
                            .byDataSetUid()
                            .eq(dataSetUid)
                            .uid(sectionUid)
                            .suspendGet()
                            ?.dataElements()
                            ?.mapNotNull { it.uid() }

                    dataSetElementsInSection =
                        dataSetElements
                            .filter {
                                it.uid in dataElementUidsInSection.orEmpty()
                            }.sortedBy { dataElementUidsInSection?.indexOf(it.uid) }

                    dataSetElementsInSection
                        .mapNotNull { dataSetElement ->
                            dataSetElement.categoryComboUid ?: dataElementCategoryComboUid(
                                dataSetElement.uid,
                            )
                        }.distinct()
                }
            }

        val sectionData =
            d2
                .dataSetModule()
                .sections()
                .uid(sectionUid)
                .suspendGet()

        val pivotedCategoryUid = sectionData?.displayOptions()?.pivotedCategory()
        val disableGrouping = sectionData?.disableDataElementAutoGroup() == true
        val pivoted = sectionData?.displayOptions()?.pivotMode() == SectionPivotMode.PIVOT

        return if (disableGrouping) {
            DisableDataElementGrouping(
                dataSetElementsInSection.map {
                    it.copy(
                        categoryComboUid =
                            it.categoryComboUid
                                ?: dataElementCategoryComboUid(it.uid),
                    )
                },
            ).mapIndexedNotNull { index, noGroupingDataSetElements ->
                val mainCellElement = noGroupingDataSetElements.first()
                val catComboUid =
                    mainCellElement.categoryComboUid ?: dataElementCategoryComboUid(
                        mainCellElement.uid,
                    )
                val catCombo =
                    d2
                        .categoryModule()
                        .categoryCombos()
                        .withCategories()
                        .uid(catComboUid)
                        .suspendGet()!!

                if (catCombo.categories()?.isEmpty() == true) return@mapIndexedNotNull null

                val catComboHasPivotedCategory =
                    catCombo.categories()?.any { it.uid() == pivotedCategoryUid } ?: false

                val pivotedCategory =
                    if (catComboHasPivotedCategory) {
                        pivotedCategoryUid
                    } else {
                        null
                    }

                val subGroups = catCombo.categories()?.mapNotNull { it.uid() } ?: emptyList()

                val tableTitle = tableTitle(catCombo, pivotedCategoryUid)

                TableGroup(
                    uid = "${catCombo.uid()}_$index",
                    label = tableTitle ?: "",
                    subgroups = subGroups,
                    cellElements = noGroupingDataSetElements,
                    headerRows = getTableGroupHeaders(catComboUid!!, subGroups, pivotedCategory),
                    headerCombinations =
                        categoryOptionCombinations(
                            categoryCombinationUid = catCombo.uid(),
                            categoryUids = subGroups,
                            pivotedCategoryUid = pivotedCategory,
                        ),
                    pivotMode =
                        when {
                            pivoted ->
                                PivoteMode.Transpose

                            pivotedCategory != null ->
                                PivoteMode.CategoryToColumn(
                                    pivotedHeaders(pivotedCategory),
                                )

                            else -> PivoteMode.None
                        },
                )
            }
        } else {
            d2
                .categoryModule()
                .categoryCombos()
                .byUid()
                .`in`(catComboUids)
                .withCategories()
                .orderByDisplayName(RepositoryScope.OrderByDirection.ASC)
                .suspendGet()
                .mapNotNull { catCombo ->
                    if (catCombo.categories()?.isEmpty() == true) return@mapNotNull null
                    val subGroups =
                        catCombo.categories()?.mapNotNull { it.uid() } ?: return@mapNotNull null
                    val cellElements =
                        dataSetElementsInSection.filter { dataSetElement ->
                            val catComboUid =
                                dataSetElement.categoryComboUid ?: dataElementCategoryComboUid(
                                    dataSetElement.uid,
                                )
                            catComboUid == catCombo.uid()
                        }

                    val catComboHasPivotedCategory =
                        catCombo.categories()?.any { it.uid() == pivotedCategoryUid } ?: false

                    val pivotedCategory =
                        if (catComboHasPivotedCategory) {
                            pivotedCategoryUid
                        } else {
                            null
                        }

                    val tableTitle = tableTitle(catCombo, pivotedCategoryUid)

                    TableGroup(
                        uid = catCombo.uid(),
                        label = tableTitle ?: "",
                        subgroups = subGroups,
                        cellElements = cellElements,
                        headerRows =
                            getTableGroupHeaders(
                                catCombo.uid(),
                                subGroups,
                                pivotedCategory,
                            ),
                        headerCombinations =
                            categoryOptionCombinations(
                                categoryCombinationUid = catCombo.uid(),
                                categoryUids = subGroups,
                                pivotedCategoryUid = pivotedCategory,
                            ),
                        pivotMode =
                            when {
                                pivoted ->
                                    PivoteMode.Transpose

                                pivotedCategory != null ->
                                    PivoteMode.CategoryToColumn(
                                        pivotedHeaders(pivotedCategory),
                                    )

                                else -> PivoteMode.None
                            },
                    )
                }
        }
    }

    private fun tableTitle(
        categoryCombo: CategoryCombo,
        pivotedCategoryUid: String?,
    ): String? =
        categoryCombo
            .displayName()
            ?.takeIf {
                val hasMoreThanOneCategory = (categoryCombo.categories()?.size ?: 0) > 1
                val hasPivotedCategory = pivotedCategoryUid != null
                val isDefaultCatCombo = categoryCombo.isDefault == true

                hasMoreThanOneCategory and hasPivotedCategory.not() and isDefaultCatCombo.not()
            }

    override suspend fun getInitialSectionToLoad(
        openErrorLocation: Boolean,
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        catOptCombo: String,
    ): Int {
        return if (openErrorLocation) {
            val sections =
                d2
                    .dataSetModule()
                    .sections()
                    .byDataSetUid()
                    .eq(dataSetUid)
                    .withDataElements()
                    .suspendGet()
                    .associate {
                        it.uid() to it.dataElements()?.map { dataElement -> dataElement.uid() }
                    }

            val sectionWithError =
                d2
                    .dataValueModule()
                    .dataValueConflicts()
                    .byDataSet(dataSetUid)
                    .byPeriod()
                    .eq(periodId)
                    .byOrganisationUnitUid()
                    .eq(orgUnitUid)
                    .byAttributeOptionCombo()
                    .eq(catOptCombo)
                    .suspendGet()
                    .mapNotNull { dataValueConflict ->
                        dataValueConflict.dataElement()?.let { dataElementUid ->
                            sections.filter { it.value?.contains(dataElementUid) == true }.keys
                        }
                    }.flatten()

            return sectionWithError.firstOrNull()?.let {
                sections.keys.indexOf(it)
            } ?: 0
        } else {
            0
        }
    }

    private suspend fun pivotedHeaders(pivotedCategoryUid: String?) =
        pivotedCategoryUid?.let {
            d2
                .categoryModule()
                .categories()
                .withCategoryOptions()
                .uid(it)
                .suspendGet()
                ?.categoryOptions()
                ?.map { catOption ->
                    CellElement(
                        uid = catOption.uid(),
                        label = catOption.displayName() ?: catOption.uid(),
                        description = catOption.displayName(),
                        isMultiText = false,
                        categoryComboUid = null,
                    )
                }
        } ?: emptyList()

    override suspend fun getLegend(
        dataElementUid: String,
        periodId: String,
        orgUnitUid: String,
        categoryOptionComboUid: String,
        attrOptionComboUid: String,
        sourceDataSetUid: String,
    ): Pair<ColorString?, LegendLabel?>? {
        val dataElement =
            d2
                .dataElementModule()
                .dataElements()
                .uid(dataElementUid)
                .suspendGet()
        if (dataElement?.valueType()?.isNumeric != true) return null

        val legendsSet =
            d2
                .dataElementModule()
                .dataElements()
                .withLegendSets()
                .uid(dataElementUid)
                .suspendGet()
                ?.legendSets()

        if (legendsSet.isNullOrEmpty()) return null

        val value =
            d2
                .dataValueModule()
                .dataValues()
                .value(
                    period = periodId,
                    organisationUnit = orgUnitUid,
                    dataElement = dataElementUid,
                    categoryOptionCombo = categoryOptionComboUid,
                    attributeOptionCombo = attrOptionComboUid,
                    sourceDataSet = sourceDataSetUid,
                ).suspendGet()
                ?.value()
                ?.toDoubleOrNull()

        if (value == null) return null

        val valueLegend =
            d2
                .legendSetModule()
                .legends()
                .byLegendSet()
                .`in`(legendsSet.map { it.uid() })
                .byStartValue()
                .smallerThan(value)
                .byEndValue()
                .biggerOrEqualTo(value)
                .one()
                .suspendGet()

        return Pair(valueLegend?.color(), valueLegend?.displayName())
    }

    private suspend fun getTableGroupHeaders(
        catComboUid: String,
        categoryUids: List<String>,
        pivotedCategoryUid: String?,
    ): List<List<CellElement>> {
        return categoryUids.mapNotNull { categoryUid ->
            if (categoryUid == pivotedCategoryUid) return@mapNotNull null
            val categoryOptions =
                d2
                    .categoryModule()
                    .categories()
                    .withCategoryOptions()
                    .uid(categoryUid)
                    .suspendGet()
                    ?.categoryOptions() ?: emptyList()

            if (categoryOptions.isNotEmpty()) {
                categoryOptions.map { categoryOption ->
                    CellElement(
                        uid = categoryOption.uid(),
                        label = categoryOption.displayName() ?: categoryOption.uid(),
                        description = categoryOption.displayName(),
                        isMultiText = false,
                        categoryComboUid = catComboUid,
                    )
                }
            } else {
                d2
                    .categoryModule()
                    .categoryOptionCombos()
                    .byCategoryComboUid()
                    .eq(categoryUid)
                    .suspendGet()
                    .map {
                        CellElement(
                            uid = it.uid(),
                            label = it.displayName() ?: it.uid(),
                            description = it.displayName(),
                            isMultiText = false,
                            categoryComboUid = catComboUid,
                        )
                    }
            }
        }
    }

    override suspend fun values(
        periodId: String,
        orgUnitUid: String,
        dataElementUids: List<String>,
        attrOptionComboUid: String,
        pivotedCategoryUid: String?,
    ): List<Pair<Pair<String, String>, String?>> {
        val pivotedCategoryOptionUids =
            pivotedCategoryUid?.let {
                d2
                    .categoryModule()
                    .categories()
                    .withCategoryOptions()
                    .uid(pivotedCategoryUid)
                    .suspendGet()
                    ?.categoryOptions()
                    ?.map { it.uid() }
            } ?: emptyList()

        return d2
            .dataValueModule()
            .dataValues()
            .byDeleted()
            .isFalse
            .byPeriod()
            .eq(periodId)
            .byOrganisationUnitUid()
            .eq(orgUnitUid)
            .byAttributeOptionComboUid()
            .eq(attrOptionComboUid)
            .byDataElementUid()
            .`in`(dataElementUids)
            .suspendGet()
            .map {
                val key =
                    if (pivotedCategoryUid.isNullOrEmpty()) {
                        Pair(it.dataElement()!!, it.categoryOptionCombo()!!)
                    } else {
                        val catOptionsInCategoryCombo =
                            d2
                                .categoryModule()
                                .categoryOptionCombos()
                                .withCategoryOptions()
                                .uid(it.categoryOptionCombo())
                                .suspendGet()
                                ?.categoryOptions()
                                ?.map { categoryOption -> categoryOption.uid() }
                                ?: emptyList()
                        val pivotedCategoryOptionUid =
                            pivotedCategoryOptionUids.find { uid -> uid in catOptionsInCategoryCombo }
                        val headerCategoryOptionsUids =
                            catOptionsInCategoryCombo.filter { uid -> uid != pivotedCategoryOptionUid }
                        Pair(
                            "${it.dataElement()!!}_$pivotedCategoryOptionUid",
                            headerCategoryOptionsUids.joinToString("_"),
                        )
                    }
                key to it.value()
            }
    }

    override suspend fun value(
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
        dataElementUid: String,
        categoryOptionComboUid: String,
        sourceDataSetUid: String,
    ) = d2
        .dataValueModule()
        .dataValues()
        .byDeleted()
        .isFalse
        .value(
            periodId,
            orgUnitUid,
            dataElementUid,
            categoryOptionComboUid,
            attrOptionComboUid,
            sourceDataSetUid,
        ).suspendGet()
        ?.value()

    override suspend fun updateValue(
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
        dataElementUid: String,
        categoryOptionComboUid: String,
        value: String?,
        sourceDataSetUid: String,
    ): Result<Unit> {
        val valueRepository =
            d2
                .dataValueModule()
                .dataValues()
                .value(
                    period = periodId,
                    organisationUnit = orgUnitUid,
                    dataElement = dataElementUid,
                    categoryOptionCombo = categoryOptionComboUid,
                    attributeOptionCombo = attrOptionComboUid,
                    sourceDataSet = sourceDataSetUid,
                )

        val dataElement =
            d2
                .dataElementModule()
                .dataElements()
                .uid(dataElementUid)
                .suspendGet()

        val validator = dataElement?.valueType()?.validator
        val fieldMask = dataElement?.fieldMask()

        return try {
            if (value.isNullOrEmpty()) {
                valueRepository.suspendDeleteIfExist()
            } else {
                val validValue = validator?.validate(value)?.getOrThrow()
                fieldMask?.let { mask ->
                    val fieldMaskValidation = FieldMaskValidator(mask).validate(value)
                    if (fieldMaskValidation is org.hisp.dhis.android.core.arch.helpers.Result.Failure) {
                        return Result.failure(fieldMaskValidation.failure)
                    }
                }
                valueRepository.suspendSet(validValue)
            }
            Result.success(Unit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun dataElementInfo(
        dataSetUid: String,
        dataElementUid: String,
        categoryOptionComboUid: String,
    ): DataElementInfo {
        val dataElement =
            d2
                .dataElementModule()
                .dataElements()
                .uid(dataElementUid)
                .suspendGet()
        val categoryOptionCombo =
            d2
                .categoryModule()
                .categoryOptionCombos()
                .withCategoryOptions()
                .uid(categoryOptionComboUid)
                .suspendGet()
        val isMandatory =
            d2
                .dataSetModule()
                .dataSets()
                .withCompulsoryDataElementOperands()
                .uid(dataSetUid)
                .suspendGet()
                ?.compulsoryDataElementOperands()
                ?.any {
                    it.dataElement()?.uid() == dataElementUid &&
                        it.categoryOptionCombo()?.uid() == categoryOptionComboUid
                } ?: false
        val dataElementValueType = dataElement?.valueType()?.toInputType()
        val inputType =
            requireNotNull(dataElementValueType).takeIf {
                (it !is InputType.MultiText) && dataElement.optionSet()?.uid() == null
            }
                ?: if (dataElementValueType is InputType.MultiText) InputType.MultiText else InputType.OptionSet

        return DataElementInfo(
            label = getDataElementInfoLabel(dataElement, categoryOptionCombo),
            inputType = inputType,
            description = dataElement.displayDescription(),
            isRequired = isMandatory,
        )
    }

    override suspend fun getCoordinatesFrom(coordinatesValue: String): Pair<Double, Double> {
        val geometry =
            Geometry
                .builder()
                .coordinates(coordinatesValue)
                .type(FeatureType.POINT)
                .build()
        return GeometryHelper.getPoint(geometry).let {
            Pair(it[1], it[0])
        }
    }

    override suspend fun categoryOptionComboFromCategoryOptions(
        dataSetUid: String,
        dataElementUid: String,
        categoryOptions: List<String>,
    ): String {
        val dataSetElement =
            d2
                .dataSetModule()
                .dataSets()
                .withDataSetElements()
                .uid(dataSetUid)
                .suspendGet()
                ?.dataSetElements()
                ?.find { it.dataElement().uid() == dataElementUid }
        val categoryComboUid =
            dataSetElement?.categoryCombo()?.uid() ?: d2
                .dataElement(dataElementUid)
                ?.categoryCombo()
                ?.uid()
        val categoryOptionCombos =
            d2
                .categoryModule()
                .categoryOptionCombos()
                .byCategoryComboUid()
                .eq(categoryComboUid)
                .byCategoryOptions(categoryOptions)
                .suspendGet()

        check(categoryOptionCombos.isNotEmpty()) { "No category option combo found" }
        check(categoryOptionCombos.size <= 1) { "More than one category option combo found" }

        return categoryOptionCombos.first().uid()
    }

    private suspend fun dataElementCategoryComboUid(dataElementUid: String?) =
        dataElementUid?.let {
            d2
                .dataElementModule()
                .dataElements()
                .uid(dataElementUid)
                .suspendGet()
                ?.categoryCombo()
                ?.uid()
        }

    override suspend fun getDataSetIndicator(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attributeOptionComboUid: String,
        sectionUid: String,
    ) = d2
        .indicatorModule()
        .indicators()
        .byDataSetUid(dataSetUid)
        .bySectionUid(sectionUid)
        .suspendGet()
        .associate { indicator ->
            (indicator.displayName() ?: indicator.uid()) to
                d2
                    .indicatorModule()
                    .dataSetIndicatorEngine()
                    .blockingEvaluate(
                        indicator.uid(),
                        dataSetUid,
                        periodId,
                        orgUnitUid,
                        attributeOptionComboUid,
                    ).toString()
        }.toSortedMap(compareBy { it })
        .takeIf { it.isNotEmpty() }

    override suspend fun checkIfHasMissingMandatoryFields(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attributeOptionComboUid: String,
    ): Boolean =
        d2
            .dataSetModule()
            .dataSetInstanceService()
            .suspendGetMissingMandatoryDataElementOperands(
                dataSetUid = dataSetUid,
                periodId = periodId,
                organisationUnitUid = orgUnitUid,
                attributeOptionComboUid = attributeOptionComboUid,
            ).isNotEmpty()

    override suspend fun checkIfHasMissingMandatoryFieldsCombination(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attributeOptionComboUid: String,
    ): Boolean =
        d2
            .dataSetModule()
            .dataSetInstanceService()
            .suspendGetMissingMandatoryFieldsCombination(
                dataSetUid = dataSetUid,
                periodId = periodId,
                organisationUnitUid = orgUnitUid,
                attributeOptionComboUid = attributeOptionComboUid,
            ).isNotEmpty()

    override suspend fun completeDataset(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attributeOptionComboUid: String,
    ): Result<Unit> =
        try {
            d2
                .dataSetModule()
                .dataSetCompleteRegistrations()
                .value(periodId, orgUnitUid, dataSetUid, attributeOptionComboUid)
                .suspendSet()
            Result.success(Unit)
        } catch (error: D2Error) {
            Result.failure(error)
        }

    override suspend fun reopenDataSet(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attributeOptionComboUid: String,
    ) {
        d2
            .dataSetModule()
            .dataSetCompleteRegistrations()
            .value(periodId, orgUnitUid, dataSetUid, attributeOptionComboUid)
            .suspendDeleteIfExist()
    }

    override suspend fun runValidationRules(
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
    ): ValidationRulesResult {
        val result =
            d2
                .validationModule()
                .validationEngine()
                .suspendValidate(
                    dataSetUid,
                    periodId,
                    orgUnitUid,
                    attrOptionComboUid,
                )

        return ValidationRulesResult(
            ValidationResultStatus.valueOf(result.status().name),
            mapViolations(
                violations = result.violations(),
                dataSetUid = dataSetUid,
                periodId = periodId,
                orgUnitUid = orgUnitUid,
                attrOptionComboUid = attrOptionComboUid,
            ),
        )
    }

    override suspend fun uploadFile(
        path: String,
        dataElementUid: String,
        dataSetUid: String,
        isImage: Boolean,
    ): Result<String?> {
        val fileContext =
            if (isImage) {
                ResourceContext.ImageContext.DatasetImageContext(
                    datasetUid = dataSetUid,
                    resourceUid = dataElementUid,
                )
            } else {
                ResourceContext.FileContext
            }
        return try {
            val fileResourceUid =
                d2.fileResourceModule().fileResources().suspendProcessAndAdd(
                    path.toPath(),
                    fileContext,
                )
            deleteStagedFile(path)
            Result.success(fileResourceUid)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFilePath(fileUid: String): String =
        d2
            .fileResourceModule()
            .fileResources()
            .uid(fileUid)
            .suspendGet()
            ?.path() ?: FILE_NOT_FOUND

    private suspend fun mapViolations(
        violations: List<ValidationResultViolation>,
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
    ): List<Violation> =
        violations.map {
            Violation(
                it.validationRule().description(),
                it.validationRule().instruction(),
                mapDataElements(
                    dataElementUids = it.dataElementUids(),
                    dataSetUid = dataSetUid,
                    periodId = periodId,
                    orgUnitUid = orgUnitUid,
                    attrOptionComboUid = attrOptionComboUid,
                ),
            )
        }

    private suspend fun mapDataElements(
        dataElementUids: Set<DataElementOperand>,
        dataSetUid: String,
        periodId: String,
        orgUnitUid: String,
        attrOptionComboUid: String,
    ): List<DataToReview> {
        val dataToReview = arrayListOf<DataToReview>()
        dataElementUids
            .mapNotNull { deOperand ->
                d2
                    .dataElementModule()
                    .dataElements()
                    .uid(deOperand.dataElement()?.uid())
                    .suspendGet()
                    ?.let {
                        Pair(deOperand, it)
                    }
            }.forEach { (deOperand, de) ->
                val catOptCombos =
                    if (deOperand.categoryOptionCombo() != null) {
                        d2
                            .categoryModule()
                            .categoryOptionCombos()
                            .byUid()
                            .like(deOperand.categoryOptionCombo()?.uid())
                            .suspendGet()
                    } else {
                        d2
                            .categoryModule()
                            .categoryOptionCombos()
                            .byCategoryComboUid()
                            .like(de.categoryCombo().uid())
                            .suspendGet()
                    }
                catOptCombos.forEach { catOptCombo ->
                    val value =
                        if (d2
                                .dataValueModule()
                                .dataValues()
                                .value(
                                    period = periodId,
                                    organisationUnit = orgUnitUid,
                                    dataElement = de.uid(),
                                    categoryOptionCombo = catOptCombo.uid(),
                                    attributeOptionCombo = attrOptionComboUid,
                                    sourceDataSet = dataSetUid,
                                ).suspendExists() &&
                            d2
                                .dataValueModule()
                                .dataValues()
                                .value(
                                    period = periodId,
                                    organisationUnit = orgUnitUid,
                                    dataElement = de.uid(),
                                    categoryOptionCombo = catOptCombo.uid(),
                                    attributeOptionCombo = attrOptionComboUid,
                                    sourceDataSet = dataSetUid,
                                ).suspendGet()
                                ?.deleted() != true
                        ) {
                            d2
                                .dataValueModule()
                                .dataValues()
                                .value(
                                    period = periodId,
                                    organisationUnit = orgUnitUid,
                                    dataElement = de.uid(),
                                    categoryOptionCombo = catOptCombo.uid(),
                                    attributeOptionCombo = attrOptionComboUid,
                                    sourceDataSet = dataSetUid,
                                ).suspendGet()
                                ?.value() ?: "-"
                        } else {
                            "-"
                        }
                    val isFromDefaultCatCombo =
                        d2
                            .categoryModule()
                            .categoryCombos()
                            .uid(catOptCombo.categoryCombo()?.uid())
                            .suspendGet()
                            ?.isDefault == true
                    dataToReview.add(
                        DataToReview(
                            de.uid(),
                            de.displayFormName(),
                            catOptCombo.uid(),
                            catOptCombo.displayName(),
                            value,
                            isFromDefaultCatCombo,
                        ),
                    )
                }
            }
        return dataToReview
    }

    private suspend fun getDataElementInfoLabel(
        dataElement: DataElement,
        coc: CategoryOptionCombo?,
    ): String {
        val isDefaultCategoryCombo =
            d2
                .categoryModule()
                .categoryCombos()
                .uid(coc?.categoryCombo()?.uid())
                .suspendGet()
                ?.isDefault == true

        val categoryOptionNames =
            coc?.categoryOptions()?.mapNotNull {
                it.displayName() ?: d2
                    .categoryModule()
                    .categories()
                    .uid(it.uid())
                    .suspendGet()
                    ?.displayName()
            } ?: emptyList()

        val dataElementLabel = dataElement.run { displayFormName() ?: displayName() ?: uid() }

        return if (isDefaultCategoryCombo) {
            dataElementLabel
        } else {
            (listOf(dataElementLabel) + categoryOptionNames).joinToString(" / ")
        }
    }

    private fun mapValidationRulesConfigurationToDomainModel(
        configuration: DataSetValidationRulesConfiguration,
    ): ValidationRulesConfiguration =
        when (configuration) {
            DataSetValidationRulesConfiguration.MANDATORY -> ValidationRulesConfiguration.MANDATORY
            DataSetValidationRulesConfiguration.OPTIONAL -> ValidationRulesConfiguration.OPTIONAL
            DataSetValidationRulesConfiguration.NONE -> ValidationRulesConfiguration.NONE
        }
}
