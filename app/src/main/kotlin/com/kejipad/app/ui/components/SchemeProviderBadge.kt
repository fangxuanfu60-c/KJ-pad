package com.kejipad.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kejipad.app.R
import com.kejipad.app.model.SavedModelProfile

internal enum class SchemeBadgeKind { QWEN, DEEPSEEK, RELAY, ASR, CUSTOM }

internal fun resolveSchemeBadgeKind(profile: SavedModelProfile, targetType: String): SchemeBadgeKind =
    resolveSchemeBadgeKind(profile.name, profile.baseUrl, profile.model, targetType)

internal fun resolveSchemeBadgeKind(
    schemeName: String = "",
    endpoint: String = "",
    modelId: String = "",
    targetType: String = "llm"
): SchemeBadgeKind {
    val signal = "$schemeName $endpoint $modelId".lowercase()
    return when {
        targetType == "asr" -> SchemeBadgeKind.ASR
        signal.contains("deeprelay") -> SchemeBadgeKind.RELAY
        signal.contains("deepseek") -> SchemeBadgeKind.DEEPSEEK
        signal.contains("千问") || signal.contains("qwen") || signal.contains("dashscope") || signal.contains("maas.aliyuncs") -> SchemeBadgeKind.QWEN
        else -> SchemeBadgeKind.CUSTOM
    }
}

private val historicalModelId = Regex("""(?:qwen(?:[0-9][a-z0-9]*)?|deepseek)(?:[._-][a-z0-9]+)+""")

/** Do not guess from the current scheme or a freely named historical profile. */
internal fun tutorSchemeBadgeKind(actualRoute: SchemeBadgeKind?, storedLabel: String?): SchemeBadgeKind {
    if (actualRoute != null) return actualRoute
    val id = storedLabel?.trim()?.removeSuffix("方案")?.trimEnd()?.lowercase()
    if (id == null || !historicalModelId.matches(id)) return SchemeBadgeKind.CUSTOM
    return when {
        id.startsWith("qwen") && !id.contains("deepseek") -> SchemeBadgeKind.QWEN
        id.startsWith("deepseek") && !id.contains("qwen") -> SchemeBadgeKind.DEEPSEEK
        else -> SchemeBadgeKind.CUSTOM
    }
}

@Composable
internal fun SchemeProviderBadge(
    kind: SchemeBadgeKind,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    brandSize: Dp = 30.dp,
    glyphSize: Dp = 26.dp
) {
    val brand = when (kind) {
        SchemeBadgeKind.QWEN -> R.drawable.kj_model_qwen
        SchemeBadgeKind.DEEPSEEK -> R.drawable.kj_model_deepseek
        else -> null
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (brand != null) {
            Image(painterResource(brand), contentDescription = null, modifier = Modifier.size(brandSize))
        } else {
            Icon(
                when (kind) {
                    SchemeBadgeKind.RELAY -> Icons.Outlined.Hub
                    SchemeBadgeKind.ASR -> Icons.Outlined.GraphicEq
                    else -> Icons.Outlined.Tune
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(glyphSize)
            )
        }
    }
}

@Composable
internal fun TutorModelAvatar(kind: SchemeBadgeKind) {
    val colors = MaterialTheme.colorScheme
    val brand = kind == SchemeBadgeKind.QWEN || kind == SchemeBadgeKind.DEEPSEEK
    // Preserve the original artwork. A small light well keeps saturated logos legible on OLED.
    val backing = if (brand && colors.surface.luminance() < .25f) Color(0xFFDEE5F5)
    else colors.surfaceContainerHighest
    SchemeProviderBadge(
        kind = kind,
        modifier = Modifier.background(backing, CutCornerShape(topStart = 2.dp, topEnd = 6.dp, bottomEnd = 2.dp, bottomStart = 2.dp)),
        size = 26.dp,
        brandSize = 19.dp,
        glyphSize = 16.dp
    )
}
