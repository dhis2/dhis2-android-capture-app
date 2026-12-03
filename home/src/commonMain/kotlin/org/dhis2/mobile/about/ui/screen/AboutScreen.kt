package org.dhis2.mobile.about.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.about.ui.state.AboutScreenState
import org.dhis2.mobile.about.ui.viewmodel.AboutViewModel
import org.dhis2.mobile.home.resources.Res
import org.dhis2.mobile.home.resources.about_available_on_device
import org.dhis2.mobile.home.resources.about_build
import org.dhis2.mobile.home.resources.about_copy_details
import org.dhis2.mobile.home.resources.about_data_sets
import org.dhis2.mobile.home.resources.about_org_units
import org.dhis2.mobile.home.resources.about_programs
import org.dhis2.mobile.home.resources.about_sdk
import org.dhis2.mobile.home.resources.about_server
import org.dhis2.mobile.home.resources.about_this_install
import org.dhis2.mobile.home.resources.about_user
import org.dhis2.mobile.home.resources.about_version
import org.hisp.dhis.mobile.ui.designsystem.component.AdditionalInfoItem
import org.hisp.dhis.mobile.ui.designsystem.component.Button
import org.hisp.dhis.mobile.ui.designsystem.component.ButtonState
import org.hisp.dhis.mobile.ui.designsystem.component.ButtonStyle
import org.hisp.dhis.mobile.ui.designsystem.component.ListCard
import org.hisp.dhis.mobile.ui.designsystem.component.ListCardTitleModel
import org.hisp.dhis.mobile.ui.designsystem.component.state.rememberAdditionalInfoColumnState
import org.hisp.dhis.mobile.ui.designsystem.component.state.rememberListCardState
import org.hisp.dhis.mobile.ui.designsystem.theme.DHIS2Theme
import org.hisp.dhis.mobile.ui.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

const val ABOUT_SCREEN_TAG = "ABOUT_SCREEN"
const val ABOUT_THIS_INSTALL_CARD_TAG = "ABOUT_THIS_INSTALL_CARD"
const val ABOUT_AVAILABLE_ON_DEVICE_CARD_TAG = "ABOUT_AVAILABLE_ON_DEVICE_CARD"
const val ABOUT_COPY_DETAILS_BUTTON_TAG = "ABOUT_COPY_DETAILS_BUTTON"

/** Never shown: these cards are never in a loading state, but ListCard requires one. */
private val noSyncProgressItem = AdditionalInfoItem(value = "")

/**
 * Content of the About screen: details of this install and what is available on the device. The
 * top bar is provided by the host.
 */
@Composable
fun AboutScreen(viewmodel: AboutViewModel) {
    val state by viewmodel.aboutScreenState.collectAsState()

    AboutContent(
        state = state,
        onCopyBuildDetails = {},
    )
}

@Composable
private fun AboutContent(
    state: AboutScreenState,
    onCopyBuildDetails: (details: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.Spacing8)
                .testTag(ABOUT_SCREEN_TAG),
        verticalArrangement = Arrangement.spacedBy(Spacing.Spacing8),
    ) {
        ThisInstallCard(state.serverDetails, onCopyBuildDetails)
        AvailableOnDeviceCard(state.serverDetails)
    }
}

@Composable
private fun ThisInstallCard(
    serverDetails: ServerDetails,
    onCopyBuildDetails: (details: String) -> Unit,
) {
    val rows = installDetailRows(serverDetails)

    AboutCard(
        title = stringResource(Res.string.about_this_install),
        testTag = ABOUT_THIS_INSTALL_CARD_TAG,
        additionalInfo = rows.map { (key, value) -> infoItem(key, value) },
    ) {
        Button(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.Spacing8)
                    .testTag(ABOUT_COPY_DETAILS_BUTTON_TAG),
            state =
                ButtonState(
                    text = stringResource(Res.string.about_copy_details),
                    style = ButtonStyle.TONAL,
                ),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = DHIS2Theme.colorScheme.primary,
                )
            },
            onClick = { onCopyBuildDetails(installDetailsText(rows)) },
        )
    }
}

/** Rows of the "This install" card, as (label, value); also the text that "Copy details" copies. */
@Composable
private fun installDetailRows(serverDetails: ServerDetails): List<Pair<String, String>> {
    val appVersion =
        with(serverDetails.appVersion) {
            commitHash?.let { "$versionNumber ($it)" } ?: versionNumber
        }
    val sdkVersion =
        with(serverDetails.sdkVersion) { snapshot?.let { "$versionNumber ($it)" } ?: versionNumber }
    return listOf(
        stringResource(Res.string.about_version) to appVersion,
        stringResource(Res.string.about_sdk) to sdkVersion,
        stringResource(Res.string.about_build) to serverDetails.build,
        stringResource(Res.string.about_server) to serverDetails.server,
        stringResource(Res.string.about_user) to serverDetails.user,
    )
}

/** One "Label: value" line per row, e.g. "Version: 3.6.0 (abc1234)". */
internal fun installDetailsText(rows: List<Pair<String, String>>): String =
    rows.joinToString(separator = "\n") { (key, value) -> "$key: $value" }

@Composable
private fun AvailableOnDeviceCard(serverDetails: ServerDetails) {
    AboutCard(
        title = stringResource(Res.string.about_available_on_device),
        testTag = ABOUT_AVAILABLE_ON_DEVICE_CARD_TAG,
        additionalInfo =
            listOf(
                infoItem(
                    stringResource(Res.string.about_programs),
                    serverDetails.availablePrograms.toString(),
                ),
                infoItem(
                    stringResource(Res.string.about_data_sets),
                    serverDetails.availableDataSets.toString(),
                ),
                // ListCard trims keys wider than half the card, so this row has no key.
                AdditionalInfoItem(
                    key = stringResource(Res.string.about_org_units),
                    value = serverDetails.availableOrgUnits.toString(),
                    isConstantItem = true,
                    truncate = false,
                ),
            ),
    )
}

/**
 * Design system ListCard with a primary-coloured title, [additionalInfo] as key-value rows and
 * [content] drawn in the card's action button slot. The card itself does nothing when clicked.
 * TODO will be replaced by new InfoCard component in  ANDROAPP-8018
 */

@Composable
private fun AboutCard(
    title: String,
    testTag: String,
    additionalInfo: List<AdditionalInfoItem> = emptyList(),
    content: (@Composable () -> Unit)? = null,
) {
    ListCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(testTag),
        listCardState =
            rememberListCardState(
                title =
                    ListCardTitleModel(
                        text = title,
                        color = DHIS2Theme.colorScheme.primary,
                        modifier = Modifier.padding(start = Spacing.Spacing16),
                    ),
                additionalInfoColumnState =
                    rememberAdditionalInfoColumnState(
                        additionalInfoList = additionalInfo,
                        syncProgressItem = noSyncProgressItem,
                        minItemsToShow = additionalInfo.size,
                    ),
            ),
        actionButton = content,
        onCardClick = {},
    )
}

/** Key-value row*/
private fun infoItem(
    key: String,
    value: String,
) = AdditionalInfoItem(
    key = key,
    value = value,
    isConstantItem = true,
    truncate = false,
)

@Preview
@Composable
private fun AboutContentPreview() {
    DHIS2Theme {
        Column(Modifier.background(DHIS2Theme.colorScheme.background)) {
            AboutContent(
                state = AboutScreenState(),
                onCopyBuildDetails = {},
            )
        }
    }
}
