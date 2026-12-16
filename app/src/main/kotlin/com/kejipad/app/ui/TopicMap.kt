package com.kejipad.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.StudyBankQuestion

@Composable
internal fun TopicMap(questions: List<StudyBankQuestion>, titles: Map<String, String>, open: (StudyBankQuestion) -> Unit) {
    val pages = remember(questions) { questions.distinctBy { it.noteId }.chunked(4) }
    if (pages.isEmpty()) return
    var page by remember(pages) { mutableIntStateOf(0) }
    val nodes = pages[page]
    val cs = MaterialTheme.colorScheme
    var scale by remember(nodes) { mutableFloatStateOf(1f) }
    var offset by remember(nodes) { mutableStateOf(Offset.Zero) }
    val vectors = remember(nodes) {
        List(nodes.size) { i ->
            val angle = Math.PI * 2 * i / nodes.size - Math.PI / 2
            Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
        }
    }
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth().height(248.dp).clipToBounds()
            .pointerInput(nodes) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(1f, 2.5f)
                    val dx = size.width * (next - 1f) / 2
                    val dy = size.height * (next - 1f) / 2
                    offset = Offset((offset.x + pan.x).coerceIn(-dx, dx), (offset.y + pan.y).coerceIn(-dy, dy))
                    scale = next
                }
            }) {
            val nodeWidth = maxWidth * .32f
            val radiusX = maxWidth * .33f
            val radiusY = maxHeight * .35f
            Box(Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
            }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    vectors.forEach { v ->
                        drawLine(cs.primary.copy(alpha = .55f), center,
                            center + Offset(v.x * radiusX.toPx(), v.y * radiusY.toPx()), 1.5.dp.toPx())
                    }
                }
                Surface(Modifier.width(nodeWidth), shape = RoundedCornerShape(10.dp), color = cs.primaryContainer) {
                    Text(nodes.first().conceptName, Modifier.padding(6.dp), maxLines = 3,
                        style = MaterialTheme.typography.labelMedium, overflow = TextOverflow.Ellipsis)
                }
                nodes.forEachIndexed { i, q ->
                    val v = vectors[i]
                    Surface(onClick = { open(q) }, modifier = Modifier.offset(radiusX * v.x, radiusY * v.y).width(nodeWidth),
                        shape = RoundedCornerShape(10.dp), color = cs.secondaryContainer) {
                        Text(titles[q.noteId] ?: q.chapterTitle, Modifier.padding(6.dp), maxLines = 2,
                            style = MaterialTheme.typography.labelMedium, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (pages.size > 1) {
                TextButton({ page-- }, enabled = page > 0) { Text("上一组") }
                Text("${page + 1}/${pages.size}")
                TextButton({ page++ }, enabled = page < pages.lastIndex) { Text("下一组") }
            }
            if (scale > 1f) TextButton({ scale = 1f; offset = Offset.Zero }) { Text("复位") }
        }
    }
}
