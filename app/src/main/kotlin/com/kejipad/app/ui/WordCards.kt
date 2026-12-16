package com.kejipad.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.delay

internal fun nextSlot(available: List<String>, selected: String?): String? =
    selected?.takeIf { it in available } ?: available.firstOrNull()

internal class CardDrag {
    var label by mutableStateOf<String?>(null)
    var finger by mutableStateOf(Offset.Zero)
    var hover by mutableStateOf<String?>(null)
    var viewport = Rect.Zero
    val zones = mutableMapOf<String, () -> Boolean>()
    fun move(point: Offset) {
        finger = point
        hover = zones.entries.firstOrNull { it.value() }?.key
    }
    fun clear() { label = null; hover = null }
}

@Composable
internal fun Modifier.answerZone(drag: CardDrag, id: String, enabled: Boolean): Modifier {
    if (!enabled) return this
    DisposableEffect(drag,id) { onDispose { drag.zones.remove(id) } }
    return onGloballyPositioned { coords ->
        drag.zones[id] = { coords.isAttached && coords.boundsInWindow().contains(drag.finger) }
    }
}

@Composable
internal fun EdgeScroll(drag: CardDrag, scroll: ScrollState) {
    val edge = with(LocalDensity.current) { 44.dp.toPx() }
    LaunchedEffect(drag, drag.label) {
        if (drag.label == null) return@LaunchedEffect
        while (true) {
            delay(16)
            val y = drag.finger.y
            val box = drag.viewport
            if (y !in box.top..box.bottom) continue
            val amount = when {
                y < box.top + edge -> -edge / 9
                y > box.bottom - edge -> edge / 9
                else -> continue
            }
            if (scroll.scrollBy(amount) != 0f) drag.move(drag.finger)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordCards(
    drag: CardDrag, cards: List<String>, active: String, title: String, error: String,
    wrong: String?, selectedWord: String? = null, onSelectWord: ((String?) -> Unit)? = null,
    submit: (String,String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val currentSubmit by rememberUpdatedState(submit)
    DisposableEffect(drag) { onDispose { drag.clear() } }
    Surface(color = cs.surfaceContainerLow, shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp)) {
        Column(Modifier.padding(horizontal=14.dp,vertical=10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(error.ifBlank { title }, color = if (error.isEmpty()) cs.onSurfaceVariant else cs.error,
                style = MaterialTheme.typography.labelLarge)
            FlowRow(Modifier.fillMaxWidth().heightIn(max=166.dp).verticalScroll(rememberScrollState()),
                horizontalArrangement=Arrangement.spacedBy(10.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                cards.forEach { word -> key(word) {
                    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    val held = drag.label == word
                    val picked = selectedWord == word
                    val missed = wrong == word
                    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val lifted = held || picked
                    val liftDp by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (lifted) -2f else 0f,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = 0.72f,
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                        ),
                        label = "wordCardLift"
                    )
                    val cardScale by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (pressed && !held) 0.97f else 1f,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = 0.72f,
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                        ),
                        label = "wordCardScale"
                    )
                    val face by androidx.compose.animation.animateColorAsState(
                        when { missed -> cs.errorContainer; lifted -> cs.primaryContainer; else -> cs.surface },
                        androidx.compose.animation.core.tween(130), label = "wordFace")
                    Surface(shape=RoundedCornerShape(12.dp), shadowElevation=if(held) 0.dp else if(lifted) 2.dp else 1.dp,
                        color=face,
                        border=BorderStroke(if (picked) 1.5.dp else 1.dp,when { held || picked -> cs.primary; missed -> cs.error; else -> cs.outlineVariant }),
                        modifier=Modifier
                            .graphicsLayer {
                                translationY = liftDp.dp.toPx()
                                scaleX = cardScale
                                scaleY = cardScale
                            }
                            .onGloballyPositioned { coords=it }
                            .pointerInput(word,drag) {
                                detectDragGestures(
                                    onDragStart = { pos ->
                                        drag.label=word
                                        coords?.let { drag.move(it.localToWindow(pos)) }
                                    },
                                    onDragEnd = {
                                        val target=drag.hover
                                        drag.clear()
                                        if(target!=null) {
                                            onSelectWord?.invoke(null)
                                            currentSubmit(word,target)
                                        }
                                    },
                                    onDragCancel = { drag.clear() },
                                    onDrag = { change,_ ->
                                        change.consume()
                                        coords?.let { drag.move(it.localToWindow(change.position)) }
                                    }
                                )
                            }.clickable(interactionSource = interaction, indication = LocalIndication.current) {
                                if (onSelectWord != null) {
                                    onSelectWord(if (picked) null else word)
                                } else {
                                    submit(word, active)
                                }
                            }) {
                        Row(Modifier.padding(horizontal=14.dp,vertical=11.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                            Text("⠿",color=cs.primary)
                            Text(word,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Medium)
                        }
                    }
                } }
            }
        }
    }
    drag.label?.let { label ->
        val point=drag.finger
        val lift=with(LocalDensity.current) { 24.dp.roundToPx() }
        Popup(popupPositionProvider=object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds:IntRect, windowSize:IntSize, layoutDirection:LayoutDirection, popupContentSize:IntSize) =
                IntOffset((point.x.toInt()-popupContentSize.width/2).coerceIn(0,(windowSize.width-popupContentSize.width).coerceAtLeast(0)),
                    (point.y.toInt()-popupContentSize.height-lift).coerceAtLeast(0))
        }, properties=PopupProperties(focusable=false,dismissOnClickOutside=false)) {
            Surface(shape=RoundedCornerShape(12.dp),color=cs.primary,contentColor=cs.onPrimary,shadowElevation=8.dp) {
                Text(label, Modifier.padding(horizontal=18.dp,vertical=12.dp),fontWeight=FontWeight.Bold)
            }
        }
    }
}
