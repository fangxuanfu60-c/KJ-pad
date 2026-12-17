package com.kejipad.app

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kejipad.app.model.ClassNote
import com.kejipad.app.ui.DateScope
import com.kejipad.app.ui.LectureRange
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LectureDateScopeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun pendingLessonDateAndResetUseTheDateFilterChip() {
        val notes = listOf(
            ClassNote("old", "测试", "旧课记录", "2026-09-08 14:00", ""),
            ClassNote("confirmed", "测试", "已定日期的记录", "2026-10-01 14:00", "", lessonDate = "2026-09-08")
        )
        compose.setContent {
            MaterialTheme {
                var range by remember { mutableStateOf(LectureRange()) }
                Column {
                    DateScope(range) { range = it }
                    notes.filter { range.contains(it, "2026-09-07") }.forEach { Text(it.title) }
                }
            }
        }

        compose.onNodeWithText("全部时间 ▾").performClick()
        compose.onNodeWithText("日期待确认").performClick()
        compose.onNodeWithText("日期待确认 ▾").assertIsSelected()
        compose.onNodeWithText("旧课记录").assertIsDisplayed()
        compose.onNodeWithText("已定日期的记录").assertDoesNotExist()

        compose.onNodeWithText("日期待确认 ▾").performClick()
        compose.onNodeWithText("全部时间").performClick()
        compose.onNodeWithText("旧课记录").assertIsDisplayed()
        compose.onNodeWithText("已定日期的记录").assertIsDisplayed()
    }
}
