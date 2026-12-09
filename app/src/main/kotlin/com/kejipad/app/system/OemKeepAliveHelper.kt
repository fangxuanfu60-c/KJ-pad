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
                cardSubtitle = "除标准权限外，小米设备必须额外开启「后台弹出界面」「锁屏显示」并将省电设为「无限制」",
                overlayTitle = "显示悬浮窗（SYSTEM_ALERT_WINDOW）",
                overlayDesc = "允许在 PPT / 其他软件上方显示极小实时字幕胶囊",
                backgroundPopupTitle = "小米「后台弹出界面」&「锁屏显示」& 自启动",
                backgroundPopupDesc = "必开！请在权限管理/其他权限中允许「后台弹出界面」「锁屏显示」和「自启动」，否则课前倒计时被拦截",
                batteryTitle = "小米省电策略（设为「无限制」）",
                batteryDesc = "请先放行电池白名单，并在应用详情→省电策略选「无限制」，同时在多任务界面长按卡片锁住本应用"
            )

            token.contains("vivo") || token.contains("iqoo") -> OemKeepAliveProfile(
                family = OemRomFamily.VIVO_ORIGINOS,
                navTitle = "OriginOS 保活",
                navSubtitle = "vivo / iQOO 后台与弹窗检查",
                cardTitle = "vivo / iQOO (OriginOS) 保活自检",
                cardSubtitle = "开启悬浮窗、后台弹出界面及后台高耗电白名单，确保课前唤醒与持续录音不被清理",
                overlayTitle = "显示悬浮窗（SYSTEM_ALERT_WINDOW）",
                overlayDesc = "允许切出应用后显示极小实时字幕悬浮按钮",
                backgroundPopupTitle = "OriginOS 后台弹出界面 & 自启动",
                backgroundPopupDesc = "在应用详情→权限中开启「后台弹出界面」「锁屏显示」与「自启动」",
                batteryTitle = "允许后台高耗电 / 电池优化白名单",
                batteryDesc = "在应用详情→耗电管理中选择「允许后台高耗电」，并在后台多任务上划加锁"
            )

            token.contains("lenovo") || token.contains("motorola") -> OemKeepAliveProfile(
                family = OemRomFamily.LENOVO_ZUI,
                navTitle = "ZUI 保活自检",
                navSubtitle = "联想平板防杀后台权限检查",
                cardTitle = "联想小新 Pad (ZUI) 保活自检",
                cardSubtitle = "将系统与桌面权限设为已授权，即可确保息屏准时弹窗不断录",
                overlayTitle = "悬浮窗 / 后台弹出权限（ZUI 关键）",
                overlayDesc = "允许息屏或使用其他 App 时弹出倒计时与迷你字幕窗",
                backgroundPopupTitle = "联想 ZUI 自启动 & 多任务卡片锁定",
                backgroundPopupDesc = "在设置→应用管理开启「允许自启动」并锁定后台卡片",
                batteryTitle = "电池优化白名单（无限制）",
                batteryDesc = "防止 90 分钟大课期间被系统省电杀后台"
            )

            else -> OemKeepAliveProfile(
                family = OemRomFamily.GENERIC,
                navTitle = "保活与弹窗自检",
                navSubtitle = "通用后台与课前唤醒权限检查",
                cardTitle = "系统后台保活与课前弹窗自检",
                cardSubtitle = "确保系统放行精确闹钟、全屏通知、悬浮窗与电池白名单，并在多任务界面锁定应用卡片",
                overlayTitle = "悬浮窗权限（SYSTEM_ALERT_WINDOW）",
                overlayDesc = "允许在其他应用上方显示迷你实时字幕悬浮窗",
                backgroundPopupTitle = "系统后台弹出 / 自启动 & 锁卡",
                backgroundPopupDesc = "在应用详情中开启「自启动」「后台弹出界面」「锁屏显示」，并在多任务视图锁定本应用",
                batteryTitle = "电池优化白名单（无限制）",
                batteryDesc = "防止 90 分钟大课期间被系统 Doze 或省电机制挂起网络与录音"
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

    fun openBatteryOptimization(context: Context, family: OemRomFamily) {
        val directIgnore = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        if (tryStartActivity(context, directIgnore)) return

        if (family == OemRomFamily.XIAOMI_HYPEROS) {
            val miuiPower = Intent().apply {
                component = ComponentName(
                    "com.miui.powerkeeper",
                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                )
                putExtra("package_name", context.packageName)
                putExtra("package_label", "课记 Pad")
            }
            if (tryStartActivity(context, miuiPower)) return
        }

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
