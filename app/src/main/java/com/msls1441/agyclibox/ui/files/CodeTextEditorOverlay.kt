package com.msls1441.agyclibox.ui.files

import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlin.math.roundToInt

data class CodeEditorSession(
    val container: ContainerConfig,
    val entry: ContainerFileEntry,
    val initialContent: String,
    val truncated: Boolean,
    val totalBytes: Long,
)

private val QUICK_CODE_SYMBOLS = listOf(
    "Tab" to "  ",
    "{" to "{",
    "}" to "}",
    "(" to "(",
    ")" to ")",
    "[" to "[",
    "]" to "]",
    "\"" to "\"",
    "'" to "'",
    "=" to "=",
    ":" to ":",
    ";" to ";",
    "/" to "/",
    "\\" to "\\",
    "_" to "_",
    "$" to "$",
    "-" to "-",
    "#" to "#",
    "`" to "`",
    "*" to "*",
)

/**
 * MT Manager-inspired full-screen code viewer & editor keeping Miuix visual language:
 * - Markdown files open in rendered reading mode; switching to Edit mode turns off Markdown
 *   rendering and enters pure syntax-highlighted source editing.
 * - Line-number gutter synchronized pixel-accurately via [TextLayoutResult], current-line highlight,
 *   multi-language syntax highlighting, find & replace, undo/redo history, word-wrap toggle,
 *   go-to-line jump, font size controls, and quick programming symbol bar.
 */
@Composable
fun CodeTextEditorOverlay(
    session: CodeEditorSession,
    onSave: suspend (String) -> Result<ContainerFileEntry>,
    onInsertPath: () -> Unit,
    onOpenExternal: () -> Unit,
    onCopyAll: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f

    val isMarkdownFile = remember(session.entry.name) {
        CodeSyntaxHighlighter.isMarkdownFile(session.entry.name)
    }

    // Markdown opens in rendered reader mode by default; entering edit mode disables MD rendering.
    var isMarkdownPreviewMode by remember(session.entry.guestPath) {
        mutableStateOf(isMarkdownFile)
    }

    var fieldValue by remember(session.entry.guestPath, session.initialContent) {
        mutableStateOf(TextFieldValue(session.initialContent, TextRange(0)))
    }
    var savedBaseline by remember(session.entry.guestPath, session.initialContent) {
        mutableStateOf(session.initialContent)
    }

    // Undo / Redo stacks
    val undoStack = remember(session.entry.guestPath) { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember(session.entry.guestPath) { mutableStateListOf<TextFieldValue>() }

    // Editor view settings (MT Manager essentials)
    var selectedLanguage by remember(session.entry.guestPath) { mutableStateOf(CodeLanguage.AUTO) }
    var showLineNumbers by remember { mutableStateOf(true) }
    var wordWrap by remember { mutableStateOf(true) }
    var fontSizeSp by remember { mutableIntStateOf(13) }

    // Find & replace state
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var findIgnoreCase by remember { mutableStateOf(true) }
    var activeMatchIndex by remember { mutableIntStateOf(-1) }

    // Dialog states
    var isSaving by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showGoToLineDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    // Scroll & layout tracking for accurate line-number gutter + jump-to-line
    val vScrollState = rememberScrollState()
    val hScrollState = rememberScrollState()
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var editorViewportHeightPx by remember { mutableIntStateOf(0) }

    val effectiveLanguage = remember(session.entry.name, selectedLanguage) {
        CodeSyntaxHighlighter.resolveLanguage(session.entry.name, selectedLanguage)
    }

    val lineStarts = remember(fieldValue.text) {
        CodeSyntaxHighlighter.computeLineStartOffsets(fieldValue.text)
    }
    val lineCount = lineStarts.size
    val (cursorLine, cursorCol) = remember(lineStarts, fieldValue.selection.start) {
        CodeSyntaxHighlighter.offsetToLineCol(lineStarts, fieldValue.selection.start)
    }
    val lineEndingLabel = remember(fieldValue.text) {
        if (fieldValue.text.contains("\r\n")) "CRLF" else "LF"
    }

    val searchMatches = remember(fieldValue.text, findQuery, findIgnoreCase, showFindBar) {
        if (!showFindBar || findQuery.isEmpty()) emptyList()
        else CodeSyntaxHighlighter.findMatches(fieldValue.text, findQuery, findIgnoreCase)
    }

    LaunchedEffect(searchMatches.size) {
        activeMatchIndex = when {
            searchMatches.isEmpty() -> -1
            activeMatchIndex !in searchMatches.indices -> 0
            else -> activeMatchIndex
        }
    }

    val dirty = !session.truncated && fieldValue.text != savedBaseline

    fun applyTextMutation(nextValue: TextFieldValue, pushUndo: Boolean = true) {
        if (session.truncated) return
        if (pushUndo && nextValue.text != fieldValue.text) {
            undoStack.add(fieldValue)
            if (undoStack.size > 80) undoStack.removeAt(0)
            redoStack.clear()
        }
        fieldValue = nextValue
    }

    fun performUndo() {
        if (undoStack.isEmpty()) return
        redoStack.add(fieldValue)
        fieldValue = undoStack.removeAt(undoStack.lastIndex)
    }

    fun performRedo() {
        if (redoStack.isEmpty()) return
        undoStack.add(fieldValue)
        fieldValue = redoStack.removeAt(redoStack.lastIndex)
    }

    fun scrollToOffset(offset: Int) {
        val layout = textLayoutResult ?: return
        val clamped = offset.coerceIn(0, fieldValue.text.length)
        val visualLine = runCatching { layout.getLineForOffset(clamped) }.getOrNull() ?: return
        val targetY = (layout.getLineTop(visualLine) - editorViewportHeightPx * 0.3f)
            .roundToInt()
            .coerceAtLeast(0)
        scope.launch {
            vScrollState.animateScrollTo(targetY)
        }
    }

    fun jumpToLine(oneBasedLine: Int) {
        val lineIdx = (oneBasedLine - 1).coerceIn(0, lineStarts.lastIndex)
        val offset = lineStarts[lineIdx].coerceIn(0, fieldValue.text.length)
        fieldValue = fieldValue.copy(selection = TextRange(offset))
        scrollToOffset(offset)
    }

    fun jumpToMatch(index: Int) {
        if (searchMatches.isEmpty()) return
        val wrapped = ((index % searchMatches.size) + searchMatches.size) % searchMatches.size
        activeMatchIndex = wrapped
        val range = searchMatches[wrapped]
        val start = range.first.coerceIn(0, fieldValue.text.length)
        val end = (range.last + 1).coerceIn(start, fieldValue.text.length)
        fieldValue = fieldValue.copy(selection = TextRange(start, end))
        scrollToOffset(start)
    }

    fun insertAtCursor(snippet: String) {
        if (session.truncated) return
        val text = fieldValue.text
        val start = fieldValue.selection.min.coerceIn(0, text.length)
        val end = fieldValue.selection.max.coerceIn(start, text.length)
        val updated = buildString(text.length - (end - start) + snippet.length) {
            append(text, 0, start)
            append(snippet)
            append(text, end, text.length)
        }
        val nextCursor = start + snippet.length
        applyTextMutation(TextFieldValue(updated, TextRange(nextCursor)))
    }

    fun requestClose() {
        if (dirty) {
            showUnsavedDialog = true
        } else {
            onClose()
        }
    }

    BackHandler(enabled = true) {
        if (showFindBar) {
            showFindBar = false
        } else {
            requestClose()
        }
    }

    val highlightedText = remember(
        fieldValue.text,
        effectiveLanguage,
        isDark,
        searchMatches,
        activeMatchIndex,
    ) {
        CodeSyntaxHighlighter.buildHighlightedAnnotatedString(
            text = fieldValue.text,
            language = effectiveLanguage,
            isDark = isDark,
            searchMatches = searchMatches,
            activeMatchIndex = activeMatchIndex,
        )
    }

    val syntaxVisualTransformation = remember(highlightedText) {
        VisualTransformation { original ->
            val styled = if (original.text == highlightedText.text) {
                highlightedText
            } else {
                original
            }
            TransformedText(styled, OffsetMapping.Identity)
        }
    }

    val primary = MiuixTheme.colorScheme.primary
    val editorBg = if (isDark) Color(0xFF14181F) else Color(0xFFFAFBFD)
    val gutterBg = if (isDark) Color(0xFF1B202A) else Color(0xFFF0F3F8)
    val gutterDividerColor = if (isDark) Color(0xFF2C3442) else Color(0xFFDCE2EC)
    val currentLineBg = if (isDark) Color(0x223B82F6) else Color(0x142563EB)
    val gutterTextNormal = if (isDark) Color(0xFF6B7588) else Color(0xFF8C96A8)
    val gutterTextActive = primary

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
        topBar = {
            SmallTopAppBar(
                title = if (dirty) "${session.entry.name} *" else session.entry.name,
                subtitle = when {
                    isMarkdownFile && isMarkdownPreviewMode ->
                        "Markdown 阅读 · ${formatBytes(session.totalBytes)}"
                    session.truncated ->
                        "${effectiveLanguage.displayName} · 只读预览 (${formatBytes(session.totalBytes)})"
                    else ->
                        "${effectiveLanguage.displayName} · $lineCount 行"
                },
                navigationIcon = {
                    IconButton(onClick = ::requestClose) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = "关闭编辑器",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
                actions = {
                    if (isMarkdownFile) {
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(primary.copy(alpha = 0.14f))
                                .clickable {
                                    isMarkdownPreviewMode = !isMarkdownPreviewMode
                                    if (isMarkdownPreviewMode) showFindBar = false
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = if (isMarkdownPreviewMode) "编辑" else "预览",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primary,
                            )
                        }
                    }

                    if (!isMarkdownPreviewMode && !session.truncated) {
                        CompactTopAction(
                            label = "↶",
                            enabled = undoStack.isNotEmpty(),
                            onClick = ::performUndo,
                        )
                        CompactTopAction(
                            label = "↷",
                            enabled = redoStack.isNotEmpty(),
                            onClick = ::performRedo,
                        )
                    }

                    if (!isMarkdownPreviewMode) {
                        CompactTopAction(
                            label = "查",
                            enabled = true,
                            active = showFindBar,
                            onClick = { showFindBar = !showFindBar },
                        )
                    }

                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(
                            imageVector = MiuixIcons.More,
                            contentDescription = "更多选项",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        containerColor = MiuixTheme.colorScheme.surface,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .windowInsetsPadding(WindowInsets.ime),
        ) {
            if (session.truncated) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AgySemanticColors.warningColor().copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "文件超过 512 KB（共 ${formatBytes(session.totalBytes)}），当前为只读预览；可用外部应用打开完整文件。",
                        fontSize = 11.sp,
                        color = AgySemanticColors.warningColor(),
                    )
                }
            }

            // MT-style Find & Replace Bar
            AnimatedVisibility(
                visible = showFindBar && !isMarkdownPreviewMode,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                FindAndReplaceBar(
                    findQuery = findQuery,
                    onFindQueryChange = { findQuery = it },
                    replaceQuery = replaceQuery,
                    onReplaceQueryChange = { replaceQuery = it },
                    ignoreCase = findIgnoreCase,
                    onToggleIgnoreCase = { findIgnoreCase = !findIgnoreCase },
                    matchCount = searchMatches.size,
                    activeIndex = activeMatchIndex,
                    readOnly = session.truncated,
                    onPrev = { jumpToMatch(activeMatchIndex - 1) },
                    onNext = { jumpToMatch(activeMatchIndex + 1) },
                    onReplaceOne = {
                        if (activeMatchIndex in searchMatches.indices) {
                            val range = searchMatches[activeMatchIndex]
                            val text = fieldValue.text
                            val updated = buildString(text.length) {
                                append(text, 0, range.first)
                                append(replaceQuery)
                                append(text, range.last + 1, text.length)
                            }
                            applyTextMutation(
                                TextFieldValue(updated, TextRange(range.first + replaceQuery.length)),
                            )
                        }
                    },
                    onReplaceAll = {
                        val (updated, count) = CodeSyntaxHighlighter.replaceAllMatches(
                            text = fieldValue.text,
                            query = findQuery,
                            replacement = replaceQuery,
                            ignoreCase = findIgnoreCase,
                        )
                        if (count > 0) {
                            applyTextMutation(TextFieldValue(updated, TextRange(0)))
                            Toast.makeText(context, "已替换 $count 处", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "未找到可替换内容", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onClose = { showFindBar = false },
                )
            }

            // Main Viewer / Editor Surface
            if (isMarkdownFile && isMarkdownPreviewMode) {
                MarkdownReaderView(
                    markdown = fieldValue.text,
                    fontSizeSp = (fontSizeSp + 1).coerceIn(12, 20),
                    isDark = isDark,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MiuixTheme.colorScheme.surface),
                )
            } else {
                val gutterDigits = maxOf(3, lineCount.toString().length)
                val gutterWidthDp = (gutterDigits * 9 + 18).dp
                val lineHeightSp = (fontSizeSp * 1.48f).sp
                val topPadPx = with(density) { 10.dp.toPx() }
                val gutterTextSizePx = with(density) { (fontSizeSp - 1.5f).coerceAtLeast(9f).sp.toPx() }

                val gutterPaint = remember(gutterTextSizePx) {
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = Typeface.MONOSPACE
                        textSize = gutterTextSizePx
                        textAlign = Paint.Align.RIGHT
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(editorBg)
                        .onSizeChanged { editorViewportHeightPx = it.height }
                        .verticalScroll(vScrollState),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 420.dp),
                    ) {
                        // Left Line-Number Gutter (Canvas-drawn for instant 60fps performance)
                        if (showLineNumbers) {
                            val totalContentHeightDp = with(density) {
                                val layoutH = textLayoutResult?.size?.height ?: 0
                                val minH = (lineCount * fontSizeSp * 1.48f * density.density).roundToInt()
                                (maxOf(layoutH, minH) + (topPadPx * 2).roundToInt()).toDp()
                            }
                            Spacer(
                                modifier = Modifier
                                    .width(gutterWidthDp)
                                    .heightIn(min = totalContentHeightDp)
                                    .background(gutterBg)
                                    .drawBehind {
                                        val layout = textLayoutResult
                                        val scrollTop = vScrollState.value.toFloat()
                                        val visibleBottom = scrollTop + editorViewportHeightPx.coerceAtLeast(1200)
                                        val rightPad = 7.dp.toPx()
                                        val fallbackStep = (fontSizeSp * 1.48f).sp.toPx()

                                        // Right divider edge of gutter
                                        drawLine(
                                            color = gutterDividerColor,
                                            start = Offset(size.width - 0.5.dp.toPx(), 0f),
                                            end = Offset(size.width - 0.5.dp.toPx(), size.height),
                                            strokeWidth = 0.75.dp.toPx(),
                                        )

                                        val fm = gutterPaint.fontMetrics
                                        val textHalfAdjust = -(fm.ascent + fm.descent) / 2f

                                        for (lineIdx in lineStarts.indices) {
                                            val lineTop: Float
                                            val lineBottom: Float
                                            val vLine = if (layout != null && lineStarts[lineIdx] <= layout.layoutInput.text.length) {
                                                runCatching { layout.getLineForOffset(lineStarts[lineIdx]) }.getOrNull()
                                            } else {
                                                null
                                            }
                                            if (layout != null && vLine != null) {
                                                lineTop = topPadPx + layout.getLineTop(vLine)
                                                lineBottom = topPadPx + layout.getLineBottom(vLine)
                                            } else {
                                                lineTop = topPadPx + lineIdx * fallbackStep
                                                lineBottom = lineTop + fallbackStep
                                            }
                                            if (lineBottom < scrollTop - 80f) continue
                                            if (lineTop > visibleBottom + 80f) break

                                            val isCurrent = (lineIdx + 1) == cursorLine
                                            if (isCurrent) {
                                                drawRect(
                                                    color = currentLineBg,
                                                    topLeft = Offset(0f, lineTop),
                                                    size = Size(size.width, (lineBottom - lineTop).coerceAtLeast(1f)),
                                                )
                                            }
                                            gutterPaint.color = if (isCurrent) {
                                                gutterTextActive.toArgb()
                                            } else {
                                                gutterTextNormal.toArgb()
                                            }
                                            gutterPaint.isFakeBoldText = isCurrent
                                            val centerY = (lineTop + lineBottom) / 2f + textHalfAdjust
                                            drawContext.canvas.nativeCanvas.drawText(
                                                (lineIdx + 1).toString(),
                                                size.width - rightPad,
                                                centerY,
                                                gutterPaint,
                                            )
                                        }
                                    },
                            )
                        }

                        // Code Editing Area
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (!wordWrap) Modifier.horizontalScroll(hScrollState)
                                    else Modifier,
                                )
                                .drawBehind {
                                    // Subtle current-line highlight band across editor width
                                    val layout = textLayoutResult ?: return@drawBehind
                                    val sel = fieldValue.selection.start.coerceIn(0, layout.layoutInput.text.length)
                                    val vLine = runCatching { layout.getLineForOffset(sel) }.getOrNull() ?: return@drawBehind
                                    val top = topPadPx + layout.getLineTop(vLine)
                                    val bottom = topPadPx + layout.getLineBottom(vLine)
                                    drawRect(
                                        color = currentLineBg,
                                        topLeft = Offset(0f, top),
                                        size = Size(size.width, (bottom - top).coerceAtLeast(1f)),
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            if (fieldValue.text.isEmpty()) {
                                Text(
                                    text = if (session.truncated) "(空文件)" else "在此输入代码或文本...",
                                    fontSize = fontSizeSp.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            BasicTextField(
                                value = fieldValue,
                                onValueChange = { next ->
                                    if (session.truncated) {
                                        fieldValue = fieldValue.copy(selection = next.selection)
                                    } else {
                                        applyTextMutation(next, pushUndo = next.text != fieldValue.text)
                                    }
                                },
                                readOnly = session.truncated,
                                textStyle = TextStyle(
                                    fontSize = fontSizeSp.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = lineHeightSp,
                                    color = MiuixTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(primary),
                                visualTransformation = syntaxVisualTransformation,
                                onTextLayout = { textLayoutResult = it },
                                modifier = Modifier
                                    .then(
                                        if (wordWrap) Modifier.fillMaxWidth()
                                        else Modifier.widthIn(min = 340.dp),
                                    )
                                    .heightIn(min = 380.dp),
                            )
                        }
                    }
                }
            }

            // Quick Programming Symbol Strip (Edit Mode)
            if (!isMarkdownPreviewMode && !session.truncated) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MiuixTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.2f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QUICK_CODE_SYMBOLS.forEach { (label, insertText) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(MiuixTheme.colorScheme.surface)
                                    .clickable { insertAtCursor(insertText) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Status & Primary Actions Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.98f),
                border = BorderStroke(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.22f)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (!isMarkdownPreviewMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showGoToLineDialog = true }
                                .padding(horizontal = 14.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "行 $cursorLine, 列 $cursorCol · 共 $lineCount 行",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Text(
                                text = "UTF-8 · $lineEndingLabel · ${effectiveLanguage.displayName}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = primary,
                            )
                        }
                        HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            text = "填入路径",
                            onClick = onInsertPath,
                            modifier = Modifier.weight(1f),
                        )
                        when {
                            isMarkdownFile && isMarkdownPreviewMode && !session.truncated -> {
                                Button(
                                    onClick = { isMarkdownPreviewMode = false },
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                    modifier = Modifier.weight(1.4f),
                                ) {
                                    Text("编辑源码", style = MiuixTheme.textStyles.button)
                                }
                            }
                            !session.truncated -> {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            isSaving = true
                                            onSave(fieldValue.text).onSuccess {
                                                savedBaseline = fieldValue.text
                                                Toast.makeText(
                                                    context,
                                                    "已保存 ${session.entry.name}",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    "保存失败：${err.message}",
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                            isSaving = false
                                        }
                                    },
                                    enabled = dirty && !isSaving,
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                    modifier = Modifier.weight(1.4f),
                                ) {
                                    Text(
                                        text = if (isSaving) "保存中..." else if (dirty) "保存修改" else "已保存",
                                        style = MiuixTheme.textStyles.button,
                                    )
                                }
                            }
                            else -> {
                                Button(
                                    onClick = onOpenExternal,
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                    modifier = Modifier.weight(1.4f),
                                ) {
                                    Text("外部应用打开", style = MiuixTheme.textStyles.button)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Editor Options & Tools Menu Dialog
    if (showMoreMenu) {
        WindowDialog(
            show = true,
            title = "编辑器选项与工具",
            summary = session.entry.guestPath,
            onDismissRequest = { showMoreMenu = false },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    if (!isMarkdownPreviewMode) {
                        ArrowPreference(
                            title = "查找与替换",
                            summary = "在当前文档中搜索并替换文本",
                            onClick = {
                                showMoreMenu = false
                                showFindBar = true
                            },
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        ArrowPreference(
                            title = "跳转到指定行",
                            summary = "当前第 $cursorLine 行 / 共 $lineCount 行",
                            onClick = {
                                showMoreMenu = false
                                showGoToLineDialog = true
                            },
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        ArrowPreference(
                            title = "语法高亮语言",
                            summary = if (selectedLanguage == CodeLanguage.AUTO) {
                                "自动识别 (${effectiveLanguage.displayName})"
                            } else {
                                selectedLanguage.displayName
                            },
                            onClick = {
                                showMoreMenu = false
                                showLanguageDialog = true
                            },
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        SwitchPreference(
                            checked = showLineNumbers,
                            onCheckedChange = { showLineNumbers = it },
                            title = "显示行号",
                            summary = "在左侧显示代码行号与当前行标记",
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        SwitchPreference(
                            checked = wordWrap,
                            onCheckedChange = { wordWrap = it },
                            title = "自动换行",
                            summary = "关闭后支持横向滑动浏览长代码行",
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    }

                    // Font size selector row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "字体大小",
                                fontSize = 14.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${fontSizeSp} sp",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactTopAction(
                                label = "A-",
                                enabled = fontSizeSp > 10,
                                onClick = { fontSizeSp = (fontSizeSp - 1).coerceAtLeast(10) },
                            )
                            CompactTopAction(
                                label = "A+",
                                enabled = fontSizeSp < 22,
                                onClick = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(22) },
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    ArrowPreference(
                        title = "复制全部文本",
                        onClick = {
                            showMoreMenu = false
                            onCopyAll(fieldValue.text)
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    ArrowPreference(
                        title = "填入文件路径到终端",
                        summary = session.entry.guestPath,
                        onClick = {
                            showMoreMenu = false
                            onInsertPath()
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    ArrowPreference(
                        title = "用其他应用打开",
                        summary = "通过系统应用选择器打开",
                        onClick = {
                            showMoreMenu = false
                            onOpenExternal()
                        },
                    )
                }
                TextButton(
                    text = "关闭",
                    onClick = { showMoreMenu = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // Go To Line Dialog
    if (showGoToLineDialog) {
        val lineInput = rememberTextFieldState(cursorLine.toString())
        WindowDialog(
            show = true,
            title = "跳转到指定行",
            summary = "输入 1 ~ $lineCount 之间的行号",
            onDismissRequest = { showGoToLineDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = lineInput,
                    label = "目标行号",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { showGoToLineDialog = false },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val target = lineInput.text.toString().trim().toIntOrNull()
                            if (target != null) {
                                jumpToLine(target)
                            }
                            showGoToLineDialog = false
                        },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("跳转", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // Syntax Language Picker Dialog
    if (showLanguageDialog) {
        WindowDialog(
            show = true,
            title = "选择语法高亮语言",
            summary = "当前识别：${effectiveLanguage.displayName}",
            onDismissRequest = { showLanguageDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                    ) {
                        items(CodeLanguage.entries) { lang ->
                            val isSelected = lang == selectedLanguage
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedLanguage = lang
                                        showLanguageDialog = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = lang.displayName,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) primary else MiuixTheme.colorScheme.onSurface,
                                )
                                if (isSelected) {
                                    StatusPill(text = "当前", color = primary)
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        }
                    }
                }
                TextButton(
                    text = "关闭",
                    onClick = { showLanguageDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // Unsaved Changes Dialog
    if (showUnsavedDialog) {
        WindowDialog(
            show = true,
            title = "保存修改？",
            summary = "文件「${session.entry.name}」有未保存的更改。",
            onDismissRequest = { showUnsavedDialog = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "放弃离开",
                    onClick = {
                        showUnsavedDialog = false
                        onClose()
                    },
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        scope.launch {
                            isSaving = true
                            onSave(fieldValue.text).onSuccess {
                                savedBaseline = fieldValue.text
                                Toast.makeText(context, "已保存 ${session.entry.name}", Toast.LENGTH_SHORT).show()
                                onClose()
                            }.onFailure { err ->
                                Toast.makeText(context, "保存失败：${err.message}", Toast.LENGTH_LONG).show()
                            }
                            isSaving = false
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保存并关闭", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

@Composable
private fun CompactTopAction(
    label: String,
    enabled: Boolean,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    active -> primary.copy(alpha = 0.18f)
                    else -> MiuixTheme.colorScheme.surfaceContainer
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f)
                active -> primary
                else -> MiuixTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun FindAndReplaceBar(
    findQuery: String,
    onFindQueryChange: (String) -> Unit,
    replaceQuery: String,
    onReplaceQueryChange: (String) -> Unit,
    ignoreCase: Boolean,
    onToggleIgnoreCase: () -> Unit,
    matchCount: Int,
    activeIndex: Int,
    readOnly: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MiuixTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    if (findQuery.isEmpty()) {
                        Text(
                            text = "查找内容...",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    BasicTextField(
                        value = findQuery,
                        onValueChange = onFindQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MiuixTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    text = if (matchCount == 0) "0/0" else "${activeIndex + 1}/$matchCount",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (matchCount > 0) primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                CompactTopAction(
                    label = "Aa",
                    enabled = true,
                    active = !ignoreCase,
                    onClick = onToggleIgnoreCase,
                )
                CompactTopAction(label = "↑", enabled = matchCount > 0, onClick = onPrev)
                CompactTopAction(label = "↓", enabled = matchCount > 0, onClick = onNext)
                CompactTopAction(label = "×", enabled = true, onClick = onClose)
            }

            if (!readOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        if (replaceQuery.isEmpty()) {
                            Text(
                                text = "替换为...",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        BasicTextField(
                            value = replaceQuery,
                            onValueChange = onReplaceQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MiuixTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    CompactTopAction(label = "替换", enabled = matchCount > 0, onClick = onReplaceOne)
                    CompactTopAction(label = "全部", enabled = matchCount > 0, onClick = onReplaceAll)
                }
            }
        }
    }
}
