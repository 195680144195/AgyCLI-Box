package com.msls1441.agyclibox.ui.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.ToolbarPosition
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbar
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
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

private data class DecodedImageResult(
    val bitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int,
)

/**
 * Pure Miuix HyperOS 4 full-screen image viewer supporting pinch-to-zoom, double-tap zoom,
 * pan, gallery prev/next navigation via [GlassFloatingToolbar], and [GlassIconDropdownMenu].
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
    val currentItem = session.items.getOrNull(currentIndex)
    if (currentItem == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val contentBackdrop = rememberGlassBackdrop()
    val pageBackdrop = rememberGlassBackdrop()
    val moreAnchor = rememberGlassPopupAnchor()

    var decoded by remember(currentItem.hostFile.absolutePath) { mutableStateOf<DecodedImageResult?>(null) }
    var isLoading by remember(currentItem.hostFile.absolutePath) { mutableStateOf(true) }
    var decodeError by remember(currentItem.hostFile.absolutePath) { mutableStateOf<String?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var keepMenuBackdrop by remember { mutableStateOf(false) }
    LaunchedEffect(showOverflowMenu) {
        if (showOverflowMenu) {
            keepMenuBackdrop = true
        } else {
            delay(320L)
            keepMenuBackdrop = false
        }
    }

    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    BackHandler(enabled = true) {
        when {
            showOverflowMenu -> showOverflowMenu = false
            scale > 1.05f -> {
                scale = 1f
                offset = Offset.Zero
            }
            else -> onClose()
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

    val resolutionText = decoded?.let { "${it.originalWidth} × ${it.originalHeight} · " }.orEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .then(if (pageBackdrop != null && (showOverflowMenu || keepMenuBackdrop)) Modifier.layerBackdrop(pageBackdrop) else Modifier),
            topBar = {
                GlassTopAppBar(
                    title = currentItem.entry.name,
                    subtitle = "$resolutionText${formatBytes(currentItem.entry.sizeBytes)}",
                    expandable = false,
                    backdrop = contentBackdrop,
                    progressiveBlur = contentBackdrop != null,
                    navigationIcon = {
                        GlassIconButton(onClick = onClose) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                                contentDescription = "返回",
                                modifier = Modifier.size(28.dp),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    },
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassIconButton(onClick = { onShare(currentItem.entry) }) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Share),
                                    contentDescription = "分享图片",
                                    modifier = Modifier.size(26.dp),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                            GlassIconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.glassPopupAnchor(
                                    anchor = moreAnchor,
                                    cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                                    floating = true,
                                ),
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                                    contentDescription = "更多",
                                    modifier = Modifier
                                        .size(26.dp)
                                        .glassPopupAnchorContent(moreAnchor),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    },
                )
            },
            floatingToolbar = {
                if (session.items.size > 1) {
                    val hasPrev = currentIndex > 0
                    val hasNext = currentIndex < session.items.lastIndex
                    GlassFloatingToolbar(backdrop = contentBackdrop) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(
                                onClick = { if (hasPrev) currentIndex -= 1 },
                                enabled = hasPrev,
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                                    contentDescription = "上一张",
                                    tint = if (hasPrev) {
                                        MiuixTheme.colorScheme.onSurface
                                    } else {
                                        MiuixTheme.colorScheme.disabledOnSurface
                                    },
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Text(
                                text = "${currentIndex + 1} / ${session.items.size}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            IconButton(
                                onClick = { if (hasNext) currentIndex += 1 },
                                enabled = hasNext,
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                                    contentDescription = "下一张",
                                    tint = if (hasNext) {
                                        MiuixTheme.colorScheme.onSurface
                                    } else {
                                        MiuixTheme.colorScheme.disabledOnSurface
                                    },
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            },
            floatingToolbarPosition = ToolbarPosition.BottomCenter,
        ) { innerPadding ->
            fun clampPanOffset(candidate: Offset, targetScale: Float): Offset {
                val vw = viewportSize.width.toFloat()
                val vh = viewportSize.height.toFloat()
                if (vw <= 0f || vh <= 0f || targetScale <= 1.01f) return Offset.Zero
                val bmp = decoded?.bitmap
                val fittedW: Float
                val fittedH: Float
                if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                    val fitRatio = minOf(vw / bmp.width.toFloat(), vh / bmp.height.toFloat())
                    fittedW = bmp.width * fitRatio
                    fittedH = bmp.height * fitRatio
                } else {
                    fittedW = vw
                    fittedH = vh
                }
                val maxX = ((fittedW * targetScale - vw) / 2f).coerceAtLeast(0f)
                val maxY = ((fittedH * targetScale - vh) / 2f).coerceAtLeast(0f)
                return Offset(
                    x = candidate.x.coerceIn(-maxX, maxX),
                    y = candidate.y.coerceIn(-maxY, maxY),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (contentBackdrop != null) Modifier.layerBackdrop(contentBackdrop) else Modifier)
                    .padding(innerPadding)
                    .clipToBounds()
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(currentIndex, decoded) {
                        detectTapGestures(
                            onDoubleTap = { tapPos ->
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    val targetScale = 2.5f
                                    val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                                    val focal = tapPos - center
                                    val nextOffset = -focal * (targetScale - 1f)
                                    scale = targetScale
                                    offset = clampPanOffset(nextOffset, targetScale)
                                }
                            },
                        )
                    }
                    .pointerInput(currentIndex, decoded) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val prevScale = scale
                            val nextScale = (prevScale * zoom).coerceIn(1f, 5f)
                            if (nextScale <= 1.01f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                                val focal = centroid - center
                                val zoomRatio = nextScale / prevScale
                                val nextOffset = (offset - focal) * zoomRatio + focal + pan
                                scale = nextScale
                                offset = clampPanOffset(nextOffset, nextScale)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isLoading -> {
                        InfiniteProgressIndicator(
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    decodeError != null -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                BasicComponent(
                                    title = "无法显示图片",
                                    summary = decodeError,
                                )
                                Button(
                                    onClick = { onOpenExternal(currentItem.entry) },
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                ) {
                                    Text("用其他应用打开", style = MiuixTheme.textStyles.button)
                                }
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
        }

        GlassIconDropdownMenu(
            show = showOverflowMenu,
            onDismissRequest = { showOverflowMenu = false },
            anchor = moreAnchor,
            anchorContent = {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            },
            entries = listOf(
                DropdownEntry(
                    items = listOf(
                        DropdownItem(text = "分享图片", onClick = { onShare(currentItem.entry) }),
                        DropdownItem(text = "用其他应用打开", onClick = { onOpenExternal(currentItem.entry) }),
                        DropdownItem(text = "填入路径到终端", onClick = { onInsertPath(currentItem.entry) }),
                    ),
                ),
            ),
            backdrop = pageBackdrop,
            collapseOnSelection = true,
        )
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
    val rawBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        ?: throw IllegalStateException("图片解码失败")
    val orientation = runCatching {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
        }
    }
    val bitmap = if (!matrix.isIdentity) {
        val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
        if (rotated !== rawBitmap) rawBitmap.recycle()
        rotated
    } else {
        rawBitmap
    }
    val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == ExifInterface.ORIENTATION_TRANSVERSE
    DecodedImageResult(
        bitmap = bitmap,
        originalWidth = if (swapped) origH else origW,
        originalHeight = if (swapped) origW else origH,
    )
}
