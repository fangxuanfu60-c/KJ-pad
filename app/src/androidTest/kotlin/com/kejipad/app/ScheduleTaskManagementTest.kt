package com.kejipad.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kejipad.app.ui.Assignment
import com.kejipad.app.ui.ScheduleTaskStore
import com.kejipad.app.ui.ScheduleTasksDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ScheduleTaskManagementTest {
    @get:Rule val compose = createComposeRule()

    @Test fun manualTaskCanBeCompletedReopenedAndDeletedOnlyOnConfirmation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = ScheduleTaskStore(context, "synthetic-" + UUID.randomUUID())
        val original = Assignment("fake-task", "虚构实验待办", "虚构课程", LocalDate.now().plusDays(1))
        store.save(original)
        try {
            compose.setContent {
                MaterialTheme {
                    ScheduleTasksDialog(store, listOf("虚构课程"), onOpenNoteById = {}, onClose = {})
                }
            }
            compose.onNodeWithContentDescription("管理待办").performClick()
            compose.onNodeWithText("标记完成").performClick()
            compose.onNodeWithText("查看已完成 (1)").performClick()
            compose.onNodeWithContentDescription("管理待办").performClick()
            compose.onNodeWithText("恢复未完成").performClick()
            compose.runOnIdle { assertEquals(original, store.tasks[original.id]) }
            compose.onNodeWithContentDescription("管理待办").performClick()
            compose.onNodeWithText("删除").performClick()
            compose.onNodeWithText("删除这条待办？").assertExists()
            compose.onNodeWithText("取消").performClick()
            compose.runOnIdle { assertEquals(original, store.tasks[original.id]) }
            compose.onNodeWithContentDescription("管理待办").performClick()
            compose.onNodeWithText("删除").performClick()
            compose.onNodeWithText("删除").performClick()
            compose.runOnIdle { assertFalse(original.id in store.tasks) }
        } finally {
            store.tasks[original.id]?.let(store::remove)
        }
    }
}
