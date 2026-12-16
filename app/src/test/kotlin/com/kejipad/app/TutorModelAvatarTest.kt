package com.kejipad.app

import com.kejipad.app.model.SavedModelProfile
import com.kejipad.app.ui.components.SchemeBadgeKind
import com.kejipad.app.ui.components.resolveSchemeBadgeKind
import com.kejipad.app.ui.components.tutorSchemeBadgeKind
import org.junit.Assert.assertEquals
import org.junit.Test

class TutorModelAvatarTest {
    @Test
    fun schemeOptionsKeepTheirOriginalProviderMapping() {
        val profile = SavedModelProfile("1", "学习", "llm", "https://dashscope.aliyuncs.com", "", "qwen3.8-flash")
        assertEquals(SchemeBadgeKind.QWEN, resolveSchemeBadgeKind(profile, "llm"))
        assertEquals(SchemeBadgeKind.ASR, resolveSchemeBadgeKind(profile, "asr"))
        assertEquals(SchemeBadgeKind.RELAY, resolveSchemeBadgeKind(
            profile.copy(baseUrl = "https://deeprelay.example/v1", model = "deepseek-v4-pro"), "llm"
        ))
    }

    @Test
    fun actualRouteOutranksTheLabelWhenTheModelFallsBackOrChanges() {
        val fallback = resolveSchemeBadgeKind(endpoint = "https://dashscope.aliyuncs.com", modelId = "qwen-vl")
        assertEquals(SchemeBadgeKind.QWEN, tutorSchemeBadgeKind(fallback, "deepseek-v4-pro 方案"))
        assertEquals(SchemeBadgeKind.DEEPSEEK, tutorSchemeBadgeKind(
            resolveSchemeBadgeKind(modelId = "deepseek-flash"), "qwen3.8-flash 方案"
        ))
        assertEquals(SchemeBadgeKind.CUSTOM, tutorSchemeBadgeKind(
            resolveSchemeBadgeKind(endpoint = "https://custom.example", modelId = "another-model"), "qwen3.8-flash 方案"
        ))
    }

    @Test
    fun historyOnlyBrandsUnambiguousModelIdentifiers() {
        assertEquals(SchemeBadgeKind.QWEN, tutorSchemeBadgeKind(null, " qwen3.8-flash 方案 "))
        assertEquals(SchemeBadgeKind.DEEPSEEK, tutorSchemeBadgeKind(null, "deepseek-v4-pro"))
        for (label in listOf(null, "", "模型未记录", "DeepSeek 复习", "qwen-plus-deepseek")) {
            assertEquals(SchemeBadgeKind.CUSTOM, tutorSchemeBadgeKind(null, label))
        }
    }
}
