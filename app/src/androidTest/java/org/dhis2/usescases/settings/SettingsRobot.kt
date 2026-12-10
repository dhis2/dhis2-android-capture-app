package org.dhis2.usescases.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers
import org.dhis2.R
import org.dhis2.common.BaseRobot
import org.dhis2.mobile.login.authentication.TwoFASettingsActivity
import org.dhis2.usescases.reservedValue.ReservedValueActivity
import org.dhis2.usescases.settings.ui.TEST_TAG_DATA_PERIOD
import org.dhis2.usescases.settings.ui.TEST_TAG_META_PERIOD
import org.dhis2.usescases.settings.ui.TEST_TAG_SYNC_PARAMETERS_EVENT_MAX_COUNT
import org.dhis2.usescases.settings.ui.TEST_TAG_SYNC_PARAMETERS_LIMIT_SCOPE
import org.dhis2.usescases.settings.ui.TEST_TAG_SYNC_PARAMETERS_TEI_MAX_COUNT

fun settingsRobot(
    composeTestRule: ComposeTestRule,
    settingsRobot: SettingsRobot.() -> Unit
) {
    SettingsRobot(composeTestRule).apply {
        settingsRobot()
    }
}

class SettingsRobot(val composeTestRule: ComposeTestRule) : BaseRobot() {

    fun clickOnSyncData() {
        composeTestRule.onNodeWithTag(SettingItem.DATA_SYNC.name).performClick()
    }

    fun checkEditPeriodIsDisableForData() {
        composeTestRule.onNodeWithTag(SettingItem.DATA_SYNC.name)
            .assertIsDisplayed()
        composeTestRule.waitUntilDisplayed(hasText(NOT_EDIT_TEXT))
        composeTestRule.onNodeWithTag(TEST_TAG_DATA_PERIOD).assertIsNotDisplayed()
    }

    fun clickOnSyncConfiguration() {
        composeTestRule.onNodeWithTag(SettingItem.META_SYNC.name).performClick()
    }

    @OptIn(ExperimentalTestApi::class)
    fun checkEditPeriodIsDisableForConfiguration() {
        composeTestRule.onNodeWithTag(SettingItem.META_SYNC.name)
            .assertIsDisplayed()
        // The opened section changes on an IO coroutine Compose does not wait for, and the Data
        // section shows the same text: wait until only the Configuration section is open.
        composeTestRule.waitUntilDoesNotExist(
            hasText(getString(R.string.SYNC_DATA), ignoreCase = true),
            TIMEOUT,
        )
        composeTestRule.waitUntilDisplayed(hasText(getString(R.string.SYNC_META), ignoreCase = true))
        composeTestRule.waitUntilExactlyOneExists(hasText(NOT_EDIT_TEXT), TIMEOUT)
        composeTestRule.waitUntilDisplayed(hasText(NOT_EDIT_TEXT))
        composeTestRule.onNodeWithTag(TEST_TAG_META_PERIOD).assertIsNotDisplayed()
    }

    fun clickOnSyncParameters() {
        composeTestRule.onNodeWithTag(SettingItem.SYNC_PARAMETERS.name).performClick()
    }

    fun checkEditPeriodIsDisableForParameters() {
        composeTestRule.onNodeWithTag(SettingItem.SYNC_PARAMETERS.name)
            .assertIsDisplayed()
        composeTestRule.waitUntilDisplayed(hasText(SYNC_PARAMETERS_NOT_EDIT_TEXT))
        composeTestRule.onNodeWithTag(TEST_TAG_SYNC_PARAMETERS_LIMIT_SCOPE).assertIsNotDisplayed()
        composeTestRule.onNodeWithTag(TEST_TAG_SYNC_PARAMETERS_EVENT_MAX_COUNT)
            .assertIsNotDisplayed()
        composeTestRule.onNodeWithTag(TEST_TAG_SYNC_PARAMETERS_TEI_MAX_COUNT).assertIsNotDisplayed()
    }

    fun clickOnReservedValues() {
        composeTestRule.onNodeWithTag(SettingItem.RESERVED_VALUES.name).performClick()
        composeTestRule.waitForIdle()
    }

    fun clickOnManageReservedValues() {
        composeTestRule.onNode(
            hasText(getString(R.string.manage_reserved_values_button), ignoreCase = true)
        ).performClick()
        Intents.intended(IntentMatchers.hasComponent(ReservedValueActivity::class.java.name))
    }

    fun clickOnOpenSyncErrorLog() {
        composeTestRule.onNodeWithTag(SettingItem.ERROR_LOG.name).performClick()
    }

    @OptIn(ExperimentalTestApi::class)
    fun checkLogViewIsDisplayed() {
        composeTestRule.waitUntilAtLeastOneExists(
            hasTestTag(ERROR_LOG_BACK_BUTTON),
            TIMEOUT
        )
        composeTestRule.onNodeWithTag(ERROR_LOG_BACK_BUTTON).assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    fun checkTwoFAOptionIsDisplayed() {
        composeTestRule.waitUntilAtLeastOneExists(
            hasTestTag(SettingItem.TWO_FACTOR_AUTH.name),
            TIMEOUT
        )
        composeTestRule.onNodeWithTag(SettingItem.TWO_FACTOR_AUTH.name).assertIsDisplayed()
    }

    fun clickOnTwoFASettings() {
        composeTestRule.onNodeWithTag(SettingItem.TWO_FACTOR_AUTH.name).performClick()
    }

    /**
     * The 2FA item is only rendered for OAuth accounts, between the error log and the
     * BASIC-only export database item. The settings list is lazy, so both neighbours are
     * brought on screen first: if they are composed, any item between them would be too,
     * which keeps the absence assertion from passing just because the row was off-screen.
     */
    fun checkTwoFAOptionIsNotShownForBasicAccount() {
        val exportDatabaseTitle = getString(R.string.settingsExportDB)
        val settingsList = composeTestRule.onNode(
            hasScrollToNodeAction() and
                    hasAnyDescendant(hasTestTag(SettingItem.RESERVED_VALUES.name))
        )
        settingsList.performScrollToNode(hasTestTag(SettingItem.ERROR_LOG.name))
        settingsList.performScrollToNode(hasText(exportDatabaseTitle))
        composeTestRule.onNodeWithTag(SettingItem.ERROR_LOG.name).assertIsDisplayed()
        composeTestRule.onNode(hasText(exportDatabaseTitle)).assertIsDisplayed()
        composeTestRule.onNodeWithTag(SettingItem.TWO_FACTOR_AUTH.name).assertDoesNotExist()
    }

    fun checkTwoFAStatusIs(statusText: String) {
        composeTestRule.onNodeWithTag(SettingItem.TWO_FACTOR_AUTH.name)
            .assertTextContains(getString(R.string.settingTwoFA))
            .assertTextContains(statusText, substring = true)
            .assertTextContains(getString(R.string.settingTwoFADescr), substring = true)
    }

    fun checkTwoFAStatusIsHidden() {
        composeTestRule.onNodeWithTag(SettingItem.TWO_FACTOR_AUTH.name)
            .assertTextContains(getString(R.string.settingTwoFA))
        composeTestRule.onNode(hasText(getString(R.string.settingsTwoFAStatus), substring = true))
            .assertDoesNotExist()
        composeTestRule.onNode(hasText(getString(R.string.settingTwoFADescr), substring = true))
            .assertDoesNotExist()
    }

    fun checkTwoFAScreenIsDisplayed() {
        Intents.intended(IntentMatchers.hasComponent(TwoFASettingsActivity::class.java.name))
    }

    companion object {
        const val NOT_EDIT_TEXT = "Syncing period is not editable"
        const val SYNC_PARAMETERS_NOT_EDIT_TEXT = "Sync parameters are not editable"
        const val ERROR_LOG_BACK_BUTTON = "ERROR_LOG_BACK_BUTTON"
    }
}
