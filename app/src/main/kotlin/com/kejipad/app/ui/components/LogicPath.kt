package com.kejipad.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kejipad.app.export.LogicChainStep

internal val LocalTranscriptLookup = staticCompositionLocalOf<((String) -> Unit)?> { null }

@Composable
internal fun LogicPath(steps: List<LogicChainStep>, ask: ((String) -> Unit)?) {
    if (steps.isEmpty()) return
    var cursor by remember(steps) { mutableIntStateOf(0) }
    val current = steps[cursor]
    val strip = rememberLazyListState()
    val cs = MaterialTheme.colorScheme
    LaunchedEffect(cursor) {
        if (strip.layoutInfo.visibleItemsInfo.none { it.index == cursor && it.offset >= 0 &&
                it.offset + it.size <= strip.layoutInfo.viewportEndOffset }) strip.animateScrollToItem(cursor)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(state = strip, verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(steps) { index, step ->
                if (index > 0) Text(" → ", color = if (index <= cursor) cs.primary else cs.outline)
                val tint by animateColorAsState(when {
                    index == cursor -> cs.primaryContainer
                    index < cursor -> cs.secondaryContainer.copy(alpha = .4f)
                    else -> cs.surfaceVariant.copy(alpha = .5f)
                }, tween(145), label = "logicFocus")
                Surface(onClick = { cursor = index }, shape = RoundedCornerShape(12.dp), color = tint) {
                    Text(step.title, Modifier.widthIn(max = 180.dp).padding(12.dp),
                        fontWeight = if (index == cursor) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        Text(current.title, fontWeight = FontWeight.SemiBold)
        current.items.forEach { item ->
            val line = item.leadLabel.takeIf { it.isNotBlank() }?.let { "$it  " }.orEmpty() + item.text
            Text(line, Modifier.padding(start = (item.depth.coerceIn(0, 6) * 12).dp).drawBehind {
                val x = 5.dp.toPx()
                drawLine(cs.outlineVariant, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                drawCircle(cs.primary, 3.dp.toPx(), Offset(x, center.y))
            }.padding(start = 18.dp, top = 5.dp, bottom = 5.dp))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ cursor = (cursor - 1).coerceAtLeast(0) }, enabled = cursor > 0) { Text("上一环") }
            Text("${cursor + 1} / ${steps.size}")
            TextButton({ cursor = (cursor + 1).coerceAtMost(steps.lastIndex) }, enabled = cursor < steps.lastIndex) { Text("下一环") }
            if (ask != null) TextButton({
                ask((current.title + "\n" + current.items.joinToString("\n") { it.leadLabel + " " + it.text }).trim())
            }) { Text("引用提问") }
        }
    }
}
