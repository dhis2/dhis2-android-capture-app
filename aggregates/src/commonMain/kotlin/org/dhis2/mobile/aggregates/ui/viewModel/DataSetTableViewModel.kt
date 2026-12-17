package org.dhis2.mobile.aggregates.ui.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dhis2.mobile.aggregates.domain.CheckCompletionStatus
import org.dhis2.mobile.aggregates.domain.CheckValidationRulesConfiguration
import org.dhis2.mobile.aggregates.domain.CompleteDataSet
import org.dhis2.mobile.aggregates.domain.ComputeResizeAction
import org.dhis2.mobile.aggregates.domain.FieldRefusedException
import org.dhis2.mobile.aggregates.domain.GetDataSetInstanceData
import org.dhis2.mobile.aggregates.domain.GetDataSetSectionData
import org.dhis2.mobile.aggregates.domain.GetDataSetSectionIndicators
import org.dhis2.mobile.aggregates.domain.GetDataValueData
import org.dhis2.mobile.aggregates.domain.GetDataValueInput
import org.dhis2.mobile.aggregates.domain.ReopenDataSet
import org.dhis2.mobile.aggregates.domain.RunValidationRules
import org.dhis2.mobile.aggregates.domain.SetDataValue
import org.dhis2.mobile.aggregates.domain.UploadFile
import org.dhis2.mobile.aggregates.model.DataSetCompletionStatus.COMPLETED
import org.dhis2.mobile.aggregates.model.DataSetCompletionStatus.NOT_COMPLETED_EDITABLE
import org.dhis2.mobile.aggregates.model.DataSetCompletionStatus.NOT_COMPLETED_NOT_EDITABLE
import org.dhis2.mobile.aggregates.model.DataSetCustomTitle
import org.dhis2.mobile.aggregates.model.DataSetMandatoryFieldsStatus.ERROR
import org.dhis2.mobile.aggregates.model.DataSetMandatoryFieldsStatus.MISSING_MANDATORY_FIELDS
import org.dhis2.mobile.aggregates.model.DataSetMandatoryFieldsStatus.MISSING_MANDATORY_FIELDS_COMBINATION
import org.dhis2.mobile.aggregates.model.DataSetMandatoryFieldsStatus.SUCCESS
import org.dhis2.mobile.aggregates.model.ValidationResultStatus
import org.dhis2.mobile.aggregates.model.ValidationRulesConfiguration.MANDATORY
import org.dhis2.mobile.aggregates.model.ValidationRulesConfiguration.NONE
import org.dhis2.mobile.aggregates.model.ValidationRulesConfiguration.OPTIONAL
import org.dhis2.mobile.aggregates.model.Violation
import org.dhis2.mobile.aggregates.model.mapper.toTableModel
import org.dhis2.mobile.aggregates.model.mapper.updateValue
import org.dhis2.mobile.aggregates.model.mapper.withTotalsRow
import org.dhis2.mobile.aggregates.ui.body.DataSetInstanceBody
import org.dhis2.mobile.aggregates.ui.constants.NO_SECTION_UID
import org.dhis2.mobile.aggregates.ui.dispatcher.Dispatcher
import org.dhis2.mobile.aggregates.ui.inputs.CellIdGenerator
import org.dhis2.mobile.aggregates.ui.inputs.ResizeAction
import org.dhis2.mobile.aggregates.ui.inputs.TableId
import org.dhis2.mobile.aggregates.ui.inputs.TableIdType
import org.dhis2.mobile.aggregates.ui.provider.DataSetModalDialogProvider
import org.dhis2.mobile.aggregates.ui.provider.IdsProvider.getCategoryOptionCombo
import org.dhis2.mobile.aggregates.ui.provider.IdsProvider.getDataElementUid
import org.dhis2.mobile.aggregates.ui.provider.ResourceManager
import org.dhis2.mobile.aggregates.ui.snackbar.SnackbarController
import org.dhis2.mobile.aggregates.ui.snackbar.SnackbarEvent
import org.dhis2.mobile.aggregates.ui.states.CellSelectionState
import org.dhis2.mobile.aggregates.ui.states.DataSetBodyState
import org.dhis2.mobile.aggregates.ui.states.DataSetScreenState
import org.dhis2.mobile.aggregates.ui.states.DataSetSectionTable
import org.dhis2.mobile.aggregates.ui.states.OverwrittenDimension
import org.dhis2.mobile.aggregates.ui.states.ValidationBarUiState
import org.dhis2.mobile.aggregates.ui.states.mapper.InputDataUiStateMapper
import org.dhis2.mobile.commons.coroutine.CoroutineTracker
import org.dhis2.mobile.commons.extensions.launchUseCase
import org.dhis2.mobile.commons.input.CallbackStatus
import org.dhis2.mobile.commons.input.InputType
import org.dhis2.mobile.commons.input.UiAction
import org.dhis2.mobile.commons.input.UiActionHandler
import org.dhis2.mobile.commons.providers.FieldErrorMessageProvider
import org.hisp.dhis.mobile.ui.designsystem.component.UploadFileState
import org.hisp.dhis.mobile.ui.designsystem.component.table.model.TableCell
import org.hisp.dhis.mobile.ui.designsystem.component.table.model.TableModel
import org.hisp.dhis.mobile.ui.designsystem.component.table.ui.TableSelection

internal class DataSetTableViewModel(
    private val onClose: () -> Unit,
    private val getDataSetInstanceData: GetDataSetInstanceData,
    private val getDataSetSectionData: GetDataSetSectionData,
    private val getDataValueData: GetDataValueData,
    private val getDataSetSectionIndicators: GetDataSetSectionIndicators,
    private val getDataValueInput: GetDataValueInput,
    private val setDataValue: SetDataValue,
    private val uploadFile: UploadFile,
    private val computeResizeAction: ComputeResizeAction,
    private val resourceManager: ResourceManager,
    private val checkValidationRulesConfiguration: CheckValidationRulesConfiguration,
    private val checkCompletionStatus: CheckCompletionStatus,
    private val dispatcher: Dispatcher,
    private val datasetModalDialogProvider: DataSetModalDialogProvider,
    private val completeDataSet: CompleteDataSet,
    private val reopenDataSet: ReopenDataSet,
    private val runValidationRules: RunValidationRules,
    private val uiActionHandler: UiActionHandler,
    private val inputDataUiStateMapper: InputDataUiStateMapper,
    private val fieldErrorMessageProvider: FieldErrorMessageProvider,
    /** Asks the DataSetInstanceBodyProvider seam, if one is bound. Null keeps the native tables. */
    private val resolveBody: suspend () -> DataSetInstanceBody? = { null },
) : ViewModel() {
    private var sectionChangeJob: Job? = null

    /** Resolved once per screen: a reload (sync) re-reads values, it doesn't switch forms. */
    private var body: DataSetBodyState? = null

    /** The replaced body's fields the host's input fills, in the body's order, as cell ids. */
    private var bodyFieldOrder: List<String> = emptyList()

    private val _dataSetScreenState =
        MutableStateFlow<DataSetScreenState>(DataSetScreenState.Loading)
    val dataSetScreenState =
        _dataSetScreenState
            .onStart { loadDataSet() }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                DataSetScreenState.Loading,
            )

    fun loadDataSet() {
        launchUseCase(dispatcher.io()) {
            val dataSetInstanceData = getDataSetInstanceData(this)
            val bodyState = nextBodyState()
            val initialSection = dataSetInstanceData.initialSectionToLoad

            val dataSetSectionTitle =
                if (!dataSetInstanceData.dataSetDetails.customTitle.isConfiguredTitle && dataSetInstanceData.dataSetSections.isNotEmpty()) {
                    dataSetInstanceData.dataSetSections[initialSection].title
                } else {
                    dataSetInstanceData.dataSetDetails.customTitle.header
                }
            val sectionToLoad =
                if (initialSection != 0) {
                    dataSetInstanceData.dataSetSections[initialSection].uid
                } else {
                    dataSetInstanceData.dataSetSections.firstOrNull()?.uid ?: NO_SECTION_UID
                }
            val initialDimensions = overwrittenWidths(sectionToLoad)
            withContext(dispatcher.main()) {
                _dataSetScreenState.value =
                    DataSetScreenState
                        .Loaded(
                            dataSetDetails =
                                dataSetInstanceData.dataSetDetails.copy(
                                    customTitle =
                                        dataSetInstanceData.dataSetDetails.customTitle.copy(
                                            header = dataSetSectionTitle,
                                        ),
                                ),
                            dataSetSections = dataSetInstanceData.dataSetSections,
                            renderingConfig = dataSetInstanceData.dataSetRenderingConfig,
                            dataSetSectionTable =
                                DataSetSectionTable(
                                    sectionToLoad,
                                    emptyList(),
                                    overridingDimensions = initialDimensions,
                                    loading = true,
                                ),
                            initialSection = dataSetInstanceData.initialSectionToLoad,
                            selectedCellInfo = CellSelectionState.Default(TableSelection.Unselected()),
                            body = bodyState,
                        ).let { loaded ->
                            if (bodyState is DataSetBodyState.Native) {
                                loaded
                            } else {
                                loaded.copy(dataSetSectionTable = loaded.dataSetSectionTable.copy(loading = false))
                            }
                        }
            }

            // Nothing renders the tables, so they are not built.
            if (bodyState !is DataSetBodyState.Native) return@launchUseCase

            val tableModels = sectionData(sectionToLoad)

            withContext(dispatcher.main()) {
                _dataSetScreenState.update {
                    (it as? DataSetScreenState.Loaded)?.copy(
                        dataSetDetails =
                            dataSetInstanceData.dataSetDetails.copy(
                                customTitle =
                                    dataSetInstanceData.dataSetDetails.customTitle.copy(
                                        header = dataSetSectionTitle,
                                    ),
                            ),
                        dataSetSectionTable =
                            DataSetSectionTable(
                                sectionToLoad,
                                tableModels,
                                overridingDimensions = it.dataSetSectionTable.overridingDimensions,
                                loading = false,
                            ),
                    ) ?: it
                }
            }
        }
    }

    private suspend fun nextBodyState(): DataSetBodyState {
        val current = body
        val next =
            when (current) {
                null -> resolveBody()?.let { DataSetBodyState.Replaced(it, reloadKey = 0) } ?: DataSetBodyState.Native
                is DataSetBodyState.Replaced -> current.copy(reloadKey = current.reloadKey + 1)
                else -> current
            }
        body = next
        return next
    }

    /**
     * The replaced body could not render: switch to the native tables for the rest of this
     * screen and tell the user. Saved values are shared, so they are kept; the failure is
     * reported by the body. Opening the data set again tries the replaced body again.
     */
    fun onBodyFailed() {
        body = DataSetBodyState.Native
        loadDataSet()
        launchUseCase { showSnackbar(resourceManager.provideBodyFailedMessage()) }
    }

    /**
     * A replaced body saves through the same use case as a table cell, which refuses a field a
     * table cell would not let the user edit. Returns null when saved, otherwise the message a
     * table cell would show. The message is also shown in a snackbar: a replaced body (a custom
     * form in a WebView) has no reliable way to show it next to the field.
     */
    suspend fun saveBodyValue(
        dataElementUid: String,
        categoryOptionComboUid: String,
        value: String?,
    ): String? {
        val save = suspend { setDataValue(dataElementUid, categoryOptionComboUid, value) }
        val result = withContext(dispatcher.io()) { save() } // conventions:allow the repository does not switch to io, as for table saves
        return result.fold(
            onSuccess = { null },
            onFailure = { error ->
                val message =
                    if (error is FieldRefusedException) {
                        resourceManager.actionCantBePerformed()
                    } else {
                        fieldErrorMessageProvider.getFriendlyErrorMessage(error)
                    }
                message.also(::showSnackbar)
            },
        )
    }

    /**
     * A replaced body asks for the host's input for one of its fields: the same input a table cell
     * opens. [fieldOrder] is every field the host's input fills, in the body's order: its "next"
     * action opens the following one, and the last one gets the "done" action.
     */
    fun openBodyInput(
        dataElementUid: String,
        categoryOptionComboUid: String,
        fieldOrder: List<Pair<String, String>>,
    ) {
        bodyFieldOrder = fieldOrder.map { (dataElement, categoryOptionCombo) -> bodyCellId(dataElement, categoryOptionCombo) }
        launchUseCase {
            updateSelectedCell(bodyCellId(dataElementUid, categoryOptionComboUid))
        }
    }

    private fun bodyCellId(
        dataElementUid: String,
        categoryOptionComboUid: String,
    ) = CellIdGenerator.generateId(
        rowIds = listOf(TableId(dataElementUid, TableIdType.DataElement)),
        columnIds = listOf(TableId(categoryOptionComboUid, TableIdType.CategoryOptionCombo)),
    )

    /**
     * A replaced body's field is saved as a field outside a table: its ids come from the body,
     * not from a table the host built, so the use case checks it as it does for [saveBodyValue].
     */
    private suspend fun saveCellValue(
        cellId: String,
        value: String?,
    ): Result<Unit> {
        val (rowIds, columnIds) = CellIdGenerator.getIdInfo(cellId)
        return if (body is DataSetBodyState.Replaced) {
            setDataValue(rowIds.first().id, columnIds.first().id, value)
        } else {
            setDataValue(rowIds = rowIds, columnIds = columnIds, value = value)
        }
    }

    /** The field after [cellId] in the replaced body's order; null for the last one. */
    private fun nextBodyCell(cellId: String): String? =
        bodyFieldOrder.indexOf(cellId).takeIf { it >= 0 }?.let { bodyFieldOrder.getOrNull(it + 1) }

    /** A value was saved through the host's input: a replaced body re-reads its values. */
    private fun onValueSavedFromInput() {
        val replaced = body as? DataSetBodyState.Replaced ?: return
        val next = replaced.copy(valuesKey = replaced.valuesKey + 1)
        body = next
        _dataSetScreenState.update {
            (it as? DataSetScreenState.Loaded)?.copy(body = next) ?: it
        }
    }

    fun onSectionSelected(sectionUid: String) {
        if (body !is DataSetBodyState.Native) return
        if (_dataSetScreenState.value.currentSection() == sectionUid) return
        sectionChangeJob?.takeIf { it.isActive }?.cancel()
        sectionChangeJob =
            launchUseCase(dispatcher.io()) {
                val selectedSectionIndex =
                    (dataSetScreenState.value as? DataSetScreenState.Loaded)
                        ?.dataSetSections
                        ?.indexOfFirst { it.uid == sectionUid }

                val initialDimensions = overwrittenWidths(sectionUid)
                withContext(dispatcher.main()) {
                    _dataSetScreenState.update {
                        if (it is DataSetScreenState.Loaded) {
                            val dataSetSectionTitle =
                                if (it.dataSetDetails.customTitle.isConfiguredTitle) {
                                    it.dataSetDetails.customTitle.header
                                } else {
                                    it.dataSetSections.firstOrNull { section -> section.uid == sectionUid }?.title
                                }
                            it.copy(
                                dataSetDetails =
                                    it.dataSetDetails.copy(
                                        customTitle =
                                            DataSetCustomTitle(
                                                header = dataSetSectionTitle,
                                                subHeader = it.dataSetDetails.customTitle.subHeader,
                                                textAlignment = it.dataSetDetails.customTitle.textAlignment,
                                                isConfiguredTitle = it.dataSetDetails.customTitle.isConfiguredTitle,
                                            ),
                                    ),
                                dataSetSectionTable =
                                    it.dataSetSectionTable.copy(
                                        id = sectionUid,
                                        tableModels = emptyList(),
                                        overridingDimensions = initialDimensions,
                                        loading = true,
                                    ),
                                selectedCellInfo = CellSelectionState.Default(TableSelection.Unselected()),
                                initialSection = selectedSectionIndex ?: 0,
                            )
                        } else {
                            it
                        }
                    }
                }

                val tableModels = sectionData(sectionUid)
                withContext(dispatcher.main()) {
                    _dataSetScreenState.update {
                        if (it is DataSetScreenState.Loaded) {
                            it.copy(
                                dataSetSectionTable =
                                    it.dataSetSectionTable.copy(
                                        id = sectionUid,
                                        tableModels = tableModels,
                                        // Preserve any resize the user applied while loading
                                        overridingDimensions = it.dataSetSectionTable.overridingDimensions,
                                        loading = false,
                                    ),
                                initialSection = selectedSectionIndex ?: 0,
                            )
                        } else {
                            it
                        }
                    }
                }
            }
    }

    private suspend fun overwrittenWidths(sectionUid: String) =
        OverwrittenDimension(
            overwrittenTableWidth =
                computeResizeAction(
                    ResizeAction.GetTableSavedWidth(sectionUid),
                )?.tableWidth() ?: emptyMap(),
            overwrittenRowHeaderWidth =
                computeResizeAction(
                    ResizeAction.GetRowHeaderSavedWidth(sectionUid),
                )?.rowHeaderWidths() ?: emptyMap(),
            overwrittenColumnWidth =
                computeResizeAction(
                    ResizeAction.GetColumSavedWidth(sectionUid),
                )?.columnWidths() ?: emptyMap(),
        )

    private suspend fun sectionData(sectionUid: String): List<TableModel> =
        withContext(dispatcher.io()) {
            val sectionData = getDataSetSectionData(sectionUid)

            val dataMaps =
                sectionData.tableGroups
                    .map { tableGroup ->
                        async {
                            tableGroup to
                                getDataValueData(
                                    dataElementUids = tableGroup.cellElements.map { it.uid },
                                    pivotedCategoryUid = sectionData.pivotedHeaderId(),
                                )
                        }
                    }.awaitAll()

            var absoluteRowIndex = 0
            val tables =
                dataMaps.map { (tableGroup, dataValueDataMap) ->
                    val tableModel =
                        tableGroup
                            .toTableModel(
                                resourceManager = resourceManager,
                                sectionData = sectionData,
                                dataValueDataMap = dataValueDataMap,
                                absoluteRowIndex = absoluteRowIndex,
                            ).also { absoluteRowIndex += it.tableRows.size }

                    if (sectionData.showColumnTotals()) {
                        tableModel
                            .withTotalsRow(resourceManager, absoluteRowIndex)
                            .also { absoluteRowIndex += 1 }
                    } else {
                        tableModel
                    }
                }

            val indicators =
                getDataSetSectionIndicators(sectionUid)
                    ?.toTableModel(resourceManager, absoluteRowIndex)
                    ?.also { absoluteRowIndex + it.tableRows.size }
                    ?.let { listOf(it) }
                    ?: emptyList()

            tables + indicators
        }

    suspend fun updateSelectedCell(
        cellId: String?,
        fetchOptions: Boolean = false,
        newValue: String? = null,
        validationError: String? = null,
        showInputDialog: Boolean = true,
    ) {
        CoroutineTracker.increment()
        val inputData =
            if (cellId != null) {
                val (rowIds, columnIds) = CellIdGenerator.getIdInfo(cellId)
                val dataElementUid = getDataElementUid(rowIds, columnIds)
                val categoryOptionComboUidData =
                    getCategoryOptionCombo(
                        rowIds,
                        columnIds,
                    )

                withContext(dispatcher.io()) {
                    val cellInfo =
                        getDataValueInput(
                            dataElementUid,
                            categoryOptionComboUidData,
                            fetchOptions,
                        )
                    inputDataUiStateMapper.map(
                        cellId = cellId,
                        cellInfo = cellInfo,
                        validationError = validationError,
                        valueWithError = newValue,
                        currentCell =
                            findCell(cellId)?.let { (tableId, cell) ->
                                TableSelection.CellSelection(
                                    tableId = tableId,
                                    rowIndex = requireNotNull(cell.row),
                                    columnIndex = cell.column,
                                    globalIndex = 0,
                                )
                            },
                        isLastCell = isLastCell(cellId),
                    )
                }
            } else {
                CellSelectionState.Default(TableSelection.Unselected())
            }

        _dataSetScreenState.update {
            (it as? DataSetScreenState.Loaded)?.copy(
                dataSetSectionTable =
                    if (inputData !is CellSelectionState.Default) {
                        require(inputData is CellSelectionState.InputDataUiState)
                        it.dataSetSectionTable.copy(
                            tableModels =
                                it.dataSetSectionTable.tableModels.map { table ->
                                    table.updateValue(
                                        cellId = cellId,
                                        updatedValue = inputData.displayValue,
                                        legendData = inputData.legendData,
                                        error = validationError,
                                        resourceManager = resourceManager,
                                    )
                                },
                        )
                    } else {
                        it.dataSetSectionTable
                    },
                selectedCellInfo =
                    if (showInputDialog) {
                        inputData
                    } else {
                        CellSelectionState.Default(
                            TableSelection.Unselected(),
                        )
                    },
            ) ?: it
        }
        CoroutineTracker.decrement()
    }

    fun onUiAction(uiAction: UiAction) {
        viewModelScope.launch {
            when (uiAction) {
                is UiAction.OnFocusChanged -> {
                }

                is UiAction.OnNextClick -> {
                    if (body is DataSetBodyState.Replaced) {
                        nextBodyCell(uiAction.id)?.let { updateSelectedCell(it) }
                        return@launch
                    }
                    findCell(
                        cellId = uiAction.id,
                        findNextEditable = true,
                    )?.let { (_, nextCell) ->
                        updateSelectedCell(nextCell.id)
                    }
                }

                is UiAction.OnDoneClick -> {
                    _dataSetScreenState.update {
                        (it as? DataSetScreenState.Loaded)?.copy(
                            selectedCellInfo = CellSelectionState.Default(TableSelection.Unselected()),
                        ) ?: it
                    }
                    updateSelectedCell(null)
                }

                is UiAction.OnValueChanged -> {
                    CoroutineTracker.increment()

                    val result =
                        withContext(dispatcher.io()) {
                            saveCellValue(uiAction.id, uiAction.newValue)
                        }
                    result.fold(
                        onSuccess = {
                            onValueSavedFromInput()
                            val selectedCellInfo =
                                (_dataSetScreenState.value as? DataSetScreenState.Loaded)
                                    ?.selectedCellInfo

                            val fetchOptions =
                                when {
                                    selectedCellInfo is CellSelectionState.InputDataUiState &&
                                        selectedCellInfo.inputType is InputType.MultiText ->
                                        !selectedCellInfo.multiTextExtras().optionsFetched

                                    else ->
                                        false
                                }

                            updateSelectedCell(
                                uiAction.id,
                                fetchOptions,
                                showInputDialog = uiAction.showInputDialog,
                            )
                        },
                        onFailure = {
                            updateSelectedCell(
                                cellId = uiAction.id,
                                newValue = uiAction.newValue,
                                validationError =
                                    fieldErrorMessageProvider.getFriendlyErrorMessage(
                                        it,
                                    ),
                                showInputDialog = uiAction.showInputDialog,
                            )
                        },
                    )
                    CoroutineTracker.decrement()
                }

                is UiAction.OnCall -> {
                    val actionCanNotBePerformedMsg = resourceManager.actionCantBePerformed()
                    uiActionHandler.onCall(uiAction.phoneNumber) {
                        showSnackbar(actionCanNotBePerformedMsg)
                    }
                }

                is UiAction.OnCaptureCoordinates -> {
                    val dataElementUid =
                        withContext(dispatcher.io()) {
                            val (rowIds, columnIds) = CellIdGenerator.getIdInfo(uiAction.id)
                            getDataElementUid(rowIds, columnIds)
                        }

                    uiActionHandler.onCaptureCoordinates(
                        fieldUid = dataElementUid,
                        locationType = uiAction.locationType,
                        initialData = uiAction.initialData,
                    ) { result ->
                        onUiAction(UiAction.OnValueChanged(uiAction.id, result))
                    }
                }

                is UiAction.OnAddImage -> {
                    val dataElementUid =
                        withContext(dispatcher.io()) {
                            val (rowIds, columnIds) = CellIdGenerator.getIdInfo(uiAction.id)
                            getDataElementUid(rowIds, columnIds)
                        }
                    uiActionHandler.onAddImage(uiAction.id) { result ->
                        result?.let {
                            uploadFile(uiAction.id, result, dataElementUid, true)
                        }
                    }
                }

                is UiAction.OnTakePhoto -> {
                    val dataElementUid =
                        withContext(dispatcher.io()) {
                            val (rowIds, columnIds) = CellIdGenerator.getIdInfo(uiAction.id)
                            getDataElementUid(rowIds, columnIds)
                        }
                    uiActionHandler.onTakePicture { result ->
                        result?.let {
                            uploadFile(uiAction.id, it, dataElementUid, true)
                        }
                    }
                }

                is UiAction.OnEmailAction -> {
                    val actionCanNotBePerformedMsg = resourceManager.actionCantBePerformed()
                    uiActionHandler.onSendEmail(uiAction.email) {
                        showSnackbar(actionCanNotBePerformedMsg)
                    }
                }

                is UiAction.OnLinkClicked -> {
                    val actionCanNotBePerformedMsg = resourceManager.actionCantBePerformed()
                    uiActionHandler.onOpenLink(uiAction.link) {
                        showSnackbar(actionCanNotBePerformedMsg)
                    }
                }

                is UiAction.OnDownloadFile -> {
                    // The user decides in the share sheet what to do with the file, so only a
                    // failure to open it is reported here.
                    val fileShareErrorMsg = resourceManager.provideFileShareError()
                    uiActionHandler.onDownloadFile(
                        uiAction.id,
                        uiAction.filePath,
                    ) { result ->
                        if (result != null && result != CallbackStatus.OK.name) {
                            showSnackbar(fileShareErrorMsg)
                        }
                    }
                }

                is UiAction.OnSelectFile -> {
                    updateFileLoadingState(UploadFileState.UPLOADING)
                    val dataElementUid =
                        withContext(dispatcher.io()) {
                            val (rowIds, columnIds) = CellIdGenerator.getIdInfo(uiAction.id)
                            getDataElementUid(rowIds, columnIds)
                        }
                    uiActionHandler.onSelectFile(
                        uiAction.id,
                        { result ->
                            result?.let { uploadFile(uiAction.id, result, dataElementUid, false) }
                        },
                        {
                            updateFileLoadingState(UploadFileState.ADD)
                        },
                    )
                }

                is UiAction.OnOpenOrgUnitTree -> {
                    uiActionHandler.onCaptureOrgUnit(
                        uiAction.currentOrgUnitUid
                            ?.let { listOf(it) } ?: emptyList(),
                    ) {
                        onUiAction(
                            UiAction.OnValueChanged(
                                id = uiAction.id,
                                newValue = it,
                            ),
                        )
                    }
                }

                is UiAction.OnFetchOptions ->
                    updateSelectedCell(uiAction.id, true)

                is UiAction.OnBarCodeScan -> {
                    // Not supported in DataSet Table
                }

                is UiAction.OnQRCodeScan -> {
                    // Not supported in DataSet Table
                }
            }
        }
    }

    private fun updateFileLoadingState(state: UploadFileState) {
        _dataSetScreenState.update {
            (it as? DataSetScreenState.Loaded)?.copy(
                selectedCellInfo =
                    if (it.selectedCellInfo is CellSelectionState.InputDataUiState) {
                        it.selectedCellInfo.copy(
                            inputExtra =
                                it.selectedCellInfo.fileExtras().copy(
                                    fileState = state,
                                ),
                        )
                    } else {
                        it.selectedCellInfo
                    },
            ) ?: it
        }
    }

    fun onReopenDataSet() {
        launchUseCase(dispatcher.io()) {
            reopenDataSet()
            val updatedDetails = getDataSetInstanceData(this).dataSetDetails
            withContext(dispatcher.main()) {
                _dataSetScreenState.update {
                    (it as? DataSetScreenState.Loaded)?.copy(
                        dataSetDetails = updatedDetails,
                    ) ?: it
                }
            }
        }
    }

    fun onTableResize(resizeAction: ResizeAction) {
        viewModelScope.launch(dispatcher.io()) {
            computeResizeAction(resizeAction)
            val currentSectionId =
                (_dataSetScreenState.value as? DataSetScreenState.Loaded)
                    ?.dataSetSectionTable
                    ?.id ?: return@launch
            val updatedDimensions = overwrittenWidths(currentSectionId)
            withContext(dispatcher.main()) {
                _dataSetScreenState.update { state ->
                    (state as? DataSetScreenState.Loaded)?.copy(
                        dataSetSectionTable =
                            state.dataSetSectionTable.copy(
                                overridingDimensions = updatedDimensions,
                            ),
                    ) ?: state
                }
            }
        }
    }

    private fun findCell(
        cellId: String,
        findNextEditable: Boolean = false,
    ): Pair<String, TableCell>? {
        val tables =
            (dataSetScreenState.value as DataSetScreenState.Loaded)
                .dataSetSectionTable.tableModels

        var currentCellFound = !findNextEditable

        for (table in tables) {
            for (row in table.tableRows) {
                for (cell in row.values.values) {
                    when {
                        findNextEditable && !currentCellFound && cell.id == cellId ->
                            currentCellFound = true

                        findNextEditable && currentCellFound && cell.editable ->
                            return Pair(table.id, cell)

                        !findNextEditable && cell.id == cellId ->
                            return Pair(table.id, cell)
                    }
                }
            }
        }
        return null
    }

    private fun isLastCell(cellId: String): Boolean {
        if (body is DataSetBodyState.Replaced) return nextBodyCell(cellId) == null
        val tables =
            (dataSetScreenState.value as DataSetScreenState.Loaded).dataSetSectionTable.tableModels

        for (table in tables.asReversed()) {
            val lastEditableCell = getLastEditableCellFromTable(table)
            if (lastEditableCell != null) {
                return lastEditableCell == cellId
            }
        }
        return false
    }

    private fun getLastEditableCellFromTable(table: TableModel): String? {
        for (row in table.tableRows.asReversed()) {
            for (cell in row.values.values.reversed()) {
                if (cell.editable) {
                    return cell.id
                }
            }
        }
        return null
    }

    private fun uploadFile(
        cellId: String,
        path: String,
        dataElementUid: String,
        isAnImage: Boolean,
    ) {
        viewModelScope.launch {
            val result =
                withContext(dispatcher.io()) {
                    uploadFile(
                        path = path,
                        dataElementUid = dataElementUid,
                        dataSetUid = (dataSetScreenState.value as DataSetScreenState.Loaded).dataSetDetails.dataSetUid,
                        isImage = isAnImage,
                    )
                }
            result.fold(
                onSuccess = {
                    onUiAction(UiAction.OnValueChanged(cellId, it))
                },
                onFailure = {
                    showSnackbar(resourceManager.provideFileUploadError())
                },
            )
        }
    }

    fun onSaveClicked() {
        viewModelScope.launch {
            CoroutineTracker.increment()
            val result =
                withContext(dispatcher.io()) {
                    checkValidationRulesConfiguration()
                }
            CoroutineTracker.decrement()

            when (result) {
                NONE -> {
                    attemptToFinish()
                }

                MANDATORY -> {
                    checkValidationRules()
                }

                OPTIONAL -> {
                    askRunValidationRules()
                }
            }
        }
    }

    private fun askRunValidationRules() {
        viewModelScope.launch {
            _dataSetScreenState.update {
                if (it is DataSetScreenState.Loaded) {
                    it.copy(
                        modalDialog =
                            datasetModalDialogProvider.provideAskRunValidationsDialog(
                                onDismiss = { onModalDialogDismissed() },
                                onDeny = { attemptToFinish() },
                                onAccept = { checkValidationRules() },
                            ),
                    )
                } else {
                    it
                }
            }
        }
    }

    private fun checkValidationRules() {
        launchUseCase {
            val rules =
                withContext(dispatcher.io()) {
                    runValidationRules()
                }

            when (rules.validationResultStatus) {
                ValidationResultStatus.OK -> {
                    _dataSetScreenState.update {
                        if (it is DataSetScreenState.Loaded) {
                            it.copy(validationBar = null)
                        } else {
                            it
                        }
                    }
                    attemptToFinish()
                }

                ValidationResultStatus.ERROR -> {
                    onModalDialogDismissed()
                    val completionStatus =
                        withContext(dispatcher.io()) {
                            checkCompletionStatus()
                        }
                    _dataSetScreenState.update {
                        if (it is DataSetScreenState.Loaded) {
                            it.copy(
                                validationBar =
                                    ValidationBarUiState(
                                        quantity = rules.violations.size,
                                        description =
                                            resourceManager.provideValidationErrorDescription(
                                                errors = rules.violations.size,
                                            ),
                                        onExpandErrors = {
                                            expandValidationErrors(
                                                violations = rules.violations,
                                                mandatory = rules.mandatory,
                                                canComplete = completionStatus == NOT_COMPLETED_EDITABLE,
                                            )
                                        },
                                    ),
                            )
                        } else {
                            it
                        }
                    }
                }
            }
        }
    }

    private fun expandValidationErrors(
        violations: List<Violation>,
        mandatory: Boolean,
        canComplete: Boolean,
    ) {
        viewModelScope.launch {
            _dataSetScreenState.update {
                if (it is DataSetScreenState.Loaded) {
                    it.copy(
                        modalDialog =
                            datasetModalDialogProvider.provideValidationRulesErrorDialog(
                                violations = violations,
                                mandatory = mandatory,
                                onDismiss = { onModalDialogDismissed() },
                                onMarkAsComplete = { attemptToComplete() },
                                canComplete = canComplete,
                            ),
                    )
                } else {
                    it
                }
            }
        }
    }

    private fun attemptToFinish() {
        launchUseCase {
            val onSavedMessage = resourceManager.provideSaved()

            val result =
                withContext(dispatcher.io()) {
                    checkCompletionStatus()
                }

            when (result) {
                COMPLETED, NOT_COMPLETED_NOT_EDITABLE -> onExit(onSavedMessage)
                NOT_COMPLETED_EDITABLE -> {
                    _dataSetScreenState.update {
                        if (it is DataSetScreenState.Loaded) {
                            it.copy(
                                modalDialog =
                                    datasetModalDialogProvider.provideCompletionDialog(
                                        onDismiss = { onModalDialogDismissed() },
                                        onNotNow = { onExit(onSavedMessage) },
                                        onComplete = { attemptToComplete() },
                                    ),
                            )
                        } else {
                            it
                        }
                    }
                }
            }
        }
    }

    private fun attemptToComplete() {
        launchUseCase {
            val result =
                withContext(dispatcher.io()) {
                    completeDataSet()
                }
            when (result) {
                MISSING_MANDATORY_FIELDS -> {
                    _dataSetScreenState.update {
                        if (it is DataSetScreenState.Loaded) {
                            it.copy(
                                modalDialog =
                                    datasetModalDialogProvider.provideMandatoryFieldsDialog(
                                        mandatoryFieldsMessage = resourceManager.provideMandatoryFieldsMessage(),
                                        onDismiss = { onModalDialogDismissed() },
                                        onAccept = { onModalDialogDismissed() },
                                    ),
                            )
                        } else {
                            it
                        }
                    }
                }

                MISSING_MANDATORY_FIELDS_COMBINATION -> {
                    _dataSetScreenState.update {
                        if (it is DataSetScreenState.Loaded) {
                            it.copy(
                                modalDialog =
                                    datasetModalDialogProvider.provideMandatoryFieldsDialog(
                                        mandatoryFieldsMessage = resourceManager.provideMandatoryFieldsCombinationMessage(),
                                        onDismiss = { onModalDialogDismissed() },
                                        onAccept = { onModalDialogDismissed() },
                                    ),
                            )
                        } else {
                            it
                        }
                    }
                }

                SUCCESS -> {
                    onModalDialogDismissed()
                    onExit(resourceManager.provideSavedAndCompleted())
                }

                ERROR -> {
                    onModalDialogDismissed()
                    showSnackbar(resourceManager.provideErrorOnCompleteDataset())
                }
            }
        }
    }

    private fun onExit(exitMessage: String) {
        showSnackbar(exitMessage)
        viewModelScope.launch {
            withContext(dispatcher.main()) {
                onClose()
            }
        }
    }

    private fun onModalDialogDismissed() {
        _dataSetScreenState.update {
            if (it is DataSetScreenState.Loaded) {
                it.copy(modalDialog = null)
            } else {
                it
            }
        }
    }

    private fun showSnackbar(message: String) {
        viewModelScope.launch {
            SnackbarController.sendEvent(
                event =
                    SnackbarEvent(
                        message = message,
                    ),
            )
        }
    }

    fun onInputAction(
        cellId: String,
        isActionDone: Boolean,
    ) {
        if (isActionDone) {
            onUiAction(UiAction.OnDoneClick(cellId))
        } else {
            onUiAction(UiAction.OnNextClick(cellId))
        }
    }

    fun onResizingStatusChanged(selection: TableSelection) {
        _dataSetScreenState.update {
            if (it is DataSetScreenState.Loaded) {
                it.copy(
                    selectedCellInfo = CellSelectionState.Default(selection),
                )
            } else {
                it
            }
        }
    }
}
