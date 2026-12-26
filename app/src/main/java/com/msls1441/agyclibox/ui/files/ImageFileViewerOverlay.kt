package com.msls1441.agyclibox.ui.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.More
import java.io.File

data class ImageViewerItem(
    val entry: ContainerFileEntry,
    val hostFile: File,
)

data class ImageViewerSession(
    val container: ContainerConfig,
    val items: List<ImageViewerItem>,
    val initialIndex: Int,
)

private val ImageShareIcon: ImageVector by lazy {
    ImageVector.Builder("ImageShareIcon", 20.dp, 20.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(12f, 3f); lineTo(12f, 15f)
            moveTo(7.5f, 7.5f); lineTo(12f, 3f); lineTo(16.5f, 7.5f)
            moveTo(5f, 13f); lineTo(5f, 19f); quadTo(5f, 21f, 7f, 21f); lineTo(17f, 21f); quadTo(19f, 21f, 19f, 19f); lineTo(19f, 13f)
        }
    }.build()
}

private data class DecodedImageResult(
    val bitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int,
)

/**
 * Built-in full-screen image viewer supporting pinch-to-zoom, double-tap zoom, pan,
 * directory prev/next navigation, sharing, and OOM-safe downsampled bitmap decoding.
 */
@Composable
fun ImageFileViewerOverlay(
    session: ImageViewerSession,
    onShare: (ContainerFileEntry) -> Unit,
    onOpenExternal: (ContainerFileEntry) -> Unit,
    onInsertPath: (ContainerFileEntry) -> Unit,
    onClose: () -> Unit,
) {
    var currentIndex by remember(session) {
        mutableIntStateOf(session.initialIndex.coerceIn(0, (session.items.size - 1).coerceAtLeast(0)))
    }
    val currentItem = session.items.getOrNull(currentIndex) ?: run {
        onClose()
        return
    }

    var decoded by remember(currentItem.hostFile.absolutePath) { mutableStateOf<DecodedImageResult?>(null) }
    var isLoading by remember(currentItem.hostFile.absolutePath) { mutableStateOf(true) }
    var decodeError by remember(currentItem.hostFile.absolutePath) { mutableStateOf<String?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    BackHandler(enabled = true) {
        if (scale > 1.05f) {
            scale = 1f
            offset = Offset.Zero
        } else {
            onClose()
        }
    }

    LaunchedEffect(currentItem.hostFile.absolutePath) {
        isLoading = true
        decodeError = null
        decoded = null
        val res = withContext(Dispatchers.IO) {
            decodeSampledImage(currentItem.hostFile, maxDimensionPx = 2560)
        }
        res.onSuccess { result ->
            decoded = result
            isLoading = false
        }.onFailure { err ->
            decodeError = err.message ?: "无法解码此图片文件"
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1016))
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        // Dark translucent top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF151922))
                .statusBarsPadding()
                .height(50.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Back,
                    contentDescription = "返回",
                    tint = Color(0xFFE6EDF3),
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                BasicText(
                    text = currentItem.entry.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE6EDF3),
                    ),
                )
                val resolutionText = decoded?.let { "${it.originalWidth} × ${it.originalHeight} · " }.orEmpty()
                BasicText(
                    text = "$resolutionText${formatBytes(currentItem.entry.sizeBytes)}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF94A3B8),
                    ),
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onShare(currentItem.entry) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ImageShareIcon,
                    contentDescription = "分享图片",
                    tint = Color(0xFFE6EDF3),
                    modifier = Modifier.size(19.dp),
                )
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { showOverflowMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.More,
                        contentDescription = "更多",
                        tint = Color(0xFFE6EDF3),
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    containerColor = Color(0xFF222730),
                ) {
                    DropdownMenuItem(
                        text = { Text("分享图片", fontSize = 13.sp, color = Color(0xFFE6EDF3)) },
                        onClick = {
                            showOverflowMenu = false
                            onShare(currentItem.entry)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("用其他应用打开", fontSize = 13.sp, color = Color(0xFFE6EDF3)) },
                        onClick = {
                            showOverflowMenu = false
                            onOpenExternal(currentItem.entry)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("填入路径到终端", fontSize = 13.sp, color = Color(0xFF58A6FF)) },
                        onClick = {
                            showOverflowMenu = false
                            onInsertPath(currentItem.entry)
                        },
                    )
                }
            }
        }

        // Interactive zoom/pan canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { viewportSize = it }
                .pointerInput(currentIndex) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                                offset = Offset.Zero
                            }
                        },
                    )
                }
                .pointerInput(currentIndex) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        if (nextScale <= 1.01f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val maxX = ((viewportSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                            val maxY = ((viewportSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                            scale = nextScale
                            offset = Offset(
                                x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                y = (offset.y + pan.y).coerceIn(-maxY, maxY),
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                isLoading -> {
                    CircularProgressIndicator(
                        color = Color(0xFF58A6FF),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp),
                    )
                }
                decodeError != null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        BasicText(
                            text = decodeError ?: "无法显示图片",
                            style = TextStyle(fontSize = 14.sp, color = Color(0xFF94A3B8)),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF58A6FF).copy(alpha = 0.18f))
                                .clickable { onOpenExternal(currentItem.entry) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            BasicText(
                                text = "用其他应用打开",
                                style = TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF58A6FF),
                                ),
                            )
                        }
                    }
                }
                decoded != null -> {
                    val imgBitmap = remember(decoded) { decoded!!.bitmap.asImageBitmap() }
                    Image(
                        bitmap = imgBitmap,
                        contentDescription = currentItem.entry.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
            }
        }

        // Gallery navigation strip when multiple images exist in the directory
        if (session.items.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF151922))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val hasPrev = currentIndex > 0
                val hasNext = currentIndex < session.items.lastIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = if (hasPrev) 0.12f else 0.04f))
                        .clickable(enabled = hasPrev) { currentIndex -= 1 }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    BasicText(
                        text = "‹ 上一张",
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = if (hasPrev) 0.92f else 0.35f),
                        ),
                    )
                }

                BasicText(
                    text = "${currentIndex + 1} / ${session.items.size}",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF94A3B8),
                    ),
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = if (hasNext) 0.12f else 0.04f))
                        .clickable(enabled = hasNext) { currentIndex += 1 }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    BasicText(
                        text = "下一张 ›",
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = if (hasNext) 0.92f else 0.35f),
                        ),
                    )
                }
            }
        }
    }
}

private fun decodeSampledImage(file: File, maxDimensionPx: Int): Result<DecodedImageResult> = runCatching {
    require(file.exists() && file.isFile) { "图片文件不存在" }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val origW = bounds.outWidth
    val origH = bounds.outHeight
    require(origW > 0 && origH > 0) { "无法识别的图片格式或文件已损坏" }

    var inSample = 1
    while (origW / inSample > maxDimensionPx || origH / inSample > maxDimensionPx) {
        inSample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = inSample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        ?: throw IllegalStateException("图片解码失败")
    DecodedImageResult(bitmap = bitmap, originalWidth = origW, originalHeight = origH)
}
