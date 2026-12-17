package com.kejipad.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Main window height before IME padding; typing should not flip between recording layouts. */
internal val LocalKeJiUnobscuredWindowHeight = staticCompositionLocalOf<Dp?> { null }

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
 * 主界面按排除侧边系统栏/挖孔后可用的窗宽判定，导航栏与分隔线占用也计入。
 */
object KeJiLayout {
    val WideContentMin = 720.dp
    val NavigationRailWidth = 84.dp
    val NavigationDividerWidth = 1.dp
    val NavigationRailWindowMin = WideContentMin + NavigationRailWidth + NavigationDividerWidth
    private val RecorderExpandedHeightMin = 480.dp

    fun useNavigationRail(availableWidth: Dp): Boolean = availableWidth >= NavigationRailWindowMin

    fun useRecorderSplit(contentWidth: Dp, windowHeightBeforeIme: Dp): Boolean =
        contentWidth >= WideContentMin && windowHeightBeforeIme >= RecorderExpandedHeightMin
    val ScheduleHeaderCompactMax = 760.dp
    val SettingsSplitMin = 740.dp
    val NotesIndexMinWidth = 260.dp
}
