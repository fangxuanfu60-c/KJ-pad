package com.kejipad.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

@Composable
internal fun RecallCard(term: String, explanation: String) {
    var target by remember(term, explanation) { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    val progress = animateFloatAsState(target, if (dragging) snap() else tween(235), label = "recallFlip")
    val back by remember(progress) { derivedStateOf { progress.value >= .5f } }
    val drag = rememberDraggableState { dx ->
        target = (target - dx / (width * .72f)).coerceIn(0f, 1f)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().onSizeChanged { width = it.width.coerceAtLeast(1) }
            .draggable(drag, Orientation.Horizontal,
                onDragStarted = {
                    target = progress.value
                    dragging = true
                },
                onDragStopped = { velocity ->
                    dragging = false
                    target = if (target - velocity / width * .08f >= .5f) 1f else 0f
                })
            .clickable(onClickLabel = if (back) "查看正面" else "查看背面") { target = if (target >= .5f) 0f else 1f }
            .graphicsLayer {
                cameraDistance = 16f * density
                rotationY = 180f * progress.value - if (back) 180f else 0f
            },
        color = if (back) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.heightIn(min = 96.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (back) "回忆卡 · 轻点返回" else "回忆卡 · 左滑或轻点翻面", style = MaterialTheme.typography.labelSmall)
            Text(if (back) explanation else term, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
