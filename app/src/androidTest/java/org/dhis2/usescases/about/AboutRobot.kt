package org.dhis2.usescases.about

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import org.dhis2.BuildConfig
import org.dhis2.common.BaseRobot
import org.dhis2.mobile.about.ui.screen.ABOUT_AVAILABLE_ON_DEVICE_CARD_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_COMMUNITY_OF_PRACTICE_ITEM_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_COPY_DETAILS_BUTTON_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_LEGAL_AND_CREDITS_CARD_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_PRIVACY_POLICY_ITEM_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_SCREEN_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_SOURCE_CODE_ITEM_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_SUPPORTED_ITEM_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_THIS_APP_CARD_TAG
import org.dhis2.mobile.about.ui.screen.ABOUT_THIS_INSTALL_CARD_TAG

fun aboutRobot(
    composeTestRule: ComposeContentTestRule,
    aboutBody: AboutRobot.() -> Unit,
) {
    AboutRobot(composeTestRule).apply {
        aboutBody()
    }
}

/**
 * Each About section is a design system InfoCard. The card is not clickable, so it does not merge
 * its children: its title, key-value rows and link rows are separate nodes under the card's tag,
 * checked in the unmerged tree.
 */
class AboutRobot(
    private val composeTestRule: ComposeContentTestRule,
) : BaseRobot() {

    @OptIn(ExperimentalTestApi::class)
    fun waitForAboutScreen() {
        composeTestRule.waitUntilExactlyOneExists(hasTestTag(ABOUT_SCREEN_TAG), TIMEOUT)
    }

    fun checkThisInstallCard() {
        checkCardShows(
            ABOUT_THIS_INSTALL_CARD_TAG,
            "This install",
            "Version:",
            BuildConfig.VERSION_NAME,
            "SDK:",
            BuildConfig.SDK_VERSION.substringBefore('-'),
            "Build:",
            "Server:",
            "User:",
        )
        composeTestRule
            .onNodeWithTag(ABOUT_COPY_DETAILS_BUTTON_TAG)
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasText("Copy details"))
    }

    fun checkAvailableOnDeviceCard() {
        checkCardShows(
            ABOUT_AVAILABLE_ON_DEVICE_CARD_TAG,
            "Available on this device",
            "Programs:",
            "Data sets:",
            "Org units (data capture)",
        )
    }

    fun checkAboutThisAppCard() {
        checkCardShows(ABOUT_THIS_APP_CARD_TAG, "About this app")
        checkLinkShows(ABOUT_SUPPORTED_ITEM_TAG, "What's supported on mobile")
        checkLinkShows(ABOUT_PRIVACY_POLICY_ITEM_TAG, "Privacy policy")
        checkLinkShows(ABOUT_SOURCE_CODE_ITEM_TAG, "Source code on GitHub")
    }

    fun checkLegalAndCreditsCard() {
        checkCardShows(
            ABOUT_LEGAL_AND_CREDITS_CARD_TAG,
            "Legal and credits",
            "Licence:",
            "GNU GPL v3.0",
            "Developed by:",
            "DHIS2 · University of Oslo",
        )
        checkLinkShows(ABOUT_COMMUNITY_OF_PRACTICE_ITEM_TAG, "Questions")
        checkLinkShows(ABOUT_COMMUNITY_OF_PRACTICE_ITEM_TAG, "DHIS2 Community of Practice · Mobile")
    }

    /** Scrolls the card into view and checks each of [texts] is in one of its child nodes. */
    private fun checkCardShows(
        cardTag: String,
        vararg texts: String,
    ) {
        val card =
            composeTestRule
                .onNodeWithTag(cardTag, useUnmergedTree = true)
                .performScrollTo()
                .assertIsDisplayed()
        texts.forEach { card.assert(hasAnyDescendant(hasText(it, substring = true))) }
    }

    /** Scrolls the link row into view and checks one of its texts contains [text]. */
    private fun checkLinkShows(
        itemTag: String,
        text: String,
    ) {
        composeTestRule
            .onNodeWithTag(itemTag, useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasText(text, substring = true)))
    }
}
