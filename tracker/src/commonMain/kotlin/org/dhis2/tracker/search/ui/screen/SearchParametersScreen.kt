package org.dhis2.tracker.search.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.dhis2.mobile.tracker.resources.Res
import org.dhis2.mobile.tracker.resources.clear_search
import org.dhis2.mobile.tracker.resources.empty_search_attributes_message
import org.dhis2.mobile.tracker.resources.optional
import org.dhis2.mobile.tracker.resources.search
import org.dhis2.tracker.input.ui.action.TrackerInputUiEvent
import org.dhis2.tracker.input.ui.state.TrackerInputUiState
import org.dhis2.tracker.input.ui.state.TrackerOptionItem
import org.dhis2.tracker.input.ui.state.loadOptionSetConfiguration
import org.dhis2.tracker.search.ui.action.SearchScreenUiEvent
import org.dhis2.tracker.search.ui.provider.provideParameterSelectorItem
import org.dhis2.tracker.search.ui.state.SearchParametersUiState
import org.dhis2.tracker.search.ui.viewmodel.SearchParametersViewModel
import org.hisp.dhis.mobile.ui.designsystem.component.AdditionalInfoItemColor
import org.hisp.dhis.mobile.ui.designsystem.component.Button
import org.hisp.dhis.mobile.ui.designsystem.component.ButtonState
import org.hisp.dhis.mobile.ui.designsystem.component.ButtonStyle
import org.hisp.dhis.mobile.ui.designsystem.component.InfoBar
import org.hisp.dhis.mobile.ui.designsystem.component.parameter.ParameterSelectorItem
import org.hisp.dhis.mobile.ui.designsystem.theme.Radius
import org.hisp.dhis.mobile.ui.designsystem.theme.Shape
import org.hisp.dhis.mobile.ui.designsystem.theme.SurfaceColor
import org.hisp.dhis.mobile.ui.designsystem.theme.TextColor
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SearchParametersScreen(
    externalUiState: SearchParametersUiState,
    onSearchScreenUiEvent: (SearchScreenUiEvent) -> Unit,
    onTrackerInputUiEvent: (TrackerInputUiEvent) -> Unit,
    isLandscape: Boolean,
    getOptionSetFlow: (fieldUid: String, optionSetUid: String) -> Flow<PagingData<TrackerOptionItem>>?,
    onOptionSetSearch: (fieldUid: String, query: String) -> Unit,
) {
    val viewModel = koinViewModel<SearchParametersViewModel>()

    LaunchedEffect(externalUiState) {
        viewModel.updateFromExternal(externalUiState)
    }

    val uiState by viewModel.uiState.collectAsState()
    val validationResult by viewModel.validationResult.collectAsState()

    val snackBarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    uiState.minAttributesMessage?.let { message ->
        coroutineScope.launch {
            uiState.shouldShowMinAttributeWarning.collectLatest {
                if (it) {
                    snackBarHostState.showSnackbar(
                        message = message,
                        duration = SnackbarDuration.Short,
                    )
                    uiState.updateMinAttributeWarning(false)
                }
            }
        }
    }

    LaunchedEffect(uiState.isOnBackPressed) {
        uiState.isOnBackPressed.collectLatest {
            manageOnBackPressed(it, focusManager, onSearchScreenUiEvent)
        }
    }

    LaunchedEffect(validationResult) {
        validationResult?.let { isValid ->
            if (isValid) {
                onSearchScreenUiEvent(SearchScreenUiEvent.OnSearchButtonClicked)
            }

            viewModel.resetValidationResult()
        }
    }

    val backgroundShape = getBackgroundShape(isLandscape)

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = {
            SnackbarHost(
                hostState = snackBarHostState,
                modifier =
                    Modifier.padding(
                        start = 8.dp,
                        top = 8.dp,
                        end = 8.dp,
                        bottom = 48.dp,
                    ),
            )
        },
    ) { paddingValues ->
        val layoutDirection = LocalLayoutDirection.current
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(color = Color.White, shape = backgroundShape)
                    .padding(
                        top = 0.dp,
                        bottom = paddingValues.calculateBottomPadding(),
                        start = paddingValues.calculateStartPadding(layoutDirection),
                        end = paddingValues.calculateEndPadding(layoutDirection),
                    ),
        ) {
            LazyColumn(
                modifier =
                    Modifier
                        .weight(1F)
                        .testTag(SEARCH_PARAMETERS_LIST_TAG),
            ) {
                if (uiState.items.isEmpty()) {
                    item {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            InfoBar(
                                modifier = Modifier.testTag("EMPTY_SEARCH_ATTRIBUTES_TEXT_TAG"),
                                text = stringResource(Res.string.empty_search_attributes_message),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = "warning",
                                        tint = AdditionalInfoItemColor.WARNING.color,
                                    )
                                },
                                textColor = AdditionalInfoItemColor.WARNING.color,
                                backgroundColor = AdditionalInfoItemColor.WARNING.color.copy(alpha = 0.1f),
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = uiState.items,
                        key = { _, fieldUiModel ->
                            fieldUiModel.uid
                        },
                    ) { index, trackerInputModel ->
                        ParameterSelectorItem(
                            modifier =
                                Modifier
                                    .testTag("SEARCH_PARAM_ITEM"),
                            model =
                                provideParameterSelectorItem(
                                    inputModel =
                                        trackerInputModel.loadOptionSetConfiguration(
                                            getOptionSetFlow = getOptionSetFlow,
                                            onOptionSetSearch = onOptionSetSearch,
                                        ),
                                    helperText = stringResource(Res.string.optional),
                                    onNextClicked = {
                                        manageOnNextClick(
                                            index,
                                            uiState.items,
                                            onTrackerInputUiEvent,
                                        )
                                    },
                                    onUiEvent = onTrackerInputUiEvent,
                                ),
                        )
                    }
                }

                if (uiState.clearSearchEnabled) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Button(
                                state =
                                    ButtonState(
                                        text = stringResource(Res.string.clear_search),
                                        style = ButtonStyle.TEXT,
                                    ),
                                onClick = {
                                    focusManager.clearFocus()
                                    onSearchScreenUiEvent(SearchScreenUiEvent.OnClearSearchButtonClicked)
                                },
                                modifier = Modifier.padding(16.dp, 24.dp, 16.dp, 8.dp),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Cancel,
                                        contentDescription = "clear search",
                                        tint = SurfaceColor.Primary,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            Button(
                state =
                    ButtonState(
                        text = stringResource(Res.string.search),
                        enabled = uiState.searchEnabled,
                        style = ButtonStyle.FILLED,
                    ),
                onClick = {
                    focusManager.clearFocus()
                    viewModel.onValidateSearch()
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp, 8.dp, 16.dp, 8.dp)
                        .testTag("SEARCH_BUTTON"),
                icon = {
                    val iconTint = getButtonColour(uiState.searchEnabled)
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "search",
                        tint = iconTint,
                    )
                },
            )
        }
    }
}

private fun manageOnBackPressed(
    it: Boolean,
    focusManager: FocusManager,
    onSearchScreenUiEvent: (SearchScreenUiEvent) -> Unit,
) {
    if (it) {
        focusManager.clearFocus()
        onSearchScreenUiEvent(SearchScreenUiEvent.OnCloseClicked)
    }
}

private fun manageOnNextClick(
    index: Int,
    items: List<TrackerInputUiState>,
    onTrackerInputUiEvent: (TrackerInputUiEvent) -> Unit,
) {
    val nextIndex = index + 1
    if (index + 1 < items.size && nextIndex < items.size) {
        val nexItemUid = items[nextIndex].uid
        onTrackerInputUiEvent(
            TrackerInputUiEvent.OnItemClick(
                nexItemUid,
            ),
        )
    }
}

fun getBackgroundShape(isLandscape: Boolean): RoundedCornerShape =
    if (isLandscape) {
        RoundedCornerShape(
            topStart = CornerSize(Radius.L),
            topEnd = CornerSize(Radius.NoRounding),
            bottomEnd = CornerSize(Radius.NoRounding),
            bottomStart = CornerSize(Radius.NoRounding),
        )
    } else {
        Shape.LargeTop
    }

fun getButtonColour(enabled: Boolean): Color =
    if (enabled) {
        TextColor.OnPrimary
    } else {
        TextColor.OnDisabledSurface
    }

const val SEARCH_PARAMETERS_LIST_TAG = "SEARCH_PARAMETERS_LIST_TAG"
