package com.kejipad.app.ui

import com.kejipad.app.ui.theme.KeJiAiGlyphs
import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.components.KeJiAlertDialog
import com.kejipad.app.ui.components.SchemeBadgeKind
import com.kejipad.app.ui.components.SchemeProviderBadge
import com.kejipad.app.ui.components.resolveSchemeBadgeKind
import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import com.kejipad.app.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.School
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.kejipad.app.ui.components.AiDslGenerationCard
import com.kejipad.app.ui.components.AppearanceAndReadingStudioSection
import com.kejipad.app.ui.components.LocalKeJiFeedback
import com.kejipad.app.ui.components.RemoteCameraConfigPanel
import com.kejipad.app.ui.components.showSmart
import com.kejipad.app.ui.components.showWeekMondayDatePicker
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kejipad.app.ai.BuiltInAsrPreset
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.ai.LocalSherpaAsrEngine
import com.kejipad.app.ai.OfflineDownloadPhase
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.model.PromptPreset
import com.kejipad.app.model.SavedModelProfile
import com.kejipad.app.system.OemKeepAliveHelper
import com.kejipad.app.system.OemKeepAliveProfile
import com.kejipad.app.ui.theme.KeJiLayout
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun SettingsScreen(
    onRequestMicAndNotif: () -> Unit,
    onTestAlert: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val feedback = LocalKeJiFeedback.current
    val scope = rememberCoroutineScope()
    val settings by AppRepository.settings.collectAsState()
    val slots by AppRepository.slots.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()

    var sectionIdx by rememberSaveable { mutableIntStateOf(0) }
    var aiApiSubTab by rememberSaveable { mutableIntStateOf(0) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    var dsUrl by remember(settings.deepseekBaseUrl) { mutableStateOf(settings.deepseekBaseUrl) }
    var dsKey by remember(settings.deepseekApiKey) { mutableStateOf(settings.deepseekApiKey) }
    var dsModel by remember(settings.deepseekModel) { mutableStateOf(settings.deepseekModel) }
    var visionModel by remember(settings.visionModel) { mutableStateOf(settings.visionModel) }
    var visionBaseUrl by remember(settings.visionBaseUrl) { mutableStateOf(settings.visionBaseUrl) }
    var visionApiKey by remember(settings.visionApiKey) { mutableStateOf(settings.visionApiKey) }
    var tavilyKey by remember(settings.tavilyApiKey) { mutableStateOf(settings.tavilyApiKey) }
    var preferTavily by remember(settings.preferTavilyWhenConfigured) { mutableStateOf(settings.preferTavilyWhenConfigured) }

    var asrUrl by remember(settings.asrBaseUrl) { mutableStateOf(settings.asrBaseUrl) }
    var asrKey by remember(settings.asrApiKey) { mutableStateOf(settings.asrApiKey) }
    var asrAppId by remember(settings.asrAppId) { mutableStateOf(settings.asrAppId) }
    var asrSecret by remember(settings.asrApiSecret) { mutableStateOf(settings.asrApiSecret) }
    var asrModel by remember(settings.asrModel) { mutableStateOf(settings.asrModel) }
    var asrEngineMode by remember(settings.asrEngineMode) { mutableStateOf(settings.asrEngineMode) }
    var localAsrModelDir by remember(settings.localAsrModelDir) { mutableStateOf(settings.localAsrModelDir) }
    var liveAsrMode by remember(settings.liveAsrMode) { mutableStateOf(settings.liveAsrMode) }
    var liveAsrModel by remember(settings.liveAsrModel) { mutableStateOf(settings.liveAsrModel) }

    var testingConn by remember { mutableStateOf(false) }
    var testingAsr by remember { mutableStateOf(false) }
    var llmTestStatus by remember(dsUrl,dsKey,dsModel) { mutableStateOf<Pair<Boolean,String>?>(null) }
    var asrTestStatus by remember(asrUrl,asrKey,asrModel,asrSecret,asrAppId) { mutableStateOf<Pair<Boolean, String>?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var pendingProfileTarget by remember { mutableStateOf<String?>(null) } // "llm" / "vision" / "asr"
    var profileNameDraft by remember { mutableStateOf("") }
    var newProfUrlDraft by remember { mutableStateOf("") }
    var newProfModelDraft by remember { mutableStateOf("") }
    var newProfKeyDraft by remember { mutableStateOf("") }
    var activeLlmProfileId by remember {
        mutableStateOf(
            settings.savedModelProfiles.firstOrNull {
                it.targetType == "llm" &&
                    it.baseUrl.trim() == settings.deepseekBaseUrl.trim() &&
                    it.model.trim() == settings.deepseekModel.trim() && it.apiKey.trim() == settings.deepseekApiKey.trim()
            }?.id
        )
    }
    var activeVisionProfileId by remember {
        mutableStateOf(
            settings.savedModelProfiles.firstOrNull {
                it.targetType == "vision" &&
                    it.baseUrl.trim() == settings.visionBaseUrl.trim() &&
                    it.model.trim() == settings.visionModel.trim() && it.apiKey.trim() == settings.visionApiKey.trim()
            }?.id
        )
    }
    var activeAsrProfileId by remember {
        mutableStateOf(
            settings.savedModelProfiles.firstOrNull {
                it.targetType == "asr" &&
                    it.baseUrl.trim() == settings.asrBaseUrl.trim() &&
                    it.model.trim() == settings.asrModel.trim() && it.apiKey.trim() == settings.asrApiKey.trim()
            }?.id
        )
    }
    var editingProfile by remember { mutableStateOf<SavedModelProfile?>(null) }
    var deletingProfile by remember { mutableStateOf<SavedModelProfile?>(null) }
    var editProfName by remember { mutableStateOf("") }
    var editProfUrl by remember { mutableStateOf("") }
    var editProfModel by remember { mutableStateOf("") }
    var editProfKey by remember { mutableStateOf("") }
    var editProfAppId by remember { mutableStateOf("") }
    var editProfSecret by remember { mutableStateOf("") }
    var editProfLiveMode by remember { mutableStateOf("dashscope_ws") }
    var editProfLiveModel by remember { mutableStateOf("paraformer-realtime-v2") }

    fun buildLlmDraftSettings(): AppSettings {
        val syncedProfiles = settings.savedModelProfiles.map { p ->
            when {
                p.targetType == "llm" && p.id == activeLlmProfileId &&
                    p.baseUrl.trim() == dsUrl.trim() &&
                    p.model.trim() == dsModel.trim() -> p.copy(apiKey = dsKey.trim())
                p.targetType == "vision" && p.id == activeVisionProfileId &&
                    p.baseUrl.trim() == visionBaseUrl.trim() &&
                    p.model.trim() == visionModel.trim() -> p.copy(apiKey = visionApiKey.trim())
                else -> p
            }
        }
        return settings.copy(
            deepseekBaseUrl = dsUrl.trim(),
            deepseekApiKey = dsKey.trim(),
            deepseekModel = dsModel.trim(),
            visionModel = visionModel.trim(),
            visionBaseUrl = visionBaseUrl.trim(),
            visionApiKey = visionApiKey.trim(),
            tavilyApiKey = tavilyKey.trim(),
            preferTavilyWhenConfigured = preferTavily,
            savedModelProfiles = syncedProfiles
        )
    }

    fun saveLlmSettings() {
        val draft = buildLlmDraftSettings()
        val extra = aiApiSubTab == 1
        val updated = if (extra) settings.copy(visionModel=draft.visionModel, visionApiKey=draft.visionApiKey,
            visionBaseUrl=draft.visionBaseUrl,tavilyApiKey=draft.tavilyApiKey,preferTavilyWhenConfigured=draft.preferTavilyWhenConfigured)
            else settings.copy(deepseekBaseUrl=draft.deepseekBaseUrl,deepseekApiKey=draft.deepseekApiKey,deepseekModel=draft.deepseekModel)
        val type = if (extra) "vision" else "llm"
        AppRepository.updateSettings(context,updated.copy(savedModelProfiles=settings.savedModelProfiles.map { old ->
            if (old.targetType == type) draft.savedModelProfiles.find { it.id == old.id } ?: old else old
        }),reschedule=false)
        feedback.showSmart(context, if(extra) "已保存识图与联网设置" else "已保存对话与总结设置", Toast.LENGTH_SHORT)
    }

    fun buildAsrDraftSettings(): AppSettings {
        val effLiveModel = liveAsrModel.trim().ifBlank { "paraformer-realtime-v2" }
        val syncedProfiles = settings.savedModelProfiles.map { p ->
            if (p.targetType == "asr" && p.id == activeAsrProfileId &&
                p.baseUrl.trim() == asrUrl.trim() &&
                p.model.trim() == asrModel.trim()
            ) {
                p.copy(
                    apiKey = asrKey.trim(),
                    appId = asrAppId.trim(),
                    apiSecret = asrSecret.trim(),
                    liveAsrMode = liveAsrMode,
                    liveAsrModel = effLiveModel
                )
            } else p
        }
        return settings.copy(
            asrEngineMode = asrEngineMode,
            localAsrModelDir = localAsrModelDir.trim(),
            asrBaseUrl = asrUrl.trim(),
            asrApiKey = asrKey.trim(),
            asrAppId = asrAppId.trim(),
            asrApiSecret = asrSecret.trim(),
            asrModel = asrModel.trim(),
            liveAsrMode = liveAsrMode,
            liveAsrModel = effLiveModel,
            savedModelProfiles = syncedProfiles
        )
    }

    fun saveAsrSettings() {
        AppRepository.updateSettings(context, buildAsrDraftSettings(), reschedule = false)
        feedback.showSmart(context, "已保存语音转文字 ASR 配置", Toast.LENGTH_SHORT)
    }

    val llmProfiles = settings.savedModelProfiles.filter { it.targetType == "llm" }
    val visionProfiles = settings.savedModelProfiles.filter { it.targetType == "vision" }
    val asrProfiles = settings.savedModelProfiles.filter { it.targetType == "asr" }

    var pendingSwitch by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun switchProfile(changed: Boolean, applyProfile: () -> Unit) {
        if (changed) pendingSwitch = applyProfile else applyProfile()
    }
    pendingSwitch?.let { change ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingSwitch = null },
            title = { Text("要切换方案吗？") },
            text = { Text("当前接口有未保存的修改，切换将替换这些字段。") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { pendingSwitch = null; change() }) { Text("放弃修改并切换") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pendingSwitch = null }) { Text("保留修改") } }
        )
    }

    fun applyVisionProfile(p: SavedModelProfile) {
        activeVisionProfileId = p.id
        visionBaseUrl = p.baseUrl
        visionModel = p.model
        visionApiKey = p.apiKey
        AppRepository.updateSettings(
            context,
            settings.copy(
                visionBaseUrl = p.baseUrl.trim(),
                visionModel = p.model.trim(),
                visionApiKey = p.apiKey.trim()
            ),
            reschedule = false
        )
        feedback.showSmart(context, "已切换并应用看图方案「${p.name}」", Toast.LENGTH_SHORT)
    }

    fun applyLlmProfile(p: SavedModelProfile) {
        activeLlmProfileId = p.id
        dsUrl = p.baseUrl
        dsModel = p.model
        dsKey = p.apiKey
        AppRepository.updateSettings(
            context,
            settings.copy(
                deepseekBaseUrl = p.baseUrl.trim(),
                deepseekModel = p.model.trim(),
                deepseekApiKey = p.apiKey.trim()
            )
        )
        feedback.showSmart(context, "已切换并应用大模型方案「${p.name}」", Toast.LENGTH_SHORT)
    }

    fun applyAsrProfile(p: SavedModelProfile) {
        activeAsrProfileId = p.id
        asrUrl = p.baseUrl
        asrModel = p.model
        asrKey = p.apiKey
        asrAppId = p.appId
        asrSecret = p.apiSecret
        liveAsrMode = p.liveAsrMode.ifBlank { "dashscope_ws" }
        liveAsrModel = p.liveAsrModel.ifBlank { "paraformer-realtime-v2" }
        AppRepository.updateSettings(
            context,
            settings.copy(
                asrBaseUrl = p.baseUrl.trim(),
                asrModel = p.model.trim(),
                asrApiKey = p.apiKey.trim(),
                asrAppId = p.appId.trim(),
                asrApiSecret = p.apiSecret.trim(),
                liveAsrMode = liveAsrMode,
                liveAsrModel = liveAsrModel
            )
        )
        feedback.showSmart(context, "已切换并应用语音方案「${p.name}」", Toast.LENGTH_SHORT)
    }

    fun updateProfileFromCurrent(p: SavedModelProfile) {
        val updated = when (p.targetType) {
            "llm" -> p.copy(
                baseUrl = dsUrl.trim(),
                model = dsModel.trim(),
                apiKey = dsKey.trim()
            )
            "vision" -> p.copy(
                baseUrl = visionBaseUrl.trim(),
                model = visionModel.trim(),
                apiKey = visionApiKey.trim()
            )
            else -> p.copy(
                baseUrl = asrUrl.trim(),
                model = asrModel.trim(),
                apiKey = asrKey.trim(),
                appId = asrAppId.trim(),
                apiSecret = asrSecret.trim(),
                liveAsrMode = liveAsrMode.ifBlank { "dashscope_ws" },
                liveAsrModel = liveAsrModel.trim().ifBlank { "paraformer-realtime-v2" }
            )
        }
        val updatedList = settings.savedModelProfiles.map { if (it.id == p.id) updated else it }
        val nextSettings = when (p.targetType) {
            "llm" -> settings.copy(
                deepseekBaseUrl = updated.baseUrl,
                deepseekModel = updated.model,
                deepseekApiKey = updated.apiKey,
                savedModelProfiles = updatedList
            )
            "vision" -> settings.copy(
                visionBaseUrl = updated.baseUrl,
                visionModel = updated.model,
                visionApiKey = updated.apiKey,
                savedModelProfiles = updatedList
            )
            else -> settings.copy(
                asrBaseUrl = updated.baseUrl,
                asrModel = updated.model,
                asrApiKey = updated.apiKey,
                asrAppId = updated.appId,
                asrApiSecret = updated.apiSecret,
                liveAsrMode = updated.liveAsrMode,
                liveAsrModel = updated.liveAsrModel,
                savedModelProfiles = updatedList
            )
        }
        AppRepository.updateSettings(context, nextSettings, reschedule = false)
        feedback.showSmart(context, "已更新方案「${updated.name}」", Toast.LENGTH_SHORT)
    }

    fun confirmDeleteProfile(id: String) {
        val target = settings.savedModelProfiles.firstOrNull { it.id == id }
        if (target != null) {
            deletingProfile = target
        }
    }

    fun deleteProfile(id: String) {
        if (activeLlmProfileId == id) activeLlmProfileId = null
        if (activeVisionProfileId == id) activeVisionProfileId = null
        if (activeAsrProfileId == id) activeAsrProfileId = null
        AppRepository.updateSettings(
            context,
            settings.copy(savedModelProfiles = settings.savedModelProfiles.filterNot { it.id == id }),
            reschedule = false
        )
        feedback.showSmart(context, "已移除已保存的模型方案", Toast.LENGTH_SHORT)
    }

    fun openEditProfile(p: SavedModelProfile) {
        when (p.targetType) {
            "llm" -> activeLlmProfileId = p.id
            "vision" -> activeVisionProfileId = p.id
            "asr" -> activeAsrProfileId = p.id
        }
        editingProfile = p
        editProfName = p.name
        editProfUrl = p.baseUrl
        editProfModel = p.model
        editProfKey = p.apiKey
        editProfAppId = p.appId
        editProfSecret = p.apiSecret
        editProfLiveMode = p.liveAsrMode.ifBlank { "dashscope_ws" }
        editProfLiveModel = p.liveAsrModel.ifBlank { "paraformer-realtime-v2" }
    }

    val oemProfile = remember { OemKeepAliveHelper.detectProfile() }

    val sections = listOf(
        "AI 与语音接口" to KeJiAiGlyphs.Connections,
        "外设联动与保活" to Icons.Outlined.Devices,
        "录音与课表提醒" to Icons.Outlined.Alarm,
        "外观与阅读" to Icons.Outlined.Palette,
        "提示词" to Icons.Outlined.Terminal,
        "学期数据" to Icons.Outlined.School,
        "使用帮助" to Icons.AutoMirrored.Outlined.MenuBook
    )

    @Composable
    fun RenderSectionContent() {
        when (sectionIdx) {
            0 -> Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ServicePicker(listOf("对话与总结","识图与联网","语音识别"),aiApiSubTab) { aiApiSubTab=it }
                if (aiApiSubTab != 2) {
                    LlmConfigCard(
                        extra = aiApiSubTab == 1,
                        testStatus = llmTestStatus,
                        modifier = Modifier.fillMaxWidth(),
                        dsUrl = dsUrl, onDsUrl = { dsUrl = it },
                        dsKey = dsKey, onDsKey = { dsKey = it },
                        dsModel = dsModel, onDsModel = { dsModel = it },
                        visionModel = visionModel, onVisionModel = { visionModel = it },
                        visionBaseUrl = visionBaseUrl, onVisionBaseUrl = { visionBaseUrl = it },
                        visionApiKey = visionApiKey, onVisionApiKey = { visionApiKey = it },
                        tavilyKey = tavilyKey, onTavilyKey = { tavilyKey = it },
                        preferTavily = preferTavily, onPreferTavily = { preferTavily = it },
                        profiles = llmProfiles,
                        visionProfiles = visionProfiles,
                        activeProfileId = activeLlmProfileId,
                        activeVisionProfileId = activeVisionProfileId,
                        onSaveNewProfile = {
                            profileNameDraft = "${dsModel.trim().ifBlank { "大模型" }} 方案"
                            newProfUrlDraft = dsUrl.trim()
                            newProfModelDraft = dsModel.trim()
                            newProfKeyDraft = dsKey.trim()
                            pendingProfileTarget = "llm"
                        },
                        onApplyProfile = { p -> switchProfile(dsUrl != settings.deepseekBaseUrl ||
                            dsModel != settings.deepseekModel || dsKey != settings.deepseekApiKey) { applyLlmProfile(p) } },
                        onSaveNewVisionProfile = {
                            profileNameDraft = "${visionModel.trim().ifBlank { "看图视觉" }} 方案"
                            newProfUrlDraft = visionBaseUrl.trim()
                            newProfModelDraft = visionModel.trim()
                            newProfKeyDraft = visionApiKey.trim()
                            pendingProfileTarget = "vision"
                        },
                        onApplyVisionProfile = { p -> switchProfile(visionBaseUrl != settings.visionBaseUrl ||
                            visionModel != settings.visionModel || visionApiKey != settings.visionApiKey) { applyVisionProfile(p) } },
                        onUpdateActiveProfile = ::updateProfileFromCurrent,
                        onEditProfile = ::openEditProfile,
                        onDeleteProfile = ::confirmDeleteProfile,
                        testing = testingConn,
                        onSave = ::saveLlmSettings,
                        onTest = {
                            val draft = buildLlmDraftSettings()
                            scope.launch {
                                testingConn = true
                                llmTestStatus = null
                                val res = DeepSeekAndAsrClient.testConnection(draft)
                                testingConn = false
                                llmTestStatus = res.isSuccess to ""
                                feedback.showSmart(context, res.getOrElse { "连接失败：${it.message}" }, Toast.LENGTH_LONG)
                            }
                        }
                    )
                } else {
                    AsrConfigCard(
                        modifier = Modifier.fillMaxWidth(),
                        language = settings.localAsrLanguage,
                        setLanguage = { AppRepository.updateSettings(context,settings.copy(localAsrLanguage=it),reschedule=false) },
                        asrEngineMode = asrEngineMode,
                        onAsrEngineMode = { mode ->
                            asrEngineMode = mode
                            AppRepository.updateSettings(context, settings.copy(asrEngineMode = mode, localAsrModelDir = localAsrModelDir.trim()), reschedule = false)
                        },
                        localAsrModelDir = localAsrModelDir,
                        onLocalAsrModelDir = { localAsrModelDir = it },
                        onOfflineModelReady = { dirPath ->
                            localAsrModelDir = dirPath
                            AppRepository.updateSettings(context, settings.copy(localAsrModelDir = dirPath), reschedule = false)
                        },
                        asrUrl = asrUrl, onAsrUrl = { asrUrl = it },
                        asrKey = asrKey, onAsrKey = { asrKey = it },
                        asrAppId = asrAppId, onAsrAppId = { asrAppId = it },
                        asrSecret = asrSecret, onAsrSecret = { asrSecret = it },
                        asrModel = asrModel, onAsrModel = { asrModel = it },
                        liveAsrMode = liveAsrMode, onLiveAsrMode = { liveAsrMode = it },
                        liveAsrModel = liveAsrModel, onLiveAsrModel = { liveAsrModel = it },
                        profiles = asrProfiles,
                        onSaveBuiltInAsr = { key ->
                            val saved = BuiltInAsrPreset.saveAsProfile(settings, "mp_" + java.util.UUID.randomUUID(), key)
                            AppRepository.updateSettings(context, saved, reschedule = false)
                            feedback.showSmart(context, "已保存语音方案，当前配置未切换", Toast.LENGTH_SHORT)
                        },
                        activeProfileId = activeAsrProfileId,
                        onSaveNewProfile = {
                            profileNameDraft = "${asrModel.trim().ifBlank { "语音识别" }} 方案"
                            newProfUrlDraft = asrUrl.trim()
                            newProfModelDraft = asrModel.trim()
                            newProfKeyDraft = asrKey.trim()
                            pendingProfileTarget = "asr"
                        },
                        onApplyProfile = { p -> switchProfile(asrUrl != settings.asrBaseUrl || asrModel != settings.asrModel ||
                            asrKey != settings.asrApiKey || asrAppId != settings.asrAppId || asrSecret != settings.asrApiSecret ||
                            liveAsrMode != settings.liveAsrMode || liveAsrModel != settings.liveAsrModel) { applyAsrProfile(p) } },
                        onUpdateActiveProfile = ::updateProfileFromCurrent,
                        onEditProfile = ::openEditProfile,
                        onDeleteProfile = ::confirmDeleteProfile,
                        testing = testingAsr,
                        testStatus = asrTestStatus,
                        onTest = {
                            val draft = buildAsrDraftSettings()
                            scope.launch {
                                testingAsr = true
                                asrTestStatus = null
                                val res = DeepSeekAndAsrClient.testAsrConnection(draft)
                                testingAsr = false
                                val msg = res.getOrElse { "连接失败：${it.message}" }
                                asrTestStatus = res.isSuccess to msg
                                feedback.showSmart(context, msg, Toast.LENGTH_LONG)
                            }
                        },
                        onSave = ::saveAsrSettings
                    )
                }
            }
            1 -> Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RemoteCameraConfigPanel(
                    modifier = Modifier.fillMaxWidth(),
                    settings = settings,
                    onSaveSettings = { AppRepository.updateSettings(context, it, reschedule = false) }
                )
                OemKeepAliveCard(
                    modifier = Modifier.fillMaxWidth(),
                    context = context,
                    profile = oemProfile,
                    refreshTick = refreshTick,
                    onRefresh = { refreshTick++ },
                    onRequestMicAndNotif = onRequestMicAndNotif
                )
            }
            2 -> RecordingAndScheduleCard(
                modifier = Modifier.fillMaxWidth(),
                settings = settings,
                activeSemester = activeSemester,
                slots = slots,
                onUpdateSettings = { AppRepository.updateSettings(context, it) },
                onTestAlert = onTestAlert
            )
            3 -> AppearanceAndReadingStudioSection(
                modifier = Modifier.fillMaxWidth(),
                settings = settings,
                onUpdateSettings = { AppRepository.updateSettings(context, it, reschedule = false) },
                onPreviewTimestamp = { sec ->
                    feedback.showSmart(
                        context,
                        "时间戳预览跳转：${String.format(java.util.Locale.US, "%02d:%02d", sec / 60, sec % 60)}",
                        Toast.LENGTH_SHORT
                    )
                }
            )
            4 -> Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AdvancedPromptWorkshopSection(context, settings) { AppRepository.updateSettings(context, it, reschedule = false) }
                AiDslGenerationCard(
                    settings = settings,
                    onUpdateSettings = { AppRepository.updateSettings(context, it, reschedule = false) }
                )
            }
            6 -> FirstRunGuideSettingsCard(modifier = Modifier.fillMaxWidth())
            else -> SemesterDataCard(
                modifier = Modifier.fillMaxWidth(),
                onNewSemester = { showRestoreConfirm = true },
                onClearAll = { showClearConfirm = true }
            )
        }
    }

    val details = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(sectionIdx, aiApiSubTab) { details.scrollTo(0) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= KeJiLayout.SettingsSplitMin
        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.width(212.dp).fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "设置", style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)
                        )
                        sections.forEachIndexed { idx, (title, icon) ->
                            val selected = sectionIdx == idx
                            val ink = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth().selectable(selected, role = Role.Tab) { sectionIdx = idx }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(icon, null, Modifier.size(20.dp), tint = ink)
                                    Text(title, style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = ink)
                                }
                            }
                        }
                    }
                }

                // 右侧宽敞单列设置表单
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(details)
                        .padding(28.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                        RenderSectionContent()
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sections.forEachIndexed { idx, (title, icon) ->
                        val selected = sectionIdx == idx
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { sectionIdx = idx }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val ink = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                Icon(icon, null, Modifier.size(17.dp), tint = ink)
                                Text(title, style = MaterialTheme.typography.labelMedium, color = ink)
                            }
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f).verticalScroll(details).padding(14.dp)) {
                    RenderSectionContent()
                }
            }
        }
    }

    if (showRestoreConfirm) {
        var name by remember { mutableStateOf("") }
        var day by remember { mutableStateOf("") }
        val valid = runCatching { java.time.LocalDate.parse(day.trim()).dayOfWeek.value == 1 }.getOrDefault(false)
        val semesters by AppRepository.semesters.collectAsState()
        val duplicate = semesters.any { it.name == name.trim() }
        KeJiAlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("新建空白学期") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("学期名称") }, singleLine = true, isError = duplicate, shape = RoundedCornerShape(KeJiRadius.Card))
                    if (duplicate) Text("请换一个未使用的名称")
                    ImportWeekButton(day) { day = it }
                }
            },
            confirmButton = {
                Button(enabled = valid && name.isNotBlank() && !duplicate, onClick = {
                    AppRepository.createSemester(context, name.trim(), "", day.trim())
                    showRestoreConfirm = false
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("创建并切换") }
            },
            dismissButton = { TextButton(onClick = { showRestoreConfirm = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") } }
        )
    }

    pendingProfileTarget?.let { target ->
        var showOfficialUrlMenu by remember(target) { mutableStateOf(false) }
        val officialUrlPresets = remember(target) {
            when (target) {
                "asr" -> listOf(
                    Triple("阿里百炼 千问 ASR 官方", "https://dashscope.aliyuncs.com/api/v1", "qwen3-asr-flash")
                )
                else -> listOf(
                    Triple("阿里百炼 千问官方", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
                    Triple("DeepSeek 官方", "https://api.deepseek.com/v1", "deepseek-flash")
                )
            }
        }
        KeJiAlertDialog(
            onDismissRequest = { pendingProfileTarget = null },
            title = {
                Text(
                    when (target) {
                        "llm" -> "新建大模型配置方案"
                        "vision" -> "新建独立看图方案"
                        else -> "新建 ASR 语音方案"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("保存后可在各厂商配置间一键切换（含 Base URL、模型名与 API Key）。", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = profileNameDraft,
                        onValueChange = { profileNameDraft = it },
                        label = { Text("方案名称（如：百炼千问 / DeepSeek）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showOfficialUrlMenu = true },
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = officialUrlPresets.firstOrNull { it.second == newProfUrlDraft.trim() }?.let { "官方预设：${it.first}" }
                                    ?: "选择内置官方 URL（千问 / DeepSeek）",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(
                            expanded = showOfficialUrlMenu,
                            onDismissRequest = { showOfficialUrlMenu = false }
                        ) {
                            officialUrlPresets.forEach { (label, presetUrl, defaultModel) ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            Text(presetUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = {
                                        newProfUrlDraft = presetUrl
                                        if (newProfModelDraft.isBlank() || officialUrlPresets.any { it.third == newProfModelDraft.trim() }) {
                                            newProfModelDraft = defaultModel
                                        }
                                        showOfficialUrlMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("自定义手动输入", style = MaterialTheme.typography.bodySmall) },
                                onClick = { showOfficialUrlMenu = false }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newProfUrlDraft,
                        onValueChange = { newProfUrlDraft = it },
                        label = { Text("请求地址（Base URL）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = newProfModelDraft,
                        onValueChange = { newProfModelDraft = it },
                        label = { Text("模型名称（Model）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = newProfKeyDraft,
                        onValueChange = { newProfKeyDraft = it },
                        label = { Text("API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val name = profileNameDraft.trim().ifBlank {
                        when (target) {
                            "llm" -> "自定义大模型"
                            "vision" -> "自定义看图方案"
                            else -> "自定义语音方案"
                        }
                    }
                    val effUrl = newProfUrlDraft.trim()
                    val effModel = newProfModelDraft.trim()
                    val effKey = newProfKeyDraft.trim()
                    val newProfile = when (target) {
                        "llm" -> SavedModelProfile(
                            id = "mp_${java.util.UUID.randomUUID().toString().take(8)}",
                            name = name,
                            targetType = "llm",
                            baseUrl = effUrl,
                            apiKey = effKey,
                            model = effModel
                        )
                        "vision" -> SavedModelProfile(
                            id = "mp_${java.util.UUID.randomUUID().toString().take(8)}",
                            name = name,
                            targetType = "vision",
                            baseUrl = effUrl,
                            apiKey = effKey,
                            model = effModel
                        )
                        else -> SavedModelProfile(
                            id = "mp_${java.util.UUID.randomUUID().toString().take(8)}",
                            name = name,
                            targetType = "asr",
                            baseUrl = effUrl,
                            apiKey = effKey,
                            model = effModel,
                            appId = asrAppId.trim(),
                            apiSecret = asrSecret.trim(),
                            liveAsrMode = liveAsrMode,
                            liveAsrModel = liveAsrModel.trim().ifBlank { "paraformer-realtime-v2" }
                        )
                    }
                    val updatedList = settings.savedModelProfiles.filterNot {
                        it.targetType == target && it.name == name
                    } + newProfile
                    when (target) {
                        "llm" -> activeLlmProfileId = newProfile.id
                        "vision" -> activeVisionProfileId = newProfile.id
                        "asr" -> activeAsrProfileId = newProfile.id
                    }
                    AppRepository.updateSettings(context, settings.copy(savedModelProfiles = updatedList), reschedule = false)
                    pendingProfileTarget = null
                    feedback.showSmart(context, "已保存方案「$name」", Toast.LENGTH_SHORT)
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("保存方案") }
            },
            dismissButton = {
                TextButton(onClick = { pendingProfileTarget = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    deletingProfile?.let { prof ->
        KeJiAlertDialog(
            onDismissRequest = { deletingProfile = null },
            title = { Text("移除模型方案？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "确认移除已保存方案「${prof.name}」（${prof.model.ifBlank { prof.baseUrl }}）？",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteProfile(prof.id)
                        deletingProfile = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text("确认移除") }
            },
            dismissButton = {
                TextButton(onClick = { deletingProfile = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    editingProfile?.let { prof ->
        KeJiAlertDialog(
            onDismissRequest = { editingProfile = null },
            title = { Text("编辑已保存方案（按 ID 更新）", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = editProfName,
                        onValueChange = { editProfName = it },
                        label = { Text("方案名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = editProfUrl,
                        onValueChange = { editProfUrl = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = editProfModel,
                        onValueChange = { editProfModel = it },
                        label = { Text("模型名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = editProfKey,
                        onValueChange = { editProfKey = it },
                        label = { Text("API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    if (prof.targetType == "asr") {
                        OutlinedTextField(
                            value = editProfAppId,
                            onValueChange = { editProfAppId = it },
                            label = { Text("AppID（讯飞选填）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(KeJiRadius.Card)
                        )
                        OutlinedTextField(
                            value = editProfSecret,
                            onValueChange = { editProfSecret = it },
                            label = { Text("SecretKey（讯飞选填）") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(KeJiRadius.Card)
                        )
                        OutlinedTextField(
                            value = editProfLiveModel,
                            onValueChange = { editProfLiveModel = it },
                            label = { Text("课中实时流式模型") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(KeJiRadius.Card)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updatedProfile = prof.copy(
                        name = editProfName.trim().ifBlank { prof.name },
                        baseUrl = editProfUrl.trim(),
                        model = editProfModel.trim(),
                        apiKey = editProfKey.trim(),
                        appId = editProfAppId.trim(),
                        apiSecret = editProfSecret.trim(),
                        liveAsrMode = editProfLiveMode.ifBlank { "dashscope_ws" },
                        liveAsrModel = editProfLiveModel.trim().ifBlank { "paraformer-realtime-v2" }
                    )
                    val updatedList = settings.savedModelProfiles.map {
                        if (it.id == prof.id) updatedProfile else it
                    }
                    var nextSettings = settings.copy(savedModelProfiles = updatedList)
                    when (prof.targetType) {
                        "llm" -> if (dsUrl.trim() == prof.baseUrl.trim() && dsModel.trim() == prof.model.trim()) {
                            dsUrl = updatedProfile.baseUrl
                            dsModel = updatedProfile.model
                            dsKey = updatedProfile.apiKey
                            nextSettings = nextSettings.copy(
                                deepseekBaseUrl = updatedProfile.baseUrl,
                                deepseekModel = updatedProfile.model,
                                deepseekApiKey = updatedProfile.apiKey
                            )
                        }
                        "vision" -> if (visionBaseUrl.trim() == prof.baseUrl.trim() && visionModel.trim() == prof.model.trim()) {
                            visionBaseUrl = updatedProfile.baseUrl
                            visionModel = updatedProfile.model
                            visionApiKey = updatedProfile.apiKey
                            nextSettings = nextSettings.copy(
                                visionBaseUrl = updatedProfile.baseUrl,
                                visionModel = updatedProfile.model,
                                visionApiKey = updatedProfile.apiKey
                            )
                        }
                        "asr" -> if (asrUrl.trim() == prof.baseUrl.trim() && asrModel.trim() == prof.model.trim()) {
                            asrUrl = updatedProfile.baseUrl
                            asrModel = updatedProfile.model
                            asrKey = updatedProfile.apiKey
                            asrAppId = updatedProfile.appId
                            asrSecret = updatedProfile.apiSecret
                            liveAsrMode = updatedProfile.liveAsrMode
                            liveAsrModel = updatedProfile.liveAsrModel
                            nextSettings = nextSettings.copy(
                                asrBaseUrl = updatedProfile.baseUrl,
                                asrModel = updatedProfile.model,
                                asrApiKey = updatedProfile.apiKey,
                                asrAppId = updatedProfile.appId,
                                asrApiSecret = updatedProfile.apiSecret,
                                liveAsrMode = updatedProfile.liveAsrMode,
                                liveAsrModel = updatedProfile.liveAsrModel
                            )
                        }
                    }
                    AppRepository.updateSettings(context, nextSettings, reschedule = false)
                    editingProfile = null
                    feedback.showSmart(context, "已按 ID 更新方案「${updatedProfile.name}」", Toast.LENGTH_SHORT)
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("保存修改") }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    if (showClearConfirm) {
        val target = remember { activeSemester }
        var name by remember { mutableStateOf("") }
        KeJiAlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("确认清空当前学期数据？", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("将清空「${target.name}」的课程（含未排课）与 ${target.notes.size} 篇笔记。不会移入回收站，无法撤销。")
                    OutlinedTextField(name, { name = it }, label = { Text("输入完整学期名称") }, singleLine = true, shape = RoundedCornerShape(KeJiRadius.Card))
                }
            },
            confirmButton = {
                Button(
                    enabled = target.id == activeSemester.id && name.isNotBlank() && name == target.name,
                    onClick = {
                        if (target.id != AppRepository.activeSemester.value.id) return@Button
                        showClearConfirm = false
                        AppRepository.clearAllCoursesAndNotes(context)
                        feedback.showSmart(context, "已清空当前学期课程与笔记", Toast.LENGTH_SHORT)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }
}

@Composable
private fun LlmConfigCard(
    modifier: Modifier,
    extra: Boolean,
    testStatus: Pair<Boolean,String>?,
    dsUrl: String,
    onDsUrl: (String) -> Unit,
    dsKey: String,
    onDsKey: (String) -> Unit,
    dsModel: String,
    onDsModel: (String) -> Unit,
    visionModel: String,
    onVisionModel: (String) -> Unit,
    visionBaseUrl: String,
    onVisionBaseUrl: (String) -> Unit,
    visionApiKey: String,
    onVisionApiKey: (String) -> Unit,
    tavilyKey: String,
    onTavilyKey: (String) -> Unit,
    preferTavily: Boolean,
    onPreferTavily: (Boolean) -> Unit,
    profiles: List<SavedModelProfile>,
    visionProfiles: List<SavedModelProfile>,
    activeProfileId: String?,
    activeVisionProfileId: String?,
    onSaveNewProfile: () -> Unit,
    onApplyProfile: (SavedModelProfile) -> Unit,
    onSaveNewVisionProfile: () -> Unit,
    onApplyVisionProfile: (SavedModelProfile) -> Unit,
    onUpdateActiveProfile: (SavedModelProfile) -> Unit,
    onEditProfile: (SavedModelProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    testing: Boolean,
    onSave: () -> Unit,
    onTest: () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        var showEditConfig by rememberSaveable { mutableStateOf(false) }

        val activeLlmProfile = profiles.firstOrNull { it.id == activeProfileId }
            ?: profiles.firstOrNull { dsUrl.trim() == it.baseUrl.trim() && dsModel.trim() == it.model.trim() && dsKey.trim() == it.apiKey.trim() }
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!extra) {
                ServiceHeader("对话与总结", if (dsKey.isBlank()) "添加密钥后可使用 AI 陪学、课堂整理和命题" else dsModel.ifBlank { "尚未指定模型" } + "  ·  已填写密钥",
                    testing,onTest,testStatus)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text("模型方案", Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                    TextButton(onClick=onSaveNewProfile) { Text("＋ 新建方案") }
                    TextButton(onClick={ showEditConfig=!showEditConfig }) { Text(if(showEditConfig) "收起参数" else "配置接口") }
                }
            ApiSchemeListSection(
                profiles = profiles,
                activeProfileId = activeProfileId,
                activeBaseUrl = dsUrl,
                activeModel = dsModel,
                isCustomActive = activeLlmProfile == null,
                customSummary = dsModel.trim().ifBlank { dsUrl.trim() }.ifBlank { "手动配置 API 地址与密钥" },
                targetType = "llm",
                onApply = onApplyProfile,
                onEdit = onEditProfile,
                onDelete = onDeleteProfile,
                onCustomRowClick = { showEditConfig = true }
            )

            AnimatedVisibility(visible = showEditConfig) {
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Container),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("对话接口",style=MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = dsUrl,
                                onValueChange = onDsUrl,
                                label = { Text("Base URL") },
                                placeholder = { Text("https://api.deepseek.com/v1") },
                                singleLine = true,
                                modifier = Modifier.weight(1.15f),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                            OutlinedTextField(
                                value = dsModel,
                                onValueChange = onDsModel,
                                label = { Text("模型名称") },
                                placeholder = { Text("deepseek-flash") },
                                singleLine = true,
                                modifier = Modifier.weight(0.85f),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                        }
                        ServiceKey(dsKey,onDsKey)
                        ServiceActions(onSave,onSaveNewProfile,activeLlmProfile?.let { item -> { onUpdateActiveProfile(item) } })
                    }
                }
            }
            } else {
                ServiceHeader("课件与板书识别","可单独指定看图模型。地址和密钥留空时使用对话接口。")
                        ModelProfileBar(
                            title = "看图方案",
                            profiles = visionProfiles,
                            activeProfileId = activeVisionProfileId,
                            activeBaseUrl = visionBaseUrl,
                            activeModel = visionModel,
                            onSaveCurrent = onSaveNewVisionProfile,
                            onUpdateActive = onUpdateActiveProfile,
                            onApply = onApplyVisionProfile,
                            onEdit = onEditProfile,
                            onDelete = onDeleteProfile
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = visionBaseUrl,
                                onValueChange = onVisionBaseUrl,
                                label = { Text("看图 Base URL（选填）") },
                                placeholder = { Text("留空复用主地址") },
                                singleLine = true,
                                modifier = Modifier.weight(1.1f),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                            OutlinedTextField(
                                value = visionModel,
                                onValueChange = onVisionModel,
                                label = { Text("看图模型") },
                                placeholder = { Text("qwen3.8-flash") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                        }
                ServiceKey(visionApiKey,onVisionApiKey,"识图密钥（选填）")
                HorizontalDivider()
                ServiceHeader("联网搜索","默认使用模型自带的搜索。配置 Tavily 后可作为备用。")
                ServiceKey(tavilyKey,onTavilyKey,"Tavily 密钥（选填）")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("优先使用 Tavily", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "开启后先用 Tavily 检索，再由模型回答。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = preferTavily, onCheckedChange = onPreferTavily)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Button(onClick = onSave, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Text("保存识图与联网设置", style = MaterialTheme.typography.labelSmall)
                            }
                        }
            }
        }
    }
}

@Composable
private fun AsrConfigCard(
    modifier: Modifier,
    language: String,
    setLanguage: (String) -> Unit,
    asrEngineMode: String,
    onAsrEngineMode: (String) -> Unit,
    localAsrModelDir: String,
    onLocalAsrModelDir: (String) -> Unit,
    onOfflineModelReady: (String) -> Unit,
    asrUrl: String,
    onAsrUrl: (String) -> Unit,
    asrKey: String,
    onAsrKey: (String) -> Unit,
    asrAppId: String,
    onAsrAppId: (String) -> Unit,
    asrSecret: String,
    onAsrSecret: (String) -> Unit,
    asrModel: String,
    onAsrModel: (String) -> Unit,
    liveAsrMode: String,
    onLiveAsrMode: (String) -> Unit,
    liveAsrModel: String,
    onLiveAsrModel: (String) -> Unit,
    profiles: List<SavedModelProfile>,
    onSaveBuiltInAsr: (String) -> Unit,
    activeProfileId: String?,
    onSaveNewProfile: () -> Unit,
    onApplyProfile: (SavedModelProfile) -> Unit,
    onUpdateActiveProfile: (SavedModelProfile) -> Unit,
    onEditProfile: (SavedModelProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    testing: Boolean,
    testStatus: Pair<Boolean, String>?,
    onTest: () -> Unit,
    onSave: () -> Unit
) {
    val context = LocalContext.current
    val feedback = LocalKeJiFeedback.current
    val dlState by LocalSherpaAsrEngine.downloadState.collectAsState()
    val punctDlState by LocalSherpaAsrEngine.punctDownloadState.collectAsState()
    var showBuiltInAsrDialog by remember { mutableStateOf(false) }
    var offlineSource by rememberSaveable { mutableIntStateOf(0) }
    var mirrorUrlDraft by remember { mutableStateOf(LocalSherpaAsrEngine.DEFAULT_SENSEVOICE_INT8_URL) }
    var punctUrlDraft by remember { mutableStateOf(LocalSherpaAsrEngine.DEFAULT_PUNCT_INT8_URL) }
    var modelScanTick by remember { mutableIntStateOf(0) }
    val readyLocalModel = remember(localAsrModelDir, dlState.phase, modelScanTick) {
        val custom = localAsrModelDir.trim().takeIf { it.isNotBlank() }?.let { LocalSherpaAsrEngine.resolveReadyModelFiles(File(it)) }
        custom ?: LocalSherpaAsrEngine.resolveReadyModelFiles(LocalSherpaAsrEngine.defaultModelDir(context))
    }
    val readyPunctFile = remember(readyLocalModel, punctDlState.phase, modelScanTick) {
        readyLocalModel?.rootDir?.let { LocalSherpaAsrEngine.resolveReadyPunctModelFileFromAsrDir(it) }
            ?: LocalSherpaAsrEngine.resolveReadyPunctModelFile(LocalSherpaAsrEngine.defaultPunctDir(context))
    }

    if (showBuiltInAsrDialog) {
        var presetKey by remember { mutableStateOf("") }
        KeJiAlertDialog(
            onDismissRequest = { showBuiltInAsrDialog = false },
            title = { Text(BuiltInAsrPreset.NAME) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("保存到方案列表后可按需切换，不会自动启用或测试连接。", style = MaterialTheme.typography.bodySmall)
                    Text(BuiltInAsrPreset.BASE_URL, style = MaterialTheme.typography.labelSmall)
                    Text(BuiltInAsrPreset.MODEL, style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(value = presetKey, onValueChange = { presetKey = it },
                        label = { Text("此方案的百炼 API Key") }, visualTransformation = PasswordVisualTransformation(),
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = presetKey.isNotBlank(), onClick = {
                    onSaveBuiltInAsr(presetKey)
                    presetKey = ""
                    showBuiltInAsrDialog = false
                }) { Text("保存为独立方案") }
            },
            dismissButton = { TextButton(onClick = { showBuiltInAsrDialog = false }) { Text("取消") } }
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val local = asrEngineMode == "local_sherpa"
            ServiceHeader("语音识别", when {
                local && readyLocalModel != null -> "SenseVoice  ·  离线可用"
                local -> "请先下载离线模型"
                asrKey.isBlank() -> "选择云端方案或配置转写接口"
                else -> asrModel.ifBlank { "云端转写" } + "  ·  已填写密钥"
            }, testing, if(local) null else onTest, if(local) null else testStatus)
            ServicePicker(listOf("云端转写","本机离线"),if(local) 1 else 0) { index ->
                if (index==1 && readyLocalModel!=null && localAsrModelDir.isBlank()) onOfflineModelReady(readyLocalModel.rootDir.absolutePath)
                onAsrEngineMode(if(index==1) "local_sherpa" else "cloud_openai")
            }
            if(local) {
                Text("课堂语言",style=MaterialTheme.typography.titleSmall)
                val values = listOf("auto","zh","en")
                ServicePicker(listOf("自动识别","中文","英文"),values.indexOf(language).coerceAtLeast(0)) { setLanguage(values[it]) }
            }

            if (asrEngineMode == "local_sherpa") {
                var showAdvancedOfflinePaths by rememberSaveable { mutableStateOf(false) }
                Text("离线模型下载源", style = MaterialTheme.typography.titleSmall)
                ServicePicker(listOf("GitHub（默认）", "大陆镜像"), offlineSource) { offlineSource = it }
                Text("两路都校验同版官方文件；失败可手动换源，已就绪的模型不会覆盖。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if ((readyLocalModel == null || readyPunctFile == null) &&
                    dlState.phase !in setOf(OfflineDownloadPhase.DOWNLOADING, OfflineDownloadPhase.EXTRACTING) &&
                    punctDlState.phase !in setOf(OfflineDownloadPhase.DOWNLOADING, OfflineDownloadPhase.EXTRACTING)) {
                    Button(
                        onClick = {
                            if (readyLocalModel == null) LocalSherpaAsrEngine.startDownloadModel(
                                context, useMainlandMirror = offlineSource == 1
                            ) { readyDir -> onOfflineModelReady(readyDir) }
                            if (readyPunctFile == null) LocalSherpaAsrEngine.startDownloadPunctModel(
                                context, useMainlandMirror = offlineSource == 1
                            ) { modelScanTick++ }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) { Text("一键下载缺少的离线模型") }
                }

                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = if (readyLocalModel != null) keJiColors.success.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, if (readyLocalModel != null) keJiColors.success.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("SenseVoice-small (int8) 主模型", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (readyLocalModel != null) "已就绪（${LocalSherpaAsrEngine.formatMb(readyLocalModel.totalBytes)}）" else "未下载（约 228 MB，国内加速直链已就绪）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (readyLocalModel != null) keJiColors.success.onTint(0.08f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val isBusy = dlState.phase == OfflineDownloadPhase.DOWNLOADING || dlState.phase == OfflineDownloadPhase.EXTRACTING
                            if (isBusy) {
                                OutlinedButton(onClick = { LocalSherpaAsrEngine.cancelDownload() }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                    Text("取消下载")
                                }
                            } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (readyLocalModel == null) Button(
                                        onClick = {
                                            LocalSherpaAsrEngine.startDownloadModel(context = context, downloadUrl = mirrorUrlDraft,
                                                useMainlandMirror = offlineSource == 1) { readyDir ->
                                                onOfflineModelReady(readyDir)
                                            }
                                        },
                                        shape = RoundedCornerShape(KeJiRadius.Control)
                                    ) { Text("下载识别模型（约 163 MB）") }
                                    if (readyLocalModel != null) {
                                        OutlinedButton(
                                            onClick = {
                                                LocalSherpaAsrEngine.deleteDownloadedModel(context, localAsrModelDir)
                                                onLocalAsrModelDir("")
                                                onAsrEngineMode("cloud_openai")
                                                modelScanTick++
                                                feedback.showSmart(context, "已卸载 SenseVoice 模型并释放存储空间", Toast.LENGTH_SHORT)
                                            },
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                        ) { Text("卸载") }
                                    }
                                }
                            }
                        }

                        if (dlState.phase == OfflineDownloadPhase.DOWNLOADING || dlState.phase == OfflineDownloadPhase.EXTRACTING) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(dlState.message, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                if (dlState.phase == OfflineDownloadPhase.DOWNLOADING && dlState.totalBytes > 0L) {
                                    LinearProgressIndicator(progress = { dlState.progress }, modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        } else if (dlState.message.isNotBlank()) {
                            Text(
                                text = dlState.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (dlState.phase == OfflineDownloadPhase.ERROR) MaterialTheme.colorScheme.error else keJiColors.success
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("离线标点恢复补充包（可选）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (readyPunctFile != null) "已就绪（${LocalSherpaAsrEngine.formatMb(readyPunctFile.length())}）" else "未下载（补全中文逗号、句号与问号）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (readyPunctFile != null) keJiColors.success.onTint(0.08f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val isPunctBusy = punctDlState.phase == OfflineDownloadPhase.DOWNLOADING || punctDlState.phase == OfflineDownloadPhase.EXTRACTING
                            if (isPunctBusy) {
                                OutlinedButton(onClick = { LocalSherpaAsrEngine.cancelPunctDownload() }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                    Text("取消下载")
                                }
                            } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (readyPunctFile == null) Button(
                                        onClick = {
                                            LocalSherpaAsrEngine.startDownloadPunctModel(context = context, downloadUrl = punctUrlDraft,
                                                useMainlandMirror = offlineSource == 1) {
                                                modelScanTick++
                                            }
                                        },
                                        shape = RoundedCornerShape(KeJiRadius.Control)
                                    ) { Text("下载标点包（约 65 MB）") }
                                    if (readyPunctFile != null) {
                                        OutlinedButton(
                                            onClick = {
                                                LocalSherpaAsrEngine.deleteDownloadedPunctModel(context)
                                                modelScanTick++
                                                feedback.showSmart(context, "已卸载离线标点模型", Toast.LENGTH_SHORT)
                                            },
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                        ) { Text("卸载") }
                                    }
                                }
                            }
                        }

                        if (punctDlState.phase == OfflineDownloadPhase.DOWNLOADING || punctDlState.phase == OfflineDownloadPhase.EXTRACTING) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(punctDlState.message, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                if (punctDlState.phase == OfflineDownloadPhase.DOWNLOADING && punctDlState.totalBytes > 0L) {
                                    LinearProgressIndicator(progress = { punctDlState.progress }, modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        } else if (punctDlState.message.isNotBlank()) {
                            Text(
                                text = punctDlState.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (punctDlState.phase == OfflineDownloadPhase.ERROR) MaterialTheme.colorScheme.error else keJiColors.success
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showAdvancedOfflinePaths = !showAdvancedOfflinePaths },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("高级镜像地址与本地目录", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (showAdvancedOfflinePaths) "收起 ▴" else "展开 ▾", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (showAdvancedOfflinePaths) {
                            OutlinedTextField(
                                value = mirrorUrlDraft,
                                onValueChange = { mirrorUrlDraft = it },
                                label = { Text("识别模型 HTTPS 镜像（同版本）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                            OutlinedTextField(
                                value = punctUrlDraft,
                                onValueChange = { punctUrlDraft = it },
                                label = { Text("标点模型 HTTPS 镜像（同版本）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                            OutlinedTextField(
                                value = localAsrModelDir,
                                onValueChange = onLocalAsrModelDir,
                                label = { Text("本地模型目录") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                        }
                    }
                }
            } else {
                var showCloudEditConfig by rememberSaveable { mutableStateOf(false) }
                var showXunfeiFields by rememberSaveable { mutableStateOf(asrAppId.isNotBlank() || asrSecret.isNotBlank()) }
                val activeAsrProfile = profiles.firstOrNull { it.id == activeProfileId }
                    ?: profiles.firstOrNull { asrUrl.trim()==it.baseUrl.trim() && asrModel.trim()==it.model.trim() && asrKey.trim()==it.apiKey.trim() }
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("转写方案",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                        TextButton(onClick=onSaveNewProfile) { Text("＋ 新建方案") }
                        TextButton(onClick={showCloudEditConfig=!showCloudEditConfig}) { Text(if(showCloudEditConfig) "收起参数" else "配置接口") }
                    }

                        OutlinedButton(onClick = { showBuiltInAsrDialog = true }, modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(KeJiRadius.Control)) { Text("内置方案：Qwen Audio 3.1 · 分段识别") }

                        ApiSchemeListSection(
                            profiles = profiles,
                            activeProfileId = activeProfileId,
                            activeBaseUrl = asrUrl,
                            activeModel = asrModel,
                            isCustomActive = activeAsrProfile == null,
                            customSummary = asrModel.trim().ifBlank { asrUrl.trim() }.ifBlank { "手动配置 ASR 地址与密钥" },
                            targetType = "asr",
                            onApply = onApplyProfile,
                            onEdit = onEditProfile,
                            onDelete = onDeleteProfile,
                            onCustomRowClick = { showCloudEditConfig = true }
                        )

                        AnimatedVisibility(visible = showCloudEditConfig) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                Text("转写接口",style=MaterialTheme.typography.titleSmall)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(value = asrUrl, onValueChange = onAsrUrl, label = { Text("Base URL") }, placeholder = { Text("https://dashscope.aliyuncs.com/api/v1") }, singleLine = true, modifier = Modifier.weight(1.1f), shape = RoundedCornerShape(KeJiRadius.Card))
                                    OutlinedTextField(value = asrModel, onValueChange = onAsrModel, label = { Text("转写模型") }, placeholder = { Text("qwen3-asr-flash") }, singleLine = true, modifier = Modifier.weight(0.9f), shape = RoundedCornerShape(KeJiRadius.Card))
                                }
                                ServiceKey(asrKey,onAsrKey)

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                                Text("课中识别方式", style=MaterialTheme.typography.titleSmall)
                                ServicePicker(listOf("实时流式","分段识别"), if(liveAsrMode=="dashscope_ws") 0 else 1) {
                                    onLiveAsrMode(if(it==0) "dashscope_ws" else "chunk_http")
                                }
                                if (liveAsrMode == "dashscope_ws") {
                                    OutlinedTextField(
                                        value = liveAsrModel,
                                        onValueChange = onLiveAsrModel,
                                        label = { Text("实时流式模型") },
                                        placeholder = { Text("paraformer-realtime-v2") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(KeJiRadius.Card)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { showXunfeiFields = !showXunfeiFields },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("讯飞专用参数（选填）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(if (showXunfeiFields) "收起 ▴" else "展开 ▾", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                if (showXunfeiFields) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(value = asrAppId, onValueChange = onAsrAppId, label = { Text("AppID") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(KeJiRadius.Card))
                                        OutlinedTextField(value = asrSecret, onValueChange = onAsrSecret, label = { Text("SecretKey") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(KeJiRadius.Card))
                                    }
                                }
                                ServiceActions(onSave,onSaveNewProfile,activeAsrProfile?.let { item -> { onUpdateActiveProfile(item) } })
                            }
                        }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordingAndScheduleCard(
    modifier: Modifier,
    settings: com.kejipad.app.model.AppSettings,
    activeSemester: com.kejipad.app.model.SemesterData,
    slots: List<com.kejipad.app.model.PeriodSlot>,
    onUpdateSettings: (com.kejipad.app.model.AppSettings) -> Unit,
    onTestAlert: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val feedback = LocalKeJiFeedback.current
    var holidayDraft by remember { mutableStateOf("") }
    var startDateDraft by remember(activeSemester.id, activeSemester.startDate) {
        mutableStateOf(activeSemester.startDate)
    }
    var weekDraft by remember(activeSemester.id, activeSemester.currentWeek) {
        mutableIntStateOf(activeSemester.currentWeek.coerceIn(1, 26))
    }
    var showCalendarSection by rememberSaveable { mutableStateOf(false) }
    var showLowFreqParams by rememberSaveable { mutableStateOf(false) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsGroup("收音与音质") {
            val sources = listOf("classroom_far", "voice_recognition", "unprocessed")
            ServicePicker(listOf("远场教室", "近场抗噪", "原声直录"), sources.indexOf(settings.recordingAudioSource)) {
                onUpdateSettings(settings.copy(recordingAudioSource = sources[it]))
            }
            SettingsSwitch("远场人声增强", "减轻空调和桌面震动声，让远处的人声更清晰。", settings.audioEnhanceEnabled) {
                onUpdateSettings(settings.copy(audioEnhanceEnabled = it))
            }
            ServicePicker(listOf("高清  ·  64 kbps", "省空间  ·  32 kbps"), if (settings.audioBitrateKbps == 64) 0 else 1) {
                onUpdateSettings(settings.copy(audioBitrateKbps = if (it == 0) 64 else 32))
            }
            SettingsSwitch("同步转写", "关闭后仍会保存录音。", settings.liveTranscriptEnabled) {
                onUpdateSettings(settings.copy(liveTranscriptEnabled = it))
            }
        }
        SettingsGroup("课后整理") {
            SettingsSwitch("纳入手动保存的回答", "只使用你在录音台保存的单条或整组问答。", settings.includeSavedRecorderQa) {
                onUpdateSettings(settings.copy(includeSavedRecorderQa = it))
            }
        }
        SettingsGroup("课表与自动续录") {
            SettingsSwitch("合并连堂课", "同一教室的连续课程只提醒一次，录成一份。", settings.mergeConsecutiveClasses) {
                onUpdateSettings(settings.copy(mergeConsecutiveClasses = it))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
            SettingsSwitch("课间暂停后自动续录", "下一小节上课前一分钟恢复，可在通知栏取消。", settings.autoResumeBreakEnabled) {
                onUpdateSettings(settings.copy(autoResumeBreakEnabled = it))
            }
            if (settings.autoResumeBreakEnabled) SettingsSwitch("续录时轻振", "恢复录音时短暂振动一次。", settings.autoResumeVibrate) {
                onUpdateSettings(settings.copy(autoResumeVibrate = it))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
            SettingsSwitch("自动更新教学周", "每天按开学日期校准周次并刷新桌面课表。", settings.autoAdvanceWeek) {
                onUpdateSettings(settings.copy(autoAdvanceWeek = it))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("课前提醒", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                if (onTestAlert != null) TextButton(onClick = onTestAlert) { Text("预览提醒") }
            }
            val leads = listOf(1,3,5)
            ServicePicker(leads.map { "提前 $it 分钟" }, leads.indexOf(settings.leadMinutes)) {
                onUpdateSettings(settings.copy(leadMinutes = leads[it]))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
            Text("录音手动结束", fontWeight = FontWeight.Medium)
            Text("下课时间仅供参考。要结束录音，请在录音台或通知里点「结束并总结」。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

            // 2. 学期教学周与节假日校准（折叠）
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
            color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCalendarSection = !showCalendarSection },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("学期教学周与节假日校准", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(
                                text = "当前：第 ${activeSemester.currentWeek} 周 · 开学 ${activeSemester.startDate} · 豁免 ${settings.holidayDates.size} 天",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = if (showCalendarSection) "收起 ▴" else "展开校准 ▾",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (showCalendarSection) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = startDateDraft,
                                onValueChange = { startDateDraft = it },
                                label = { Text("开学第 1 周周一（yyyy-MM-dd）") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                            OutlinedButton(onClick = {
                                showWeekMondayDatePicker(context, startDateDraft) { pickedMonday ->
                                    startDateDraft = pickedMonday
                                }
                            }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("选日期")
                            }
                            Button(onClick = {
                                AppRepository.setSemesterStartDateAndRecalc(context, startDateDraft)
                                    .onSuccess { (monday, week) ->
                                        feedback.showSmart(context, "已设置第1周周一为 $monday（当前第 $week 周）", Toast.LENGTH_SHORT)
                                    }
                                    .onFailure { err ->
                                        feedback.showSmart(context, err.message ?: "日期格式无效", Toast.LENGTH_SHORT)
                                    }
                            }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("应用并算周") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("或按今天是：", style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = { weekDraft = (weekDraft - 1).coerceIn(1, 26) }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("-") }
                                Text("第 $weekDraft 周", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                OutlinedButton(onClick = { weekDraft = (weekDraft + 1).coerceIn(1, 26) }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("+") }
                            }
                            OutlinedButton(onClick = {
                                val (monday, week) = AppRepository.calibrateWeekAsToday(context, weekDraft)
                                feedback.showSmart(context, "已锁定本周为第 $week 周，第1周周一校准为 $monday", Toast.LENGTH_LONG)
                            }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Text("反推第 1 周周一")
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("节假日 / 停课豁免日期", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = holidayDraft,
                                    onValueChange = { holidayDraft = it },
                                    placeholder = { Text("YYYY-MM-DD（如 2026-10-01）") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(KeJiRadius.Card)
                                )
                                Button(
                                    onClick = {
                                        val d = holidayDraft.trim()
                                        if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(d)) {
                                            feedback.showSmart(context, "请输入 YYYY-MM-DD 格式日期", Toast.LENGTH_SHORT)
                                            return@Button
                                        }
                                        onUpdateSettings(settings.copy(holidayDates = (settings.holidayDates + d).sorted().toSet()))
                                        holidayDraft = ""
                                    },
                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                ) { Text("添加") }
                            }
                            if (settings.holidayDates.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    settings.holidayDates.sorted().forEach { d ->
                                        FilterChip(
                                            selected = true,
                                            onClick = { onUpdateSettings(settings.copy(holidayDates = settings.holidayDates - d)) },
                                            label = { Text(d) },
                                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "移除", modifier = Modifier.size(14.dp)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. 低频课表与高级音频参数（默认折叠）
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
            color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLowFreqParams = !showLowFreqParams },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                    Text("转写分段与提醒时长", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "分片 ${settings.liveChunkSeconds}s · 提前 ${settings.leadMinutes} 分钟 · 倒计时 ${settings.alertCountdownSec}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (showLowFreqParams) "收起 ▴" else "展开 ▾",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (showLowFreqParams) {
                    Text("字幕分段", style = MaterialTheme.typography.labelLarge)
                    val intervals = listOf(15,30,60,90)
                    ServicePicker(intervals.map { "$it 秒" }, intervals.indexOf(settings.liveChunkSeconds)) {
                        onUpdateSettings(settings.copy(liveChunkSeconds = intervals[it]))
                    }
                    Text("到达设定时长后会稍等片刻，尽量在停顿处断句。", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("提醒倒计时", style = MaterialTheme.typography.labelLarge)
                    val delays = listOf(5,10,15)
                    ServicePicker(delays.map { "$it 秒" }, delays.indexOf(settings.alertCountdownSec)) {
                        onUpdateSettings(settings.copy(alertCountdownSec = delays[it]))
                    }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("教务自签证书信任白名单", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                if (settings.trustedEduHosts.isNotEmpty()) {
                                    TextButton(onClick = { onUpdateSettings(settings.copy(trustedEduHosts = emptySet())) }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                        Text("清空全部")
                                    }
                                }
                            }
                            if (settings.trustedEduHosts.isEmpty()) {
                                Text(
                                    text = "当前仅信任系统根证书（访问内网自签名教务 HTTPS 时将弹窗确认）。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    settings.trustedEduHosts.sorted().forEach { h ->
                                        FilterChip(
                                            selected = true,
                                            onClick = { onUpdateSettings(settings.copy(trustedEduHosts = settings.trustedEduHosts - h)) },
                                            label = { Text(h) },
                                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "移除", modifier = Modifier.size(14.dp)) }
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("当前学期 1~${slots.size} 节精准作息：", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = slots.joinToString("  ·  ") { "${it.label}(${it.startTime}-${it.endTime})" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

}

@Composable
private fun SemesterDataCard(
    modifier: Modifier,
    onNewSemester: () -> Unit,
    onClearAll: () -> Unit
) {
    var showDangerZone by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("学期数据", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("新建后切换到新学期，原学期的课表和笔记仍可查看。")
            OutlinedButton(onClick = onNewSemester, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("新建空白学期") }
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showDangerZone = !showDangerZone },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("危险操作", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                        Text(if (showDangerZone) "收起 ▴" else "展开 ▾", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (showDangerZone) {
                        Text("仅清除当前学期课表与笔记，已保存的 API 密钥与模型方案会保留。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = onClearAll,
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) { Text("清空本学期课程与笔记") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedPromptWorkshopSection(
    context: Context,
    settings: com.kejipad.app.model.AppSettings,
    onUpdateSettings: (com.kejipad.app.model.AppSettings) -> Unit
) {

    val feedback = LocalKeJiFeedback.current
    var recordDraft by rememberSaveable(settings.recordPrompt) { mutableStateOf(settings.recordPrompt) }
    var summaryDraft by rememberSaveable(settings.summaryPrompt) { mutableStateOf(settings.summaryPrompt) }
    var companionDraft by rememberSaveable(settings.companionPrompt) { mutableStateOf(settings.companionPrompt) }
    var floatingDraft by rememberSaveable(settings.floatingPrompt) { mutableStateOf(settings.floatingPrompt) }
    var studyQuestionDraft by rememberSaveable(settings.studyQuestionPrompt) { mutableStateOf(settings.studyQuestionPrompt) }
    var showApplyConfirm by remember { mutableStateOf(false) }
    var showResetAllConfirm by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var newPresetNameDraft by remember { mutableStateOf("") }
    var editingPromptPreset by remember { mutableStateOf<PromptPreset?>(null) }
    var editPresetName by remember { mutableStateOf("") }
    var editPresetRecord by remember { mutableStateOf("") }
    var editPresetSummary by remember { mutableStateOf("") }
    var editPresetCompanion by remember { mutableStateOf("") }
    var editPresetQuestion by remember { mutableStateOf("") }
    var editPresetFloating by remember { mutableStateOf("") }

    val allPresets = remember(settings.customPromptPresets) {
        PromptDefaults.allPresets(settings.customPromptPresets)
    }
    val activeCustomPreset = remember(settings.customPromptPresets, settings.activePromptPresetId) {
        settings.customPromptPresets.firstOrNull { it.id == settings.activePromptPresetId }
    }
    val hasPendingEdits = recordDraft.trim() != settings.recordPrompt.trim() ||
        summaryDraft.trim() != settings.summaryPrompt.trim() ||
        companionDraft.trim() != settings.companionPrompt.trim() ||
        floatingDraft.trim() != settings.floatingPrompt.trim() ||
        studyQuestionDraft.trim() != settings.studyQuestionPrompt.trim()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val cs = MaterialTheme.colorScheme
            var showSchemes by remember { mutableStateOf(false) }
            var fullEditor by rememberSaveable { mutableStateOf(false) }
            var editor by rememberSaveable { mutableIntStateOf(0) }
            val labels = listOf("课堂记录","课程讲义","AI 陪学","悬浮速答","学习台命题")
            val draft = listOf(recordDraft,summaryDraft,companionDraft,floatingDraft,studyQuestionDraft)[editor]
            val change: (String) -> Unit = { value ->
                when (editor) {
                    0 -> recordDraft = value
                    1 -> summaryDraft = value
                    2 -> companionDraft = value
                    3 -> floatingDraft = value
                    else -> studyQuestionDraft = value
                }
            }
            val active = allPresets.find { it.id == settings.activePromptPresetId }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("提示词方案", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(if (hasPendingEdits) "有未保存的修改" else "仅应用于之后生成的内容", color = cs.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
                androidx.compose.foundation.layout.Box {
                    androidx.compose.material3.FilledTonalButton(onClick = { showSchemes = true }, enabled = !hasPendingEdits,
                        shape = RoundedCornerShape(12.dp)) { Text((active?.name ?: "自定义").take(18) + "  ▾") }
                    androidx.compose.material3.DropdownMenu(expanded = showSchemes, onDismissRequest = { showSchemes = false }) {
                        allPresets.forEach { preset ->
                            androidx.compose.material3.DropdownMenuItem(text = { Text(preset.name) }, onClick = {
                                showSchemes = false
                                recordDraft = preset.recordPrompt
                                summaryDraft = preset.summaryPrompt
                                companionDraft = preset.companionPrompt
                                floatingDraft = preset.floatingPrompt
                                studyQuestionDraft = preset.studyQuestionPrompt
                                onUpdateSettings(
                                settings.copy(
                                activePromptPresetId = preset.id,
                                recordPrompt = preset.recordPrompt,
                                summaryPrompt = preset.summaryPrompt,
                                companionPrompt = preset.companionPrompt,
                                studyQuestionPrompt = preset.studyQuestionPrompt,
                                floatingPrompt = preset.floatingPrompt
                                )
                                )
                                feedback.showSmart(context, "已切换场景模板「${preset.name}」", Toast.LENGTH_SHORT)
                            })
                        }
                        if (activeCustomPreset != null) {
                            val preset = activeCustomPreset
                            HorizontalDivider()
                            androidx.compose.material3.DropdownMenuItem(text = { Text("编辑当前方案") }, onClick = {
                                showSchemes = false
                                editingPromptPreset = preset
                                editPresetName = preset.name
                                editPresetRecord = preset.recordPrompt
                                editPresetSummary = preset.summaryPrompt
                                editPresetCompanion = preset.companionPrompt
                                editPresetFloating = preset.floatingPrompt
                                editPresetQuestion = preset.studyQuestionPrompt
                            })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("删除当前方案", color = cs.error) }, onClick = {
                                showSchemes = false
                                val remaining = settings.customPromptPresets.filterNot { it.id == preset.id }
                                val fallbackId = if (settings.activePromptPresetId == preset.id) "default" else settings.activePromptPresetId
                                val fallbackPreset = PromptDefaults.allPresets(remaining).firstOrNull { it.id == fallbackId }
                                ?: PromptDefaults.BUILT_IN_PRESETS.first()
                                onUpdateSettings(
                                settings.copy(
                                customPromptPresets = remaining,
                                activePromptPresetId = fallbackPreset.id,
                                recordPrompt = if (settings.activePromptPresetId == preset.id) fallbackPreset.recordPrompt else settings.recordPrompt,
                                summaryPrompt = if (settings.activePromptPresetId == preset.id) fallbackPreset.summaryPrompt else settings.summaryPrompt,
                                companionPrompt = if (settings.activePromptPresetId == preset.id) fallbackPreset.companionPrompt else settings.companionPrompt,
                                studyQuestionPrompt = if (settings.activePromptPresetId == preset.id) fallbackPreset.studyQuestionPrompt else settings.studyQuestionPrompt,
                                floatingPrompt = if (settings.activePromptPresetId == preset.id) fallbackPreset.floatingPrompt else settings.floatingPrompt
                                )
                                )
                            })
                        }
                    }
                }
            }
            ServicePicker(labels, editor) { editor = it }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${draft.length} 字", Modifier.weight(1f), color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = {
                    change(listOf(PromptDefaults.DEFAULT_RECORD_PROMPT, PromptDefaults.DEFAULT_SUMMARY_PROMPT,
                        PromptDefaults.DEFAULT_COMPANION_PROMPT, PromptDefaults.DEFAULT_FLOATING_PROMPT,
                        PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT)[editor])
                }) { Text("恢复本项") }
                TextButton(onClick = { fullEditor = true }) { Text("全屏编辑") }
            }
            val fieldColors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedContainerColor = cs.surfaceContainerLow, unfocusedContainerColor = cs.surfaceContainerLow,
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent)
            androidx.compose.material3.TextField(draft, change, Modifier.fillMaxWidth(), minLines = 8, maxLines = 14,
                shape = RoundedCornerShape(16.dp), colors = fieldColors, textStyle = MaterialTheme.typography.bodyLarge)
            Text("{{course}} 课程名     {{keywords}} 课程关键词", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            if (fullEditor) androidx.compose.ui.window.Dialog(onDismissRequest = { fullEditor = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(Modifier.fillMaxSize(), color = cs.surface) {
                    Column(Modifier.padding(22.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(labels[editor]+"   ·   ${draft.length} 字", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { fullEditor = false }) { Text("返回草稿") }
                        }
                        androidx.compose.material3.TextField(draft, change, Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(16.dp), colors = fieldColors, textStyle = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                newPresetNameDraft = ""
                                showSavePresetDialog = true
                            },
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        ) { Text("另存为新方案") }

                        OutlinedButton(
                            onClick = { showResetAllConfirm = true },
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        ) { Text("全部恢复默认") }

                        Button(
                            enabled = hasPendingEdits,
                            onClick = { showApplyConfirm = true },
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        ) {
                            Text(
                                if (activeCustomPreset != null) "更新「${activeCustomPreset.name}」"
                                else "保存生效"
                            )
                        }
                    }
        }
    }

    if (showApplyConfirm) {
        KeJiAlertDialog(
            onDismissRequest = { showApplyConfirm = false },
            title = {
                Text(
                    if (activeCustomPreset != null) "更新自定义方案「${activeCustomPreset.name}」？"
                    else "应用修改后的提示词？",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    if (activeCustomPreset != null) {
                        "确认后将直接更新已保存方案「${activeCustomPreset.name}」并立即生效；若想保留原方案，请点击「另存为新方案」。"
                    } else {
                        "确认后将覆盖当前生效的 AI 系统提示词（后续笔记总结、AI 陪学与课中悬浮窗将立即采用新指令）。若效果不理想，可随时点「全部恢复默认」无损还原。"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(onClick = {
                    val rPrompt = recordDraft.trim().ifBlank { PromptDefaults.DEFAULT_RECORD_PROMPT }
                    val sPrompt = summaryDraft.trim().ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT }
                    val cPrompt = companionDraft.trim().ifBlank { PromptDefaults.DEFAULT_COMPANION_PROMPT }
                    val fPrompt = floatingDraft.trim().ifBlank { PromptDefaults.DEFAULT_FLOATING_PROMPT }
                    val qPrompt = studyQuestionDraft.trim().ifBlank { PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT }
                    recordDraft = rPrompt
                    summaryDraft = sPrompt
                    companionDraft = cPrompt
                    floatingDraft = fPrompt
                    studyQuestionDraft = qPrompt
                    val targetCustom = activeCustomPreset
                    if (targetCustom != null) {
                        val updatedPresets = settings.customPromptPresets.map { p ->
                            if (p.id == targetCustom.id) {
                                p.copy(
                                    recordPrompt = rPrompt,
                                    summaryPrompt = sPrompt,
                                    companionPrompt = cPrompt,
                                    studyQuestionPrompt = qPrompt,
                                    floatingPrompt = fPrompt
                                )
                            } else p
                        }
                        onUpdateSettings(
                            settings.copy(
                                customPromptPresets = updatedPresets,
                                activePromptPresetId = targetCustom.id,
                                recordPrompt = rPrompt,
                                summaryPrompt = sPrompt,
                                companionPrompt = cPrompt,
                                floatingPrompt = fPrompt,
                                studyQuestionPrompt = qPrompt
                            )
                        )
                        feedback.showSmart(context, "已更新方案「${targetCustom.name}」", Toast.LENGTH_SHORT)
                    } else {
                        onUpdateSettings(
                            settings.copy(
                                recordPrompt = rPrompt,
                                summaryPrompt = sPrompt,
                                companionPrompt = cPrompt,
                                floatingPrompt = fPrompt,
                                studyQuestionPrompt = qPrompt,
                                activePromptPresetId = "custom_live"
                            )
                        )
                        feedback.showSmart(context, "已保存自定义 Prompt 配置", Toast.LENGTH_SHORT)
                    }
                    showApplyConfirm = false
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text(if (activeCustomPreset != null) "确认更新" else "确认应用") }
            },
            dismissButton = {
                TextButton(onClick = { showApplyConfirm = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    editingPromptPreset?.let { preset ->
        KeJiAlertDialog(
            onDismissRequest = { editingPromptPreset = null },
            title = { Text("编辑自定义 Prompt 方案（按 ID 更新）", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = editPresetName,
                        onValueChange = { editPresetName = it },
                        label = { Text("方案名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = editPresetRecord,
                        onValueChange = { editPresetRecord = it },
                        label = { Text("课堂记录") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = editPresetSummary,
                        onValueChange = { editPresetSummary = it },
                        label = { Text("课程讲义") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = editPresetCompanion,
                        onValueChange = { editPresetCompanion = it },
                        label = { Text("AI 陪学") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = editPresetFloating,
                        onValueChange = { editPresetFloating = it },
                        label = { Text("悬浮速答") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = editPresetQuestion,
                        onValueChange = { editPresetQuestion = it },
                        label = { Text("学习台命题") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newName = editPresetName.trim().ifBlank { preset.name }
                    val rPrompt = editPresetRecord.trim().ifBlank { PromptDefaults.DEFAULT_RECORD_PROMPT }
                    val sPrompt = editPresetSummary.trim().ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT }
                    val cPrompt = editPresetCompanion.trim().ifBlank { PromptDefaults.DEFAULT_COMPANION_PROMPT }
                    val fPrompt = editPresetFloating.trim().ifBlank { PromptDefaults.DEFAULT_FLOATING_PROMPT }
                    val qPrompt = editPresetQuestion.trim().ifBlank { PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT }
                    val updatedPresets = settings.customPromptPresets.map { p ->
                        if (p.id == preset.id) {
                            p.copy(
                                name = newName,
                                recordPrompt = rPrompt,
                                summaryPrompt = sPrompt,
                                companionPrompt = cPrompt,
                                studyQuestionPrompt = qPrompt,
                                floatingPrompt = fPrompt
                            )
                        } else p
                    }
                    val isCurrent = settings.activePromptPresetId == preset.id
                    if (isCurrent) {
                        recordDraft = rPrompt
                        summaryDraft = sPrompt
                        companionDraft = cPrompt
                        floatingDraft = fPrompt
                        studyQuestionDraft = qPrompt
                    }
                    onUpdateSettings(
                        settings.copy(
                            customPromptPresets = updatedPresets,
                            recordPrompt = if (isCurrent) rPrompt else settings.recordPrompt,
                            summaryPrompt = if (isCurrent) sPrompt else settings.summaryPrompt,
                            companionPrompt = if (isCurrent) cPrompt else settings.companionPrompt,
                            studyQuestionPrompt = if (isCurrent) qPrompt else settings.studyQuestionPrompt,
                            floatingPrompt = if (isCurrent) fPrompt else settings.floatingPrompt
                        )
                    )
                    editingPromptPreset = null
                    feedback.showSmart(context, "已按 ID 更新方案「$newName」", Toast.LENGTH_SHORT)
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("保存修改") }
            },
            dismissButton = {
                TextButton(onClick = { editingPromptPreset = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    if (showResetAllConfirm) {
        KeJiAlertDialog(
            onDismissRequest = { showResetAllConfirm = false },
            title = { Text("恢复出厂默认 Prompt？", fontWeight = FontWeight.Bold) },
            text = { Text("将五项提示词全部还原为「教材精讲 · 考点掌握」，已另存的场景预设仍会保留。") },
            confirmButton = {
                Button(onClick = {
                    val def = PromptDefaults.BUILT_IN_PRESETS.first()
                    recordDraft = def.recordPrompt
                    summaryDraft = def.summaryPrompt
                    companionDraft = def.companionPrompt
                    floatingDraft = def.floatingPrompt
                    studyQuestionDraft = PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT
                    onUpdateSettings(
                        settings.copy(
                            activePromptPresetId = def.id,
                            recordPrompt = def.recordPrompt,
                            summaryPrompt = def.summaryPrompt,
                            companionPrompt = def.companionPrompt,
                            floatingPrompt = def.floatingPrompt,
                            studyQuestionPrompt = PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT
                        )
                    )
                    showResetAllConfirm = false
                    feedback.showSmart(context, "已全部恢复出厂默认 Prompt", Toast.LENGTH_SHORT)
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("确认恢复") }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllConfirm = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    if (showSavePresetDialog) {
        KeJiAlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("另存为学科/场景预设", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("将当前五段提示词打包保存为可一键切换的场景方案：", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = newPresetNameDraft,
                        onValueChange = { newPresetNameDraft = it },
                        label = { Text("场景名称（如：环境经济学论述 / 高数推导）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newPresetNameDraft.isNotBlank(),
                    onClick = {
                        val name = newPresetNameDraft.trim()
                        val rPrompt = recordDraft.trim().ifBlank { PromptDefaults.DEFAULT_RECORD_PROMPT }
                        val sPrompt = summaryDraft.trim().ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT }
                        val cPrompt = companionDraft.trim().ifBlank { PromptDefaults.DEFAULT_COMPANION_PROMPT }
                        val fPrompt = floatingDraft.trim().ifBlank { PromptDefaults.DEFAULT_FLOATING_PROMPT }
                        val qPrompt = studyQuestionDraft.trim().ifBlank { PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT }
                        val preset = PromptPreset(
                            id = "pp_${java.util.UUID.randomUUID().toString().take(8)}",
                            name = name,
                            summaryPrompt = sPrompt,
                            companionPrompt = cPrompt,
                            studyQuestionPrompt = qPrompt,
                            floatingPrompt = fPrompt,
                            builtIn = false,
                            recordPrompt = rPrompt
                        )
                        val updated = settings.customPromptPresets.filterNot { it.name == name } + preset
                        onUpdateSettings(
                            settings.copy(
                                customPromptPresets = updated,
                                activePromptPresetId = preset.id,
                                recordPrompt = rPrompt,
                                summaryPrompt = sPrompt,
                                companionPrompt = cPrompt,
                                studyQuestionPrompt = qPrompt,
                                floatingPrompt = fPrompt
                            )
                        )
                        showSavePresetDialog = false
                        feedback.showSmart(context, "已保存并启用预设「$name」", Toast.LENGTH_SHORT)
                    },
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text("确认保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }
}

@Composable
private fun OemKeepAliveCard(
    modifier: Modifier,
    context: Context,
    profile: OemKeepAliveProfile,
    refreshTick: Int,
    onRefresh: () -> Unit,
    onRequestMicAndNotif: () -> Unit
) {
    val alarmOk = remember(refreshTick) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
            } else true
        }.getOrDefault(false)
    }
    val fullScreenOk = remember(refreshTick) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()
            } else true
        }.getOrDefault(true)
    }
    val micOk = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val overlayOk = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val batteryOk = remember(refreshTick) {
        runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    val checks = listOf(
        Triple("准时提醒", "按设定时间唤醒课前提醒", alarmOk to {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    })
                }.onFailure { OemKeepAliveHelper.openAppDetails(context) }
            }
        }),
        Triple("锁屏提醒", "允许息屏或锁屏态直接弹出课前倒计时界面", fullScreenOk to {
            OemKeepAliveHelper.openFullScreenIntentSettings(context)
        }),
        Triple("麦克风与通知权限", "允许自动录音并在通知栏显示打点快捷按钮", (micOk && notifOk) to { onRequestMicAndNotif() }),
        Triple(profile.overlayTitle, profile.overlayDesc, overlayOk to {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
            }.onFailure { OemKeepAliveHelper.openAppDetails(context) }
        }),
        Triple(profile.backgroundPopupTitle, profile.backgroundPopupDesc, false to {
            OemKeepAliveHelper.openOemBackgroundAndAutostart(context, profile.family)
        })
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("后台运行与提醒", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("已就绪 ${checks.count { it.third.first }} / ${checks.size - 1} 项可检测权限", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(10.dp))
                TextButton(onClick = onRefresh) { Text("重新检查") }
            }

            var expanded by rememberSaveable { mutableStateOf(false) }
            val ready = checks.count { it.third.first }
            androidx.compose.material3.LinearProgressIndicator(progress = { ready.toFloat() / (checks.size-1) },
                modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
            checks.forEachIndexed { index, (title, desc, pair) ->
                val (ok, action) = pair
                val manual = index == checks.lastIndex
                if (!ok || expanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(10.dp))
                        if (ok) {
                            Surface(shape = RoundedCornerShape(999.dp), color = keJiColors.success.copy(alpha = 0.16f)) {
                                Text("已授权", color = keJiColors.success.onTint(0.16f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        } else {
                            androidx.compose.material3.FilledTonalButton(onClick = { action() }, shape = RoundedCornerShape(12.dp)) {
                                Text(if (manual) "手动检查" else "去开启")
                            }
                        }
                    }
                }
            }
            if (ready > 0) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起已开启项" else "查看已开启的 $ready 项") }
            if (!batteryOk || expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.batteryTitle + "（可选）", style = MaterialTheme.typography.labelLarge)
                        Text(profile.batteryDesc, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { OemKeepAliveHelper.openBatterySettings(context) }) { Text("查看") }
                }
            }
        }
    }
}

@Composable
private fun ApiSchemeListSection(
    profiles: List<SavedModelProfile>,
    activeProfileId: String?,
    activeBaseUrl: String,
    activeModel: String,
    isCustomActive: Boolean,
    customSummary: String,
    targetType: String,
    onApply: (SavedModelProfile) -> Unit,
    onEdit: (SavedModelProfile) -> Unit,
    onDelete: (String) -> Unit,
    onCustomRowClick: () -> Unit
) {
    val current = if (isCustomActive) null else profiles.firstOrNull { it.id==activeProfileId }
        ?: profiles.firstOrNull { it.baseUrl.trim()==activeBaseUrl.trim() && it.model.trim()==activeModel.trim() }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        profiles.forEach { profile ->
            val selected = profile.id == current?.id
            val badgeKind = resolveSchemeBadgeKind(profile, targetType)
            val subtitle = buildSchemeSubtitle(profile, targetType)
            ApiSchemeOptionRow(
                title = profile.name,
                subtitle = subtitle,
                badgeKind = badgeKind,
                selected = selected,
                onSelect = { onApply(profile) },
                onEdit = { onEdit(profile) },
                onDelete = { onDelete(profile.id) }
            )
        }
        ApiSchemeOptionRow(
            title = "自定义方案",
            subtitle = customSummary,
            badgeKind = SchemeBadgeKind.CUSTOM,
            selected = isCustomActive,
            onSelect = onCustomRowClick
        )
    }
}

@Composable
private fun ApiSchemeOptionRow(
    title: String,
    subtitle: String,
    badgeKind: SchemeBadgeKind,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Card),
        border = BorderStroke(1.dp,if(selected) MaterialTheme.colorScheme.primary.copy(alpha=.55f) else MaterialTheme.colorScheme.outlineVariant),
        color = if(selected) MaterialTheme.colorScheme.primary.copy(alpha=.065f) else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SchemeProviderBadge(kind = badgeKind)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) Icon(Icons.Default.Check,"已选择",tint=MaterialTheme.colorScheme.primary)
            if (onEdit != null && onDelete != null) SchemeActions(onEdit,onDelete)
        }
    }
}

private fun buildSchemeSubtitle(profile: SavedModelProfile, targetType: String): String {
    val host = runCatching {
        val raw = profile.baseUrl.trim()
        if (raw.isBlank()) "" else java.net.URI(if (raw.contains("://")) raw else "https://$raw").host.orEmpty()
    }.getOrDefault("")
    val parts = buildList {
        if (profile.model.isNotBlank()) add(profile.model.trim())
        if (host.isNotBlank()) add(host)
        if (targetType == "asr" && profile.liveAsrMode.isNotBlank()) {
            add(if (profile.liveAsrMode == "dashscope_ws") "实时 WS" else "分段识别")
        }
        if (profile.apiKey.isBlank()) add("未填 Key")
    }
    return parts.joinToString(" · ").ifBlank { "未填写模型参数" }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelProfileBar(
    title: String,
    profiles: List<SavedModelProfile>,
    activeProfileId: String? = null,
    activeBaseUrl: String,
    activeModel: String,
    onSaveCurrent: () -> Unit,
    onUpdateActive: ((SavedModelProfile) -> Unit)? = null,
    onApply: (SavedModelProfile) -> Unit,
    onEdit: (SavedModelProfile) -> Unit,
    onDelete: (String) -> Unit
) {
    val matchedByFields = profiles.firstOrNull {
        activeBaseUrl.trim() == it.baseUrl.trim() && activeModel.trim() == it.model.trim()
    }
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId } ?: matchedByFields
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style=MaterialTheme.typography.titleSmall)
        if (activeProfile != null && onUpdateActive != null) {
            TextButton(onClick={onUpdateActive(activeProfile)}) { Text("更新当前方案") }
        }
        TextButton(onClick=onSaveCurrent) { Text("＋ 新建方案") }
    }
    profiles.forEach { item ->
        ApiSchemeOptionRow(item.name, buildSchemeSubtitle(item, "vision"), resolveSchemeBadgeKind(item, "vision"),
            selected=item.id==activeProfile?.id, onSelect={ onApply(item) },
            onEdit={onEdit(item)}, onDelete={onDelete(item.id)})
    }
}
