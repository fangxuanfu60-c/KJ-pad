package com.kejipad.app.ui.theme

import androidx.compose.ui.unit.dp

/**
 * 统一语义间距体系（4dp 基础网格）。
 */
object KeJiSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 24.dp
}

/**
 * 语义响应式布局断点：
 * MainScreen 测量的是整窗宽度，扣除 NavigationRail（80dp）与分隔线（1dp）后，
 * 子页面可用内容宽度在 801dp 整窗时刚好达到 720dp 宽屏标准。
 */
object KeJiLayout {
    val WideContentMin = 720.dp
    val NavigationRailWidth = 80.dp
    val NavigationDividerWidth = 1.dp
    val NavigationRailWindowMin = WideContentMin + NavigationRailWidth + NavigationDividerWidth
    val ScheduleHeaderCompactMax = 760.dp
    val SettingsSplitMin = 740.dp
    val NotesIndexMinWidth = 260.dp
}
