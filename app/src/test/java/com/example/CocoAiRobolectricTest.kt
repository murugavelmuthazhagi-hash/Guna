package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.AssistantMode
import com.example.data.PlannerTask
import com.example.data.TaskCategory
import com.example.data.TaskPriority
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.CocoAiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CocoAiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appMetadataAndConfigResourcesArePopulated() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("COCO AI", context.getString(R.string.app_name))
        assertEquals("Your AI. Your World.", context.getString(R.string.tagline))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun enumSafeFallbacksReturnDefaultsOnUnknownValues() {
        assertEquals(AssistantMode.CHAT, AssistantMode.fromRaw("UNKNOWN"))
        assertEquals(AssistantMode.STUDY, AssistantMode.fromRaw("STUDY"))
        assertEquals(TaskCategory.PERSONAL, TaskCategory.fromRaw(null))
        assertEquals(TaskPriority.MEDIUM, TaskPriority.fromRaw("URGENT"))
    }

    @Test
    fun homeScreenDisplaysLogoTaglineAndAllFeatureActionsWork() {
        var openedChatMode: AssistantMode? = null
        var openedVoice = false
        var openedImageCreator = false
        var openedPlanner = false
        var openedHistory = false
        var openedSettings = false

        val sampleTask = PlannerTask(
            id = "t1",
            title = "Review physics chapter",
            dueDateText = "Today",
            dueTimeText = "05:00 PM",
            completed = false
        )

        composeTestRule.setContent {
            CocoAiTheme {
                HomeScreen(
                    userName = "Alex Rivera",
                    pendingTaskCount = 1,
                    nextTask = sampleTask,
                    recentConversation = null,
                    conversationCount = 0,
                    onOpenChat = { mode, _, _ -> openedChatMode = mode },
                    onOpenVoice = { openedVoice = true },
                    onOpenImageCreator = { openedImageCreator = true },
                    onOpenPlanner = { openedPlanner = true },
                    onOpenHistory = { openedHistory = true },
                    onOpenSettings = { openedSettings = true },
                    onQuickPrompt = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("COCO AI").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your AI. Your World.").assertIsDisplayed()

        val listNode = composeTestRule.onNodeWithTag("home_lazy_column")

        listNode.performScrollToNode(hasTestTag("feature_card_ai_chat"))
        composeTestRule.onNodeWithTag("feature_card_ai_chat").performClick()
        assertEquals(AssistantMode.CHAT, openedChatMode)

        listNode.performScrollToNode(hasTestTag("feature_card_study"))
        composeTestRule.onNodeWithTag("feature_card_study").performClick()
        assertEquals(AssistantMode.STUDY, openedChatMode)

        listNode.performScrollToNode(hasTestTag("feature_card_coding"))
        composeTestRule.onNodeWithTag("feature_card_coding").performClick()
        assertEquals(AssistantMode.CODING, openedChatMode)

        listNode.performScrollToNode(hasTestTag("feature_card_voice"))
        composeTestRule.onNodeWithTag("feature_card_voice").performClick()
        assertTrue(openedVoice)

        listNode.performScrollToNode(hasTestTag("feature_card_image"))
        composeTestRule.onNodeWithTag("feature_card_image").performClick()
        assertTrue(openedImageCreator)

        listNode.performScrollToNode(hasTestTag("feature_card_planner"))
        composeTestRule.onNodeWithTag("feature_card_planner").performClick()
        assertTrue(openedPlanner)

        listNode.performScrollToNode(hasTestTag("feature_card_history"))
        composeTestRule.onNodeWithTag("feature_card_history").performClick()
        assertTrue(openedHistory)

        listNode.performScrollToNode(hasTestTag("feature_card_settings"))
        composeTestRule.onNodeWithTag("feature_card_settings").performClick()
        assertTrue(openedSettings)

        listNode.performScrollToNode(hasTestTag("home_next_task_card"))
        composeTestRule.onNodeWithTag("home_next_task_card").assertIsDisplayed()
    }
}
