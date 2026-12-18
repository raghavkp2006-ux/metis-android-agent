package dev.metis.agent

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsLicensesScreenTest {
    @get:Rule(order = 0) val isolatedState = IsolatedAppStateRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun enter() {
        compose.enterFrontend()
    }

    @Test
    fun settingsExposesOfflineOpenSourceFontLicensesDialog() {
        compose.navigateWorkspace("SETTINGS")
        compose.onNodeWithTag("open_licenses").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("licenses_dialog").assertIsDisplayed()
        compose.onNodeWithText("Plus Jakarta Sans (SIL OFL 1.1)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Instrument Serif (SIL OFL 1.1)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("close_licenses").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("licenses_dialog").assertDoesNotExist()
    }
}
