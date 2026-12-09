package com.kejipad.app

import com.kejipad.app.ai.DashScopeRealtimeAsrStream
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.ai.RealtimeAsrEvent
import com.kejipad.app.model.AppSettings
import com.kejipad.app.service.ClassRecordingService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashScopeAsrCodecTest {

    @Test
    fun routesDashScopeFileTransEvenWithCompatibleModeUrl() {
        assertTrue(
            DeepSeekAndAsrClient.shouldUseDashScopeFileTrans(
                "https://dashscope.aliyuncs.com/compatible-mode/v1",
                "qwen-audio-3.1-asr-flash-filetrans"
            )
        )
        assertTrue(
            DeepSeekAndAsrClient.shouldUseDashScopeFileTrans(
                "https://dashscope.aliyuncs.com/api/v1",
                "qwen-audio-3.1-asr-flash-filetrans"
            )
        )
        assertFalse(
            DeepSeekAndAsrClient.shouldUseDashScopeFileTrans(
                "https://dashscope.aliyuncs.com/compatible-mode/v1",
                "qwen3-asr-flash"
            )
        )
        assertEquals(
            "https://dashscope.aliyuncs.com",
            DeepSeekAndAsrClient.resolveDashScopeOrigin("https://dashscope.aliyuncs.com/compatible-mode/v1")
        )
        assertEquals(
            "https://dashscope-intl.aliyuncs.com",
            DeepSeekAndAsrClient.resolveDashScopeOrigin("https://dashscope-intl.aliyuncs.com/api/v1/services/audio/asr/transcription")
        )
    }

    @Test
    fun parsesDashScopeTranscriptionJsonWithSentenceTimestamps() {
        val sampleJson = """
            {
              "file_url": "oss://dashscope-instant/demo.wav",
              "transcripts": [
                {
                  "channel_id": 0,
                  "text": "hello world，这里是阿里巴巴语音实验室。下面我们讲生态红线。",
                  "sentences": [
                    { "begin_time": 600, "end_time": 3810, "text": "hello world，这里是阿里巴巴语音实验室。" },
                    { "begin_time": 12400, "end_time": 16200, "text": "下面我们讲生态红线。" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val segs = DeepSeekAndAsrClient.parseDashScopeTranscriptionJson(sampleJson)
        assertEquals(2, segs.size)
        assertEquals(0, segs[0].timeSec)
        assertEquals("hello world，这里是阿里巴巴语音实验室。", segs[0].text)
        assertEquals(12, segs[1].timeSec)
        assertEquals("下面我们讲生态红线。", segs[1].text)
    }

    @Test
    fun parsesDashScopeRealtimeWsEventsAndStreamRouting() {
        assertEquals(
            "wss://dashscope.aliyuncs.com/api-ws/v1/inference",
            DashScopeRealtimeAsrStream.resolveRealtimeWsUrl("https://dashscope.aliyuncs.com/compatible-mode/v1")
        )
        assertEquals(
            "wss://dashscope-intl.aliyuncs.com/api-ws/v1/inference",
            DashScopeRealtimeAsrStream.resolveRealtimeWsUrl("https://dashscope-intl.aliyuncs.com/api/v1")
        )

        val started = DashScopeRealtimeAsrStream.parseRealtimeEvent(
            """{"header":{"task_id":"t1","event":"task-started"},"payload":{}}"""
        )
        assertTrue(started is RealtimeAsrEvent.TaskStarted)

        val partial = DashScopeRealtimeAsrStream.parseRealtimeEvent(
            """{"header":{"event":"result-generated"},"payload":{"output":{"sentence":{"begin_time":1500,"end_time":2100,"text":"今天讲多源","sentence_end":false}}}}"""
        ) as RealtimeAsrEvent.ResultGenerated
        assertFalse(partial.sentenceEnd)
        assertEquals(1500L, partial.beginTimeMs)
        assertEquals("今天讲多源", partial.text)

        val finalEvt = DashScopeRealtimeAsrStream.parseRealtimeEvent(
            """{"header":{"event":"result-generated"},"payload":{"output":{"sentence":{"begin_time":1500,"end_time":4800,"text":"今天讲多源影像配准。","sentence_end":true}}}}"""
        ) as RealtimeAsrEvent.ResultGenerated
        assertTrue(finalEvt.sentenceEnd)
        assertEquals("今天讲多源影像配准。", finalEvt.text)

        val failed = DashScopeRealtimeAsrStream.parseRealtimeEvent(
            """{"header":{"event":"task-failed","error_code":"400","error_message":"bad audio"}}"""
        ) as RealtimeAsrEvent.TaskFailed
        assertEquals("400", failed.code)

        val wsSettings = AppSettings(
            asrBaseUrl = "https://dashscope.aliyuncs.com/api/v1",
            asrApiKey = "sk-test",
            liveAsrMode = "dashscope_ws"
        )
        assertTrue(ClassRecordingService.shouldUseRealtimeWsStream(wsSettings))
        assertFalse(ClassRecordingService.shouldUseRealtimeWsStream(wsSettings.copy(liveAsrMode = "chunk_http")))
        assertFalse(ClassRecordingService.shouldUseRealtimeWsStream(wsSettings.copy(asrBaseUrl = "https://api.openai.com/v1")))
    }
}
