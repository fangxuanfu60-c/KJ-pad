package com.kejipad.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.ui.notes.DerivedLectureDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DerivedLectureDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun legacyDefaultIsExplicitAndSwitchOnlySerializesOneTimeChoice() {
        val note = ClassNote("fake", "合成课", "旧笔记", "2026-09-28", "")
        var choice = ""
        compose.setContent {
            MaterialTheme {
                DerivedLectureDialog(note, "both", PromptDefaults.BUILT_IN_PRESETS, onDismiss = {},
                    onSubmit = { choice = it })
            }
        }
        compose.onNodeWithText("历史模板未知 · 默认听课").assertIsSelected()
        compose.onNodeWithText("组会").performClick()
        compose.onNodeWithText("生成并另存").performClick()
        compose.runOnIdle { assertEquals("preset:builtin_meeting", choice) }
    }
}
