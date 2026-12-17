package com.kejipad.app

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kejipad.app.storage.visibleLibrarySelection
import com.kejipad.app.ui.LibraryBatchActions
import com.kejipad.app.ui.LibraryBatchFileRow
import com.kejipad.app.ui.theme.KeJiPadTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LibraryBatchControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pickingThenFilteringSharesOnlyVisibleFilesAndCanExit() {
        var sent = emptyList<String>()
        compose.setContent {
            KeJiPadTheme {
                var visible by remember { mutableStateOf(listOf("虚构讲义", "虚构录音")) }
                var selected by remember { mutableStateOf(emptySet<String>()) }
                var open by remember { mutableStateOf(true) }
                val active = visibleLibrarySelection(selected, visible)
                Column {
                    androidx.compose.material3.Button(onClick = { visible = listOf("虚构讲义") }) {
                        androidx.compose.material3.Text("切换筛选")
                    }
                    if (open) {
                        LibraryBatchActions(active.size, active.size == visible.size, visible.isNotEmpty(),
                            busy = false, onToggleVisible = { selected = visible.toSet() },
                            onShare = { sent = active }, onExport = {}, onClose = { open = false })
                        visible.forEach { name ->
                            LibraryBatchFileRow(name, "测试", name in active, true) {
                                selected = if (name in selected) selected - name else selected + name
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("批量分享").assertIsNotEnabled()
        compose.onNodeWithText("全选当前列表").performClick()
        compose.onNodeWithText("已选 2 项").assertIsDisplayed()
        compose.onNodeWithText("切换筛选").performClick()
        compose.onNodeWithText("已选 1 项").assertIsDisplayed()
        compose.onNodeWithText("批量分享").performClick()
        compose.runOnIdle { assertEquals(listOf("虚构讲义"), sent) }
        compose.onNodeWithText("退出多选").performClick()
        compose.onNodeWithText("批量分享").assertDoesNotExist()
    }
}
