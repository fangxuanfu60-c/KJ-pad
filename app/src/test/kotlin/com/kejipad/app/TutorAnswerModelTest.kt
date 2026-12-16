package com.kejipad.app

import com.kejipad.app.ai.ClassroomAskClient
import com.kejipad.app.ai.SlideVisionClient
import com.kejipad.app.ai.resolveAnswerModelLabel
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.SavedModelProfile
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TutorAnswerModelTest {
    @Test
    fun storedModelLabelSurvivesReloadWhileOldTurnsRemainUnlabeled() {
        val old = InClassQaEntry(id = "old", timeSec = 0, question = "旧问题")
        val known = old.copy(id = "new", answerModelLabel = "Vision Flash", sourceNoteIds = listOf("note"))
        val session = AiStudySession("s", "演示", "", listOf(old, known))
        val note = ClassNote("note", "物理", "振动", "", "", aiStudySessions = listOf(session))
        val persisted = AppRepository.noteToJson(note)
        val serializedTurns = persisted.getJSONArray("aiStudySessions").getJSONObject(0).getJSONArray("turns")
        assertFalse(serializedTurns.getJSONObject(0).has("answerModelLabel"))
        val restored = AppRepository.jsonToNote(JSONObject(persisted.toString())).aiStudySessions.single().turns
        assertNull(restored[0].answerModelLabel)
        assertEquals("Vision Flash", restored[1].answerModelLabel)
        assertEquals(listOf("note"), restored[1].sourceNoteIds)
    }

    @Test
    fun aSavedDisplayNameOnlyAppliesToItsExactRoutedModelAndEndpoint() {
        val base = "https://example.com/v1"
        val saved = SavedModelProfile("1", "阅读模型", "llm", base, "", "model-pro")
        assertEquals("阅读模型", resolveAnswerModelLabel("model-pro", "$base/", null, listOf(saved)))
        assertEquals("model-flash", resolveAnswerModelLabel("model-flash", base, saved, listOf(saved)))
        assertEquals("model-pro", resolveAnswerModelLabel("model-pro", "https://other.example/v1", saved, listOf(saved)))
        assertEquals("model-pro", resolveAnswerModelLabel("model-pro", base, null, listOf(saved, saved.copy(id = "2"))))
        assertNull(resolveAnswerModelLabel(null, base, saved, listOf(saved)))
    }

    @Test
    fun visionRouteHonorsAnIndependentModelAndTheOfficialTextOnlyFallback() {
        val original = AppSettings(deepseekModel = "deepseek-v4-pro")
        assertEquals("deepseek-flash", SlideVisionClient.resolveVisionEndpoint(original).third)
        assertEquals("image-model", SlideVisionClient.resolveVisionEndpoint(original.copy(
            visionBaseUrl = "https://vision.example/v1", visionModel = "image-model"
        )).third)
    }

    @Test
    fun streamingUsesServerReportedModelAndJsonFallsBackToTheActualSentModel() = runBlocking {
        val observed = mutableListOf<String>()
        val outgoing = mutableListOf<String>()
        suspend fun ask(media: String, data: String): String? {
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                val bytes = Buffer()
                request.body?.writeTo(bytes)
                outgoing.add(JSONObject(bytes.readUtf8()).getString("model"))
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", media)
                    .body(data.toResponseBody(media.toMediaType()))
                    .build()
            }.build()
            return ClassroomAskClient.streamClassroomAskWithDeepSeek(
                question = "解释这个现象", courseName = "物理", keywords = "",
                lectureContext = "", history = emptyList(),
                settings = AppSettings(deepseekBaseUrl = "https://example.com/v1",
                    deepseekApiKey = "test", deepseekModel = ""),
                enableWebSearch = false, httpClientFactory = { client },
                onAnswerModel = { observed.add(it) }
            ).getOrThrow().answerModelId
        }
        assertEquals("served-model", ask("text/event-stream", listOf(
            """data: {"model":"served-model","choices":[{"delta":{"content":"示例"}}]}""",
            "data: [DONE]"
        ).joinToString("\n") + "\n"))
        assertEquals("deepseek-flash", ask("application/json", """{"model":null,"choices":[{"message":{"content":"示例"}}]}"""))
        assertEquals("json-model", ask("application/json", """{"model":"json-model","choices":[{"message":{"content":"示例"}}]}"""))
        assertEquals(listOf("deepseek-flash", "deepseek-flash", "deepseek-flash"), outgoing)
        assertEquals(listOf("deepseek-flash", "served-model", "deepseek-flash", "deepseek-flash", "json-model"), observed)
    }
}
