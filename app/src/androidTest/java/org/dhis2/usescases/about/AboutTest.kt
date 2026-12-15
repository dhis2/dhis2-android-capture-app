package org.dhis2.usescases.about

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.dhis2.lazyActivityScenarioRule
import org.dhis2.usescases.BaseTest
import org.dhis2.usescases.main.MainActivity
import org.dhis2.usescases.main.MainScreenType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AboutTest : BaseTest() {

    @get:Rule
    val rule = lazyActivityScenarioRule<MainActivity>(launchActivity = false)

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun shouldShowAboutScreenWhenOpened() {
        startActivity()

        aboutRobot(composeTestRule) {
            waitForAboutScreen()
            checkThisInstallCard()
            checkAvailableOnDeviceCard()
            checkAboutThisAppCard()
            checkLegalAndCreditsCard()
        }
    }

    private fun startActivity() {
        rule.launch(
            MainActivity.intent(
                ApplicationProvider.getApplicationContext(),
                MainScreenType.About,
            )
        )
    }
}
