package dev.metis.agent

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.metis.agent.presentation.navigation.RequestViewModel
import dev.metis.agent.presentation.navigation.Workspace
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationShellTest {
    @get:Rule(order = 0) val isolatedState = IsolatedAppStateRule()
    @get:Rule(order = 1) val composeRule = createAndroidComposeRule<MainActivity>()
    @Before fun welcome() { composeRule.enterFrontend() }

    @Test fun chatIsDefaultAndEveryWorkspaceKeepsGlobalComposer() {
        composeRule.onNodeWithText("Ask METIS").assertIsDisplayed()
        composeRule.onNodeWithTag("send_request").assertDoesNotExist()
        Workspace.entries.forEach { workspace ->
            composeRule.navigateWorkspace(workspace.name)
            if (workspace == Workspace.CHAT) composeRule.onNodeWithText("Plan my day").assertIsDisplayed()
            else composeRule.onNodeWithTag("screen_title").assertTextContains(workspace.title)
            composeRule.onNodeWithTag("composer_input").assertIsDisplayed()
        }
    }

    @Test fun progressReflectsEditsAfterReopening() {
        val repository = PersonalStorage.repository(composeRule.activity)
        val day = java.time.LocalDate.now()
        kotlinx.coroutines.runBlocking {
            val block = dev.metis.agent.domain.storage.ScheduleBlock("progress", day.dayOfWeek.value,
                540, 600, "Reading lab", dev.metis.agent.domain.storage.ScheduleKind.LAB, true)
            repository.timetable.replaceSchedule(listOf(block), emptyList())
        }
        composeRule.onNodeWithContentDescription("Progress").performClick()
        fun waitForText(text: String) {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            }
        }
        waitForText("Reading lab")
        composeRule.onNodeWithText("Done").performScrollTo().performClick()
        waitForText("1 done   /   0 skipped   /   0 left")
        composeRule.onNodeWithText("Skipped").performScrollTo().performClick()
        waitForText("0 done   /   1 skipped   /   0 left")
        composeRule.onNodeWithContentDescription("Home").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Progress").performClick()
        waitForText("0 done   /   1 skipped   /   0 left")
        composeRule.onNodeWithText("Skipped").performScrollTo().performClick()
        waitForText("0 done   /   0 skipped   /   1 left")
        composeRule.onNodeWithText("Weekly review").performScrollTo().assertIsDisplayed()
    }

    @Test fun swipingSuggestionsMovesBothWaysWithoutSubmitting() {
        val deck = composeRule.onNodeWithTag("suggestion_deck")
        composeRule.onNodeWithText("Plan my day").assertIsDisplayed()
        deck.performTouchInput { swipeLeft() }
        composeRule.onNodeWithText("What should I do?").assertIsDisplayed()
        deck.performTouchInput { swipeRight() }
        composeRule.onNodeWithText("Plan my day").assertIsDisplayed()
        composeRule.onNodeWithTag("send_request").assertDoesNotExist()
        composeRule.onNodeWithTag("request_result").assertDoesNotExist()
    }

    @Test fun sidebarSearchFiltersAndOpensWorkspace() {
        composeRule.onNodeWithTag("open_navigation").performClick()
        composeRule.onNodeWithContentDescription("Search").performClick()
        composeRule.onNodeWithTag("sidebar_search").performTextInput("mem")
        composeRule.onNodeWithTag("workspace_PLAN").assertDoesNotExist()
        composeRule.onNodeWithTag("workspace_MEMORY").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("screen_title").assertTextContains("Memory")
    }

    @Test fun draftSurvivesWorkspaceNavigationAndRotation() {
        composeRule.onNodeWithTag("composer_input").performTextInput("Synthetic unsent draft")
        composeRule.navigateWorkspace("MEMORY")
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("composer_input").assertTextContains("Synthetic unsent draft")
        composeRule.navigateWorkspace("CHAT")
        composeRule.onNodeWithTag("composer_input").assertTextContains("Synthetic unsent draft")
    }

    @Test fun typedDraftIsSubmittedAndClearedWithoutLoss() {
        val draft = "Synthetic draft submitted without loss"
        composeRule.onNodeWithTag("composer_input").performTextInput(draft)
        composeRule.onNodeWithTag("send_request").performClick()
        val model = composeRule.runOnIdle {
            ViewModelProvider(composeRule.activity)[RequestViewModel::class.java]
        }
        composeRule.awaitState("typed composer draft submitted") {
            model.uiState.value.turns.any { it.text == draft }
        }
        assertEquals("", composeRule.onNodeWithTag("composer_input").fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text)
        composeRule.onNodeWithTag("send_request").assertDoesNotExist()
    }

    @Test fun shortcutPrefillsWithoutSubmittingAndNewChatClearsDraft() {
        composeRule.onNodeWithText("Plan my day").performScrollTo().performClick()
        composeRule.onNodeWithTag("composer_input").assertTextContains("Plan my day")
        composeRule.onNodeWithTag("request_result").assertDoesNotExist()
        composeRule.onNodeWithTag("open_navigation").performClick()
        composeRule.onNodeWithTag("new_chat").performClick()
        composeRule.onNodeWithText("New chat", useUnmergedTree = true)
        composeRule.onNodeWithText("Starts a fresh temporary conversation.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_new_chat").performClick()
        composeRule.onNodeWithTag("send_request").assertDoesNotExist()
    }

    @Test fun submittedConversationSurvivesRotationAndWorkspaceNavigation() {
        composeRule.onNodeWithTag("composer_input").performTextInput("What should I do?")
        composeRule.onNodeWithTag("send_request").performClick()
        composeRule.awaitCondition("navigation submitted request result") {
            composeRule.onAllNodesWithTag("request_result").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.navigateWorkspace("TODAY")
        composeRule.activityRule.scenario.recreate()
        composeRule.navigateWorkspace("CHAT")
        composeRule.onNodeWithTag("request_result").performScrollTo().assertIsDisplayed()
    }
}
