package com.kejipad.app.ai

import com.kejipad.app.model.SavedModelProfile
import org.json.JSONObject

internal fun cleanAnswerModelText(value: String?): String? = value?.trim()?.takeIf {
    it.isNotEmpty() && !it.equals("null", ignoreCase = true) &&
        it.length <= 128 && it.none { char -> char.isISOControl() }
}

internal fun JSONObject.responseAnswerModelId(): String? = cleanAnswerModelText(opt("model") as? String)

/** Reuse a name only for a profile that matches both the routed model and its endpoint. */
internal fun resolveAnswerModelLabel(
    modelId: String?,
    requestBase: String,
    selected: SavedModelProfile?,
    savedProfiles: List<SavedModelProfile>
): String? {
    val id = cleanAnswerModelText(modelId) ?: return null
    val base = requestBase.trim().trimEnd('/')
    fun SavedModelProfile.matches() = targetType == "llm" &&
        model.trim() == id && baseUrl.trim().trimEnd('/') == base && base.isNotBlank()
    val named = selected?.takeIf { it.matches() } ?: savedProfiles.singleOrNull { it.matches() }
    return cleanAnswerModelText(named?.name) ?: id
}
