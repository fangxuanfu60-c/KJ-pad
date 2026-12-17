package com.kejipad.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.ui.CourseLecturePromptSelector
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CourseLecturePromptSelectorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun choosesWeeklyPreferenceAndClearsOnlyThatWeekWithoutStartingRecorder() {
        val before = RecordingSessionManager.state.value
        val choices = mutableListOf<Pair<String?, Int?>>()
        compose.setContent {
            var recurring by remember { mutableStateOf<String?>(null) }
            var exception by remember { mutableStateOf<String?>(null) }
            MaterialTheme {
                CourseLecturePromptSelector("synthetic", 4, recurring, exception, PromptDefaults.BUILT_IN_PRESETS) { id, week ->
                    choices += id to week
                    if (week == null) recurring = id else exception = id
                }
            }
        }
        compose.onNodeWithTag("course-prompt-recurring").performClick()
        compose.onNodeWithText("组会").performClick()
        compose.onNodeWithTag("course-prompt-exception").performClick()
        compose.onNodeWithText("实验课").performClick()
        compose.onNodeWithTag("course-prompt-exception").performClick()
        compose.onNodeWithText("跟随每周").performClick()
        compose.runOnIdle {
            assertEquals(listOf("builtin_meeting" to null, "builtin_practicum" to 4, null to 4), choices)
            assertEquals(before, RecordingSessionManager.state.value)
        }
    }
}
