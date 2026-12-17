package com.kejipad.app.ai

import com.kejipad.app.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInAsrPresetTest {
    @Test
    fun savingPresetKeepsCurrentConfigurationAndOtherProfileKeys() {
        val current = AppSettings(asrEngineMode = "local_sherpa", asrBaseUrl = "https://other.example.invalid/v1",
            asrApiKey = "fake-active-key", asrAppId = "fake-app", asrApiSecret = "fake-secret",
            asrModel = "other", liveAsrMode = "dashscope_ws")
        val first = BuiltInAsrPreset.saveAsProfile(current, "fake-one", " fake-new-key ")
        val second = BuiltInAsrPreset.saveAsProfile(first, "fake-two", "fake-new-other-key")
        assertEquals(current, second.copy(savedModelProfiles = emptyList()))
        val profile = first.savedModelProfiles.single()
        assertEquals("fake-new-key", profile.apiKey)
        assertTrue(profile.appId.isEmpty())
        assertTrue(profile.apiSecret.isEmpty())
        assertEquals("chunk_http", profile.liveAsrMode)
        assertEquals(profile, second.savedModelProfiles.first())
        assertFalse(profile.name == second.savedModelProfiles.last().name)
        assertTrue(runCatching { BuiltInAsrPreset.saveAsProfile(current, "fake-blank", " ") }.isFailure)
    }

    @Test
    fun screenshotEndpointAndExactModelUseAsynchronousFilePayload() {
        assertTrue(CloudAsrClient.shouldUseDashScopeFileTrans(BuiltInAsrPreset.BASE_URL, BuiltInAsrPreset.MODEL))
        assertEquals("https://dashscope.aliyuncs.com", CloudAsrClient.resolveDashScopeOrigin(BuiltInAsrPreset.BASE_URL))
        val payload = CloudAsrClient.buildDashScopeFileTransPayload(BuiltInAsrPreset.MODEL, "oss://fake/clip.wav")
        assertEquals("qwen-audio-3.1-asr-flash-filetrans", payload.getString("model"))
        assertEquals("oss://fake/clip.wav", payload.getJSONObject("input").getJSONArray("file_urls").getString(0))
        assertEquals(0, payload.getJSONObject("parameters").length())
        assertFalse(payload.has("api_key"))
        assertFalse(CloudAsrClient.buildDashScopeFileTransPayload("qwen3-asr-flash-filetrans", "oss://fake/clip.wav").has("parameters"))
    }
}
