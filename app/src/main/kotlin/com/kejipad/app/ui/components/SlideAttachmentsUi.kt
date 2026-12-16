package com.kejipad.app.ui.components

import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.KeJiRadius
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.storage.RecordedSpanMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun rememberDecodedImageBitmap(path: String, sampleSize: Int): ImageBitmap? {
    val bmp by produceState<ImageBitmap?>(initialValue = null, key1 = path, key2 = sampleSize) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(path)
                if (!f.exists()) return@runCatching null
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                BitmapFactory.decodeFile(f.absolutePath, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }
    return bmp
}

@Composable
fun SlideAttachmentsStrip(
    attachments: List<SlideAttachment>,
    onTimestampClick: (Int) -> Unit,
    recordedSpans: List<RecordedSpan> = emptyList(),
    analyzingSlideIds: Set<String> = emptySet(),
    isBatchAnalyzing: Boolean = false,
    onAddFromGallery: (() -> Unit)? = null,
    onAddFromCamera: (() -> Unit)? = null,
    onAddFromRemoteCamera: (() -> Unit)? = null,
    onAnalyzeSlide: ((SlideAttachment) -> Unit)? = null,
    onBatchAnalyzeSlides: (() -> Unit)? = null,
    onAppendAnalysisToSummary: ((SlideAttachment) -> Unit)? = null,
    onAskWithSlide: ((SlideAttachment) -> Unit)? = null,
    onUpdateCaption: ((String, String) -> Unit)? = null,
    onDeleteAttachment: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var previewingId by remember { mutableStateOf<String?>(null) }
    val previewing = attachments.find { it.id == previewingId }
    val pendingVisionCount = attachments.count { it.visionAnalysis.isBlank() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "课件与板书插图（${attachments.size} 张）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onBatchAnalyzeSlides != null && pendingVisionCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                        modifier = Modifier.clickable(enabled = !isBatchAnalyzing, onClick = onBatchAnalyzeSlides)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isBatchAnalyzing) {
                                CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.5.dp)
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.secondary)
                            }
                            Text(
                                text = if (isBatchAnalyzing) "识图中…" else "批量识图 ($pendingVisionCount)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
                if (onAddFromGallery != null) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.clickable(onClick = onAddFromGallery)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("相册插图", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (onAddFromCamera != null) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable(onClick = onAddFromCamera)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("拍板书", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (onAddFromRemoteCamera != null) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier.clickable(onClick = onAddFromRemoteCamera)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.tertiary)
                            Text("手机拍", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
        }

        if (attachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                attachments.forEach { att ->
                    val thumb = rememberDecodedImageBitmap(att.imagePath, sampleSize = 4)
                    val isBusy = analyzingSlideIds.contains(att.id)
                    val timeLabel = RecordedSpanMapper.formatDualTimestamp(att.timeSec, recordedSpans)
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Card),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .width(168.dp)
                            .clickable { previewingId = att.id }
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(94.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb,
                                        contentDescription = att.caption,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text("图片已移除", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (att.visionAnalysis.isNotBlank() || att.capturedDuringPause) {
                                    Surface(
                                        shape = RoundedCornerShape(KeJiRadius.Badge),
                                        color = if (att.visionAnalysis.isNotBlank()) keJiColors.success else keJiColors.warning,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(5.dp)
                                    ) {
                                        Text(
                                            text = if (att.visionAnalysis.isNotBlank()) "已识图" else "课间",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (att.visionAnalysis.isNotBlank()) keJiColors.onSuccess else keJiColors.onWarning,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Badge),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .clickable { onTimestampClick(att.timeSec) }
                                ) {
                                    Text(
                                        text = "▶ $timeLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = att.caption.ifBlank { "课堂课件/板书" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (onAnalyzeSlide != null && att.visionAnalysis.isBlank()) {
                                    Spacer(Modifier.width(4.dp))
                                    if (isBusy) {
                                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp)
                                    } else {
                                        Icon(
                                            Icons.Default.AutoAwesome,
                                            contentDescription = "AI 看图解析",
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { onAnalyzeSlide(att) },
                                            tint = MaterialTheme.colorScheme.primary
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

    previewing?.let { att ->
        SlideImageLightboxDialog(
            attachment = att,
            recordedSpans = recordedSpans,
            isAnalyzing = analyzingSlideIds.contains(att.id),
            onDismiss = { previewingId = null },
            onJumpTimestamp = { sec ->
                previewingId = null
                onTimestampClick(sec)
            },
            onAnalyze = onAnalyzeSlide?.let { cb -> { cb(att) } },
            onAppendToSummary = if (onAppendAnalysisToSummary != null && att.visionAnalysis.isNotBlank()) {
                { onAppendAnalysisToSummary(att) }
            } else null,
            onAskWithSlide = onAskWithSlide?.let { cb ->
                {
                    previewingId = null
                    cb(att)
                }
            },
            onSaveCaption = if (onUpdateCaption != null) { newCap ->
                onUpdateCaption(att.id, newCap)
            } else null,
            onDelete = if (onDeleteAttachment != null) {
                {
                    onDeleteAttachment(att.id)
                    previewingId = null
                }
            } else null
        )
    }
}

@Composable
internal fun SlideImageLightboxDialog(
    attachment: SlideAttachment,
    recordedSpans: List<RecordedSpan>,
    isAnalyzing: Boolean,
    onDismiss: () -> Unit,
    onJumpTimestamp: (Int) -> Unit,
    onAnalyze: (() -> Unit)?,
    onAppendToSummary: (() -> Unit)?,
    onAskWithSlide: (() -> Unit)?,
    onSaveCaption: ((String) -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val fullBmp = rememberDecodedImageBitmap(attachment.imagePath, sampleSize = 1)
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var captionDraft by remember(attachment.id, attachment.caption) { mutableStateOf(attachment.caption) }
    val dualTime = RecordedSpanMapper.formatDualTimestamp(attachment.timeSec, recordedSpans)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xEE0B101B)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onJumpTimestamp(attachment.timeSec) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "听 [$dualTime] 讲解",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                        if (attachment.timeSourceTag.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = if (attachment.capturedDuringPause) "${attachment.timeSourceTag}·课间" else attachment.timeSourceTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (onAnalyze != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFF0EA5E9).copy(alpha = 0.25f),
                                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.6f)),
                                modifier = Modifier.clickable(enabled = !isAnalyzing, onClick = onAnalyze)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (isAnalyzing) {
                                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = Color.White)
                                    } else {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(15.dp))
                                    }
                                    Text(
                                        text = when {
                                            isAnalyzing -> "AI 看图解析中…"
                                            attachment.visionAnalysis.isBlank() -> "AI 看图解析"
                                            else -> "重新识图"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (onDelete != null) {
                            IconButton(onClick = onDelete) {
                                Icon(Icons.Default.Delete, contentDescription = "删除插图", tint = Color(0xFFFCA5A5))
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "关闭预览", tint = Color.White)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4.5f)
                                scale = nextScale
                                offset = if (nextScale <= 1.02f) Offset.Zero else offset + pan
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (fullBmp != null) {
                        Image(
                            bitmap = fullBmp,
                            contentDescription = attachment.caption,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    } else {
                        Text("无法加载图片原件", color = Color.White.copy(alpha = 0.8f))
                    }
                }

                if (attachment.visionAnalysis.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(topStart = KeJiRadius.Container, topEnd = KeJiRadius.Container),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(235.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "AI 板书/课件解析",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (onAskWithSlide != null) {
                                        OutlinedButton(onClick = onAskWithSlide, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                            Text("带此图问 AI", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (onAppendToSummary != null) {
                                        OutlinedButton(onClick = onAppendToSummary, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                            Text("并入课程讲义", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                RichNoteContent(
                                    markdown = attachment.visionAnalysis,
                                    onTimestampClick = onJumpTimestamp
                                )
                            }
                        }
                    }
                }

                if (onSaveCaption != null) {
                    Surface(color = Color(0xFF131A26), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = captionDraft,
                                onValueChange = { captionDraft = it },
                                placeholder = { Text("给这张板书/PPT 写一句备注…", color = Color.White.copy(alpha = 0.5f)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(KeJiRadius.Card)
                            )
                            OutlinedButton(
                                onClick = { onSaveCaption(captionDraft.trim()) },
                                shape = RoundedCornerShape(KeJiRadius.Control)
                            ) {
                                Text("存备注", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
