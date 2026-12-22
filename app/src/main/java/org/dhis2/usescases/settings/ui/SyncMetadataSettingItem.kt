package org.dhis2.usescases.settings.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement.Absolute.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.capitalize
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import org.dhis2.BuildConfig
import org.dhis2.R
import org.dhis2.bindings.EVERY_12_HOUR
import org.dhis2.bindings.EVERY_24_HOUR
import org.dhis2.bindings.EVERY_6_HOUR
import org.dhis2.bindings.EVERY_7_DAYS
import org.dhis2.commons.Constants.TIME_MANUAL
import org.dhis2.usescases.settings.SettingItem
import org.dhis2.usescases.settings.models.MetadataSettingsViewModel
import org.hisp.dhis.mobile.ui.designsystem.component.AdditionalInfoItem
import org.hisp.dhis.mobile.ui.designsystem.component.AdditionalInfoItemColor
import org.hisp.dhis.mobile.ui.designsystem.component.Button
import org.hisp.dhis.mobile.ui.designsystem.component.ButtonState
import org.hisp.dhis.mobile.ui.designsystem.component.ButtonStyle
import org.hisp.dhis.mobile.ui.designsystem.component.DropdownItem
import org.hisp.dhis.mobile.ui.designsystem.component.InputDropDown
import org.hisp.dhis.mobile.ui.designsystem.component.InputShellState
import org.hisp.dhis.mobile.ui.designsystem.theme.TextColor

@Composable
internal fun SyncMetadataSettingItem(
    metadataSettings: MetadataSettingsViewModel,
    canInitSync: Boolean,
    isOpened: Boolean,
    onClick: () -> Unit,
    onSyncMetadataClick: () -> Unit,
    onSyncMetaPeriodChanged: (Int) -> Unit,
    context: Context = LocalContext.current,
) {
    val additionalInfoList =
        when {
            metadataSettings.syncInProgress -> {
                provideSyncInProgressInfoItems(metadataSettings.metadataSyncPeriod, context)
            }

            metadataSettings.hasErrors -> {
                provideHasErrorItems(metadataSettings.metadataSyncPeriod, context)
            }

            else -> {
                provideDefaultInfoItems(
                    metadataSettings.metadataSyncPeriod,
                    metadataSettings.lastMetadataSync,
                    metadataSettings.nextMetadataSync,
                    metadataSettings.nextSettingsSync,
                    context,
                )
            }
        }

    SettingItem(
        modifier = Modifier.testTag(SettingItem.META_SYNC.name),
        title = stringResource(id = R.string.settingsSyncMetadata),
        additionalInfoList = additionalInfoList,
        icon = Icons.Outlined.CloudSync,
        extraActions = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = spacedBy(8.dp),
            ) {
                if (metadataSettings.canEdit) {
                    val metaSyncPeriods =
                        listOf(
                            SyncMetadataPeriods.Every6Hours,
                            SyncMetadataPeriods.Every12Hours,
                            SyncMetadataPeriods.Every24Hours,
                            SyncMetadataPeriods.EveryWeek,
                            SyncMetadataPeriods.Manual,
                        )

                    val dropdownItemLabel =
                        metaSyncPeriods.map {
                            stringResource(it.label)
                        }

                    var selectedItem by
                        remember {
                            mutableStateOf(
                                DropdownItem(
                                    label =
                                        syncPeriodLabel(
                                            metadataSettings.metadataSyncPeriod,
                                            context,
                                        ),
                                ),
                            )
                        }
                    var inputSyncConfigurationState by remember {
                        mutableStateOf(InputShellState.UNFOCUSED)
                    }

                    InputDropDown(
                        modifier = Modifier.testTag(TEST_TAG_META_PERIOD),
                        title = stringResource(R.string.settingsSyncMetadata),
                        state = inputSyncConfigurationState,
                        itemCount = metaSyncPeriods.size,
                        onSearchOption = {},
                        fetchItem = { index ->
                            DropdownItem(dropdownItemLabel[index])
                        },
                        selectedItem = selectedItem,
                        onClear = { },
                        onItemSelected = { index, newItem ->
                            selectedItem = newItem
                            inputSyncConfigurationState = InputShellState.UNFOCUSED
                            onSyncMetaPeriodChanged(metaSyncPeriods[index].syncPeriod)
                        },
                        showSearchBar = false,
                        loadOptions = {},
                        showDeleteButton = false,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.syncing_period_not_editable),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Button(
                    state =
                        ButtonState(
                            text =
                                stringResource(R.string.SYNC_META)
                                    .lowercase()
                                    .capitalize(Locale.current),
                            enabled = canInitSync,
                            style = ButtonStyle.TONAL,
                        ),
                    onClick = onSyncMetadataClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        showExtraActions = isOpened,
        onClick = onClick,
    )
}

@Composable
private fun provideDefaultInfoItems(
    metadataSyncPeriod: Int,
    lastMetadataSync: String,
    nextMetadataSync: String?,
    nextSettingsSync: String?,
    context: Context,
) = buildList {
    add(
        AdditionalInfoItem(
            key = stringResource(R.string.settings_sync_period_v2),
            value = syncPeriodLabel(metadataSyncPeriod, context),
        ),
    )
    add(
        AdditionalInfoItem(
            key = stringResource(R.string.last_data_sync),
            value = lastMetadataSync,
            color = TextColor.OnSurface,
        ),
    )
    nextMetadataSync?.takeIf { BuildConfig.DEBUG }?.let {
        add(
            AdditionalInfoItem(
                key = "Next sync on",
                value = it,
                color = TextColor.OnSurface,
            ),
        )
    }
    nextSettingsSync?.takeIf { BuildConfig.DEBUG }?.let {
        add(
            AdditionalInfoItem(
                key = "Next settings sync on",
                value = it,
                color = TextColor.OnSurface,
            ),
        )
    }
}

@Composable
private fun provideHasErrorItems(
    metadataSyncPeriod: Int,
    context: Context,
) = listOf(
    AdditionalInfoItem(
        key = stringResource(R.string.settings_sync_period_v2),
        value = syncPeriodLabel(metadataSyncPeriod, context),
        isConstantItem = true,
    ),
    AdditionalInfoItem(
        value = stringResource(R.string.metadata_sync_error),
        isConstantItem = true,
        color = AdditionalInfoItemColor.ERROR.color,
    ),
)

@Composable
private fun provideSyncInProgressInfoItems(
    metadataSyncPeriod: Int,
    context: Context,
) = listOf(
    AdditionalInfoItem(
        key = stringResource(R.string.settings_sync_period_v2),
        value = syncPeriodLabel(metadataSyncPeriod, context),
        isConstantItem = true,
    ),
    AdditionalInfoItem(
        value = stringResource(R.string.syncing_configuration),
        isConstantItem = true,
    ),
)

internal sealed class SyncMetadataPeriods(
    @StringRes val label: Int,
    val syncPeriod: Int,
) {
    data object Every24Hours : SyncMetadataPeriods(R.string.a_day, EVERY_24_HOUR)

    data object Every12Hours : SyncMetadataPeriods(R.string.every_12_hours, EVERY_12_HOUR)

    data object Every6Hours : SyncMetadataPeriods(R.string.every_6_hours, EVERY_6_HOUR)

    data object EveryWeek : SyncMetadataPeriods(R.string.a_week, EVERY_7_DAYS)

    data object Manual : SyncMetadataPeriods(R.string.Manual, TIME_MANUAL)
}
