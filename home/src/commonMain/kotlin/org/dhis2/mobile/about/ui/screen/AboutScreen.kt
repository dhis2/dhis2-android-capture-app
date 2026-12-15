package org.dhis2.mobile.about.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.about.ui.state.AboutScreenState
import org.dhis2.mobile.about.ui.viewmodel.AboutViewModel
import org.dhis2.mobile.commons.clipboard.copyText
import org.dhis2.mobile.commons.clipboard.systemShowsCopyConfirmation
import org.dhis2.mobile.commons.links.tryOpenUri
import org.dhis2.mobile.commons.resources.open_link_error
import org.dhis2.mobile.commons.ui.DHIS2SnackBarHost
import org.dhis2.mobile.home.resources.Res
import org.dhis2.mobile.home.resources.about_available_on_device
import org.dhis2.mobile.home.resources.about_available_org_units
import org.dhis2.mobile.home.resources.about_build
import org.dhis2.mobile.home.resources.about_community_of_practice
import org.dhis2.mobile.home.resources.about_copy_details
import org.dhis2.mobile.home.resources.about_data_sets
import org.dhis2.mobile.home.resources.about_details_copied
import org.dhis2.mobile.home.resources.about_developed_by
import org.dhis2.mobile.home.resources.about_developers
import org.dhis2.mobile.home.resources.about_legal_and_credits
import org.dhis2.mobile.home.resources.about_licence
import org.dhis2.mobile.home.resources.about_licence_name
import org.dhis2.mobile.home.resources.about_org_units
import org.dhis2.mobile.home.resources.about_privacy_policy
import org.dhis2.mobile.home.resources.about_programs
import org.dhis2.mobile.home.resources.about_questions
import org.dhis2.mobile.home.resources.about_sdk
import org.dhis2.mobile.home.resources.about_server
import org.dhis2.mobile.home.resources.about_source_code
import org.dhis2.mobile.home.resources.about_this_app
import org.dhis2.mobile.home.resources.about_this_install
import org.dhis2.mobile.home.resources.about_user
import org.dhis2.mobile.home.resources.about_version
import org.dhis2.mobile.home.resources.about_view_org_units
import org.dhis2.mobile.home.resources.about_whats_supported
import org.dhis2.mobile.home.resources.button_done
import org.dhis2.mobile.home.resources.ic_org_unit_tree
import org.hisp.dhis.mobile.ui.designsystem.component.AdditionalInfoItem
import org.hisp.dhis.mobile.ui.designsystem.component.Button
import org.hisp.dhis.mobile.ui.designsystem.component.ButtonState
import org.hisp.dhis.mobile.ui.designsystem.component.ButtonStyle
import org.hisp.dhis.mobile.ui.designsystem.component.ListCard
import org.hisp.dhis.mobile.ui.designsystem.component.ListCardTitleModel
import org.hisp.dhis.mobile.ui.designsystem.component.OrgBottomSheet
import org.hisp.dhis.mobile.ui.designsystem.component.menu.MenuItem
import org.hisp.dhis.mobile.ui.designsystem.component.menu.MenuItemData
import org.hisp.dhis.mobile.ui.designsystem.component.menu.MenuTrailingElement
import org.hisp.dhis.mobile.ui.designsystem.component.state.rememberAdditionalInfoColumnState
import org.hisp.dhis.mobile.ui.designsystem.component.state.rememberListCardState
import org.hisp.dhis.mobile.ui.designsystem.theme.Border
import org.hisp.dhis.mobile.ui.designsystem.theme.DHIS2Theme
import org.hisp.dhis.mobile.ui.designsystem.theme.Spacing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.dhis2.mobile.commons.resources.Res as CommonsRes

private const val INSTALL_DETAILS_CLIP_LABEL = "DHIS2 install details"

const val ABOUT_SCREEN_TAG = "ABOUT_SCREEN"
const val ABOUT_THIS_INSTALL_CARD_TAG = "ABOUT_THIS_INSTALL_CARD"
const val ABOUT_AVAILABLE_ON_DEVICE_CARD_TAG = "ABOUT_AVAILABLE_ON_DEVICE_CARD"
const val ABOUT_THIS_APP_CARD_TAG = "ABOUT_THIS_APP_CARD"
const val ABOUT_LEGAL_AND_CREDITS_CARD_TAG = "ABOUT_LEGAL_AND_CREDITS_CARD"
const val ABOUT_COPY_DETAILS_BUTTON_TAG = "ABOUT_COPY_DETAILS_BUTTON"
const val ABOUT_VIEW_ORG_UNITS_TAG = "ABOUT_VIEW_ORG_UNITS"
const val ABOUT_SUPPORTED_ITEM_TAG = "ABOUT_SUPPORTED_ITEM"
const val ABOUT_PRIVACY_POLICY_ITEM_TAG = "ABOUT_PRIVACY_POLICY_ITEM"
const val ABOUT_SOURCE_CODE_ITEM_TAG = "ABOUT_SOURCE_CODE_ITEM"
const val ABOUT_COMMUNITY_OF_PRACTICE_ITEM_TAG = "ABOUT_COMMUNITY_OF_PRACTICE_ITEM"

/** Never shown: these cards are never in a loading state, but ListCard requires one. */
private val noSyncProgressItem = AdditionalInfoItem(value = "")

/**
 * Content of the About screen: details of this install, what is available on the device, links
 * about the app, and legal information. The top bar is provided by the host.
 */
@Composable
fun AboutScreen(
    viewmodel: AboutViewModel,
    onDisplayPrivacyPolicy: () -> Unit,
) {
    val state by viewmodel.aboutScreenState.collectAsState()
    val clipboard = LocalClipboard.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackBarHostState = remember { SnackbarHostState() }
    val copiedMessage = stringResource(Res.string.about_details_copied)
    val linkErrorMessage = stringResource(CommonsRes.string.open_link_error)
    var displayOrgBottomSheet by remember { mutableStateOf(false) }
    val orgUnitsTree by viewmodel.orgUnitsTree.collectAsState()

    val openLink: (String) -> Unit = { url ->
        if (!uriHandler.tryOpenUri(url)) {
            scope.launch { snackBarHostState.showReplacingCurrent(linkErrorMessage) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AboutContent(
            state = state,
            onCopyBuildDetails = { details ->
                scope.launch {
                    clipboard.copyText(details, label = INSTALL_DETAILS_CLIP_LABEL)
                    // Android 13+ confirms copies itself; Android's guidance is not to add a second message.
                    if (!systemShowsCopyConfirmation()) {
                        snackBarHostState.showReplacingCurrent(copiedMessage)
                    }
                }
            },
            onDisplayPrivacyPolicy = onDisplayPrivacyPolicy,
            onSupportedDetailsClicked = { openLink(AboutLinks.WHATS_SUPPORTED) },
            onDisplaySourceCode = { openLink(AboutLinks.SOURCE_CODE) },
            onDisplayCoP = { openLink(AboutLinks.COMMUNITY_OF_PRACTICE) },
            onViewAllOrgUnits = {
                viewmodel.loadOrgUnits()
                displayOrgBottomSheet = true
            },
        )
        DHIS2SnackBarHost(
            hostState = snackBarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        if (displayOrgBottomSheet) {
            OrgBottomSheet(
                title = stringResource(Res.string.about_org_units),
                subtitle = stringResource(Res.string.about_available_org_units, state.serverDetails.availableOrgUnits),
                headerTextAlignment = TextAlign.Start,
                doneButtonText = stringResource(Res.string.button_done),
                doneButtonIcon = Icons.Default.Done,
                orgTreeItems = orgUnitsTree,
                onSearch = viewmodel::filterOrgUnits,
                onDismiss = {
                    displayOrgBottomSheet = false
                    viewmodel.clearSearch()
                },
                onItemClick = {
                    // no-op
                },
                onItemSelected = { _, _ ->
                    // no-op
                },
                onDone = {
                    displayOrgBottomSheet = false
                    viewmodel.clearSearch()
                },
            )
        }
    }
}

@Composable
private fun AboutContent(
    state: AboutScreenState,
    onCopyBuildDetails: (details: String) -> Unit,
    onDisplayPrivacyPolicy: () -> Unit,
    onSupportedDetailsClicked: () -> Unit,
    onDisplaySourceCode: () -> Unit,
    onDisplayCoP: () -> Unit,
    onViewAllOrgUnits: () -> Unit,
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
        AvailableOnDeviceCard(state.serverDetails, onViewAllOrgUnits)
        AboutThisAppCard(
            onSupportedDetailsClicked = onSupportedDetailsClicked,
            onDisplayPrivacyPolicy = onDisplayPrivacyPolicy,
            onDisplaySourceCode = onDisplaySourceCode,
        )
        LegalAndCreditsCard(onDisplayCoP)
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
private fun AvailableOnDeviceCard(
    serverDetails: ServerDetails,
    onViewAllOrgUnits: () -> Unit,
) {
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
                AdditionalInfoItem(
                    key = stringResource(Res.string.about_org_units),
                    value = serverDetails.availableOrgUnits.toString(),
                    isConstantItem = true,
                    truncate = false,
                ),
            ),
    ) {
        Button(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.Spacing8)
                    .testTag(ABOUT_VIEW_ORG_UNITS_TAG),
            state =
                ButtonState(
                    text = stringResource(Res.string.about_view_org_units),
                    style = ButtonStyle.TONAL,
                ),
            icon = {
                Icon(
                    painter = painterResource(Res.drawable.ic_org_unit_tree),
                    contentDescription = null,
                    tint = DHIS2Theme.colorScheme.primary,
                )
            },
            onClick = onViewAllOrgUnits,
        )
    }
}

/** ListCard has no content slot, so the links are drawn in its action button slot. */
@Composable
private fun AboutThisAppCard(
    onSupportedDetailsClicked: () -> Unit,
    onDisplayPrivacyPolicy: () -> Unit,
    onDisplaySourceCode: () -> Unit,
) {
    AboutCard(
        title = stringResource(Res.string.about_this_app),
        testTag = ABOUT_THIS_APP_CARD_TAG,
    ) {
        Column(Modifier.padding(top = Spacing.Spacing4)) {
            LinkItem(
                label = stringResource(Res.string.about_whats_supported),
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                showDivider = true,
                testTag = ABOUT_SUPPORTED_ITEM_TAG,
                onClick = onSupportedDetailsClicked,
            )
            LinkItem(
                label = stringResource(Res.string.about_privacy_policy),
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                showDivider = true,
                testTag = ABOUT_PRIVACY_POLICY_ITEM_TAG,
                onClick = onDisplayPrivacyPolicy,
            )
            LinkItem(
                label = stringResource(Res.string.about_source_code),
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                testTag = ABOUT_SOURCE_CODE_ITEM_TAG,
                onClick = onDisplaySourceCode,
            )
        }
    }
}

/** Licence and developers as additional info; the Questions link in the action button slot. */
@Composable
private fun LegalAndCreditsCard(onDisplayCoP: () -> Unit) {
    AboutCard(
        title = stringResource(Res.string.about_legal_and_credits),
        testTag = ABOUT_LEGAL_AND_CREDITS_CARD_TAG,
        additionalInfo =
            listOf(
                infoItem(
                    stringResource(Res.string.about_licence),
                    stringResource(Res.string.about_licence_name),
                ),
                infoItem(
                    stringResource(Res.string.about_developed_by),
                    stringResource(Res.string.about_developers),
                ),
            ),
    ) {
        LinkItem(
            label = stringResource(Res.string.about_questions),
            supportingText = stringResource(Res.string.about_community_of_practice),
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            testTag = ABOUT_COMMUNITY_OF_PRACTICE_ITEM_TAG,
            onClick = onDisplayCoP,
        )
    }
}

/**
 * Design system ListCard with a primary-coloured title, [additionalInfo] as key-value rows and
 * [content] drawn in the card's action button slot. The card itself does nothing when clicked.
 */
@Composable
private fun AboutCard(
    title: String,
    testTag: String,
    additionalInfo: List<AdditionalInfoItem> = emptyList(),
    content: (@Composable () -> Unit)? = null,
) {
    // TODO: replace with the design system InfoCard component (ANDROAPP-8018).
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

@Composable
private fun LinkItem(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    supportingText: String? = null,
    showDivider: Boolean = false,
) {
    MenuItem(
        modifier =
            Modifier
                // TODO should be removed when InfoCard is implemented.
                .horizontalBleed(Spacing.Spacing12)
                .testTag(testTag),
        menuItemData =
            MenuItemData(
                id = testTag,
                label = label,
                supportingText = supportingText,
                trailingElement = MenuTrailingElement.Icon(icon),
            ),
        onItemClick = { onClick() },
    )
    if (showDivider) {
        HorizontalDivider(
            modifier = Modifier.padding(vertical = Spacing.Spacing8),
            thickness = Border.Thin,
            color = DHIS2Theme.extendedColors.outlineMedium,
        )
    }
}

/** Widens the element by [bleed] on each side, drawing it past its parent's horizontal padding. */
private fun Modifier.horizontalBleed(bleed: Dp): Modifier =
    // TODO should be removed when InfoCard is implemented.
    layout { measurable, constraints ->
        val bleedPx = bleed.roundToPx()
        val placeable =
            measurable.measure(
                if (constraints.hasBoundedWidth) {
                    constraints.copy(
                        minWidth = constraints.minWidth + 2 * bleedPx,
                        maxWidth = constraints.maxWidth + 2 * bleedPx,
                    )
                } else {
                    constraints
                },
            )
        layout(placeable.width - 2 * bleedPx, placeable.height) {
            placeable.place(-bleedPx, 0)
        }
    }

/** Shows [message], dismissing the snackbar on screen so repeated taps don't queue copies. */
private suspend fun SnackbarHostState.showReplacingCurrent(message: String) {
    currentSnackbarData?.dismiss()
    showSnackbar(message)
}

@Preview
@Composable
private fun AboutContentPreview() {
    DHIS2Theme {
        Column(Modifier.background(DHIS2Theme.colorScheme.background)) {
            AboutContent(
                state = AboutScreenState(),
                onCopyBuildDetails = {},
                onDisplayPrivacyPolicy = {},
                onSupportedDetailsClicked = {},
                onDisplaySourceCode = {},
                onDisplayCoP = {},
                onViewAllOrgUnits = {},
            )
        }
    }
}
