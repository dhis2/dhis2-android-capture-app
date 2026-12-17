package org.dhis2.mobile.aggregates.ui.viewModel

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.ui.graphics.Color
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.dhis2.mobile.aggregates.data.DataSetInstanceRepository
import org.dhis2.mobile.aggregates.di.aggregatesModule
import org.dhis2.mobile.aggregates.domain.CheckCompletionStatus
import org.dhis2.mobile.aggregates.domain.CheckValidationRulesConfiguration
import org.dhis2.mobile.aggregates.domain.CompleteDataSet
import org.dhis2.mobile.aggregates.domain.ComputeResizeAction
import org.dhis2.mobile.aggregates.domain.FieldNotEditableException
import org.dhis2.mobile.aggregates.domain.GetDataSetInstanceData
import org.dhis2.mobile.aggregates.domain.GetDataSetSectionData
import org.dhis2.mobile.aggregates.domain.GetDataSetSectionIndicators
import org.dhis2.mobile.aggregates.domain.GetDataValueData
import org.dhis2.mobile.aggregates.domain.GetDataValueInput
import org.dhis2.mobile.aggregates.domain.ReopenDataSet
import org.dhis2.mobile.aggregates.domain.RunValidationRules
import org.dhis2.mobile.aggregates.domain.SetDataValue
import org.dhis2.mobile.aggregates.domain.UploadFile
import org.dhis2.mobile.aggregates.model.CellElement
import org.dhis2.mobile.aggregates.model.CellInfo
import org.dhis2.mobile.aggregates.model.DataSetCompletionStatus.COMPLETED
import org.dhis2.mobile.aggregates.model.DataSetCompletionStatus.NOT_COMPLETED_EDITABLE
import org.dhis2.mobile.aggregates.model.DataSetCustomTitle
import org.dhis2.mobile.aggregates.model.DataSetDetails
import org.dhis2.mobile.aggregates.model.DataSetEdition
import org.dhis2.mobile.aggregates.model.DataSetInstanceConfiguration
import org.dhis2.mobile.aggregates.model.DataSetInstanceData
import org.dhis2.mobile.aggregates.model.DataSetInstanceSectionConfiguration
import org.dhis2.mobile.aggregates.model.DataSetInstanceSectionData
import org.dhis2.mobile.aggregates.model.DataSetRenderingConfig
import org.dhis2.mobile.aggregates.model.DataSetSection
import org.dhis2.mobile.aggregates.model.NonEditableReason
import org.dhis2.mobile.aggregates.model.PivoteMode
import org.dhis2.mobile.aggregates.model.TableGroup
import org.dhis2.mobile.aggregates.model.TextAlignment
import org.dhis2.mobile.aggregates.model.ValidationResultStatus
import org.dhis2.mobile.aggregates.model.ValidationRulesConfiguration.MANDATORY
import org.dhis2.mobile.aggregates.model.ValidationRulesConfiguration.NONE
import org.dhis2.mobile.aggregates.model.ValidationRulesConfiguration.OPTIONAL
import org.dhis2.mobile.aggregates.model.ValidationRulesResult
import org.dhis2.mobile.aggregates.ui.body.DataSetInstanceBody
import org.dhis2.mobile.aggregates.ui.dispatcher.Dispatcher
import org.dhis2.mobile.aggregates.ui.inputs.CellIdGenerator
import org.dhis2.mobile.aggregates.ui.inputs.TableId
import org.dhis2.mobile.aggregates.ui.inputs.TableIdType
import org.dhis2.mobile.aggregates.ui.provider.DataSetModalDialogProvider
import org.dhis2.mobile.aggregates.ui.provider.IdsProvider
import org.dhis2.mobile.aggregates.ui.provider.ResourceManager
import org.dhis2.mobile.aggregates.ui.snackbar.SnackbarController
import org.dhis2.mobile.aggregates.ui.states.ButtonAction
import org.dhis2.mobile.aggregates.ui.states.CellSelectionState
import org.dhis2.mobile.aggregates.ui.states.CellSelectionState.InputDataUiState
import org.dhis2.mobile.aggregates.ui.states.DataSetBodyState
import org.dhis2.mobile.aggregates.ui.states.DataSetModalDialogUIState
import org.dhis2.mobile.aggregates.ui.states.DataSetScreenState
import org.dhis2.mobile.aggregates.ui.states.mapper.InputDataUiStateMapper
import org.dhis2.mobile.commons.di.commonsModule
import org.dhis2.mobile.commons.extensions.toColor
import org.dhis2.mobile.commons.input.CallbackStatus
import org.dhis2.mobile.commons.input.InputExtra
import org.dhis2.mobile.commons.input.InputType
import org.dhis2.mobile.commons.input.UiAction
import org.dhis2.mobile.commons.input.UiActionHandler
import org.dhis2.mobile.commons.providers.FieldErrorMessageProvider
import org.hisp.dhis.mobile.ui.designsystem.component.InputShellState
import org.hisp.dhis.mobile.ui.designsystem.component.LegendData
import org.hisp.dhis.mobile.ui.designsystem.component.table.ui.TableSelection
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.koin.core.component.get
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.test.KoinTest
import org.koin.test.mock.MockProvider
import org.koin.test.mock.declareMock
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doReturnConsecutively
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
internal class DataSetTableViewModelTest : KoinTest {
    private lateinit var getDataSetInstanceData: GetDataSetInstanceData
    private lateinit var getDataSetSectionData: GetDataSetSectionData
    private lateinit var getDataValue: GetDataValueData
    private lateinit var getIndicators: GetDataSetSectionIndicators
    private lateinit var getDataValueInput: GetDataValueInput
    private lateinit var setDataValue: SetDataValue
    private lateinit var uploadFile: UploadFile
    private lateinit var computeResizeAction: ComputeResizeAction
    private lateinit var fieldErrorMessageProvider: FieldErrorMessageProvider

    private lateinit var dispatcher: Dispatcher
    private lateinit var testDispatcher: TestDispatcher

    private lateinit var checkValidationRulesConfiguration: CheckValidationRulesConfiguration
    private lateinit var checkCompletionStatus: CheckCompletionStatus
    private lateinit var dataSetModalDialogProvider: DataSetModalDialogProvider
    private lateinit var completeDataSet: CompleteDataSet
    private lateinit var reopenDataSet: ReopenDataSet
    private lateinit var runValidationRules: RunValidationRules
    private lateinit var uiActionHandler: UiActionHandler
    private lateinit var inputDataUiStateMapper: InputDataUiStateMapper

    private val onCloseCallback: () -> Unit = mock()
    private val modalDialog: DataSetModalDialogUIState = mock()

    private lateinit var viewModel: DataSetTableViewModel

    /** What the DataSetInstanceBodyProvider seam answers; null keeps the native tables. */
    private var replacementBody: DataSetInstanceBody? = null
    private var bodyResolutions = 0

    @Before
    fun setUp() =
        runTest {
            testDispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(testDispatcher)
            startKoin {
                modules(aggregatesModule)
                modules(commonsModule)
                modules()
                MockProvider.register {
                    mock(it.java)
                }
            }

            declareMock<DataSetInstanceRepository>()
            getDataSetInstanceData = declareMock<GetDataSetInstanceData>()
            getDataSetSectionData = declareMock<GetDataSetSectionData>()
            getDataValue = declareMock<GetDataValueData>()
            getDataValueInput = declareMock<GetDataValueInput>()
            setDataValue = declareMock<SetDataValue>()
            getIndicators = declareMock<GetDataSetSectionIndicators>()
            uploadFile = declareMock<UploadFile>()
            declareMock<ResourceManager> {
                whenever(runBlocking { defaultHeaderLabel() }) doReturn "HeaderLabel"
                whenever(runBlocking { totalsHeader() }) doReturn "TotalsHeader"
                whenever(runBlocking { provideSaved() }) doReturn "saved"
                whenever(runBlocking { provideBodyFailedMessage() }) doReturn "custom form failed"
                whenever(runBlocking { actionCantBePerformed() }) doReturn "Action can't be performed"
            }
            dispatcher = declareMock<Dispatcher>()
            checkValidationRulesConfiguration = declareMock<CheckValidationRulesConfiguration>()
            checkCompletionStatus = declareMock<CheckCompletionStatus>()
            dataSetModalDialogProvider = declareMock<DataSetModalDialogProvider>()
            completeDataSet = declareMock<CompleteDataSet>()
            reopenDataSet = declareMock<ReopenDataSet>()
            runValidationRules = declareMock<RunValidationRules>()
            uiActionHandler = declareMock<UiActionHandler>()
            inputDataUiStateMapper = declareMock<InputDataUiStateMapper>()
            computeResizeAction = declareMock<ComputeResizeAction>()
            fieldErrorMessageProvider = declareMock<FieldErrorMessageProvider>()

            whenever(dispatcher.io).thenReturn { testDispatcher }
            whenever(dispatcher.main).thenReturn { testDispatcher }
            whenever(getDataSetInstanceData(any())).thenReturn(
                DataSetInstanceData(
                    dataSetDetails =
                        DataSetDetails(
                            dataSetUid = "dataSetUid",
                            customTitle =
                                DataSetCustomTitle(
                                    header = "title",
                                    subHeader = null,
                                    textAlignment = null,
                                    isConfiguredTitle = true,
                                ),
                            dateLabel = "date",
                            orgUnitLabel = "ou",
                            catOptionComboLabel = null,
                            dataSetTitle = "dataSetTitle",
                            isCompleted = false,
                            edition = DataSetEdition(editable = true, NonEditableReason.None),
                        ),
                    dataSetSections =
                        listOf(
                            DataSetSection(
                                uid = "section_uid1",
                                title = "sectionTitle1",
                                misconfiguredRows = emptyList(),
                            ),
                            DataSetSection(
                                uid = "section_uid2",
                                title = "sectionTitle2",
                                misconfiguredRows = emptyList(),
                            ),
                        ),
                    dataSetRenderingConfig = DataSetRenderingConfig(useVerticalTabs = true),
                    initialSectionToLoad = 0,
                ),
            )
            whenever(getDataValue(any(), anyOrNull())) doReturn emptyMap()
            whenever(getDataSetSectionData(any())).thenReturn(
                DataSetInstanceSectionData(
                    dataSetInstanceConfiguration =
                        DataSetInstanceConfiguration(
                            hasDataElementDecoration = false,
                            compulsoryDataElements = emptyList(),
                            allDataSetElements = listOf(),
                            greyedOutFields = emptyList(),
                            blockedCategoryOptionCombos = emptyList(),
                            editable = true,
                        ),
                    dataSetInstanceSectionConfiguration =
                        DataSetInstanceSectionConfiguration(
                            showRowTotals = true,
                            showColumnTotals = true,
                            pivotedHeaderId = null,
                        ),
                    tableGroups =
                        listOf(
                            TableGroup(
                                uid = "tableGroupUid",
                                label = "tableGroupTitle",
                                subgroups = emptyList(),
                                cellElements =
                                    listOf(
                                        CellElement(
                                            uid = "cellElementUid",
                                            label = "cellElementLabel",
                                            categoryComboUid = "categoryComboUid",
                                            description = null,
                                            isMultiText = false,
                                        ),
                                        CellElement(
                                            uid = "cellElementUid2",
                                            label = "cellElementLabel2",
                                            categoryComboUid = "categoryComboUid",
                                            description = null,
                                            isMultiText = false,
                                        ),
                                    ),
                                headerRows =
                                    listOf(
                                        listOf(
                                            CellElement(
                                                uid = "row1Uid",
                                                label = "Row1",
                                                categoryComboUid = null,
                                                description = null,
                                                isMultiText = false,
                                            ),
                                        ),
                                        listOf(
                                            CellElement(
                                                uid = "row2Uid",
                                                label = "Row2",
                                                categoryComboUid = null,
                                                description = null,
                                                isMultiText = false,
                                            ),
                                        ),
                                    ),
                                headerCombinations = listOf("Values"),
                                pivotMode = PivoteMode.None,
                            ),
                        ),
                ),
            )
            whenever(getIndicators(any())).thenReturn(null)

            viewModel =
                DataSetTableViewModel(
                    onClose = onCloseCallback,
                    getDataSetInstanceData = get(),
                    getDataSetSectionData = get(),
                    getDataValueData = get(),
                    getDataSetSectionIndicators = get(),
                    getDataValueInput = get(),
                    setDataValue = get(),
                    uploadFile = get(),
                    resourceManager = get(),
                    checkValidationRulesConfiguration = get(),
                    checkCompletionStatus = get(),
                    dispatcher = get(),
                    datasetModalDialogProvider = get(),
                    completeDataSet = get(),
                    reopenDataSet = get(),
                    runValidationRules = get(),
                    uiActionHandler = get(),
                    inputDataUiStateMapper = get(),
                    fieldErrorMessageProvider = get(),
                    computeResizeAction = get(),
                    resolveBody = {
                        bodyResolutions++
                        replacementBody
                    },
                )
        }

    private val fakeBody = DataSetInstanceBody { _, _, _, _, _, _, _, _ -> }

    @Test
    fun `a replaced body skips the tables and two pane layout`() =
        runTest {
            replacementBody = fakeBody
            viewModel.dataSetScreenState.test {
                assertTrue(awaitItem() is DataSetScreenState.Loading)
                val loaded = awaitItem() as DataSetScreenState.Loaded
                assertEquals(DataSetBodyState.Replaced(fakeBody, reloadKey = 0), loaded.body)
                assertEquals(false, loaded.dataSetSectionTable.loading)
                assertEquals(false, loaded.allowTwoPane(canUseTwoPane = true))
                expectNoEvents()
            }
            verify(getDataSetSectionData, never()).invoke(any())
        }

    @Test
    fun `a reload re-reads values without asking the provider again`() =
        runTest {
            replacementBody = fakeBody
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                viewModel.loadDataSet()
                val reloaded = awaitItem() as DataSetScreenState.Loaded
                assertEquals(1, (reloaded.body as DataSetBodyState.Replaced).reloadKey)
                assertEquals(1, bodyResolutions)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed body switches to the native form, which loads the tables`() =
        runTest {
            replacementBody = fakeBody
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                viewModel.onBodyFailed()
                val native = awaitItem() as DataSetScreenState.Loaded
                assertEquals(DataSetBodyState.Native, native.body)
                assertTrue(native.dataSetSectionTable.loading)
                assertEquals(false, (awaitItem() as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                cancelAndIgnoreRemainingEvents()
            }
            verify(getDataSetSectionData).invoke(any())
        }

    @Test
    fun `a failed body tells the user the standard form is shown instead`() =
        runTest {
            replacementBody = fakeBody
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                SnackbarController.events.test {
                    viewModel.onBodyFailed()
                    // SnackbarController is one channel for the whole process: events other tests
                    // sent can arrive first.
                    var message = awaitItem().message
                    while (message != "custom form failed") message = awaitItem().message
                    cancelAndIgnoreRemainingEvents()
                }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a replaced body saves through the same use case as a table cell`() =
        runTest {
            replacementBody = fakeBody
            whenever(setDataValue("dataElement", "coc", "5")) doReturn Result.success(Unit)
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                assertEquals(null, viewModel.saveBodyValue("dataElement", "coc", "5"))
                cancelAndIgnoreRemainingEvents()
            }
            verify(setDataValue).invoke("dataElement", "coc", "5")
        }

    @Test
    fun `a value a replaced body cannot save is explained in a snackbar`() =
        runTest {
            replacementBody = fakeBody
            val error = IllegalArgumentException("invalid email")
            whenever(setDataValue("dataElement", "coc", "notanemail")) doReturn Result.failure(error)
            whenever(fieldErrorMessageProvider.getFriendlyErrorMessage(error)) doReturn "Not a valid email"
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                SnackbarController.events.test {
                    assertEquals("Not a valid email", viewModel.saveBodyValue("dataElement", "coc", "notanemail"))
                    // SnackbarController is one channel for the whole process: events other tests
                    // sent can arrive first.
                    var message = awaitItem().message
                    while (message != "Not a valid email") message = awaitItem().message
                    cancelAndIgnoreRemainingEvents()
                }
                cancelAndIgnoreRemainingEvents()
            }
        }

    private val bodyFieldCellId =
        CellIdGenerator.generateId(
            rowIds = listOf(TableId("dataElemen1", TableIdType.DataElement)),
            columnIds = listOf(TableId("catOptCom01", TableIdType.CategoryOptionCombo)),
        )

    private val bodyFieldInfo =
        CellInfo(
            label = "Allergies",
            value = null,
            displayValue = null,
            inputType = InputType.Text,
            inputExtra = null,
            supportingText = emptyList(),
            errors = emptyList(),
            warnings = emptyList(),
            legendColor = null,
            legendLabel = null,
            isRequired = false,
        )

    private suspend fun givenTheBodyFieldInput(): InputDataUiState {
        val inputData = mock(InputDataUiState::class.java)
        whenever(getDataValueInput(any(), any(), any())) doReturn bodyFieldInfo
        whenever(
            inputDataUiStateMapper.map(
                cellId = any(),
                cellInfo = any(),
                validationError = anyOrNull(),
                valueWithError = anyOrNull(),
                currentCell = anyOrNull(),
                isLastCell = any(),
            ),
        ) doReturn inputData
        return inputData
    }

    private val secondBodyFieldCellId =
        CellIdGenerator.generateId(
            rowIds = listOf(TableId("dataElemen2", TableIdType.DataElement)),
            columnIds = listOf(TableId("catOptCom01", TableIdType.CategoryOptionCombo)),
        )

    private val bodyFieldOrder = listOf("dataElemen1" to "catOptCom01", "dataElemen2" to "catOptCom01")

    @Test
    fun `a replaced body opens the native input of its last field, which ends there`() =
        runTest {
            replacementBody = fakeBody
            val inputData = givenTheBodyFieldInput()
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                viewModel.openBodyInput("dataElemen1", "catOptCom01", listOf("dataElemen1" to "catOptCom01"))
                assertEquals(inputData, (awaitItem() as DataSetScreenState.Loaded).selectedCellInfo)
                cancelAndIgnoreRemainingEvents()
            }
            verify(getDataValueInput).invoke("dataElemen1", Pair("catOptCom01", emptyList()), false)
            verify(inputDataUiStateMapper).map(
                cellId = eq(bodyFieldCellId),
                cellInfo = eq(bodyFieldInfo),
                validationError = anyOrNull(),
                valueWithError = anyOrNull(),
                currentCell = anyOrNull(),
                isLastCell = eq(true),
            )
        }

    @Test
    fun `the native input of a replaced body's field goes on to the next one in the body's order`() =
        runTest {
            replacementBody = fakeBody
            givenTheBodyFieldInput()
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                viewModel.openBodyInput("dataElemen1", "catOptCom01", bodyFieldOrder)
                awaitItem()
                viewModel.onInputAction(bodyFieldCellId, isActionDone = false)
                testDispatcher.scheduler.advanceUntilIdle()
                cancelAndIgnoreRemainingEvents()
            }
            verify(inputDataUiStateMapper).map(
                cellId = eq(bodyFieldCellId),
                cellInfo = any(),
                validationError = anyOrNull(),
                valueWithError = anyOrNull(),
                currentCell = anyOrNull(),
                isLastCell = eq(false),
            )
            verify(getDataValueInput).invoke("dataElemen2", Pair("catOptCom01", emptyList()), false)
            verify(inputDataUiStateMapper).map(
                cellId = eq(secondBodyFieldCellId),
                cellInfo = any(),
                validationError = anyOrNull(),
                valueWithError = anyOrNull(),
                currentCell = anyOrNull(),
                isLastCell = eq(true),
            )
        }

    @Test
    fun `a value saved from the native input tells the replaced body to refresh its values`() =
        runTest {
            replacementBody = fakeBody
            givenTheBodyFieldInput()
            whenever(setDataValue("dataElemen1", "catOptCom01", "Penicillin")) doReturn Result.success(Unit)
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                viewModel.onUiAction(UiAction.OnValueChanged(bodyFieldCellId, "Penicillin"))
                testDispatcher.scheduler.advanceUntilIdle()
                val body = (viewModel.dataSetScreenState.value as DataSetScreenState.Loaded).body
                assertEquals(1, (body as DataSetBodyState.Replaced).valuesKey)
                cancelAndIgnoreRemainingEvents()
            }
            verify(setDataValue, never()).invoke(any<List<TableId>>(), any<List<TableId>>(), anyOrNull())
        }

    @Test
    fun `a field a table cell could not edit is refused with the table's message`() =
        runTest {
            replacementBody = fakeBody
            whenever(setDataValue("dataElement", "coc", "5")) doReturn
                Result.failure(FieldNotEditableException("dataElement", "coc"))
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                assertEquals("Action can't be performed", viewModel.saveBodyValue("dataElement", "coc", "5"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `section selection is ignored while the body is replaced`() =
        runTest {
            replacementBody = fakeBody
            viewModel.dataSetScreenState.test {
                awaitItem()
                awaitItem()
                viewModel.onSectionSelected("otherSection")
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        stopKoin()
    }

    @Test
    fun `should receive initial states`() =
        runTest {
            viewModel.dataSetScreenState.test {
                assertTrue(awaitItem() is DataSetScreenState.Loading)
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue((this as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                }
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue(!(this as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                }
            }
        }

    @Test
    fun `should not update selected section if it is the same`() =
        runTest {
            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onSectionSelected("section_uid1")
                expectNoEvents()
            }
        }

    @Test
    fun `should update selected section`() =
        runTest {
            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onSectionSelected("section_uid2")
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue((this as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                }
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue(!(this as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                }
            }
        }

    @Test
    fun `should update selected cell`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            val cellInfoData =
                listOf(
                    CellInfo(
                        label = "Input label",
                        value = "This is it",
                        displayValue = "The display value",
                        inputType = InputType.Text,
                        inputExtra = null,
                        supportingText = emptyList(),
                        errors = emptyList(),
                        warnings = emptyList(),
                        isRequired = false,
                        legendColor = "#90EE90",
                        legendLabel = "Legend label 1",
                    ),
                    CellInfo(
                        label = "Input label",
                        value = "This is other",
                        displayValue = "The display value",
                        inputType = InputType.Text,
                        inputExtra = null,
                        supportingText = emptyList(),
                        errors = emptyList(),
                        warnings = emptyList(),
                        isRequired = false,
                        legendColor = "#CD5C5C",
                        legendLabel = "Legend label 2",
                    ),
                )
            val inputData =
                cellInfoData.map { cellInfo ->
                    InputDataUiState(
                        id = testingId,
                        label = cellInfo.label,
                        value = cellInfo.value,
                        displayValue = cellInfo.displayValue,
                        inputType = cellInfo.inputType,
                        inputShellState = InputShellState.UNFOCUSED,
                        inputExtra = InputExtra.None,
                        supportingText = emptyList(),
                        isRequired = cellInfo.isRequired,
                        legendData =
                            if (cellInfo.legendLabel != null) {
                                LegendData(
                                    color = cellInfo.legendColor?.toColor() ?: Color.Unspecified,
                                    title = cellInfo.legendLabel,
                                )
                            } else {
                                null
                            },
                        currentSelectedCell =
                            TableSelection.CellSelection(
                                tableId = "tableId",
                                columnIndex = 0,
                                rowIndex = 0,
                                globalIndex = 0,
                            ),
                        buttonAction =
                            ButtonAction(
                                buttonText = "done",
                                icon = Icons.Default.Done,
                                isDoneAction = true,
                            ),
                    )
                }

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                whenever(getDataValueInput(any(), any(), any())) doReturnConsecutively cellInfoData
                whenever(
                    inputDataUiStateMapper.map(
                        cellId = any(),
                        cellInfo = any(),
                        validationError = anyOrNull(),
                        valueWithError = anyOrNull(),
                        currentCell = anyOrNull(),
                        isLastCell = any(),
                    ),
                ) doReturnConsecutively inputData
                viewModel.updateSelectedCell(testingId)
                with(awaitItem()) {
                    if (this is DataSetScreenState.Loaded) {
                        assertTrue(this.selectedCellInfo is InputDataUiState)
                        require(this.selectedCellInfo is InputDataUiState)
                        assertEquals("Legend label 1", this.selectedCellInfo.legendData?.title)
                        assertEquals("#90EE90".toColor(), this.selectedCellInfo.legendData?.color)
                    } else {
                        assertTrue(false)
                    }
                }
                viewModel.updateSelectedCell(testingId)
                with(awaitItem()) {
                    if (this is DataSetScreenState.Loaded) {
                        assertTrue(this.selectedCellInfo is InputDataUiState)
                        require(this.selectedCellInfo is InputDataUiState)
                        assertEquals("Legend label 2", this.selectedCellInfo.legendData?.title)
                        assertEquals("#CD5C5C".toColor(), this.selectedCellInfo.legendData?.color)
                    } else {
                        assertTrue(false)
                    }
                }
                viewModel.updateSelectedCell(null)
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue((this as DataSetScreenState.Loaded).selectedCellInfo is CellSelectionState.Default)
                }
            }
        }

    @Test
    fun `should finish a completed data set without validation rules`() =
        runTest {
            // Given there are no validation rules
            whenever(checkValidationRulesConfiguration()) doReturn NONE
            // And data set instance is completed
            whenever(checkCompletionStatus()) doReturn COMPLETED

            // When attempt to save
            viewModel.onSaveClicked()

            // Then data set instance is closed
            runCurrent() // Advance coroutine execution
            verify(onCloseCallback).invoke()
        }

    @Test
    fun `should show complete dialog when no validation rules and uncompleted`() =
        runTest {
            // Given there are no validation rules
            whenever(checkValidationRulesConfiguration()) doReturn NONE
            // And data set is not completed
            whenever(checkCompletionStatus()) doReturn NOT_COMPLETED_EDITABLE

            whenever(
                dataSetModalDialogProvider.provideCompletionDialog(
                    any(),
                    any(),
                    any(),
                ),
            ) doReturn modalDialog

            viewModel.dataSetScreenState.test {
                awaitInitialization()

                // When attempt to save
                viewModel.onSaveClicked()

                // Then shows completion dialog
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertEquals(modalDialog, (this as DataSetScreenState.Loaded).modalDialog)
                }
            }
        }

    @Test
    fun `should ask to complete when running mandatory validation rules successfully`() =
        runTest {
            // Given there are mandatory validation rules
            whenever(checkValidationRulesConfiguration()) doReturn MANDATORY
            // And validation rules execution is OK
            val validationRulesResult =
                ValidationRulesResult(
                    validationResultStatus = ValidationResultStatus.OK,
                    violations = emptyList(),
                )
            whenever(runValidationRules()) doReturn validationRulesResult
            // And data set is not completed
            whenever(checkCompletionStatus()) doReturn NOT_COMPLETED_EDITABLE

            whenever(
                dataSetModalDialogProvider.provideCompletionDialog(
                    any(),
                    any(),
                    any(),
                ),
            ) doReturn modalDialog

            viewModel.dataSetScreenState.test {
                awaitInitialization()

                // When attempt to save
                viewModel.onSaveClicked()

                // Then shows completion dialog
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertEquals(modalDialog, (this as DataSetScreenState.Loaded).modalDialog)
                }
            }
        }

    @Test
    fun `should ask to run optional validation rules`() =
        runTest {
            // Given there are optional validation rules
            whenever(checkValidationRulesConfiguration()) doReturn OPTIONAL

            whenever(
                dataSetModalDialogProvider.provideAskRunValidationsDialog(
                    any(),
                    any(),
                    any(),
                ),
            ) doReturn modalDialog

            viewModel.dataSetScreenState.test {
                awaitInitialization()

                // When attempt to save
                viewModel.onSaveClicked()

                // Then shows optional validation rules dialog
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertEquals(modalDialog, (this as DataSetScreenState.Loaded).modalDialog)
                }
            }
        }

    @Test
    fun `should open org unit tree`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            val cellInfo =
                CellInfo(
                    label = "Org Unit Field",
                    value = null,
                    displayValue = null,
                    inputType = InputType.Text,
                    inputExtra = null,
                    supportingText = emptyList(),
                    errors = emptyList(),
                    warnings = emptyList(),
                    isRequired = false,
                    legendLabel = null,
                    legendColor = null,
                )
            val inputData =
                InputDataUiState(
                    id = testingId,
                    label = cellInfo.label,
                    value = cellInfo.value,
                    displayValue = cellInfo.displayValue,
                    inputType = cellInfo.inputType,
                    inputShellState = InputShellState.UNFOCUSED,
                    inputExtra = InputExtra.None,
                    supportingText = emptyList(),
                    isRequired = cellInfo.isRequired,
                    legendData =
                        if (cellInfo.legendLabel != null) {
                            LegendData(
                                color = cellInfo.legendColor?.toColor() ?: Color.Unspecified,
                                title = cellInfo.legendLabel,
                            )
                        } else {
                            null
                        },
                    currentSelectedCell =
                        TableSelection.CellSelection(
                            tableId = "tableId",
                            columnIndex = 0,
                            rowIndex = 0,
                            globalIndex = 0,
                        ),
                    buttonAction =
                        ButtonAction(
                            buttonText = "done",
                            icon = Icons.Default.Done,
                            isDoneAction = true,
                        ),
                )

            whenever(getDataValueInput(any(), any(), any())) doReturn cellInfo
            whenever(
                inputDataUiStateMapper.map(
                    cellId = any(),
                    cellInfo = any(),
                    validationError = anyOrNull(),
                    valueWithError = anyOrNull(),
                    currentCell = anyOrNull(),
                    isLastCell = any(),
                ),
            ) doReturn inputData

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.updateSelectedCell(testingId)
                awaitItem()
                viewModel.onUiAction(UiAction.OnOpenOrgUnitTree(testingId, null))
                testDispatcher.scheduler.advanceUntilIdle()
                verify(uiActionHandler).onCaptureOrgUnit(any(), any())
            }
        }

    @Test
    fun `should start call intent`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnCall(testingId, "111111111"))
                testDispatcher.scheduler.advanceUntilIdle()
                verify(uiActionHandler).onCall(any(), any())
            }
        }

    @Test
    fun `should start send email intent`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnEmailAction(testingId, "email@email.com"))
                testDispatcher.scheduler.advanceUntilIdle()
                verify(uiActionHandler).onSendEmail(any(), any())
            }
        }

    @Test
    fun `should start open url intent`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnLinkClicked(testingId, "www.test.com"))
                testDispatcher.scheduler.advanceUntilIdle()
                verify(uiActionHandler).onOpenLink(any(), any())
            }
        }

    @Test
    fun `should upload file`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            val filepath = "filepath"

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnDownloadFile(testingId, filepath))
                testDispatcher.scheduler.advanceUntilIdle()
                verify(uiActionHandler).onDownloadFile(any(), any(), any())
            }
        }

    @Test
    fun `opening a file to share or save shows no message`() =
        runTest {
            val callback = requestFileDownload()

            shareErrorMessages().test {
                callback(CallbackStatus.OK.name)
                testDispatcher.scheduler.advanceUntilIdle()
                expectNoEvents()
            }
        }

    @Test
    fun `a file that cannot be shared shows the share error`() =
        runTest {
            val callback = requestFileDownload()

            shareErrorMessages().test {
                callback(CallbackStatus.ERROR.name)
                testDispatcher.scheduler.advanceUntilIdle()
                assertEquals(SHARE_ERROR, awaitItem().message)
            }
        }

    /**
     * Other tests leave snackbar events pending in the shared [SnackbarController], so only the
     * share error is looked at.
     */
    private fun shareErrorMessages() = SnackbarController.events.filter { it.message == SHARE_ERROR }

    private suspend fun TestScope.requestFileDownload(): (String?) -> Unit {
        val resourceManager: ResourceManager = get()
        whenever(runBlocking { resourceManager.provideFileShareError() }) doReturn SHARE_ERROR
        val testingId =
            CellIdGenerator.generateId(
                rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
            )
        val callbackCaptor = argumentCaptor<(String?) -> Unit>()
        viewModel.dataSetScreenState.test {
            awaitInitialization()
            viewModel.onUiAction(UiAction.OnDownloadFile(testingId, "filepath"))
            testDispatcher.scheduler.advanceUntilIdle()
            verify(uiActionHandler).onDownloadFile(any(), any(), callbackCaptor.capture())
            cancelAndIgnoreRemainingEvents()
        }
        return callbackCaptor.firstValue
    }

    @Test
    fun `should select image from gallery`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnAddImage(testingId))
                testDispatcher.scheduler.advanceUntilIdle()
                verify(uiActionHandler).onAddImage(any(), any())
            }
        }

    @Test
    fun `should open camera to take photo`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnTakePhoto(testingId))
                testDispatcher.scheduler.advanceUntilIdle()
                verify(uiActionHandler).onTakePicture(any())
            }
        }

    @Test
    fun `should throw error if more than one data element is provided`() {
        val exception =
            assertFailsWith<IllegalStateException> {
                IdsProvider.getDataElementUid(
                    rowIds = listOf(TableId("dataElementId", TableIdType.DataElement)),
                    columnIds = listOf(TableId("dataElementId", TableIdType.DataElement)),
                )
            }
        assertEquals(
            "Only one data element can be provided",
            exception.message,
        )
    }

    @Test
    fun `should throw error if more than one category option combo is provided`() =
        runTest {
            val exception =
                assertFailsWith<IllegalStateException> {
                    IdsProvider.getCategoryOptionCombo(
                        rowIds =
                            listOf(
                                TableId("dataElementUid", TableIdType.DataElement),
                                TableId("catOptionComboUid", TableIdType.CategoryOptionCombo),
                            ),
                        columnIds = listOf(TableId("catOptionComboUid", TableIdType.CategoryOptionCombo)),
                    )
                }
            assertEquals(
                "Only one category option combo can be provided",
                exception.message,
            )
        }

    @Test
    fun `should throw error if category options and category option combos are provided`() =
        runTest {
            val exception =
                assertFailsWith<IllegalStateException> {
                    IdsProvider.getCategoryOptionCombo(
                        rowIds =
                            listOf(
                                TableId("dataElementUid", TableIdType.DataElement),
                                TableId("catOptionUid", TableIdType.CategoryOption),
                            ),
                        columnIds =
                            listOf(
                                TableId("catOptionComboUid", TableIdType.CategoryOptionCombo),
                            ),
                    )
                }
            assertEquals(
                "Category options and category option combos cannot be provided at the same time",
                exception.message,
            )
        }

    @Test
    fun `should set left title alignment correctly`() =
        runTest {
            whenever(getDataSetInstanceData(any())).thenReturn(
                DataSetInstanceData(
                    dataSetDetails =
                        DataSetDetails(
                            dataSetUid = "dataSetUid",
                            customTitle =
                                DataSetCustomTitle(
                                    header = "Title",
                                    subHeader = "Subtitle",
                                    textAlignment = TextAlignment.LEFT,
                                    isConfiguredTitle = true,
                                ),
                            dateLabel = "date",
                            orgUnitLabel = "ou",
                            catOptionComboLabel = null,
                            dataSetTitle = "dataSetTitle",
                            isCompleted = false,
                            edition = DataSetEdition(editable = true, NonEditableReason.None),
                        ),
                    dataSetSections =
                        listOf(
                            DataSetSection(
                                uid = "sectionUid",
                                title = "sectionTitle",
                                misconfiguredRows = emptyList(),
                            ),
                        ),
                    dataSetRenderingConfig = DataSetRenderingConfig(useVerticalTabs = true),
                    initialSectionToLoad = 0,
                ),
            )

            viewModel.dataSetScreenState.test {
                // Then shows optional validation rules dialog
                assertTrue(awaitItem() is DataSetScreenState.Loading)
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertEquals(
                        TextAlignment.LEFT,
                        (this as DataSetScreenState.Loaded).dataSetDetails.customTitle.textAlignment,
                    )
                    assertEquals("Title", this.dataSetDetails.customTitle.header)
                    assertEquals("Subtitle", this.dataSetDetails.customTitle.subHeader)
                }
            }
        }

    @Test
    fun `should set right title alignment correctly`() =
        runTest {
            whenever(getDataSetInstanceData(any())).thenReturn(
                DataSetInstanceData(
                    dataSetDetails =
                        DataSetDetails(
                            dataSetUid = "dataSetUid",
                            customTitle =
                                DataSetCustomTitle(
                                    header = "Title",
                                    subHeader = "Subtitle",
                                    textAlignment = TextAlignment.RIGHT,
                                    isConfiguredTitle = true,
                                ),
                            dateLabel = "date",
                            orgUnitLabel = "ou",
                            catOptionComboLabel = null,
                            dataSetTitle = "dataSetTitle",
                            isCompleted = false,
                            edition = DataSetEdition(editable = true, NonEditableReason.None),
                        ),
                    dataSetSections =
                        listOf(
                            DataSetSection(
                                uid = "sectionUid",
                                title = "sectionTitle",
                                misconfiguredRows = emptyList(),
                            ),
                        ),
                    dataSetRenderingConfig = DataSetRenderingConfig(useVerticalTabs = true),
                    initialSectionToLoad = 0,
                ),
            )

            viewModel.dataSetScreenState.test {
                // Then shows optional validation rules dialog
                assertTrue(awaitItem() is DataSetScreenState.Loading)
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertEquals(
                        TextAlignment.RIGHT,
                        (this as DataSetScreenState.Loaded).dataSetDetails.customTitle.textAlignment,
                    )
                }
            }
        }

    @Test
    fun `should set center title alignment correctly`() =
        runTest {
            whenever(getDataSetInstanceData(any())).thenReturn(
                DataSetInstanceData(
                    dataSetDetails =
                        DataSetDetails(
                            dataSetUid = "dataSetUid",
                            customTitle =
                                DataSetCustomTitle(
                                    header = "Title",
                                    subHeader = "Subtitle",
                                    textAlignment = TextAlignment.CENTER,
                                    isConfiguredTitle = true,
                                ),
                            dateLabel = "date",
                            orgUnitLabel = "ou",
                            catOptionComboLabel = null,
                            dataSetTitle = "dataSetTitle",
                            isCompleted = false,
                            edition = DataSetEdition(editable = true, NonEditableReason.None),
                        ),
                    dataSetSections =
                        listOf(
                            DataSetSection(
                                uid = "sectionUid",
                                title = "sectionTitle",
                                misconfiguredRows = emptyList(),
                            ),
                        ),
                    dataSetRenderingConfig = DataSetRenderingConfig(useVerticalTabs = true),
                    initialSectionToLoad = 0,
                ),
            )

            viewModel.dataSetScreenState.test {
                // Then shows optional validation rules dialog
                assertTrue(awaitItem() is DataSetScreenState.Loading)
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertEquals(
                        TextAlignment.CENTER,
                        (this as DataSetScreenState.Loaded).dataSetDetails.customTitle.textAlignment,
                    )
                }
            }
        }

    @Test
    fun shouldKeepFirstSection() =
        runTest {
            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onSectionSelected("section_uid2")
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue((this as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                    assertTrue(this.currentSection() == "section_uid2")
                }
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue(!(this as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                    assertTrue(this.currentSection() == "section_uid2")
                }
                viewModel.onSectionSelected("section_uid1")
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue((this as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                    assertTrue(this.currentSection() == "section_uid1")
                }
                with(awaitItem()) {
                    assertTrue(this is DataSetScreenState.Loaded)
                    assertTrue(!(this as DataSetScreenState.Loaded).dataSetSectionTable.loading)
                    assertTrue(this.currentSection() == "section_uid1")
                }
                expectNoEvents()
            }
        }

    @Test
    fun `should call uploadFile with dataElementUid and isImage true when image selected from gallery`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            val imagePath = "imagePath"
            val resourceManager: ResourceManager = get()
            whenever(runBlocking { resourceManager.provideFileUploadError() }) doReturn "upload error"
            whenever(uploadFile(any(), any(), any(), any())) doReturn Result.failure(Exception("test"))

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnAddImage(testingId))
                testDispatcher.scheduler.advanceUntilIdle()

                val callbackCaptor = argumentCaptor<(String?) -> Unit>()
                verify(uiActionHandler).onAddImage(any(), callbackCaptor.capture())
                callbackCaptor.firstValue.invoke(imagePath)
                testDispatcher.scheduler.advanceUntilIdle()

                verify(uploadFile).invoke(imagePath, "rowId123456", "dataSetUid", true)
            }
        }

    @Test
    fun `should call uploadFile with dataElementUid and isImage true when photo taken`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            val photoPath = "photoPath"
            val resourceManager: ResourceManager = get()
            whenever(runBlocking { resourceManager.provideFileUploadError() }) doReturn "upload error"
            whenever(uploadFile(any(), any(), any(), any())) doReturn Result.failure(Exception("test"))

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnTakePhoto(testingId))
                testDispatcher.scheduler.advanceUntilIdle()

                val callbackCaptor = argumentCaptor<(String?) -> Unit>()
                verify(uiActionHandler).onTakePicture(callbackCaptor.capture())
                callbackCaptor.firstValue.invoke(photoPath)
                testDispatcher.scheduler.advanceUntilIdle()

                verify(uploadFile).invoke(photoPath, "rowId123456", "dataSetUid", true)
            }
        }

    @Test
    fun `should call uiActionHandler onSelectFile when selecting file`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnSelectFile(testingId))
                testDispatcher.scheduler.advanceUntilIdle()
                verify(uiActionHandler).onSelectFile(any(), any(), any())
            }
        }

    @Test
    fun `should call uploadFile with dataElementUid and isImage false when file selected`() =
        runTest {
            val testingId =
                CellIdGenerator.generateId(
                    rowIds = listOf(TableId("rowId123456", TableIdType.DataElement)),
                    columnIds = listOf(TableId("columnId123", TableIdType.CategoryOptionCombo)),
                )
            val filePath = "filePath"
            val resourceManager: ResourceManager = get()
            whenever(runBlocking { resourceManager.provideFileUploadError() }) doReturn "upload error"
            whenever(uploadFile(any(), any(), any(), any())) doReturn Result.failure(Exception("test"))

            viewModel.dataSetScreenState.test {
                awaitInitialization()
                viewModel.onUiAction(UiAction.OnSelectFile(testingId))
                testDispatcher.scheduler.advanceUntilIdle()

                val successCaptor = argumentCaptor<(String?) -> Unit>()
                val failureCaptor = argumentCaptor<() -> Unit>()
                verify(uiActionHandler).onSelectFile(any(), successCaptor.capture(), failureCaptor.capture())
                successCaptor.firstValue.invoke(filePath)
                testDispatcher.scheduler.advanceUntilIdle()

                verify(uploadFile).invoke(filePath, "rowId123456", "dataSetUid", false)
            }
        }

    private suspend fun ReceiveTurbine<DataSetScreenState>.awaitInitialization() =
        with(this) {
            awaitItem()
            awaitItem()
            awaitItem()
        }

    private companion object {
        const val SHARE_ERROR = "share error"
    }
}
