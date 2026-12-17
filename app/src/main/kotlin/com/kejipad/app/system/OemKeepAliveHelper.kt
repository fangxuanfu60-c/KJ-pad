package com.kejipad.app.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.util.Locale

enum class OemRomFamily {
    XIAOMI_HYPEROS,
    VIVO_ORIGINOS,
    LENOVO_ZUI,
    GENERIC
}

data class OemKeepAliveProfile(
    val family: OemRomFamily,
    val navTitle: String,
    val navSubtitle: String,
    val cardTitle: String,
    val cardSubtitle: String,
    val overlayTitle: String,
    val overlayDesc: String,
    val backgroundPopupTitle: String,
    val backgroundPopupDesc: String,
    val batteryTitle: String,
    val batteryDesc: String
)

object OemKeepAliveHelper {

    fun detectProfile(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty()
    ): OemKeepAliveProfile {
        val token = "$manufacturer $brand".lowercase(Locale.US)
        return when {
            token.contains("xiaomi") || token.contains("redmi") || token.contains("poco") -> OemKeepAliveProfile(
                family = OemRomFamily.XIAOMI_HYPEROS,
                navTitle = "小米保活自检",
                navSubtitle = "澎湃 OS / MIUI 弹窗与省电检查",
                cardTitle = "小米平板 / 手机 (HyperOS / MIUI) 保活自检",
                cardSubtitle = "普通录音使用系统麦克风权限。只有课前提醒或后台运行异常时，再查看系统提供的相关设置。",
                overlayTitle = "显示悬浮窗（SYSTEM_ALERT_WINDOW）",
                overlayDesc = "允许在 PPT / 其他软件上方显示极小实时字幕胶囊",
                backgroundPopupTitle = "小米「后台弹出界面」&「锁屏显示」& 自启动",
                backgroundPopupDesc = "如锁屏课前提醒未显示，可在系统设置中检查本机提供的相关选项；不同版本的名称可能不同。",
                batteryTitle = "小米电池设置",
                batteryDesc = "仅在后台录音反复中断时检查电源管理，不是开始录音的前置条件。"
            )

            token.contains("vivo") || token.contains("iqoo") -> OemKeepAliveProfile(
                family = OemRomFamily.VIVO_ORIGINOS,
                navTitle = "OriginOS 保活",
                navSubtitle = "vivo / iQOO 后台与弹窗检查",
                cardTitle = "vivo / iQOO (OriginOS) 保活自检",
                cardSubtitle = "录音与课前提醒分别受系统权限管理；悬浮字幕和后台设置按实际需要检查。",
                overlayTitle = "显示悬浮窗（SYSTEM_ALERT_WINDOW）",
                overlayDesc = "允许切出应用后显示极小实时字幕悬浮按钮",
                backgroundPopupTitle = "OriginOS 后台弹出界面 & 自启动",
                backgroundPopupDesc = "在应用详情→权限中开启「后台弹出界面」「锁屏显示」与「自启动」",
                batteryTitle = "OriginOS 电池设置",
                batteryDesc = "仅在后台录音反复中断时检查电源管理，不是开始录音的前置条件。"
            )

            token.contains("lenovo") || token.contains("motorola") -> OemKeepAliveProfile(
                family = OemRomFamily.LENOVO_ZUI,
                navTitle = "ZUI 保活自检",
                navSubtitle = "联想平板防杀后台权限检查",
                cardTitle = "联想小新 Pad (ZUI) 保活自检",
                cardSubtitle = "可检查系统提醒、麦克风及可选的悬浮字幕；息屏行为仍由当前系统管理。",
                overlayTitle = "悬浮窗 / 后台弹出权限（ZUI 关键）",
                overlayDesc = "允许息屏或使用其他 App 时弹出倒计时与迷你字幕窗",
                backgroundPopupTitle = "联想 ZUI 自启动 & 多任务卡片锁定",
                backgroundPopupDesc = "在设置→应用管理开启「允许自启动」并锁定后台卡片",
                batteryTitle = "联想电池设置",
                batteryDesc = "仅在后台录音反复中断时检查电源管理，不是开始录音的前置条件。"
            )

            else -> OemKeepAliveProfile(
                family = OemRomFamily.GENERIC,
                navTitle = "保活与弹窗自检",
                navSubtitle = "通用后台与课前唤醒权限检查",
                cardTitle = "系统后台保活与课前弹窗自检",
                cardSubtitle = "普通录音需要麦克风权限；其余选项按课前提醒和悬浮字幕等需求检查。",
                overlayTitle = "悬浮窗权限（SYSTEM_ALERT_WINDOW）",
                overlayDesc = "允许在其他应用上方显示迷你实时字幕悬浮窗",
                backgroundPopupTitle = "系统中的课前提醒设置",
                backgroundPopupDesc = "如课前提醒未出现，可在本机的应用详情中检查通知和锁屏显示。",
                batteryTitle = "系统电池设置",
                batteryDesc = "仅在后台录音反复中断时检查电源管理，不是开始录音的前置条件。"
            )
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (tryStartActivity(
                    context,
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                )
            ) {
                return
            }
        }
        val notifFallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        if (!tryStartActivity(context, notifFallback)) {
            openAppDetails(context)
        }
    }

    fun openOemBackgroundAndAutostart(context: Context, family: OemRomFamily) {
        val candidates: List<Intent> = when (family) {
            OemRomFamily.XIAOMI_HYPEROS -> listOf(
                Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                    putExtra("extra_pkgname", context.packageName)
                },
                Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                    component = ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.permissions.PermissionsEditorActivity"
                    )
                    putExtra("extra_pkgname", context.packageName)
                },
                Intent().apply {
                    component = ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                }
            )

            OemRomFamily.VIVO_ORIGINOS -> listOf(
                Intent().apply {
                    component = ComponentName(
                        "com.vivo.permissionmanager",
                        "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                    )
                },
                Intent().apply {
                    component = ComponentName(
                        "com.iqoo.secure",
                        "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                    )
                }
            )

            else -> emptyList()
        }

        for (intent in candidates) {
            if (tryStartActivity(context, intent)) return
        }
        openAppDetails(context)
    }

    fun openBatterySettings(context: Context) {
        if (!tryStartActivity(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
            openAppDetails(context)
        }
    }

    fun openAppDetails(context: Context) {
        tryStartActivity(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        )
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return runCatching {
            val resolved = context.packageManager.resolveActivity(intent, 0) ?: return@runCatching false
            if (!resolved.activityInfo.exported) return@runCatching false
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
