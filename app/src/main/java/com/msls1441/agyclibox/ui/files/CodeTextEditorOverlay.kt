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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.engine.ContainerFileManager
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val LARGE_FILE_FAST_VIEW_CHARS = 48_000
private const val LARGE_FILE_FAST_VIEW_LINES = 1_200
private const val MAX_EDITABLE_TEXT_CHARS = 262_144

private val EditorBackIcon: ImageVector by lazy {
    ImageVector.Builder("EditorBackIcon", 20.dp, 20.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.0f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(19f, 12f); lineTo(5f, 12f)
            moveTo(12f, 19f); lineTo(5f, 12f); lineTo(12f, 5f)
        }
    }.build()
}

private val EditorUndoIcon: ImageVector by lazy {
    ImageVector.Builder("EditorUndoIcon", 20.dp, 20.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(9f, 14f); lineTo(4f, 9f); lineTo(9f, 4f)
            moveTo(20f, 20f); curveTo(20f, 13.5f, 16.5f, 9f, 10f, 9f); lineTo(4.5f, 9f)
        }
    }.build()
}

private val EditorRedoIcon: ImageVector by lazy {
    ImageVector.Builder("EditorRedoIcon", 20.dp, 20.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(15f, 14f); lineTo(20f, 9f); lineTo(15f, 4f)
            moveTo(4f, 20f); curveTo(4f, 13.5f, 7.5f, 9f, 14f, 9f); lineTo(19.5f, 9f)
        }
    }.build()
}

private val EditorSaveIcon: ImageVector by lazy {
    ImageVector.Builder("EditorSaveIcon", 20.dp, 20.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(19f, 21f); lineTo(5f, 21f); quadTo(3f, 21f, 3f, 19f); lineTo(3f, 5f); quadTo(3f, 3f, 5f, 3f); lineTo(16f, 3f); lineTo(21f, 8f); lineTo(21f, 19f); quadTo(21f, 21f, 19f, 21f); close()
            moveTo(17f, 21f); lineTo(17f, 13f); lineTo(7f, 13f); lineTo(7f, 21f)
            moveTo(7f, 3f); lineTo(7f, 8f); lineTo(15f, 8f)
        }
    }.build()
}

private val EditorSearchIcon: ImageVector by lazy {
    ImageVector.Builder("EditorSearchIcon", 20.dp, 20.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(11f, 4f); curveTo(14.87f, 4f, 18f, 7.13f, 18f, 11f); curveTo(18f, 14.87f, 14.87f, 18f, 11f, 18f); curveTo(7.13f, 18f, 4f, 14.87f, 4f, 11f); curveTo(4f, 7.13f, 7.13f, 4f, 11f, 4f); close()
            moveTo(20.5f, 20.5f); lineTo(16.2f, 16.2f)
        }
    }.build()
}

private val EditorMoreIcon: ImageVector by lazy {
    ImageVector.Builder("EditorMoreIcon", 20.dp, 20.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 6.5f); curveTo(12.83f, 6.5f, 13.5f, 5.83f, 13.5f, 5f); curveTo(13.5f, 4.17f, 12.83f, 3.5f, 12f, 3.5f); curveTo(11.17f, 3.5f, 10.5f, 4.17f, 10.5f, 5f); curveTo(10.5f, 5.83f, 11.17f, 6.5f, 12f, 6.5f); close()
            moveTo(12f, 13.5f); curveTo(12.83f, 13.5f, 13.5f, 12.83f, 13.5f, 12f); curveTo(13.5f, 11.17f, 12.83f, 10.5f, 12f, 10.5f); curveTo(11.17f, 10.5f, 10.5f, 11.17f, 10.5f, 12f); curveTo(10.5f, 12.83f, 11.17f, 13.5f, 12f, 13.5f); close()
            moveTo(12f, 20.5f); curveTo(12.83f, 20.5f, 13.5f, 19.83f, 13.5f, 19f); curveTo(13.5f, 18.17f, 12.83f, 17.5f, 12f, 17.5f); curveTo(11.17f, 17.5f, 10.5f, 18.17f, 10.5f, 19f); curveTo(10.5f, 19.83f, 11.17f, 20.5f, 12f, 20.5f); close()
        }
    }.build()
}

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

private data class EditorChromePalette(
    val toolbarBg: Color,
    val toolbarText: Color,
    val toolbarSubtext: Color,
    val editorBg: Color,
    val editorText: Color,
    val gutterBg: Color,
    val gutterSeparator: Color,
    val gutterNumNormal: Color,
    val gutterNumActive: Color,
    val currentLineBg: Color,
    val divider: Color,
    val accent: Color,
    val accentSuccess: Color,
    val warningBg: Color,
    val warningText: Color,
    val panelBg: Color,
    val chipBg: Color,
    val dialogBg: Color,
)

private fun editorPalette(isDark: Boolean): EditorChromePalette = if (isDark) {
    EditorChromePalette(
        toolbarBg = Color(0xFF1F242D),
        toolbarText = Color(0xFFE6EDF3),
        toolbarSubtext = Color(0xFF8B949E),
        editorBg = Color(0xFF161A20),
        editorText = Color(0xFFE2E8F0),
        gutterBg = Color(0xFF1C212A),
        gutterSeparator = Color(0xFF3A4454),
        gutterNumNormal = Color(0xFF6E788A),
        gutterNumActive = Color(0xFF60A5FA),
        currentLineBg = Color(0x1F3B82F6),
        divider = Color(0xFF2D3440),
        accent = Color(0xFF58A6FF),
        accentSuccess = Color(0xFF3FB950),
        warningBg = Color(0x29D29922),
        warningText = Color(0xFFE3B341),
        panelBg = Color(0xFF1E232B),
        chipBg = Color(0xFF28303D),
        dialogBg = Color(0xFF222730),
    )
} else {
    EditorChromePalette(
        toolbarBg = Color(0xFFF3F5F8),
        toolbarText = Color(0xFF1F2328),
        toolbarSubtext = Color(0xFF656D76),
        editorBg = Color(0xFFFFFFFF),
        editorText = Color(0xFF1F2328),
        gutterBg = Color(0xFFF6F8FA),
        gutterSeparator = Color(0xFFC8D1DC),
        gutterNumNormal = Color(0xFF8C959F),
        gutterNumActive = Color(0xFF0969DA),
        currentLineBg = Color(0x140969DA),
        divider = Color(0xFFD8DEE4),
        accent = Color(0xFF0969DA),
        accentSuccess = Color(0xFF1A7F37),
        warningBg = Color(0x24D97706),
        warningText = Color(0xFFB45309),
        panelBg = Color(0xFFF3F5F8),
        chipBg = Color(0xFFE6EAF0),
        dialogBg = Color(0xFFFFFFFF),
    )
}

/**
 * Clean MT Manager-style full-screen text viewer & code editor (independent of Miuix chrome):
 * - Compact IDE top toolbar with Save / Undo / Redo / Find / overflow DropdownMenu (no big bottom buttons).
 * - Markdown files open in full-screen rendered viewer with Edit & actions in top-right menu;
 *   switching to Edit mode disables Markdown rendering and enters raw syntax-highlighted editing.
 * - Tight, baseline-aligned line-number gutter separated by a crisp 1.dp vertical rule.
 */
@Composable
fun CodeTextEditorOverlay(
    session: CodeEditorSession,
    isDark: Boolean,
    onSave: suspend (String) -> Result<ContainerFileEntry>,
    onInsertPath: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit = {},
    onOpenHtmlPreview: (() -> Unit)? = null,
    onCopyAll: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val palette = remember(isDark) { editorPalette(isDark) }

    val isMarkdownFile = remember(session.entry.name) {
        CodeSyntaxHighlighter.isMarkdownFile(session.entry.name)
    }
    val isHtmlFile = remember(session.entry.name) {
        ContainerFileManager.isHtmlFile(session.entry.name)
    }

    // Markdown opens in rendered reading view by default; Edit mode turns off MD rendering.
    var isMarkdownPreviewMode by remember(session.entry.guestPath) {
        mutableStateOf(isMarkdownFile)
    }

    var fieldValue by remember(session.entry.guestPath, session.initialContent) {
        mutableStateOf(TextFieldValue(session.initialContent, TextRange(0)))
    }
    var savedBaseline by remember(session.entry.guestPath, session.initialContent) {
        mutableStateOf(session.initialContent)
    }

    val initialLineStarts = remember(session.initialContent) {
        CodeSyntaxHighlighter.computeLineStartOffsets(session.initialContent)
    }
    // Large files open in a virtualized LazyColumn viewer so they NEVER freeze the UI thread.
    var isFastLargeViewMode by remember(session.entry.guestPath, session.initialContent) {
        mutableStateOf(
            session.truncated ||
                session.initialContent.length > LARGE_FILE_FAST_VIEW_CHARS ||
                initialLineStarts.size > LARGE_FILE_FAST_VIEW_LINES,
        )
    }
    val fastViewListState = rememberLazyListState()
    val fastViewLines by produceState<List<String>>(
        initialValue = emptyList(),
        key1 = isFastLargeViewMode,
        key2 = fieldValue.text,
    ) {
        if (isFastLargeViewMode) {
            value = withContext(Dispatchers.Default) {
                fieldValue.text.replace("\r\n", "\n").split('\n')
            }
        }
    }

    // Undo / Redo stacks
    val undoStack = remember(session.entry.guestPath) { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember(session.entry.guestPath) { mutableStateListOf<TextFieldValue>() }

    // Editor view settings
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

    // Menu & dialog states
    var isSaving by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showGoToLineDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    // Scroll & layout tracking for exact baseline-aligned gutter + jump-to-line
    val vScrollState = rememberScrollState()
    val hScrollState = rememberScrollState()
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var editorViewportHeightPx by remember { mutableIntStateOf(0) }
    var codeContentHeightPx by remember { mutableIntStateOf(0) }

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

    fun saveDocument(closeAfter: Boolean = false) {
        if (session.truncated || isSaving) return
        scope.launch {
            isSaving = true
            onSave(fieldValue.text).onSuccess {
                savedBaseline = fieldValue.text
                Toast.makeText(context, "已保存 ${session.entry.name}", Toast.LENGTH_SHORT).show()
                if (closeAfter) onClose()
            }.onFailure { err ->
                Toast.makeText(context, "保存失败：${err.message}", Toast.LENGTH_LONG).show()
            }
            isSaving = false
        }
    }

    fun scrollToOffset(offset: Int) {
        val layout = textLayoutResult ?: return
        val clamped = offset.coerceIn(0, layout.layoutInput.text.length)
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
        if (isFastLargeViewMode) {
            scope.launch {
                fastViewListState.animateScrollToItem(lineIdx)
            }
        } else {
            scrollToOffset(offset)
        }
    }

    fun jumpToMatch(index: Int) {
        if (searchMatches.isEmpty()) return
        val wrapped = ((index % searchMatches.size) + searchMatches.size) % searchMatches.size
        activeMatchIndex = wrapped
        val range = searchMatches[wrapped]
        val start = range.first.coerceIn(0, fieldValue.text.length)
        val end = (range.last + 1).coerceIn(start, fieldValue.text.length)
        fieldValue = fieldValue.copy(selection = TextRange(start, end))
        if (isFastLargeViewMode) {
            val (targetLine, _) = CodeSyntaxHighlighter.offsetToLineCol(lineStarts, start)
            scope.launch {
                fastViewListState.animateScrollToItem((targetLine - 1).coerceAtLeast(0))
            }
        } else {
            scrollToOffset(start)
        }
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
        applyTextMutation(TextFieldValue(updated, TextRange(start + snippet.length)))
    }

    fun requestClose() {
        if (dirty) {
            showUnsavedDialog = true
        } else {
            onClose()
        }
    }

    BackHandler(enabled = true) {
        when {
            showOverflowMenu -> showOverflowMenu = false
            showFindBar -> showFindBar = false
            else -> requestClose()
        }
    }

    // Skip synchronous syntax highlighting in fast-view mode or above 48 KB to prevent jank.
    val allowSyntaxHighlight = !isFastLargeViewMode && fieldValue.text.length <= LARGE_FILE_FAST_VIEW_CHARS
    val highlightedText = remember(
        fieldValue.text,
        effectiveLanguage,
        isDark,
        searchMatches,
        activeMatchIndex,
        allowSyntaxHighlight,
    ) {
        if (!allowSyntaxHighlight) {
            null
        } else {
            CodeSyntaxHighlighter.buildHighlightedAnnotatedString(
                text = fieldValue.text,
                language = effectiveLanguage,
                isDark = isDark,
                searchMatches = searchMatches,
                activeMatchIndex = activeMatchIndex,
            )
        }
    }

    val syntaxVisualTransformation = remember(highlightedText) {
        if (highlightedText == null) {
            VisualTransformation.None
        } else {
            VisualTransformation { original ->
                val styled = if (original.text == highlightedText.text) highlightedText else original
                TransformedText(styled, OffsetMapping.Identity)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.editorBg)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .windowInsetsPadding(WindowInsets.ime),
    ) {
        // Compact MT Manager-style Top Toolbar with crisp vector icons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.toolbarBg)
                .statusBarsPadding()
                .height(50.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ToolbarVectorIconBtn(
                icon = EditorBackIcon,
                contentDescription = "返回",
                tint = palette.toolbarText,
                onClick = ::requestClose,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                BasicText(
                    text = if (dirty) "${session.entry.name} *" else session.entry.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.toolbarText,
                    ),
                )
                BasicText(
                    text = when {
                        isMarkdownFile && isMarkdownPreviewMode ->
                            "Markdown · ${formatBytes(session.totalBytes)}"
                        session.truncated ->
                            "${effectiveLanguage.displayName} · 只读 (${formatBytes(session.totalBytes)})"
                        isFastLargeViewMode ->
                            "${effectiveLanguage.displayName} · 高速只读 ($lineCount 行)"
                        else ->
                            "${effectiveLanguage.displayName} · $lineCount 行"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.toolbarSubtext,
                    ),
                )
            }

            if (isMarkdownFile) {
                ToolbarTextBtn(
                    label = if (isMarkdownPreviewMode) "编辑" else "预览",
                    color = palette.accent,
                    bg = palette.accent.copy(alpha = 0.14f),
                    onClick = {
                        isMarkdownPreviewMode = !isMarkdownPreviewMode
                        if (isMarkdownPreviewMode) showFindBar = false
                    },
                )
            } else if (isHtmlFile && onOpenHtmlPreview != null) {
                ToolbarTextBtn(
                    label = "预览",
                    color = palette.accent,
                    bg = palette.accent.copy(alpha = 0.14f),
                    onClick = onOpenHtmlPreview,
                )
            }

            if (!isMarkdownPreviewMode && !isFastLargeViewMode && !session.truncated) {
                ToolbarVectorIconBtn(
                    icon = EditorUndoIcon,
                    contentDescription = "撤销",
                    tint = if (undoStack.isNotEmpty()) palette.toolbarText else palette.toolbarSubtext.copy(alpha = 0.30f),
                    enabled = undoStack.isNotEmpty(),
                    onClick = ::performUndo,
                )
                ToolbarVectorIconBtn(
                    icon = EditorRedoIcon,
                    contentDescription = "重做",
                    tint = if (redoStack.isNotEmpty()) palette.toolbarText else palette.toolbarSubtext.copy(alpha = 0.30f),
                    enabled = redoStack.isNotEmpty(),
                    onClick = ::performRedo,
                )
                ToolbarVectorIconBtn(
                    icon = EditorSaveIcon,
                    contentDescription = "保存",
                    tint = if (dirty) palette.accent else palette.toolbarSubtext.copy(alpha = 0.35f),
                    bg = if (dirty) palette.accent.copy(alpha = 0.15f) else Color.Transparent,
                    enabled = dirty && !isSaving,
                    onClick = { saveDocument(closeAfter = false) },
                )
            }

            if (!isMarkdownPreviewMode) {
                ToolbarVectorIconBtn(
                    icon = EditorSearchIcon,
                    contentDescription = "查找",
                    tint = if (showFindBar) palette.accent else palette.toolbarText,
                    bg = if (showFindBar) palette.accent.copy(alpha = 0.15f) else Color.Transparent,
                    onClick = { showFindBar = !showFindBar },
                )
            }

            // Overflow menu anchored cleanly to top-right ⋮
            Box {
                ToolbarVectorIconBtn(
                    icon = EditorMoreIcon,
                    contentDescription = "更多",
                    tint = palette.toolbarText,
                    onClick = { showOverflowMenu = true },
                )
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    containerColor = palette.dialogBg,
                ) {
                    if (isMarkdownFile && isMarkdownPreviewMode && !session.truncated) {
                        DropdownMenuItem(
                            text = { Text("编辑源码", fontSize = 13.sp, color = palette.toolbarText) },
                            onClick = {
                                showOverflowMenu = false
                                isMarkdownPreviewMode = false
                            },
                        )
                    }
                    if (!isMarkdownPreviewMode) {
                        if (!session.truncated && dirty) {
                            DropdownMenuItem(
                                text = { Text("保存修改", fontSize = 13.sp, color = palette.accent, fontWeight = FontWeight.SemiBold) },
                                onClick = {
                                    showOverflowMenu = false
                                    saveDocument(closeAfter = false)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("查找与替换", fontSize = 13.sp, color = palette.toolbarText) },
                            onClick = {
                                showOverflowMenu = false
                                showFindBar = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("跳转到行 (共 $lineCount 行)", fontSize = 13.sp, color = palette.toolbarText) },
                            onClick = {
                                showOverflowMenu = false
                                showGoToLineDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (showLineNumbers) "✓ 显示行号" else "   显示行号",
                                    fontSize = 13.sp,
                                    color = palette.toolbarText,
                                )
                            },
                            onClick = {
                                showLineNumbers = !showLineNumbers
                                showOverflowMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (wordWrap) "✓ 自动换行" else "   自动换行",
                                    fontSize = 13.sp,
                                    color = palette.toolbarText,
                                )
                            },
                            onClick = {
                                wordWrap = !wordWrap
                                showOverflowMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("语法高亮：${effectiveLanguage.displayName}", fontSize = 13.sp, color = palette.toolbarText) },
                            onClick = {
                                showOverflowMenu = false
                                showLanguageDialog = true
                            },
                        )
                        HorizontalDivider(color = palette.divider)
                    }
                    DropdownMenuItem(
                        text = { Text("放大字号 (${fontSizeSp}sp → ${(fontSizeSp + 1).coerceAtMost(22)}sp)", fontSize = 13.sp, color = palette.toolbarText) },
                        onClick = {
                            fontSizeSp = (fontSizeSp + 1).coerceAtMost(22)
                            showOverflowMenu = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("缩小字号 (${fontSizeSp}sp → ${(fontSizeSp - 1).coerceAtLeast(10)}sp)", fontSize = 13.sp, color = palette.toolbarText) },
                        onClick = {
                            fontSizeSp = (fontSizeSp - 1).coerceAtLeast(10)
                            showOverflowMenu = false
                        },
                    )
                    HorizontalDivider(color = palette.divider)
                    DropdownMenuItem(
                        text = { Text("填入路径到终端", fontSize = 13.sp, color = palette.accent) },
                        onClick = {
                            showOverflowMenu = false
                            onInsertPath()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("复制全部文本", fontSize = 13.sp, color = palette.toolbarText) },
                        onClick = {
                            showOverflowMenu = false
                            onCopyAll(fieldValue.text)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("分享文件", fontSize = 13.sp, color = palette.toolbarText) },
                        onClick = {
                            showOverflowMenu = false
                            onShare()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("用其他应用打开", fontSize = 13.sp, color = palette.toolbarText) },
                        onClick = {
                            showOverflowMenu = false
                            onOpenExternal()
                        },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.divider),
        )

        if (session.truncated || isFastLargeViewMode) {
            val canSwitchToEdit = !session.truncated && fieldValue.text.length <= MAX_EDITABLE_TEXT_CHARS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.warningBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = if (session.truncated) {
                        "大文件已启用高速查看（共 ${formatBytes(session.totalBytes)}，仅预览前 1 MB）"
                    } else {
                        "大文件高速虚拟化查看（${formatBytes(session.totalBytes)} · $lineCount 行，流畅不卡顿）"
                    },
                    style = TextStyle(fontSize = 11.sp, color = palette.warningText),
                    modifier = Modifier.weight(1f),
                )
                if (canSwitchToEdit && isFastLargeViewMode) {
                    BasicText(
                        text = "切换编辑",
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                        ),
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(palette.accent.copy(alpha = 0.14f))
                            .clickable { isFastLargeViewMode = false }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // MT-style Find & Replace Bar
        AnimatedVisibility(
            visible = showFindBar && !isMarkdownPreviewMode,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            FindReplaceStrip(
                palette = palette,
                findQuery = findQuery,
                onFindQueryChange = { findQuery = it },
                replaceQuery = replaceQuery,
                onReplaceQueryChange = { replaceQuery = it },
                ignoreCase = findIgnoreCase,
                onToggleIgnoreCase = { findIgnoreCase = !findIgnoreCase },
                matchCount = searchMatches.size,
                activeIndex = activeMatchIndex,
                readOnly = session.truncated || isFastLargeViewMode,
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

        // Main Content Viewport (Full-bleed Markdown Viewer OR Virtualized Fast Large Viewer OR MT Code Editor)
        if (isMarkdownFile && isMarkdownPreviewMode) {
            MarkdownReaderView(
                markdown = fieldValue.text,
                fontSizeSp = (fontSizeSp + 1).coerceIn(12, 22),
                isDark = isDark,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        } else if (isFastLargeViewMode) {
            val lineHeightSp = (fontSizeSp * 1.46f).sp
            val gutterChars = maxOf(3, lineCount.toString().length)
            val gutterWidthDp = (gutterChars * 8 + 12).dp
            val activeMatchLine = if (activeMatchIndex in searchMatches.indices) {
                CodeSyntaxHighlighter.offsetToLineCol(lineStarts, searchMatches[activeMatchIndex].first).first
            } else {
                -1
            }

            SelectionContainer(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(palette.editorBg),
            ) {
                LazyColumn(
                    state = fastViewListState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(fastViewLines) { idx, lineText ->
                        val oneBased = idx + 1
                        val isHighlighted = oneBased == activeMatchLine || oneBased == cursorLine
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isHighlighted) palette.currentLineBg else Color.Transparent),
                            verticalAlignment = Alignment.Top,
                        ) {
                            if (showLineNumbers) {
                                Box(
                                    modifier = Modifier
                                        .width(gutterWidthDp)
                                        .background(palette.gutterBg)
                                        .padding(end = 6.dp, top = 1.dp, bottom = 1.dp),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    BasicText(
                                        text = oneBased.toString(),
                                        style = TextStyle(
                                            fontSize = (fontSizeSp - 2).coerceAtLeast(9).sp,
                                            lineHeight = lineHeightSp,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (isHighlighted) palette.gutterNumActive else palette.gutterNumNormal,
                                        ),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(with(density) { lineHeightSp.toDp() })
                                        .background(palette.gutterSeparator),
                                )
                            }
                            BasicText(
                                text = lineText.ifEmpty { " " },
                                softWrap = wordWrap,
                                maxLines = if (wordWrap) Int.MAX_VALUE else 1,
                                overflow = if (wordWrap) TextOverflow.Clip else TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = lineHeightSp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.editorText,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp, vertical = 1.dp),
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.75.dp)
                    .background(palette.divider),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.toolbarBg)
                    .clickable { showGoToLineDialog = true }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "高速查看 · 共 $lineCount 行 · 点此跳行",
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.toolbarSubtext,
                    ),
                )
                BasicText(
                    text = "UTF-8 · $lineEndingLabel · ${formatBytes(session.totalBytes)}",
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.accent,
                    ),
                )
            }
        } else {
            val topPadDp = 8.dp
            val topPadPx = with(density) { topPadDp.toPx() }
            val lineHeightSp = (fontSizeSp * 1.46f).sp
            val gutterFontSizePx = with(density) { (fontSizeSp - 2f).coerceAtLeast(9f).sp.toPx() }

            val gutterPaint = remember(gutterFontSizePx) {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = Typeface.MONOSPACE
                    textSize = gutterFontSizePx
                    textAlign = Paint.Align.RIGHT
                }
            }
            val gutterDigits = maxOf(2, lineCount.toString().length)
            val gutterWidthDp = remember(gutterDigits, gutterFontSizePx, density) {
                with(density) {
                    val textW = gutterPaint.measureText("8".repeat(gutterDigits))
                    (textW + 10.dp.toPx()).toDp()
                }
            }
            val syncedHeightDp = with(density) {
                maxOf(codeContentHeightPx, editorViewportHeightPx).coerceAtLeast(1).toDp()
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(palette.editorBg)
                    .onSizeChanged { editorViewportHeightPx = it.height }
                    .verticalScroll(vScrollState),
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    if (showLineNumbers) {
                        // Tight, baseline-aligned line-number gutter
                        Spacer(
                            modifier = Modifier
                                .width(gutterWidthDp)
                                .height(syncedHeightDp)
                                .background(palette.gutterBg)
                                .drawBehind {
                                    val layout = textLayoutResult
                                    val scrollTop = vScrollState.value.toFloat()
                                    val visibleBottom = scrollTop + editorViewportHeightPx.coerceAtLeast(1200)
                                    val rightPadPx = 5.dp.toPx()
                                    val fallbackStepPx = lineHeightSp.toPx()
                                    val fallbackBaselineOffset = gutterPaint.fontMetrics.let { -it.ascent }

                                    for (lineIdx in lineStarts.indices) {
                                        val lineTop: Float
                                        val lineBottom: Float
                                        val baselineY: Float

                                        val vLine = if (layout != null && lineStarts[lineIdx] <= layout.layoutInput.text.length) {
                                            runCatching { layout.getLineForOffset(lineStarts[lineIdx]) }.getOrNull()
                                        } else {
                                            null
                                        }
                                        if (layout != null && vLine != null) {
                                            lineTop = topPadPx + layout.getLineTop(vLine)
                                            lineBottom = topPadPx + layout.getLineBottom(vLine)
                                            baselineY = topPadPx + layout.getLineBaseline(vLine)
                                        } else {
                                            lineTop = topPadPx + lineIdx * fallbackStepPx
                                            lineBottom = lineTop + fallbackStepPx
                                            baselineY = lineTop + fallbackBaselineOffset
                                        }

                                        if (lineBottom < scrollTop - 100f) continue
                                        if (lineTop > visibleBottom + 100f) break

                                        val isCurrent = (lineIdx + 1) == cursorLine
                                        if (isCurrent) {
                                            drawRect(
                                                color = palette.currentLineBg,
                                                topLeft = Offset(0f, lineTop),
                                                size = Size(size.width, (lineBottom - lineTop).coerceAtLeast(1f)),
                                            )
                                        }
                                        gutterPaint.color = if (isCurrent) {
                                            palette.gutterNumActive.toArgb()
                                        } else {
                                            palette.gutterNumNormal.toArgb()
                                        }
                                        gutterPaint.isFakeBoldText = isCurrent
                                        drawContext.canvas.nativeCanvas.drawText(
                                            (lineIdx + 1).toString(),
                                            size.width - rightPadPx,
                                            baselineY,
                                            gutterPaint,
                                        )
                                    }
                                },
                        )

                        // Crisp 1.dp vertical separator line isolating line numbers from code
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(syncedHeightDp)
                                .background(palette.gutterSeparator),
                        )
                    }

                    // Code Editor Area
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .onSizeChanged { codeContentHeightPx = it.height }
                            .then(
                                if (!wordWrap) Modifier.horizontalScroll(hScrollState)
                                else Modifier,
                            )
                            .drawBehind {
                                val layout = textLayoutResult ?: return@drawBehind
                                val sel = fieldValue.selection.start.coerceIn(0, layout.layoutInput.text.length)
                                val vLine = runCatching { layout.getLineForOffset(sel) }.getOrNull() ?: return@drawBehind
                                val top = topPadPx + layout.getLineTop(vLine)
                                val bottom = topPadPx + layout.getLineBottom(vLine)
                                drawRect(
                                    color = palette.currentLineBg,
                                    topLeft = Offset(0f, top),
                                    size = Size(size.width, (bottom - top).coerceAtLeast(1f)),
                                )
                            }
                            .padding(start = 8.dp, end = 10.dp, top = topPadDp, bottom = 28.dp),
                    ) {
                        if (fieldValue.text.isEmpty()) {
                            BasicText(
                                text = if (session.truncated) "(空文件)" else "在此输入文本或代码...",
                                style = TextStyle(
                                    fontSize = fontSizeSp.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = lineHeightSp,
                                    color = palette.toolbarSubtext,
                                ),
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
                                color = palette.editorText,
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            visualTransformation = syntaxVisualTransformation,
                            onTextLayout = { textLayoutResult = it },
                            modifier = Modifier
                                .then(
                                    if (wordWrap) Modifier.fillMaxWidth()
                                    else Modifier.widthIn(min = 340.dp),
                                )
                                .heightIn(min = 420.dp),
                        )
                    }
                }
            }

            // Slim Programming Symbol Strip (edit mode only)
            if (!session.truncated) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(palette.divider),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.panelBg)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QUICK_CODE_SYMBOLS.forEach { (label, insertText) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(palette.chipBg)
                                .clickable { insertAtCursor(insertText) }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = label,
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.toolbarText,
                                ),
                            )
                        }
                    }
                }
            }

            // Ultra-slim IDE Status Bar (tap to jump to line; NO bulky bottom buttons)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.75.dp)
                    .background(palette.divider),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.toolbarBg)
                    .clickable { showGoToLineDialog = true }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "Ln $cursorLine, Col $cursorCol  ·  共 $lineCount 行",
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.toolbarSubtext,
                    ),
                )
                BasicText(
                    text = "UTF-8 · $lineEndingLabel · ${effectiveLanguage.displayName}",
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.accent,
                    ),
                )
            }
        }
    }

    // Flat Dialog: Go To Line
    if (showGoToLineDialog) {
        var lineInputText by remember { mutableStateOf(cursorLine.toString()) }
        EditorFlatDialog(
            palette = palette,
            title = "跳转到行",
            subtitle = "输入 1 ~ $lineCount 之间的行号",
            onDismiss = { showGoToLineDialog = false },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.editorBg)
                    .border(1.dp, palette.divider, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            ) {
                BasicTextField(
                    value = lineInputText,
                    onValueChange = { next ->
                        if (next.all { it.isDigit() }) lineInputText = next
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.editorText,
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlatDialogButton(
                    text = "取消",
                    color = palette.toolbarSubtext,
                    onClick = { showGoToLineDialog = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                FlatDialogButton(
                    text = "跳转",
                    color = palette.accent,
                    bold = true,
                    onClick = {
                        lineInputText.toIntOrNull()?.let { jumpToLine(it) }
                        showGoToLineDialog = false
                    },
                )
            }
        }
    }

    // Flat Dialog: Syntax Language Picker
    if (showLanguageDialog) {
        EditorFlatDialog(
            palette = palette,
            title = "选择语法高亮",
            subtitle = "当前：${effectiveLanguage.displayName}",
            onDismiss = { showLanguageDialog = false },
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
            ) {
                items(CodeLanguage.entries) { lang ->
                    val isSelected = lang == selectedLanguage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSelected) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable {
                                selectedLanguage = lang
                                showLanguageDialog = false
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = lang.displayName,
                            style = TextStyle(
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) palette.accent else palette.toolbarText,
                            ),
                        )
                        if (isSelected) {
                            BasicText(
                                text = "✓",
                                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.accent),
                            )
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FlatDialogButton(
                    text = "关闭",
                    color = palette.toolbarSubtext,
                    onClick = { showLanguageDialog = false },
                )
            }
        }
    }

    // Flat Dialog: Unsaved Changes Confirmation
    if (showUnsavedDialog) {
        EditorFlatDialog(
            palette = palette,
            title = "保存修改？",
            subtitle = "文件「${session.entry.name}」有尚未保存的更改。",
            onDismiss = { showUnsavedDialog = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlatDialogButton(
                    text = "不保存",
                    color = palette.toolbarSubtext,
                    onClick = {
                        showUnsavedDialog = false
                        onClose()
                    },
                )
                Spacer(modifier = Modifier.width(8.dp))
                FlatDialogButton(
                    text = "取消",
                    color = palette.toolbarText,
                    onClick = { showUnsavedDialog = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                FlatDialogButton(
                    text = "保存",
                    color = palette.accent,
                    bold = true,
                    onClick = {
                        showUnsavedDialog = false
                        saveDocument(closeAfter = true)
                    },
                )
            }
        }
    }
}

@Composable
private fun ToolbarVectorIconBtn(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    bg: Color = Color.Transparent,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun ToolbarTextBtn(
    label: String,
    color: Color,
    bg: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
            ),
        )
    }
}

@Composable
private fun FindReplaceStrip(
    palette: EditorChromePalette,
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.panelBg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(5.dp))
                    .background(palette.editorBg)
                    .border(0.75.dp, palette.divider, RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                if (findQuery.isEmpty()) {
                    BasicText(
                        text = "查找...",
                        style = TextStyle(fontSize = 12.sp, color = palette.toolbarSubtext),
                    )
                }
                BasicTextField(
                    value = findQuery,
                    onValueChange = onFindQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.editorText,
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BasicText(
                text = if (matchCount == 0) "0/0" else "${activeIndex + 1}/$matchCount",
                style = TextStyle(
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (matchCount > 0) palette.accent else palette.toolbarSubtext,
                ),
            )
            ToolbarTextBtn(
                label = "Aa",
                color = if (!ignoreCase) palette.accent else palette.toolbarSubtext,
                bg = if (!ignoreCase) palette.accent.copy(alpha = 0.16f) else palette.chipBg,
                onClick = onToggleIgnoreCase,
            )
            ToolbarTextBtn(
                label = "↑",
                color = if (matchCount > 0) palette.toolbarText else palette.toolbarSubtext.copy(alpha = 0.4f),
                bg = palette.chipBg,
                enabled = matchCount > 0,
                onClick = onPrev,
            )
            ToolbarTextBtn(
                label = "↓",
                color = if (matchCount > 0) palette.toolbarText else palette.toolbarSubtext.copy(alpha = 0.4f),
                bg = palette.chipBg,
                enabled = matchCount > 0,
                onClick = onNext,
            )
            ToolbarTextBtn(
                label = "×",
                color = palette.toolbarText,
                bg = palette.chipBg,
                onClick = onClose,
            )
        }

        if (!readOnly) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.editorBg)
                        .border(0.75.dp, palette.divider, RoundedCornerShape(5.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    if (replaceQuery.isEmpty()) {
                        BasicText(
                            text = "替换为...",
                            style = TextStyle(fontSize = 12.sp, color = palette.toolbarSubtext),
                        )
                    }
                    BasicTextField(
                        value = replaceQuery,
                        onValueChange = onReplaceQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = palette.editorText,
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ToolbarTextBtn(
                    label = "替换",
                    color = if (matchCount > 0) palette.toolbarText else palette.toolbarSubtext.copy(alpha = 0.4f),
                    bg = palette.chipBg,
                    enabled = matchCount > 0,
                    onClick = onReplaceOne,
                )
                ToolbarTextBtn(
                    label = "全部",
                    color = if (matchCount > 0) palette.accent else palette.toolbarSubtext.copy(alpha = 0.4f),
                    bg = palette.chipBg,
                    enabled = matchCount > 0,
                    onClick = onReplaceAll,
                )
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.75.dp)
            .background(palette.divider),
    )
}

@Composable
private fun EditorFlatDialog(
    palette: EditorChromePalette,
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.dialogBg)
                .border(0.75.dp, palette.divider, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.toolbarText,
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                BasicText(
                    text = subtitle,
                    style = TextStyle(
                        fontSize = 12.sp,
                        color = palette.toolbarSubtext,
                    ),
                )
            }
            content()
        }
    }
}

@Composable
private fun FlatDialogButton(
    text: String,
    color: Color,
    bold: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
                color = color,
            ),
        )
    }
}
