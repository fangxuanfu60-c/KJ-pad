package com.kejipad.app.ui.components

import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.theme.KeJiSpacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 保持 Material 3 的插槽、关闭策略及焦点处理，只统一纸面视觉默认值。 */
@Composable
fun KeJiAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(KeJiRadius.Container),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    iconContentColor: Color = MaterialTheme.colorScheme.secondary,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    textContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    tonalElevation: Dp = 0.dp,
    properties: DialogProperties = DialogProperties()
) {
    MaterialAlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
        properties = properties
    )
}

enum class KeJiStatusTone {
    NEUTRAL,
    PRIMARY,
    SUCCESS,
    WARNING,
    ERROR
}

class KeJiFeedbackController(
    val hostState: SnackbarHostState,
    private val scope: CoroutineScope
) {
    var currentTone by mutableStateOf(KeJiStatusTone.NEUTRAL)
        private set

    fun show(
        message: String,
        tone: KeJiStatusTone = KeJiStatusTone.NEUTRAL,
        actionLabel: String? = null,
        duration: SnackbarDuration = SnackbarDuration.Short,
        onAction: (() -> Unit)? = null
    ) {
        if (message.isBlank()) return
        scope.launch {
            hostState.currentSnackbarData?.dismiss()
            currentTone = tone
            val result = hostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = duration
            )
            if (result == SnackbarResult.ActionPerformed) {
                onAction?.invoke()
            }
        }
    }
}

val LocalKeJiFeedback = staticCompositionLocalOf<KeJiFeedbackController?> { null }

fun KeJiFeedbackController?.showSmart(
    context: Context,
    message: String,
    toastDuration: Int = Toast.LENGTH_SHORT
) {
    if (message.isBlank()) return
    if (this != null) {
        val tone = when {
            message.contains("失败") || message.contains("异常") || message.contains("错误") ||
                message.contains("损坏") || message.contains("无法") -> KeJiStatusTone.ERROR
            message.contains("成功") || message.contains("已保存") || message.contains("已导出") ||
                message.contains("已复制") || message.contains("已生成") || message.contains("完成") ||
                message.contains("已更新") || message.contains("已切换") -> KeJiStatusTone.SUCCESS
            message.contains("请先") || message.contains("未配置") || message.contains("暂无") ||
                message.contains("警告") -> KeJiStatusTone.WARNING
            else -> KeJiStatusTone.NEUTRAL
        }
        show(
            message = message,
            tone = tone,
            duration = if (toastDuration == Toast.LENGTH_LONG) SnackbarDuration.Long else SnackbarDuration.Short
        )
    } else {
        Toast.makeText(context, message, toastDuration).show()
    }
}

@Composable
fun KeJiSnackbarHost(
    controller: KeJiFeedbackController,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = controller.hostState,
        modifier = modifier.padding(horizontal = KeJiSpacing.Lg, vertical = KeJiSpacing.Md)
    ) { data: SnackbarData ->
        val tone = controller.currentTone
        val (accent, icon) = when (tone) {
            KeJiStatusTone.SUCCESS -> keJiColors.success to Icons.Default.CheckCircle
            KeJiStatusTone.WARNING -> keJiColors.warning to Icons.Default.WarningAmber
            KeJiStatusTone.ERROR -> MaterialTheme.colorScheme.error to Icons.Default.ErrorOutline
            KeJiStatusTone.PRIMARY -> MaterialTheme.colorScheme.primary to Icons.Default.Info
            KeJiStatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant to Icons.Default.Info
        }
        Surface(
            modifier = Modifier.widthIn(max = 520.dp),
            shape = RoundedCornerShape(KeJiRadius.Card),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.38f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val label = data.visuals.actionLabel
                if (!label.isNullOrBlank()) {
                    TextButton(
                        onClick = { data.performAction() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun KeJiStatusTag(
    text: String,
    tone: KeJiStatusTone = KeJiStatusTone.NEUTRAL,
    modifier: Modifier = Modifier
) {
    val (fg, bg) = when (tone) {
        KeJiStatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        KeJiStatusTone.PRIMARY -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        KeJiStatusTone.SUCCESS -> keJiColors.success to keJiColors.success.copy(alpha = 0.12f)
        KeJiStatusTone.WARNING -> keJiColors.warning to keJiColors.warning.copy(alpha = 0.14f)
        KeJiStatusTone.ERROR -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(KeJiRadius.Badge),
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (tone == KeJiStatusTone.NEUTRAL) fg else fg.onTint(bg.alpha),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun KeJiSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Box(modifier = Modifier.padding(start = KeJiSpacing.Sm)) {
                trailing()
            }
        }
    }
}

@Composable
fun KeJiEmptyState(
    @androidx.annotation.DrawableRes illustration: Int,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.widthIn(max = 360.dp),
        shape = RoundedCornerShape(KeJiRadius.Card),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(KeJiSpacing.Sm)
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(illustration),
                contentDescription = null
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.padding(top = 2.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
