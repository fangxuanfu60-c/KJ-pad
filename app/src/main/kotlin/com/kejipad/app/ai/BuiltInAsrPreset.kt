package com.kejipad.app.ai

import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.SavedModelProfile

/** Public preset parameters only; each new profile requires an explicitly entered key. */
internal object BuiltInAsrPreset {
    const val NAME = "百炼 Qwen Audio 3.1 · 分段识别"
    const val BASE_URL = "https://dashscope.aliyuncs.com/api/v1"
    const val MODEL = "qwen-audio-3.1-asr-flash-filetrans"
    const val LIVE_MODE = "chunk_http"

    fun saveAsProfile(settings: AppSettings, id: String, apiKey: String): AppSettings {
        val key = apiKey.trim()
        require(key.isNotEmpty())
        require(id.isNotBlank() && settings.savedModelProfiles.none { it.id == id })
        val usedNames = settings.savedModelProfiles.filter { it.targetType == "asr" }.map { it.name }.toSet()
        var name = NAME
        var suffix = 2
        while (name in usedNames) name = "$NAME (${suffix++})"
        val profile = SavedModelProfile(id = id, name = name, targetType = "asr",
            baseUrl = BASE_URL, apiKey = key, model = MODEL, liveAsrMode = LIVE_MODE)
        return settings.copy(savedModelProfiles = settings.savedModelProfiles + profile)
    }
}
