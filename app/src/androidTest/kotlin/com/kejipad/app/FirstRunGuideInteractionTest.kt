package com.kejipad.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kejipad.app.ui.FirstRunGuideSettingsCard
import com.kejipad.app.ui.theme.KeJiPadTheme
import org.junit.Rule
import org.junit.Test

class FirstRunGuideInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun settingsCanReplaySkipAndCompleteGuide() {
        compose.setContent { KeJiPadTheme { FirstRunGuideSettingsCard() } }
        compose.onNodeWithText("重看引导").performClick()
        compose.onNodeWithText("先把课表放进来").assertIsDisplayed()
        compose.onNodeWithText("跳过").performClick()
        compose.onNodeWithText("先把课表放进来").assertDoesNotExist()

        compose.onNodeWithText("重看引导").performClick()
        compose.onNodeWithText("继续").performClick()
        compose.onNodeWithText("上课时手动开录").assertIsDisplayed()
        compose.onNodeWithText("上一步").performClick()
        compose.onNodeWithText("先把课表放进来").assertIsDisplayed()
        repeat(2) { compose.onNodeWithText("继续").performClick() }
        compose.onNodeWithText("课后回看这一节").assertIsDisplayed()
        compose.onNodeWithText("开始使用").performClick()
        compose.onNodeWithText("重看引导").assertIsDisplayed()
    }
}
