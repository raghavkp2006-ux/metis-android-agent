package dev.metis.agent

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.metis.agent.presentation.navigation.AgentApp
import dev.metis.agent.presentation.navigation.ShellViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComposerDraftProcessDeathTest {
    @get:Rule(order = 0) val isolatedState = IsolatedAppStateRule()
    @get:Rule(order = 1) val composeRule = createAndroidComposeRule<DesignSystemTestActivity>()

    @Test
    fun composerRestoresUnsentDraftAfterSavedInstanceStateRestore() {
        val handle = SavedStateHandle()
        val model = ShellViewModel(handle)
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { AgentApp(viewModel = model) }
        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithTag("welcome_start").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("welcome_start").performClick()
        }
        val draft = "Synthetic draft restored after process death"
        composeRule.onNodeWithTag("composer_input").performTextInput(draft)
        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("composer_input").assertIsDisplayed().assertTextContains(draft)
        // The locally restored draft is reconciled back into the shell snapshot after restoration.
        assertEquals(draft, composeRule.runOnIdle { model.uiState.value.draft })
    }
}
