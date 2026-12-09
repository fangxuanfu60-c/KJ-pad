package com.kejipad.app.ui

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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import com.kejipad.app.ui.components.RemoteCameraConfigPanel
import com.kejipad.app.ui.components.showWeekMondayDatePicker
import androidx.compose.material3.AlertDialog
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
import com.kejipad.app.ui.theme.SuccessGreen
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun SettingsScreen(
    onRequestMicAndNotif: () -> Unit,
    onTestAlert: (() -> Unit)? = null
) {
    val context = LocalContext.current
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
    var asrTestStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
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
                    it.model.trim() == settings.deepseekModel.trim()
            }?.id
        )
    }
    var activeVisionProfileId by remember {
        mutableStateOf(
            settings.savedModelProfiles.firstOrNull {
                it.targetType == "vision" &&
                    it.baseUrl.trim() == settings.visionBaseUrl.trim() &&
                    it.model.trim() == settings.visionModel.trim()
            }?.id
        )
    }
    var activeAsrProfileId by remember {
        mutableStateOf(
            settings.savedModelProfiles.firstOrNull {
                it.targetType == "asr" &&
                    it.baseUrl.trim() == settings.asrBaseUrl.trim() &&
                    it.model.trim() == settings.asrModel.trim()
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
                p.targetType == "llm" &&
                    p.baseUrl.trim() == dsUrl.trim() &&
                    p.model.trim() == dsModel.trim() -> p.copy(apiKey = dsKey.trim())
                p.targetType == "vision" &&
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
            savedModelProfiles = syncedProfiles
        )
    }

    fun saveLlmSettings() {
        AppRepository.updateSettings(context, buildLlmDraftSettings(), reschedule = false)
        Toast.makeText(context, "已保存大模型、视觉与联网配置", Toast.LENGTH_SHORT).show()
    }

    fun buildAsrDraftSettings(): AppSettings {
        val effLiveModel = liveAsrModel.trim().ifBlank { "paraformer-realtime-v2" }
        val syncedProfiles = settings.savedModelProfiles.map { p ->
            if (p.targetType == "asr" &&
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
        Toast.makeText(context, "已保存语音转文字 ASR 配置", Toast.LENGTH_SHORT).show()
    }

    val llmProfiles = settings.savedModelProfiles.filter { it.targetType == "llm" }
    val visionProfiles = settings.savedModelProfiles.filter { it.targetType == "vision" }
    val asrProfiles = settings.savedModelProfiles.filter { it.targetType == "asr" }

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
        Toast.makeText(context, "已切换并应用看图方案「${p.name}」", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(context, "已切换并应用大模型方案「${p.name}」", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(context, "已切换并应用语音方案「${p.name}」", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(context, "已更新方案「${updated.name}」", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(context, "已移除已保存的模型方案", Toast.LENGTH_SHORT).show()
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
        Triple("AI 与语音接口", "大模型 · 视觉 · 联网 · ASR", Icons.Default.AutoAwesome),
        Triple("外设联动与保活", "手机拍照 · ${oemProfile.navTitle}", Icons.Default.PhoneAndroid),
        Triple("录音与课表提醒", "收音增强 · 课前弹窗 · 教学周", Icons.Default.Alarm),
        Triple("笔记、图表与阅读", "重点高亮色 · 图表与导图输出", Icons.Default.Tune),
        Triple("外观与高级实验室", "主题 · Prompt · 数据重置", Icons.Default.Security)
    )

    @Composable
    fun RenderSectionContent() {
        when (sectionIdx) {
            0 -> Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            0 to "总结与视觉大模型",
                            1 to "语音识别 ASR"
                        ).forEach { (idx, label) ->
                            val selected = aiApiSubTab == idx
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                modifier = Modifier.weight(1f).clickable { aiApiSubTab = idx }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
                if (aiApiSubTab == 0) {
                    LlmConfigCard(
                        modifier = Modifier.fillMaxWidth(),
                        dsUrl = dsUrl, onDsUrl = { dsUrl = it },
                        dsKey = dsKey, onDsKey = { dsKey = it },
                        dsModel = dsModel, onDsModel = { dsModel = it },
                        visionModel = visionModel, onVisionModel = { visionModel = it },
                        visionBaseUrl = visionBaseUrl, onVisionBaseUrl = { visionBaseUrl = it },
                        visionApiKey = visionApiKey, onVisionApiKey = { visionApiKey = it },
                        tavilyKey = tavilyKey, onTavilyKey = { tavilyKey = it },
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
                        onApplyProfile = ::applyLlmProfile,
                        onSaveNewVisionProfile = {
                            profileNameDraft = "${visionModel.trim().ifBlank { "看图视觉" }} 方案"
                            newProfUrlDraft = visionBaseUrl.trim()
                            newProfModelDraft = visionModel.trim()
                            newProfKeyDraft = visionApiKey.trim()
                            pendingProfileTarget = "vision"
                        },
                        onApplyVisionProfile = ::applyVisionProfile,
                        onUpdateActiveProfile = ::updateProfileFromCurrent,
                        onEditProfile = ::openEditProfile,
                        onDeleteProfile = ::confirmDeleteProfile,
                        testing = testingConn,
                        onSave = ::saveLlmSettings,
                        onTest = {
                            val draft = buildLlmDraftSettings()
                            scope.launch {
                                testingConn = true
                                val res = DeepSeekAndAsrClient.testConnection(draft)
                                testingConn = false
                                Toast.makeText(context, res.getOrElse { "连接失败：${it.message}" }, Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                } else {
                    AsrConfigCard(
                        modifier = Modifier.fillMaxWidth(),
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
                        activeProfileId = activeAsrProfileId,
                        onSaveNewProfile = {
                            profileNameDraft = "${asrModel.trim().ifBlank { "语音识别" }} 方案"
                            newProfUrlDraft = asrUrl.trim()
                            newProfModelDraft = asrModel.trim()
                            newProfKeyDraft = asrKey.trim()
                            pendingProfileTarget = "asr"
                        },
                        onApplyProfile = ::applyAsrProfile,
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
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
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
            3 -> NotesAndReadingSettingsCard(
                modifier = Modifier.fillMaxWidth(),
                settings = settings,
                onUpdateSettings = { AppRepository.updateSettings(context, it, reschedule = false) }
            )
            else -> AppearanceAndAdvancedCard(
                modifier = Modifier.fillMaxWidth(),
                context = context,
                settings = settings,
                onUpdateSettings = { AppRepository.updateSettings(context, it) },
                onRestoreDemo = { showRestoreConfirm = true },
                onClearAll = { showClearConfirm = true }
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= KeJiLayout.SettingsSplitMin
        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                // 左侧分组目录（平板经典设置双栏风格）
                Surface(
                    modifier = Modifier.width(248.dp).fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("设置中心", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                        sections.forEachIndexed { idx, (title, sub, icon) ->
                            val selected = sectionIdx == idx
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.background,
                                modifier = Modifier.fillMaxWidth().clickable { sectionIdx = idx }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column {
                                        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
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
                        .verticalScroll(rememberScrollState())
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
                    sections.forEachIndexed { idx, (title, _, _) ->
                        val selected = sectionIdx == idx
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { sectionIdx = idx }
                        ) {
                            Text(title, style = MaterialTheme.typography.labelMedium, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
                    RenderSectionContent()
                }
            }
        }
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("确认初始化空白学期？", fontWeight = FontWeight.Bold) },
            text = { Text("此操作会重置当前课表与笔记为纯净空白学期（API 密钥与已保存的模型方案会保留），原有课表和笔记将被清空，是否继续？") },
            confirmButton = {
                Button(onClick = {
                    showRestoreConfirm = false
                    AppRepository.restoreSampleData(context)
                    Toast.makeText(context, "已初始化纯净空白学期", Toast.LENGTH_SHORT).show()
                }) { Text("确认重置") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) { Text("取消") }
            }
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
                    Triple("DeepSeek 官方", "https://api.deepseek.com/v1", "deepseek-chat")
                )
            }
        }
        AlertDialog(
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
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showOfficialUrlMenu = true },
                            shape = RoundedCornerShape(10.dp),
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
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newProfModelDraft,
                        onValueChange = { newProfModelDraft = it },
                        label = { Text("模型名称（Model）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newProfKeyDraft,
                        onValueChange = { newProfKeyDraft = it },
                        label = { Text("API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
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
                    Toast.makeText(context, "已保存方案「$name」", Toast.LENGTH_SHORT).show()
                }) { Text("保存方案") }
            },
            dismissButton = {
                TextButton(onClick = { pendingProfileTarget = null }) { Text("取消") }
            }
        )
    }

    deletingProfile?.let { prof ->
        AlertDialog(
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
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("确认移除") }
            },
            dismissButton = {
                TextButton(onClick = { deletingProfile = null }) { Text("取消") }
            }
        )
    }

    editingProfile?.let { prof ->
        AlertDialog(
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
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editProfUrl,
                        onValueChange = { editProfUrl = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editProfModel,
                        onValueChange = { editProfModel = it },
                        label = { Text("模型名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editProfKey,
                        onValueChange = { editProfKey = it },
                        label = { Text("API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (prof.targetType == "asr") {
                        OutlinedTextField(
                            value = editProfAppId,
                            onValueChange = { editProfAppId = it },
                            label = { Text("AppID（讯飞选填）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editProfSecret,
                            onValueChange = { editProfSecret = it },
                            label = { Text("SecretKey（讯飞选填）") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editProfLiveModel,
                            onValueChange = { editProfLiveModel = it },
                            label = { Text("课中实时流式模型") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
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
                    Toast.makeText(context, "已按 ID 更新方案「${updatedProfile.name}」", Toast.LENGTH_SHORT).show()
                }) { Text("保存修改") }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = null }) { Text("取消") }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("确认清空当前学期数据？", fontWeight = FontWeight.Bold) },
            text = { Text("此操作将清空当前学期的全部课程与知识库笔记且不可撤销，确定继续吗？") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        AppRepository.clearAllCoursesAndNotes(context)
                        Toast.makeText(context, "已清空当前学期课程与笔记", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun LlmConfigCard(
    modifier: Modifier,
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
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        var showVisionSection by rememberSaveable { mutableStateOf(false) }
        var showTavilySection by rememberSaveable { mutableStateOf(false) }
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("总结与随堂大模型 API（多厂商可保存切换）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("用于随堂提问、课后陪学梳理及将转写文稿整理为背诵提纲。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ModelProfileBar(
                title = "已保存的大模型方案（点按一键切换）",
                profiles = profiles,
                activeProfileId = activeProfileId,
                activeBaseUrl = dsUrl,
                activeModel = dsModel,
                onSaveCurrent = onSaveNewProfile,
                onUpdateActive = onUpdateActiveProfile,
                onApply = onApplyProfile,
                onEdit = onEditProfile,
                onDelete = onDeleteProfile
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = dsUrl,
                    onValueChange = onDsUrl,
                    label = { Text("请求地址（Base URL）") },
                    placeholder = { Text("https://api.deepseek.com/v1") },
                    singleLine = true,
                    modifier = Modifier.weight(1.15f)
                )
                OutlinedTextField(
                    value = dsModel,
                    onValueChange = onDsModel,
                    label = { Text("模型名称（Model）") },
                    placeholder = { Text("deepseek-flash") },
                    singleLine = true,
                    modifier = Modifier.weight(0.85f)
                )
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple("deepseek-flash", "https://api.deepseek.com/v1", "DeepSeek-Flash (推荐)"),
                    Triple("deeprelay/deepseek-v4.1-flash", "https://api.deeprelay.ai/v1", "DeepRelay V4.1"),
                    Triple("qwen-flash", "https://dashscope.aliyuncs.com/compatible-mode/v1", "百炼 Qwen-Flash"),
                    Triple("qwen-long", "https://dashscope.aliyuncs.com/compatible-mode/v1", "百炼 Qwen-Long"),
                    Triple("deepseek-v4-pro", "https://api.deepseek.com/v1", "DeepSeek-V4-Pro")
                ).forEach { (id, presetUrl, label) ->
                    FilterChip(
                        selected = dsModel.trim() == id,
                        onClick = {
                            onDsModel(id)
                            onDsUrl(presetUrl)
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            OutlinedTextField(value = dsKey, onValueChange = onDsKey, label = { Text("API Key") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())

            // 独立看图模型折叠区
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showVisionSection = !showVisionSection },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("独立看图模型（可选）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (visionModel.isNotBlank()) "当前已配置：${visionModel.trim()}" else "未单独配置（默认复用上方主模型）",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (visionModel.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (showVisionSection) "收起 ▴" else "展开配置 ▾",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (showVisionSection) {
                        ModelProfileBar(
                            title = "已保存的看图方案（点按一键切换）",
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = visionModel.trim() == "qwen3.8-flash" && visionBaseUrl.contains("dashscope.aliyuncs.com"),
                                onClick = {
                                    onVisionModel("qwen3.8-flash")
                                    onVisionBaseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1")
                                },
                                label = { Text("一键填入百炼 qwen3.8-flash 看图", style = MaterialTheme.typography.labelSmall) }
                            )
                            if (visionModel.isNotBlank() || visionBaseUrl.isNotBlank() || visionApiKey.isNotBlank()) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        onVisionModel("")
                                        onVisionBaseUrl("")
                                        onVisionApiKey("")
                                    },
                                    label = { Text("清空（随主模型）", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = visionModel,
                                onValueChange = onVisionModel,
                                label = { Text("看图模型") },
                                placeholder = { Text("qwen3.8-flash") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                            OutlinedTextField(
                                value = visionBaseUrl,
                                onValueChange = onVisionBaseUrl,
                                label = { Text("看图 Base URL（选填）") },
                                placeholder = { Text("留空复用主地址") },
                                singleLine = true,
                                modifier = Modifier.weight(1.1f)
                            )
                        }
                        OutlinedTextField(
                            value = visionApiKey,
                            onValueChange = onVisionApiKey,
                            label = { Text("看图 API Key（选填，留空复用上方 Key）") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Tavily 联网搜索折叠区
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showTavilySection = !showTavilySection },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tavily 外部联网搜索（可选兜底）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (tavilyKey.isNotBlank()) "已配置 Tavily Key（仅用于无原生联网的中转站；DeepSeek / 百炼千问走原生联网）" else "未配置（DeepSeek / 百炼千问走原生联网；中转站无原生联网时才需配置）",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tavilyKey.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (showTavilySection) "收起 ▴" else "展开配置 ▾",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (showTavilySection) {
                        OutlinedTextField(
                            value = tavilyKey,
                            onValueChange = onTavilyKey,
                            label = { Text("Tavily API Key（免费版 1000 次/月）") },
                            placeholder = { Text("tvly-...（app.tavily.com 免费获取）") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton(onClick = onTest, enabled = !testing, shape = RoundedCornerShape(12.dp)) {
                    Text(if (testing) "测试中..." else "测试连通性")
                }
                Spacer(Modifier.width(10.dp))
                Button(onClick = onSave, shape = RoundedCornerShape(12.dp)) { Text("保存配置") }
            }
        }
    }
}

@Composable
private fun AsrConfigCard(
    modifier: Modifier,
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
    val dlState by LocalSherpaAsrEngine.downloadState.collectAsState()
    val punctDlState by LocalSherpaAsrEngine.punctDownloadState.collectAsState()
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

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("语音转文字 ASR 引擎", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("按需在云端 API 与端侧离线 SenseVoice 之间切换，界面仅展示当前启用模式。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // 顶层引擎切换
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "cloud_openai" to "云端高精度 API（推荐）",
                    "local_sherpa" to "端侧离线 SenseVoice（0 费用）"
                ).forEach { (mode, label) ->
                    val selected = asrEngineMode == mode
                    OutlinedButton(
                        onClick = {
                            if (mode == "local_sherpa" && readyLocalModel != null && localAsrModelDir.isBlank()) {
                                onOfflineModelReady(readyLocalModel.rootDir.absolutePath)
                            }
                            onAsrEngineMode(mode)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            if (asrEngineMode == "local_sherpa") {
                var showAdvancedOfflinePaths by rememberSaveable { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (readyLocalModel != null) SuccessGreen.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, if (readyLocalModel != null) SuccessGreen.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant)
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
                                    color = if (readyLocalModel != null) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val isBusy = dlState.phase == OfflineDownloadPhase.DOWNLOADING || dlState.phase == OfflineDownloadPhase.EXTRACTING
                            if (isBusy) {
                                OutlinedButton(onClick = { LocalSherpaAsrEngine.cancelDownload() }, shape = RoundedCornerShape(10.dp)) {
                                    Text("取消下载")
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            LocalSherpaAsrEngine.startDownloadModel(context = context, downloadUrl = mirrorUrlDraft) { readyDir ->
                                                onOfflineModelReady(readyDir)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text(if (readyLocalModel != null) "重新下载" else "一键下载 (~228 MB)") }
                                    if (readyLocalModel != null) {
                                        OutlinedButton(
                                            onClick = {
                                                LocalSherpaAsrEngine.deleteDownloadedModel(context, localAsrModelDir)
                                                onLocalAsrModelDir("")
                                                onAsrEngineMode("cloud_openai")
                                                modelScanTick++
                                                Toast.makeText(context, "已卸载 SenseVoice 模型并释放存储空间", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = RoundedCornerShape(10.dp),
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
                                color = if (dlState.phase == OfflineDownloadPhase.ERROR) MaterialTheme.colorScheme.error else SuccessGreen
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
                                    color = if (readyPunctFile != null) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val isPunctBusy = punctDlState.phase == OfflineDownloadPhase.DOWNLOADING || punctDlState.phase == OfflineDownloadPhase.EXTRACTING
                            if (isPunctBusy) {
                                OutlinedButton(onClick = { LocalSherpaAsrEngine.cancelPunctDownload() }, shape = RoundedCornerShape(10.dp)) {
                                    Text("取消下载")
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            LocalSherpaAsrEngine.startDownloadPunctModel(context = context, downloadUrl = punctUrlDraft) {
                                                modelScanTick++
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text(if (readyPunctFile != null) "重新下载" else "下载标点包") }
                                    if (readyPunctFile != null) {
                                        OutlinedButton(
                                            onClick = {
                                                LocalSherpaAsrEngine.deleteDownloadedPunctModel(context)
                                                modelScanTick++
                                                Toast.makeText(context, "已卸载离线标点模型", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = RoundedCornerShape(10.dp),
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
                                color = if (punctDlState.phase == OfflineDownloadPhase.ERROR) MaterialTheme.colorScheme.error else SuccessGreen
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
                                label = { Text("主模型下载地址") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = punctUrlDraft,
                                onValueChange = { punctUrlDraft = it },
                                label = { Text("标点模型下载地址") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = localAsrModelDir,
                                onValueChange = onLocalAsrModelDir,
                                label = { Text("本地模型目录") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                ModelProfileBar(
                    title = "已保存的语音识别方案（点按一键切换）",
                    profiles = profiles,
                    activeProfileId = activeProfileId,
                    activeBaseUrl = asrUrl,
                    activeModel = asrModel,
                    onSaveCurrent = onSaveNewProfile,
                    onUpdateActive = onUpdateActiveProfile,
                    onApply = onApplyProfile,
                    onEdit = onEditProfile,
                    onDelete = onDeleteProfile
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = asrUrl, onValueChange = onAsrUrl, label = { Text("请求地址（Base URL）") }, placeholder = { Text("https://dashscope.aliyuncs.com/api/v1") }, singleLine = true, modifier = Modifier.weight(1.1f))
                    OutlinedTextField(value = asrModel, onValueChange = onAsrModel, label = { Text("课后全量转写模型") }, placeholder = { Text("qwen3-asr-flash") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                OutlinedTextField(value = asrKey, onValueChange = onAsrKey, label = { Text("API Key（Bearer Token）") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("课中实时字幕轨道", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "dashscope_ws" to "百炼流式 WebSocket（秒级出字）",
                                "chunk_http" to "兼容分片 HTTP"
                            ).forEach { (mode, label) ->
                                val selected = liveAsrMode == mode
                                OutlinedButton(
                                    onClick = { onLiveAsrMode(mode) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        if (liveAsrMode == "dashscope_ws") {
                            OutlinedTextField(
                                value = liveAsrModel,
                                onValueChange = onLiveAsrModel,
                                label = { Text("实时流式模型（paraformer-realtime-v2 / fun-asr-realtime）") },
                                placeholder = { Text("paraformer-realtime-v2") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                var showXunfeiFields by rememberSaveable { mutableStateOf(asrAppId.isNotBlank() || asrSecret.isNotBlank()) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showXunfeiFields = !showXunfeiFields },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("讯飞专用参数（选填，非讯飞接口可忽略）", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(if (showXunfeiFields) "收起 ▴" else "展开 ▾", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (showXunfeiFields) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(value = asrAppId, onValueChange = onAsrAppId, label = { Text("AppID") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = asrSecret, onValueChange = onAsrSecret, label = { Text("SecretKey") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                testStatus?.let { (ok, msg) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (ok) SuccessGreen.copy(alpha = 0.12f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) SuccessGreen else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = onTest, enabled = !testing, shape = RoundedCornerShape(12.dp)) {
                        Text(if (testing) "测试中..." else "测试 ASR 连通性")
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(onClick = onSave, shape = RoundedCornerShape(12.dp)) { Text("保存 ASR 配置") }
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
    var holidayDraft by remember { mutableStateOf("") }
    var startDateDraft by remember(activeSemester.id, activeSemester.startDate) {
        mutableStateOf(activeSemester.startDate)
    }
    var weekDraft by remember(activeSemester.id, activeSemester.currentWeek) {
        mutableIntStateOf(activeSemester.currentWeek.coerceIn(1, 26))
    }
    var showCalendarSection by rememberSaveable { mutableStateOf(false) }
    var showLowFreqParams by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("录音与课表提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (onTestAlert != null) {
                    OutlinedButton(onClick = onTestAlert, shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("预览下节课提醒弹窗", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // 1. 分组 A：收音与音质
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("收音与音质", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("端侧远场语音增强（90Hz去底噪 + 软件平滑AGC + 防爆限幅）", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("自动过滤空调轰鸣与桌面震动，抬升后排人声响度并限制拍桌突响削波（同步优化录音与 ASR）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.audioEnhanceEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(audioEnhanceEnabled = it)) }
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("收音灵敏度与音频源：", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "classroom_far" to "远场教室(CAMCORDER · 推荐)",
                                "voice_recognition" to "近场抗噪(VOICE_RECOGNITION)",
                                "unprocessed" to "原始高保真(UNPROCESSED)"
                            ).forEach { (mode, label) ->
                                val active = settings.recordingAudioSource == mode
                                OutlinedButton(
                                    onClick = { onUpdateSettings(settings.copy(recordingAudioSource = mode)) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                                ) { Text(label, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("录音编码码率：", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(100.dp))
                        listOf(64 to "64 kbps（高清辅音推荐）", 32 to "32 kbps（省体积）").forEach { (kbps, label) ->
                            val active = settings.audioBitrateKbps == kbps
                            OutlinedButton(
                                onClick = { onUpdateSettings(settings.copy(audioBitrateKbps = kbps)) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                            ) { Text(label, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                        }
                    }
                }
            }

            // 2. 分组 B：实时听讲与自动续录
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("实时听讲与自动续录", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("默认开启「实时听讲 & 自动抓老师提问」", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("录音同时分段识别老师提问与重点，方便走神时一抬头救急", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.liveTranscriptEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(liveTranscriptEnabled = it)) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("相邻连堂课自动合并", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("同一天同教室紧邻的同一课程合并为整段录音与一次提醒", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.mergeConsecutiveClasses,
                            onCheckedChange = { onUpdateSettings(settings.copy(mergeConsecutiveClasses = it)) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("每日 00:05 自动同步当前教学周", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("根据学期「开学周一日期」自动跨周推进并刷新桌面微件", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.autoAdvanceWeek,
                            onCheckedChange = { onUpdateSettings(settings.copy(autoAdvanceWeek = it)) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("课间暂停后上课前 1 分钟自动续录", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("课间手动暂停后，依据课表下一小节开课前 1 分钟（预备铃响起时）自动恢复录音；通知栏支持一键取消本次续录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.autoResumeBreakEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(autoResumeBreakEnabled = it)) }
                        )
                    }

                    if (settings.autoResumeBreakEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动续录时轻微短震提示（25ms）", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("无声短震提醒已复录，适合教室静音场景", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.autoResumeVibrate,
                                onCheckedChange = { onUpdateSettings(settings.copy(autoResumeVibrate = it)) }
                            )
                        }
                    }
                }
            }

            // 2. 学期教学周与节假日校准（折叠）
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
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
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                showWeekMondayDatePicker(context, startDateDraft) { pickedMonday ->
                                    startDateDraft = pickedMonday
                                }
                            }) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("选日期")
                            }
                            Button(onClick = {
                                AppRepository.setSemesterStartDateAndRecalc(context, startDateDraft)
                                    .onSuccess { (monday, week) ->
                                        Toast.makeText(context, "已设置第1周周一为 $monday（当前第 $week 周）", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: "日期格式无效", Toast.LENGTH_SHORT).show()
                                    }
                            }) { Text("应用并算周") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("或按今天是：", style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = { weekDraft = (weekDraft - 1).coerceIn(1, 26) }, shape = RoundedCornerShape(8.dp)) { Text("-") }
                                Text("第 $weekDraft 周", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                OutlinedButton(onClick = { weekDraft = (weekDraft + 1).coerceIn(1, 26) }, shape = RoundedCornerShape(8.dp)) { Text("+") }
                            }
                            OutlinedButton(onClick = {
                                val (monday, week) = AppRepository.calibrateWeekAsToday(context, weekDraft)
                                Toast.makeText(context, "已锁定本周为第 $week 周，第1周周一校准为 $monday", Toast.LENGTH_LONG).show()
                            }) {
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
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val d = holidayDraft.trim()
                                        if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(d)) {
                                            Toast.makeText(context, "请输入 YYYY-MM-DD 格式日期", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        onUpdateSettings(settings.copy(holidayDates = (settings.holidayDates + d).sorted().toSet()))
                                        holidayDraft = ""
                                    },
                                    shape = RoundedCornerShape(10.dp)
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
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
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
                            Text("更多课表与高级参数（低频）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("兼容分片周期：", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(100.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(15 to "15秒", 30 to "30秒", 60 to "1分钟", 90 to "90秒").forEach { (s, label) ->
                                    val active = settings.liveChunkSeconds == s
                                    OutlinedButton(
                                        onClick = { onUpdateSettings(settings.copy(liveChunkSeconds = s)) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                                    ) { Text(label, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                                }
                            }
                        }
                        Text(
                            text = "已启用句尾静音停顿切分：到达周期后最多多等 6 秒寻找老师换气停顿，大幅减少句子拦腰截断。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("课前提前量：", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(100.dp))
                            listOf(1, 3, 5).forEach { m ->
                                val active = settings.leadMinutes == m
                                OutlinedButton(
                                    onClick = { onUpdateSettings(settings.copy(leadMinutes = m)) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                                ) { Text("${m}分钟", color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("弹窗倒计时：", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(100.dp))
                            listOf(5, 10, 15).forEach { s ->
                                val active = settings.alertCountdownSec == s
                                OutlinedButton(
                                    onClick = { onUpdateSettings(settings.copy(alertCountdownSec = s)) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                                ) { Text("${s}秒", color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("教务自签证书信任白名单", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                if (settings.trustedEduHosts.isNotEmpty()) {
                                    TextButton(onClick = { onUpdateSettings(settings.copy(trustedEduHosts = emptySet())) }) {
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotesAndReadingSettingsCard(
    modifier: Modifier,
    settings: com.kejipad.app.model.AppSettings,
    onUpdateSettings: (com.kejipad.app.model.AppSettings) -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("笔记、图表与阅读偏好", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("重点高亮颜色将同步应用在知识库阅读与 Word/PDF 讲义导出；字号与背诵挖空可在知识库顶栏「阅读」中随时切换。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("笔记重点加粗与导出高亮色", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "" to "默认主题蓝",
                            "#D97706" to "琥珀金",
                            "#16A34A" to "翠绿",
                            "#E11D48" to "珊瑚红",
                            "#7C3AED" to "紫罗兰",
                            "#1B2230" to "深黑"
                        ).forEach { (hex, label) ->
                            val selected = settings.noteHighlightColorHex.equals(hex, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateSettings(settings.copy(noteHighlightColorHex = hex)) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "允许输出数学函数 / 统计图表 / GeoGebra",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "默认开启。按需输出 ```chart 函数/统计图与 ```geogebra 3D 指令（无数据时严禁编造图表）。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.enableChartDsl,
                            onCheckedChange = { enabled ->
                                onUpdateSettings(settings.copy(enableChartDsl = enabled))
                            }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "允许输出思维导图 / 流程图卡片",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "默认关闭。开启后在知识库与总结中额外注入 ```mindmap 脑图与 ```flow 流程图排版提示词。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.enableMindmapDsl,
                            onCheckedChange = { enabled ->
                                onUpdateSettings(settings.copy(enableMindmapDsl = enabled))
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceAndAdvancedCard(
    modifier: Modifier,
    context: Context,
    settings: com.kejipad.app.model.AppSettings,
    onUpdateSettings: (com.kejipad.app.model.AppSettings) -> Unit,
    onRestoreDemo: () -> Unit,
    onClearAll: () -> Unit
) {
    var showDangerZone by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("外观与高级实验室", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("全局外观风格", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text("统一切换课表、知识库、录音台与夜间阅读配色", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "system" to "跟随系统",
                            "light" to "洁净浅色",
                            "warm" to "护眼暖米",
                            "dark" to "静谧暗夜"
                        ).forEach { (mode, label) ->
                            val active = settings.uiThemeMode == mode
                            OutlinedButton(
                                onClick = { onUpdateSettings(settings.copy(uiThemeMode = mode)) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            AdvancedPromptWorkshopSection(
                context = context,
                settings = settings,
                onUpdateSettings = onUpdateSettings
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showDangerZone = !showDangerZone },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("数据重置与危险操作（默认收起防误触）", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                        Text(if (showDangerZone) "收起 ▴" else "展开 ▾", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (showDangerZone) {
                        Text("仅清除当前学期课表与笔记，已保存的 API 密钥与模型方案会保留。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onRestoreDemo, shape = RoundedCornerShape(10.dp)) { Text("初始化空白学期") }
                            OutlinedButton(
                                onClick = onClearAll,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) { Text("清空当前学期数据") }
                        }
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
    var unlocked by rememberSaveable { mutableStateOf(false) }
    var summaryDraft by remember(settings.summaryPrompt) { mutableStateOf(settings.summaryPrompt) }
    var companionDraft by remember(settings.companionPrompt) { mutableStateOf(settings.companionPrompt) }
    var floatingDraft by remember(settings.floatingPrompt) { mutableStateOf(settings.floatingPrompt) }
    var showApplyConfirm by remember { mutableStateOf(false) }
    var showResetAllConfirm by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var newPresetNameDraft by remember { mutableStateOf("") }
    var editingPromptPreset by remember { mutableStateOf<PromptPreset?>(null) }
    var editPresetName by remember { mutableStateOf("") }
    var editPresetSummary by remember { mutableStateOf("") }
    var editPresetCompanion by remember { mutableStateOf("") }
    var editPresetFloating by remember { mutableStateOf("") }

    val allPresets = remember(settings.customPromptPresets) {
        PromptDefaults.allPresets(settings.customPromptPresets)
    }
    val activeCustomPreset = remember(settings.customPromptPresets, settings.activePromptPresetId) {
        settings.customPromptPresets.firstOrNull { it.id == settings.activePromptPresetId }
    }
    val hasPendingEdits = summaryDraft.trim() != settings.summaryPrompt.trim() ||
        companionDraft.trim() != settings.companionPrompt.trim() ||
        floatingDraft.trim() != settings.floatingPrompt.trim()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 隐蔽折叠入口：日常不占视线，需要深度调教时点开
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { unlocked = !unlocked }
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "高级实验室 · 全场景 Prompt 与学科模板管理（改动将影响 AI 输出）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
            Text(
                text = if (unlocked) "收起 ▴" else "展开 ▾",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }

        if (unlocked) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "底座安全护栏（课表 JSON 解析契约、Prefix Caching 缓存结构、跨课误选防拒答）由系统自动锁定保护；下方仅开放可安全定制的教学与输出角色提示词，支持 {{course}} 与 {{keywords}} 变量。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("学科与场景预设方案（点按立即切换）：", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allPresets.forEach { preset ->
                                val active = settings.activePromptPresetId == preset.id
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        summaryDraft = preset.summaryPrompt
                                        companionDraft = preset.companionPrompt
                                        floatingDraft = preset.floatingPrompt
                                        onUpdateSettings(
                                            settings.copy(
                                                activePromptPresetId = preset.id,
                                                summaryPrompt = preset.summaryPrompt,
                                                companionPrompt = preset.companionPrompt,
                                                floatingPrompt = preset.floatingPrompt
                                            )
                                        )
                                        Toast.makeText(context, "已切换场景模板「${preset.name}」", Toast.LENGTH_SHORT).show()
                                    },
                                    label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                                    trailingIcon = if (!preset.builtIn) {
                                        {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = "编辑预设",
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable {
                                                            editingPromptPreset = preset
                                                            editPresetName = preset.name
                                                            editPresetSummary = preset.summaryPrompt
                                                            editPresetCompanion = preset.companionPrompt
                                                            editPresetFloating = preset.floatingPrompt
                                                        }
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "删除预设",
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable {
                                                            val remaining = settings.customPromptPresets.filterNot { it.id == preset.id }
                                                            val fallbackId = if (settings.activePromptPresetId == preset.id) "default" else settings.activePromptPresetId
                                                            val fallbackPreset = PromptDefaults.allPresets(remaining).firstOrNull { it.id == fallbackId }
                                                                ?: PromptDefaults.BUILT_IN_PRESETS.first()
                                                            onUpdateSettings(
                                                                settings.copy(
                                                                    customPromptPresets = remaining,
                                                                    activePromptPresetId = fallbackPreset.id,
                                                                    summaryPrompt = if (settings.activePromptPresetId == preset.id) fallbackPreset.summaryPrompt else settings.summaryPrompt,
                                                                    companionPrompt = if (settings.activePromptPresetId == preset.id) fallbackPreset.companionPrompt else settings.companionPrompt,
                                                                    floatingPrompt = if (settings.activePromptPresetId == preset.id) fallbackPreset.floatingPrompt else settings.floatingPrompt
                                                                )
                                                            )
                                                        }
                                                )
                                            }
                                        }
                                    } else null
                                )
                            }
                        }
                    }

                    // 1. 课后提纲整理 Prompt
                    Text(
                        text = "提示：资料真实性边界、防脑补约束与输出格式契约由软件底层固定保证；此处编辑仅作为补充学科风格与表达偏好。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("① 课后知识提纲整理 Prompt", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { summaryDraft = PromptDefaults.DEFAULT_SUMMARY_PROMPT }) {
                                Text("填回默认", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        OutlinedTextField(
                            value = summaryDraft,
                            onValueChange = { summaryDraft = it },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 2. 知识库 / 录音台完整 AI 陪学 Prompt
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("② 知识库与录音台 AI 陪学 Prompt", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { companionDraft = PromptDefaults.DEFAULT_COMPANION_PROMPT }) {
                                Text("填回默认", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        OutlinedTextField(
                            value = companionDraft,
                            onValueChange = { companionDraft = it },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 3. 课中悬浮窗极简速答 Prompt
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("③ 课中悬浮窗极简速答 Prompt", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { floatingDraft = PromptDefaults.DEFAULT_FLOATING_PROMPT }) {
                                Text("填回默认", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        OutlinedTextField(
                            value = floatingDraft,
                            onValueChange = { floatingDraft = it },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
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
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("另存为新方案") }

                        OutlinedButton(
                            onClick = { showResetAllConfirm = true },
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("全部恢复默认") }

                        Button(
                            enabled = hasPendingEdits,
                            onClick = { showApplyConfirm = true },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                if (activeCustomPreset != null) "更新「${activeCustomPreset.name}」"
                                else "保存修改（需确认）"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showApplyConfirm) {
        AlertDialog(
            onDismissRequest = { showApplyConfirm = false },
            title = {
                Text(
                    if (activeCustomPreset != null) "更新自定义方案「${activeCustomPreset.name}」？"
                    else "二次确认：应用自定义 Prompt？",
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
                    val sPrompt = summaryDraft.trim().ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT }
                    val cPrompt = companionDraft.trim().ifBlank { PromptDefaults.DEFAULT_COMPANION_PROMPT }
                    val fPrompt = floatingDraft.trim().ifBlank { PromptDefaults.DEFAULT_FLOATING_PROMPT }
                    summaryDraft = sPrompt
                    companionDraft = cPrompt
                    floatingDraft = fPrompt
                    val targetCustom = activeCustomPreset
                    if (targetCustom != null) {
                        val updatedPresets = settings.customPromptPresets.map { p ->
                            if (p.id == targetCustom.id) {
                                p.copy(
                                    summaryPrompt = sPrompt,
                                    companionPrompt = cPrompt,
                                    floatingPrompt = fPrompt
                                )
                            } else p
                        }
                        onUpdateSettings(
                            settings.copy(
                                customPromptPresets = updatedPresets,
                                activePromptPresetId = targetCustom.id,
                                summaryPrompt = sPrompt,
                                companionPrompt = cPrompt,
                                floatingPrompt = fPrompt
                            )
                        )
                        Toast.makeText(context, "已更新方案「${targetCustom.name}」", Toast.LENGTH_SHORT).show()
                    } else {
                        onUpdateSettings(
                            settings.copy(
                                summaryPrompt = sPrompt,
                                companionPrompt = cPrompt,
                                floatingPrompt = fPrompt,
                                activePromptPresetId = "custom_live"
                            )
                        )
                        Toast.makeText(context, "已保存自定义 Prompt 配置", Toast.LENGTH_SHORT).show()
                    }
                    showApplyConfirm = false
                }) { Text(if (activeCustomPreset != null) "确认更新" else "确认应用") }
            },
            dismissButton = {
                TextButton(onClick = { showApplyConfirm = false }) { Text("取消") }
            }
        )
    }

    editingPromptPreset?.let { preset ->
        AlertDialog(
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
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPresetSummary,
                        onValueChange = { editPresetSummary = it },
                        label = { Text("① 课后知识提纲整理 Prompt") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPresetCompanion,
                        onValueChange = { editPresetCompanion = it },
                        label = { Text("② 知识库与录音台 AI 陪学 Prompt") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPresetFloating,
                        onValueChange = { editPresetFloating = it },
                        label = { Text("③ 课中悬浮窗极简速答 Prompt") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newName = editPresetName.trim().ifBlank { preset.name }
                    val sPrompt = editPresetSummary.trim().ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT }
                    val cPrompt = editPresetCompanion.trim().ifBlank { PromptDefaults.DEFAULT_COMPANION_PROMPT }
                    val fPrompt = editPresetFloating.trim().ifBlank { PromptDefaults.DEFAULT_FLOATING_PROMPT }
                    val updatedPresets = settings.customPromptPresets.map { p ->
                        if (p.id == preset.id) {
                            p.copy(
                                name = newName,
                                summaryPrompt = sPrompt,
                                companionPrompt = cPrompt,
                                floatingPrompt = fPrompt
                            )
                        } else p
                    }
                    val isCurrent = settings.activePromptPresetId == preset.id
                    if (isCurrent) {
                        summaryDraft = sPrompt
                        companionDraft = cPrompt
                        floatingDraft = fPrompt
                    }
                    onUpdateSettings(
                        settings.copy(
                            customPromptPresets = updatedPresets,
                            summaryPrompt = if (isCurrent) sPrompt else settings.summaryPrompt,
                            companionPrompt = if (isCurrent) cPrompt else settings.companionPrompt,
                            floatingPrompt = if (isCurrent) fPrompt else settings.floatingPrompt
                        )
                    )
                    editingPromptPreset = null
                    Toast.makeText(context, "已按 ID 更新方案「$newName」", Toast.LENGTH_SHORT).show()
                }) { Text("保存修改") }
            },
            dismissButton = {
                TextButton(onClick = { editingPromptPreset = null }) { Text("取消") }
            }
        )
    }

    if (showResetAllConfirm) {
        AlertDialog(
            onDismissRequest = { showResetAllConfirm = false },
            title = { Text("恢复出厂默认 Prompt？", fontWeight = FontWeight.Bold) },
            text = { Text("将三项提示词全部还原为「通用期末背诵（默认）」，已另存的场景预设仍会保留。") },
            confirmButton = {
                Button(onClick = {
                    val def = PromptDefaults.BUILT_IN_PRESETS.first()
                    summaryDraft = def.summaryPrompt
                    companionDraft = def.companionPrompt
                    floatingDraft = def.floatingPrompt
                    onUpdateSettings(
                        settings.copy(
                            activePromptPresetId = def.id,
                            summaryPrompt = def.summaryPrompt,
                            companionPrompt = def.companionPrompt,
                            floatingPrompt = def.floatingPrompt
                        )
                    )
                    showResetAllConfirm = false
                    Toast.makeText(context, "已全部恢复出厂默认 Prompt", Toast.LENGTH_SHORT).show()
                }) { Text("确认恢复") }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllConfirm = false }) { Text("取消") }
            }
        )
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("另存为学科/场景预设", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("将当前三段提示词打包保存为可一键切换的场景方案：", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = newPresetNameDraft,
                        onValueChange = { newPresetNameDraft = it },
                        label = { Text("场景名称（如：环境经济学论述 / 高数推导）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newPresetNameDraft.isNotBlank(),
                    onClick = {
                        val name = newPresetNameDraft.trim()
                        val sPrompt = summaryDraft.trim().ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT }
                        val cPrompt = companionDraft.trim().ifBlank { PromptDefaults.DEFAULT_COMPANION_PROMPT }
                        val fPrompt = floatingDraft.trim().ifBlank { PromptDefaults.DEFAULT_FLOATING_PROMPT }
                        val preset = PromptPreset(
                            id = "pp_${java.util.UUID.randomUUID().toString().take(8)}",
                            name = name,
                            summaryPrompt = sPrompt,
                            companionPrompt = cPrompt,
                            floatingPrompt = fPrompt,
                            builtIn = false
                        )
                        val updated = settings.customPromptPresets.filterNot { it.name == name } + preset
                        onUpdateSettings(
                            settings.copy(
                                customPromptPresets = updated,
                                activePromptPresetId = preset.id,
                                summaryPrompt = sPrompt,
                                companionPrompt = cPrompt,
                                floatingPrompt = fPrompt
                            )
                        )
                        showSavePresetDialog = false
                        Toast.makeText(context, "已保存并启用预设「$name」", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("确认保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("取消") }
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
        Triple("精确闹钟（SCHEDULE_EXACT_ALARM）", "保证课前 3 分钟准时唤醒弹窗", alarmOk to {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    })
                }.onFailure { OemKeepAliveHelper.openAppDetails(context) }
            }
        }),
        Triple("锁屏全屏弹窗权限（Android 14+）", "允许息屏或锁屏态直接弹出课前倒计时界面", fullScreenOk to {
            OemKeepAliveHelper.openFullScreenIntentSettings(context)
        }),
        Triple("麦克风与通知权限", "允许自动录音并在通知栏显示打点快捷按钮", (micOk && notifOk) to { onRequestMicAndNotif() }),
        Triple(profile.overlayTitle, profile.overlayDesc, overlayOk to {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
            }.onFailure { OemKeepAliveHelper.openAppDetails(context) }
        }),
        Triple(profile.batteryTitle, profile.batteryDesc, batteryOk to {
            OemKeepAliveHelper.openBatteryOptimization(context, profile.family)
        }),
        Triple(profile.backgroundPopupTitle, profile.backgroundPopupDesc, false to {
            OemKeepAliveHelper.openOemBackgroundAndAutostart(context, profile.family)
        })
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.cardTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(profile.cardSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(10.dp)) { Text("刷新状态") }
            }

            checks.forEach { (title, desc, pair) ->
                val (ok, action) = pair
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(10.dp))
                        if (ok) {
                            Surface(shape = RoundedCornerShape(999.dp), color = SuccessGreen.copy(alpha = 0.16f)) {
                                Text("已授权", color = SuccessGreen, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        } else {
                            Button(onClick = { action() }, shape = RoundedCornerShape(999.dp)) { Text("去开启") }
                        }
                    }
                }
            }
        }
    }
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
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (activeProfile != null && onUpdateActive != null) {
                        OutlinedButton(onClick = { onUpdateActive(activeProfile) }, shape = RoundedCornerShape(999.dp)) {
                            Text("更新「${activeProfile.name}」", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(onClick = onSaveCurrent, shape = RoundedCornerShape(999.dp)) {
                        Text("+ 另存为新方案", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (profiles.isEmpty()) {
                Text(
                    text = "填好下方 Base URL、模型名与 API Key 后点「+ 保存当前为方案」，以后切换不同厂商只需一键点选。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profiles.forEach { p ->
                        val active = activeBaseUrl.trim() == p.baseUrl.trim() && activeModel.trim() == p.model.trim()
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.clickable { onApply(p) }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (active) "✓ ${p.name}" else p.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clickable { onEdit(p) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "编辑方案",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clickable { onDelete(p.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "删除方案",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
