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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.engine.ContainerFileManager
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.HtmlViewer
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Redo
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Undo
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private const val LARGE_FILE_FAST_VIEW_CHARS = 48_000
private const val LARGE_FILE_FAST_VIEW_LINES = 800
private const val SEGMENT_EDIT_LINES = 350
private const val SEGMENT_EDIT_MAX_CHARS = 32_000
private const val MAX_EDITABLE_TEXT_CHARS = 1024 * 1024

private data class EditorSegmentSlice(
    val startOffset: Int,
    val endOffset: Int,
    val firstLineIdx: Int,
    val endLineExclusive: Int,
)

/**
 * Splits a large document into safe editor slices bounded by BOTH [SEGMENT_EDIT_LINES] and
 * [SEGMENT_EDIT_MAX_CHARS], so neither tall multi-line files nor single-line 1 MB minified
 * files can trigger Compose Constraints overflow, StaticLayout ANR, or IME Binder limits.
 */
private fun buildEditorSegments(text: String, lineStarts: List<Int>): List<EditorSegmentSlice> {
    if (text.isEmpty() || lineStarts.isEmpty()) {
        return listOf(EditorSegmentSlice(0, text.length, 0, 1))
    }
    val out = ArrayList<EditorSegmentSlice>()
    val totalLines = lineStarts.size
    var lineIdx = 0
    while (lineIdx < totalLines) {
        val segFirstLine = lineIdx
        val segStart = lineStarts[lineIdx].coerceIn(0, text.length)
        var lastIncludedLine = lineIdx
        var segEnd = if (lineIdx + 1 < totalLines) lineStarts[lineIdx + 1] else text.length
        // Handle a single giant line (> SEGMENT_EDIT_MAX_CHARS) by chunking along char boundaries.
        if (segEnd - segStart > SEGMENT_EDIT_MAX_CHARS) {
            var pos = segStart
            var effectiveLineEnd = segEnd
            if (lineIdx + 1 < totalLines && effectiveLineEnd > segStart && text[effectiveLineEnd - 1] == '\n') {
                effectiveLineEnd--
                if (effectiveLineEnd > segStart && text[effectiveLineEnd - 1] == '\r') effectiveLineEnd--
            }
            while (pos < effectiveLineEnd) {
                val nextPos = minOf(pos + SEGMENT_EDIT_MAX_CHARS, effectiveLineEnd)
                out += EditorSegmentSlice(pos, nextPos, segFirstLine, segFirstLine + 1)
                pos = nextPos
            }
            lineIdx++
            continue
        }
        var linesInSeg = 1
        while (lastIncludedLine + 1 < totalLines && linesInSeg < SEGMENT_EDIT_LINES) {
            val candEnd = if (lastIncludedLine + 2 < totalLines) lineStarts[lastIncludedLine + 2] else text.length
            if (candEnd - segStart > SEGMENT_EDIT_MAX_CHARS) break
            lastIncludedLine++
            linesInSeg++
            segEnd = candEnd
        }
        var trimmedEnd = segEnd.coerceIn(segStart, text.length)
        if (lastIncludedLine + 1 < totalLines && trimmedEnd > segStart && text[trimmedEnd - 1] == '\n') {
            trimmedEnd--
            if (trimmedEnd > segStart && text[trimmedEnd - 1] == '\r') trimmedEnd--
        }
        out += EditorSegmentSlice(segStart, trimmedEnd, segFirstLine, lastIncludedLine + 1)
        lineIdx = lastIncludedLine + 1
    }
    return out.ifEmpty { listOf(EditorSegmentSlice(0, text.length, 0, totalLines)) }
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

/**
 * Pure Miuix HyperOS 4 full-screen text viewer & code editor using [GlassTopAppBar],
 * [GlassIconButton], [GlassIconDropdownMenu], [GlassDialog], [GlassTextField], and [MiuixTheme].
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

    val contentBackdrop = rememberGlassBackdrop()
    val pageBackdrop = rememberGlassBackdrop()
    val moreAnchor = rememberGlassPopupAnchor()

    val colorScheme = MiuixTheme.colorScheme
    val editorBg = colorScheme.surface
    val editorText = colorScheme.onSurface
    val gutterBg = colorScheme.surfaceContainer
    val gutterSeparator = colorScheme.dividerLine
    val gutterNumNormal = colorScheme.onSurfaceVariantSummary
    val gutterNumActive = colorScheme.primary
    val currentLineBg = colorScheme.primary.copy(alpha = 0.08f)

    val isMarkdownFile = remember(session.entry.name) {
        CodeSyntaxHighlighter.isMarkdownFile(session.entry.name)
    }
    val isHtmlFile = remember(session.entry.name) {
        ContainerFileManager.isHtmlFile(session.entry.name)
    }

    val sessionKey = "${session.container.id}:${session.entry.guestPath}"

    var isMarkdownPreviewMode by remember(sessionKey) {
        mutableStateOf(isMarkdownFile)
    }

    var fieldValue by remember(sessionKey, session.initialContent) {
        mutableStateOf(TextFieldValue(session.initialContent, TextRange(0)))
    }
    var savedBaseline by remember(sessionKey, session.initialContent) {
        mutableStateOf(session.initialContent)
    }

    val initialLineStarts = remember(session.initialContent) {
        CodeSyntaxHighlighter.computeLineStartOffsets(session.initialContent)
    }
    var isFastLargeViewMode by remember(sessionKey, session.initialContent) {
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
                fieldValue.text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            }
        }
    }

    val undoStack = remember(sessionKey) { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember(sessionKey) { mutableStateListOf<TextFieldValue>() }
    var lastUndoPushMs by remember(sessionKey) { mutableStateOf(0L) }

    var selectedLanguage by remember(sessionKey) { mutableStateOf(CodeLanguage.AUTO) }
    var showLineNumbers by remember { mutableStateOf(true) }
    var wordWrap by remember { mutableStateOf(true) }
    var fontSizeSp by remember { mutableIntStateOf(13) }

    var showFindBar by remember { mutableStateOf(false) }
    var showReplaceRow by remember { mutableStateOf(false) }
    val findState = rememberTextFieldState("")
    val replaceState = rememberTextFieldState("")
    var findQuery by remember { mutableStateOf("") }
    var findIgnoreCase by remember { mutableStateOf(true) }
    var activeMatchIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(findState) {
        snapshotFlow { findState.text.toString() }.collectLatest { next ->
            if (next.isEmpty()) {
                findQuery = ""
            } else {
                delay(100L)
                findQuery = next
            }
        }
    }

    var activeSegmentPage by remember(sessionKey) { mutableIntStateOf(0) }
    var pendingScrollToSliceOffset by remember(sessionKey) { mutableStateOf<Int?>(null) }
    var isEditorFocused by remember(sessionKey) { mutableStateOf(false) }

    var isSaving by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var pendingExitAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showGoToLineDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    val anyOverlayActive = showOverflowMenu || showUnsavedDialog || showGoToLineDialog || showLanguageDialog
    var keepOverlayBackdrop by remember { mutableStateOf(false) }
    LaunchedEffect(anyOverlayActive) {
        if (anyOverlayActive) {
            keepOverlayBackdrop = true
        } else {
            delay(320L)
            keepOverlayBackdrop = false
        }
    }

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
    val isLargeDocument = fieldValue.text.length > LARGE_FILE_FAST_VIEW_CHARS || lineCount > LARGE_FILE_FAST_VIEW_LINES
    val isSegmentedEditMode = !isFastLargeViewMode && !session.truncated && isLargeDocument
    val editorSegments = remember(fieldValue.text, lineStarts, isSegmentedEditMode) {
        if (!isSegmentedEditMode) {
            listOf(EditorSegmentSlice(0, fieldValue.text.length, 0, lineCount))
        } else {
            buildEditorSegments(fieldValue.text, lineStarts)
        }
    }
    val totalSegmentPages = editorSegments.size.coerceAtLeast(1)
    val safeSegmentPage = activeSegmentPage.coerceIn(0, totalSegmentPages - 1)
    val activeSegment = editorSegments[safeSegmentPage]
    val segFirstLineIdx = activeSegment.firstLineIdx
    val segEndLineExclusive = activeSegment.endLineExclusive
    val segStartOffset = activeSegment.startOffset.coerceIn(0, fieldValue.text.length)
    val segEndOffset = activeSegment.endOffset.coerceIn(segStartOffset, fieldValue.text.length)
    val editorSliceText = if (isSegmentedEditMode) {
        fieldValue.text.substring(segStartOffset, segEndOffset)
    } else {
        fieldValue.text
    }
    val editorSliceValue = remember(fieldValue, segStartOffset, segEndOffset, isSegmentedEditMode) {
        if (!isSegmentedEditMode) {
            fieldValue
        } else {
            val relStart = (fieldValue.selection.start - segStartOffset).coerceIn(0, editorSliceText.length)
            val relEnd = (fieldValue.selection.end - segStartOffset).coerceIn(0, editorSliceText.length)
            val relComp = fieldValue.composition?.let { comp ->
                val cStart = comp.start - segStartOffset
                val cEnd = comp.end - segStartOffset
                if (cStart >= 0 && cEnd <= editorSliceText.length && cStart <= cEnd) {
                    TextRange(cStart, cEnd)
                } else {
                    null
                }
            }
            TextFieldValue(editorSliceText, TextRange(relStart, relEnd), relComp)
        }
    }
    val editorSliceLineStarts = remember(editorSliceText, isSegmentedEditMode, lineStarts) {
        if (!isSegmentedEditMode) lineStarts
        else CodeSyntaxHighlighter.computeLineStartOffsets(editorSliceText)
    }
    val (cursorLine, cursorCol) = remember(lineStarts, fieldValue.selection.start) {
        CodeSyntaxHighlighter.offsetToLineCol(lineStarts, fieldValue.selection.start)
    }
    val lineEndingLabel = remember(fieldValue.text) {
        if (fieldValue.text.contains("\r\n")) "CRLF" else "LF"
    }

    val searchMatches by produceState<List<IntRange>>(
        initialValue = emptyList(),
        key1 = fieldValue.text,
        key2 = findQuery,
        key3 = findIgnoreCase to showFindBar,
    ) {
        value = if (!showFindBar || findQuery.isEmpty()) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                CodeSyntaxHighlighter.findMatches(fieldValue.text, findQuery, findIgnoreCase)
            }
        }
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
            val now = System.currentTimeMillis()
            val lenDelta = kotlin.math.abs(nextValue.text.length - fieldValue.text.length)
            val cursorDelta = kotlin.math.abs(nextValue.selection.start - fieldValue.selection.start)
            val insertedNewline = nextValue.text.length > fieldValue.text.length &&
                nextValue.selection.start > 0 &&
                nextValue.selection.start <= nextValue.text.length &&
                nextValue.text[nextValue.selection.start - 1] == '\n'
            val shouldCoalesce = undoStack.isNotEmpty() &&
                lenDelta == 1 &&
                cursorDelta <= 1 &&
                (now - lastUndoPushMs) < 450L &&
                !insertedNewline
            if (shouldCoalesce) {
                lastUndoPushMs = now
            } else {
                undoStack.add(fieldValue)
                lastUndoPushMs = now
                // Cap both entry count and aggregate character budget (~4M chars) to avoid OOM on large files.
                var totalChars = undoStack.sumOf { it.text.length }
                while (undoStack.size > 1 && (undoStack.size > 80 || totalChars > 4_000_000)) {
                    totalChars -= undoStack.removeAt(0).text.length
                }
            }
            redoStack.clear()
        }
        fieldValue = nextValue
    }

    fun performUndo() {
        if (undoStack.isEmpty()) return
        redoStack.add(fieldValue)
        fieldValue = undoStack.removeAt(undoStack.lastIndex)
        lastUndoPushMs = 0L
    }

    fun performRedo() {
        if (redoStack.isEmpty()) return
        undoStack.add(fieldValue)
        fieldValue = redoStack.removeAt(redoStack.lastIndex)
        lastUndoPushMs = 0L
    }

    fun saveDocument(onSaved: (() -> Unit)? = null) {
        if (session.truncated || isSaving) return
        // Capture immutable snapshot BEFORE suspending I/O so edits typed during save are never lost.
        val snapshot = fieldValue.text
        scope.launch {
            isSaving = true
            try {
                onSave(snapshot).onSuccess {
                    savedBaseline = snapshot
                    Toast.makeText(context, "已保存 ${session.entry.name}", Toast.LENGTH_SHORT).show()
                    onSaved?.invoke()
                }.onFailure { err ->
                    Toast.makeText(context, "保存失败：${err.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                isSaving = false
            }
        }
    }

    fun requestNavigateAway(action: () -> Unit) {
        if (dirty) {
            pendingExitAction = action
            showUnsavedDialog = true
        } else {
            action()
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

    LaunchedEffect(safeSegmentPage, pendingScrollToSliceOffset, textLayoutResult) {
        val targetOffset = pendingScrollToSliceOffset ?: return@LaunchedEffect
        val layout = textLayoutResult ?: return@LaunchedEffect
        if (layout.layoutInput.text.length != editorSliceText.length) return@LaunchedEffect
        pendingScrollToSliceOffset = null
        scrollToOffset(targetOffset)
    }

    fun segmentIndexForOffset(fullOffset: Int): Int {
        val idx = editorSegments.indexOfFirst { fullOffset in it.startOffset..it.endOffset }
        return if (idx >= 0) idx else editorSegments.lastIndex.coerceAtLeast(0)
    }

    fun jumpToLine(oneBasedLine: Int) {
        val lineIdx = (oneBasedLine - 1).coerceIn(0, lineStarts.lastIndex)
        val offset = lineStarts[lineIdx].coerceIn(0, fieldValue.text.length)
        fieldValue = fieldValue.copy(selection = TextRange(offset))
        if (isFastLargeViewMode) {
            scope.launch {
                fastViewListState.animateScrollToItem(lineIdx)
            }
        } else if (isSegmentedEditMode) {
            val targetPage = segmentIndexForOffset(offset)
            val targetSeg = editorSegments[targetPage]
            val relOff = (offset - targetSeg.startOffset).coerceAtLeast(0)
            if (targetPage != safeSegmentPage) {
                activeSegmentPage = targetPage
                pendingScrollToSliceOffset = relOff
            } else {
                scrollToOffset(relOff)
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
        } else if (isSegmentedEditMode) {
            val targetPage = segmentIndexForOffset(start)
            val targetSeg = editorSegments[targetPage]
            val relOff = (start - targetSeg.startOffset).coerceAtLeast(0)
            if (targetPage != safeSegmentPage) {
                activeSegmentPage = targetPage
                pendingScrollToSliceOffset = relOff
            } else {
                scrollToOffset(relOff)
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
        requestNavigateAway(onClose)
    }

    BackHandler(enabled = true) {
        when {
            showOverflowMenu -> showOverflowMenu = false
            showFindBar -> showFindBar = false
            else -> requestClose()
        }
    }

    val editorSliceMatches = remember(searchMatches, activeMatchIndex, segStartOffset, segEndOffset, isSegmentedEditMode) {
        if (!isSegmentedEditMode) {
            searchMatches to activeMatchIndex
        } else {
            val relList = mutableListOf<IntRange>()
            var relActive = -1
            searchMatches.forEachIndexed { idx, r ->
                if (r.first >= segStartOffset && r.last < segEndOffset) {
                    if (idx == activeMatchIndex) relActive = relList.size
                    relList += (r.first - segStartOffset)..(r.last - segStartOffset)
                }
            }
            relList to relActive
        }
    }

    val allowSyntaxHighlight = !isFastLargeViewMode && editorSliceText.length <= LARGE_FILE_FAST_VIEW_CHARS
    val highlightedText = remember(
        editorSliceText,
        effectiveLanguage,
        isDark,
        editorSliceMatches,
        allowSyntaxHighlight,
    ) {
        if (!allowSyntaxHighlight) {
            null
        } else {
            CodeSyntaxHighlighter.buildHighlightedAnnotatedString(
                text = editorSliceText,
                language = effectiveLanguage,
                isDark = isDark,
                searchMatches = editorSliceMatches.first,
                activeMatchIndex = editorSliceMatches.second,
            )
        }
    }

    // Single stable VisualTransformation instance reading the latest highlighted AnnotatedString
    // so BasicTextField never invalidates internal state or jumps scroll on keystrokes.
    val latestHighlightedText by rememberUpdatedState(highlightedText)
    val syntaxVisualTransformation = remember {
        VisualTransformation { original ->
            val h = latestHighlightedText
            val styled = if (h != null && original.text == h.text) h else original
            TransformedText(styled, OffsetMapping.Identity)
        }
    }

    val subtitleText = when {
        isMarkdownFile && isMarkdownPreviewMode -> "Markdown · ${formatBytes(session.totalBytes)}"
        session.truncated -> "${effectiveLanguage.displayName} · 预览前 1 MB"
        isSegmentedEditMode -> "${effectiveLanguage.displayName} · 第 ${safeSegmentPage + 1}/$totalSegmentPages 段"
        else -> "${effectiveLanguage.displayName} · $lineCount 行"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .then(if (pageBackdrop != null && (anyOverlayActive || keepOverlayBackdrop)) Modifier.layerBackdrop(pageBackdrop) else Modifier),
            topBar = {
                GlassTopAppBar(
                    title = if (dirty) "${session.entry.name} *" else session.entry.name,
                    subtitle = subtitleText,
                    expandable = false,
                    backdrop = contentBackdrop,
                    progressiveBlur = contentBackdrop != null,
                    navigationIcon = {
                        GlassIconButton(onClick = ::requestClose) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                                contentDescription = "返回",
                                modifier = Modifier.size(28.dp),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    },
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isMarkdownFile) {
                                GlassIconButton(
                                    onClick = {
                                        isMarkdownPreviewMode = !isMarkdownPreviewMode
                                        if (isMarkdownPreviewMode) showFindBar = false
                                    },
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(
                                            if (isMarkdownPreviewMode) MiuixIcons.Symbol.Edit else MiuixIcons.Symbol.Document,
                                        ),
                                        contentDescription = if (isMarkdownPreviewMode) "编辑源码" else "Markdown 预览",
                                        modifier = Modifier.size(24.dp),
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            } else if (isHtmlFile && onOpenHtmlPreview != null) {
                                GlassIconButton(onClick = { requestNavigateAway(onOpenHtmlPreview) }) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.HtmlViewer),
                                        contentDescription = "HTML 预览",
                                        modifier = Modifier.size(24.dp),
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            }

                            if (!isMarkdownPreviewMode && !isFastLargeViewMode && !session.truncated) {
                                if (undoStack.isNotEmpty()) {
                                    GlassIconButton(onClick = ::performUndo) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Undo),
                                            contentDescription = "撤销",
                                            modifier = Modifier.size(24.dp),
                                            tint = MiuixTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                if (redoStack.isNotEmpty()) {
                                    GlassIconButton(onClick = ::performRedo) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Redo),
                                            contentDescription = "重做",
                                            modifier = Modifier.size(24.dp),
                                            tint = MiuixTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                if (dirty && !isSaving) {
                                    GlassIconButton(onClick = { saveDocument() }) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Save),
                                            contentDescription = "保存",
                                            modifier = Modifier.size(24.dp),
                                            tint = MiuixTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }

                            if (!isMarkdownPreviewMode) {
                                GlassIconButton(onClick = { showFindBar = !showFindBar }) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                                        contentDescription = "查找",
                                        modifier = Modifier.size(24.dp),
                                        tint = if (showFindBar) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurface
                                        },
                                    )
                                }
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
                                        .size(24.dp)
                                        .glassPopupAnchorContent(moreAnchor),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (contentBackdrop != null) Modifier.layerBackdrop(contentBackdrop) else Modifier)
                    .padding(top = innerPadding.calculateTopPadding())
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .windowInsetsPadding(WindowInsets.ime),
            ) {
                if (!isMarkdownPreviewMode && (session.truncated || isFastLargeViewMode || isSegmentedEditMode)) {
                    val canSwitchToEdit = !session.truncated && fieldValue.text.length <= MAX_EDITABLE_TEXT_CHARS
                    val stripEdgeColor = MiuixTheme.colorScheme.dividerLine
                    Surface(
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawLine(
                                    color = stripEdgeColor,
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, size.height),
                                    strokeWidth = 0.5.dp.toPx(),
                                )
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isSegmentedEditMode) {
                                IconButton(
                                    onClick = {
                                        if (safeSegmentPage > 0) {
                                            val nextPage = safeSegmentPage - 1
                                            activeSegmentPage = nextPage
                                            val nextStart = editorSegments[nextPage].startOffset
                                            fieldValue = fieldValue.copy(selection = TextRange(nextStart))
                                            scope.launch { vScrollState.scrollTo(0) }
                                        }
                                    },
                                    enabled = safeSegmentPage > 0,
                                    minWidth = 28.dp,
                                    minHeight = 28.dp,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                                        contentDescription = "上一段",
                                        tint = if (safeSegmentPage > 0) {
                                            MiuixTheme.colorScheme.onSurface
                                        } else {
                                            MiuixTheme.colorScheme.disabledOnSurface
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = "分段编辑 ${safeSegmentPage + 1}/$totalSegmentPages · 行 ${segFirstLineIdx + 1}–$segEndLineExclusive",
                                    style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        if (safeSegmentPage < totalSegmentPages - 1) {
                                            val nextPage = safeSegmentPage + 1
                                            activeSegmentPage = nextPage
                                            val nextStart = editorSegments[nextPage].startOffset
                                            fieldValue = fieldValue.copy(selection = TextRange(nextStart))
                                            scope.launch { vScrollState.scrollTo(0) }
                                        }
                                    },
                                    enabled = safeSegmentPage < totalSegmentPages - 1,
                                    minWidth = 28.dp,
                                    minHeight = 28.dp,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                                        contentDescription = "下一段",
                                        tint = if (safeSegmentPage < totalSegmentPages - 1) {
                                            MiuixTheme.colorScheme.onSurface
                                        } else {
                                            MiuixTheme.colorScheme.disabledOnSurface
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                TextButton(
                                    text = "只读",
                                    minWidth = 44.dp,
                                    minHeight = 28.dp,
                                    cornerRadius = 8.dp,
                                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    textStyle = MiuixTheme.textStyles.footnote1,
                                    onClick = { isFastLargeViewMode = true },
                                )
                            } else {
                                Text(
                                    text = if (session.truncated) {
                                        "大文件只读预览（前 1 MB / 共 ${formatBytes(session.totalBytes)}）"
                                    } else {
                                        "高速虚拟化视图 · ${formatBytes(session.totalBytes)} · $lineCount 行"
                                    },
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (canSwitchToEdit && isFastLargeViewMode) {
                                    TextButton(
                                        text = "编辑",
                                        minWidth = 48.dp,
                                        minHeight = 28.dp,
                                        cornerRadius = 8.dp,
                                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        textStyle = MiuixTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                                        onClick = {
                                            val curTopLineIdx = fastViewListState.firstVisibleItemIndex.coerceIn(0, lineStarts.lastIndex)
                                            val curOffset = lineStarts[curTopLineIdx]
                                            val computedSegs = buildEditorSegments(fieldValue.text, lineStarts)
                                            val page = computedSegs.indexOfFirst { curOffset in it.startOffset..it.endOffset }
                                                .coerceAtLeast(0)
                                            activeSegmentPage = page
                                            fieldValue = fieldValue.copy(selection = TextRange(curOffset))
                                            isFastLargeViewMode = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Compact HyperOS 4 Find & Replace Strip
                AnimatedVisibility(
                    visible = showFindBar && !isMarkdownPreviewMode,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    val canReplace = !session.truncated && !isFastLargeViewMode
                    val matchCountText = when {
                        findQuery.isEmpty() -> ""
                        searchMatches.isEmpty() -> "0/0"
                        else -> "${activeMatchIndex + 1}/${searchMatches.size}"
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (canReplace) {
                                    IconButton(
                                        onClick = { showReplaceRow = !showReplaceRow },
                                        minWidth = 28.dp,
                                        minHeight = 28.dp,
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(
                                                if (showReplaceRow) MiuixIcons.Symbol.ExpandLess else MiuixIcons.Symbol.ExpandMore1,
                                            ),
                                            contentDescription = if (showReplaceRow) "收起替换" else "展开替换",
                                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                CompactEditorSearchInput(
                                    state = findState,
                                    placeholder = "查找",
                                    trailingBadge = matchCountText,
                                    trailingBadgeActive = searchMatches.isNotEmpty(),
                                    imeAction = ImeAction.Search,
                                    onImeAction = {
                                        if (searchMatches.isNotEmpty()) {
                                            jumpToMatch(activeMatchIndex + 1)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    text = "Aa",
                                    onClick = { findIgnoreCase = !findIgnoreCase },
                                    minWidth = 30.dp,
                                    minHeight = 28.dp,
                                    cornerRadius = 8.dp,
                                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    colors = if (!findIgnoreCase) {
                                        ButtonDefaults.textButtonColorsPrimary()
                                    } else {
                                        ButtonDefaults.textButtonColors()
                                    },
                                    textStyle = MiuixTheme.textStyles.footnote1.copy(
                                        fontWeight = if (!findIgnoreCase) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                )
                                IconButton(
                                    onClick = { jumpToMatch(activeMatchIndex - 1) },
                                    enabled = searchMatches.isNotEmpty(),
                                    minWidth = 28.dp,
                                    minHeight = 28.dp,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                                        contentDescription = "上一处",
                                        tint = if (searchMatches.isNotEmpty()) {
                                            MiuixTheme.colorScheme.onSurface
                                        } else {
                                            MiuixTheme.colorScheme.disabledOnSurface
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { jumpToMatch(activeMatchIndex + 1) },
                                    enabled = searchMatches.isNotEmpty(),
                                    minWidth = 28.dp,
                                    minHeight = 28.dp,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                                        contentDescription = "下一处",
                                        tint = if (searchMatches.isNotEmpty()) {
                                            MiuixTheme.colorScheme.onSurface
                                        } else {
                                            MiuixTheme.colorScheme.disabledOnSurface
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { showFindBar = false },
                                    minWidth = 28.dp,
                                    minHeight = 28.dp,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                        contentDescription = "关闭查找",
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            if (canReplace && showReplaceRow) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    CompactEditorSearchInput(
                                        state = replaceState,
                                        placeholder = "替换为...",
                                        imeAction = ImeAction.Done,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        text = "替换",
                                        enabled = searchMatches.isNotEmpty(),
                                        minWidth = 42.dp,
                                        minHeight = 32.dp,
                                        cornerRadius = 8.dp,
                                        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                        textStyle = MiuixTheme.textStyles.footnote1,
                                        onClick = {
                                            if (activeMatchIndex in searchMatches.indices) {
                                                val range = searchMatches[activeMatchIndex]
                                                val text = fieldValue.text
                                                val repl = replaceState.text.toString()
                                                val updated = buildString(text.length) {
                                                    append(text, 0, range.first)
                                                    append(repl)
                                                    append(text, range.last + 1, text.length)
                                                }
                                                applyTextMutation(
                                                    TextFieldValue(updated, TextRange(range.first + repl.length)),
                                                )
                                            }
                                        },
                                    )
                                    TextButton(
                                        text = "全部",
                                        enabled = searchMatches.isNotEmpty(),
                                        minWidth = 42.dp,
                                        minHeight = 32.dp,
                                        cornerRadius = 8.dp,
                                        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                        textStyle = MiuixTheme.textStyles.footnote1,
                                        onClick = {
                                            val (updated, count) = CodeSyntaxHighlighter.replaceAllMatches(
                                                text = fieldValue.text,
                                                query = findQuery,
                                                replacement = replaceState.text.toString(),
                                                ignoreCase = findIgnoreCase,
                                            )
                                            if (count > 0) {
                                                applyTextMutation(TextFieldValue(updated, TextRange(0)))
                                                Toast.makeText(context, "已替换 $count 处", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "未找到可替换内容", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Main Content Viewport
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
                            .background(editorBg),
                    ) {
                        LazyColumn(
                            state = fastViewListState,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(fastViewLines) { idx, lineText ->
                                val oneBased = idx + 1
                                val isHighlighted = oneBased == activeMatchLine || oneBased == cursorLine
                                val renderedLine = remember(
                                    lineText,
                                    effectiveLanguage,
                                    isDark,
                                    findQuery,
                                    findIgnoreCase,
                                    showFindBar,
                                    oneBased == activeMatchLine,
                                ) {
                                    if (lineText.isEmpty()) {
                                        androidx.compose.ui.text.AnnotatedString(" ")
                                    } else {
                                        val lineMatches = if (showFindBar && findQuery.isNotEmpty()) {
                                            CodeSyntaxHighlighter.findMatches(lineText, findQuery, findIgnoreCase)
                                        } else {
                                            emptyList()
                                        }
                                        CodeSyntaxHighlighter.buildHighlightedAnnotatedString(
                                            text = lineText,
                                            language = effectiveLanguage,
                                            isDark = isDark,
                                            searchMatches = lineMatches,
                                            activeMatchIndex = if (oneBased == activeMatchLine && lineMatches.isNotEmpty()) 0 else -1,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .background(if (isHighlighted) currentLineBg else Color.Transparent),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    if (showLineNumbers) {
                                        Box(
                                            modifier = Modifier
                                                .width(gutterWidthDp)
                                                .fillMaxHeight()
                                                .background(gutterBg)
                                                .padding(end = 6.dp, top = 1.dp, bottom = 1.dp),
                                            contentAlignment = Alignment.TopEnd,
                                        ) {
                                            Text(
                                                text = oneBased.toString(),
                                                style = TextStyle(
                                                    fontSize = (fontSizeSp - 2).coerceAtLeast(9).sp,
                                                    lineHeight = lineHeightSp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = if (isHighlighted) gutterNumActive else gutterNumNormal,
                                                ),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .fillMaxHeight()
                                                .background(gutterSeparator),
                                        )
                                    }
                                    Text(
                                        text = renderedLine,
                                        softWrap = wordWrap,
                                        maxLines = if (wordWrap) Int.MAX_VALUE else 1,
                                        overflow = if (wordWrap) TextOverflow.Clip else TextOverflow.Ellipsis,
                                        style = TextStyle(
                                            fontSize = fontSizeSp.sp,
                                            lineHeight = lineHeightSp,
                                            fontFamily = FontFamily.Monospace,
                                            color = editorText,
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

                    val dockEdgeColor = MiuixTheme.colorScheme.dividerLine
                    Surface(
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        onClick = { showGoToLineDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawLine(
                                    color = dockEdgeColor,
                                    start = Offset(0f, 0f),
                                    end = Offset(size.width, 0f),
                                    strokeWidth = 0.5.dp.toPx(),
                                )
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 34.dp)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "高速查看 · 共 $lineCount 行 · 跳行",
                                style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$lineEndingLabel · ${formatBytes(session.totalBytes)}",
                                style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                                color = MiuixTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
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
                    // Gutter sits OUTSIDE verticalScroll as a viewport-height sibling drawn via
                    // -vScrollState.value so it can NEVER hit Compose's 262,142px Constraints limit
                    // or trigger scroll jumps from content height re-measurement.
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(editorBg)
                            .onSizeChanged { editorViewportHeightPx = it.height },
                    ) {
                        if (showLineNumbers) {
                            Spacer(
                                modifier = Modifier
                                    .width(gutterWidthDp)
                                    .fillMaxHeight()
                                    .clipToBounds()
                                    .background(gutterBg)
                                    .drawBehind {
                                        val layout = textLayoutResult
                                        val scrollTop = vScrollState.value.toFloat()
                                        val visibleBottom = scrollTop + size.height.coerceAtLeast(1200f)
                                        val rightPadPx = 5.dp.toPx()
                                        val fallbackStepPx = lineHeightSp.toPx()
                                        val fallbackBaselineOffset = gutterPaint.fontMetrics.let { -it.ascent }

                                        val startLineIdx = if (layout != null && editorSliceLineStarts.size > 1) {
                                            val topVisualLine = layout.getLineForVerticalPosition((scrollTop - topPadPx - 100f).coerceAtLeast(0f))
                                            val topOffset = runCatching { layout.getLineStart(topVisualLine) }.getOrDefault(0)
                                            val bs = editorSliceLineStarts.binarySearch(topOffset)
                                            val idx = if (bs >= 0) bs else (-bs - 2)
                                            idx.coerceIn(0, editorSliceLineStarts.lastIndex)
                                        } else {
                                            ((scrollTop - topPadPx - 100f) / fallbackStepPx.coerceAtLeast(1f))
                                                .toInt()
                                                .coerceIn(0, editorSliceLineStarts.lastIndex)
                                        }

                                        for (lineIdx in startLineIdx until editorSliceLineStarts.size) {
                                            val lineTop: Float
                                            val lineBottom: Float
                                            val baselineY: Float

                                            val vLine = if (layout != null && editorSliceLineStarts[lineIdx] <= layout.layoutInput.text.length) {
                                                runCatching { layout.getLineForOffset(editorSliceLineStarts[lineIdx]) }.getOrNull()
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

                                            val realLineNumber = segFirstLineIdx + lineIdx + 1
                                            val isCurrent = realLineNumber == cursorLine
                                            if (isCurrent) {
                                                drawRect(
                                                    color = currentLineBg,
                                                    topLeft = Offset(0f, lineTop - scrollTop),
                                                    size = Size(size.width, (lineBottom - lineTop).coerceAtLeast(1f)),
                                                )
                                            }
                                            gutterPaint.color = if (isCurrent) {
                                                gutterNumActive.toArgb()
                                            } else {
                                                gutterNumNormal.toArgb()
                                            }
                                            gutterPaint.isFakeBoldText = isCurrent
                                            drawContext.canvas.nativeCanvas.drawText(
                                                realLineNumber.toString(),
                                                size.width - rightPadPx,
                                                baselineY - scrollTop,
                                                gutterPaint,
                                            )
                                        }
                                    },
                            )

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(gutterSeparator),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(vScrollState)
                                .then(
                                    if (!wordWrap) Modifier.horizontalScroll(hScrollState)
                                    else Modifier,
                                )
                                .drawBehind {
                                    val layout = textLayoutResult ?: return@drawBehind
                                    val sel = editorSliceValue.selection.start.coerceIn(0, layout.layoutInput.text.length)
                                    val vLine = runCatching { layout.getLineForOffset(sel) }.getOrNull() ?: return@drawBehind
                                    val top = topPadPx + layout.getLineTop(vLine)
                                    val bottom = topPadPx + layout.getLineBottom(vLine)
                                    drawRect(
                                        color = currentLineBg,
                                        topLeft = Offset(0f, top),
                                        size = Size(size.width, (bottom - top).coerceAtLeast(1f)),
                                    )
                                }
                                .pointerInput(segStartOffset, isEditorFocused) {
                                    // Pre-position selection at the exact tapped character on pointer-UP in
                                    // PointerEventPass.Initial (BEFORE BasicTextField's Main pass requests focus &
                                    // calls bringIntoView(cursorRect)) — prevents first-tap jump to top while never
                                    // disturbing scroll drags!
                                    awaitEachGesture {
                                        val down = awaitFirstDown(
                                            requireUnconsumed = false,
                                            pass = PointerEventPass.Initial,
                                        )
                                        val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                                        if (up != null && !isEditorFocused) {
                                            val dx = up.position.x - down.position.x
                                            val dy = up.position.y - down.position.y
                                            val slop = viewConfiguration.touchSlop
                                            if (dx * dx + dy * dy <= slop * slop) {
                                                val layout = textLayoutResult
                                                if (layout != null) {
                                                    val localX = (up.position.x - 8.dp.toPx()).coerceAtLeast(0f)
                                                    val localY = (up.position.y - topPadPx).coerceAtLeast(0f)
                                                    val relOffset = runCatching {
                                                        layout.getOffsetForPosition(Offset(localX, localY))
                                                    }.getOrNull()
                                                    if (relOffset != null) {
                                                        val fullOff = (segStartOffset + relOffset).coerceIn(0, fieldValue.text.length)
                                                        if (fieldValue.selection.start != fullOff || fieldValue.selection.end != fullOff) {
                                                            fieldValue = fieldValue.copy(selection = TextRange(fullOff))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                .padding(start = 8.dp, end = 10.dp, top = topPadDp, bottom = 28.dp),
                        ) {
                            if (editorSliceValue.text.isEmpty()) {
                                Text(
                                    text = if (session.truncated) "(空文件)" else "在此输入文本或代码...",
                                    style = TextStyle(
                                        fontSize = fontSizeSp.sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = lineHeightSp,
                                        color = gutterNumNormal,
                                    ),
                                )
                            }
                            BasicTextField(
                                value = editorSliceValue,
                                onValueChange = { nextSlice ->
                                    if (session.truncated) {
                                        fieldValue = fieldValue.copy(selection = nextSlice.selection)
                                    } else if (!isSegmentedEditMode) {
                                        applyTextMutation(nextSlice, pushUndo = nextSlice.text != fieldValue.text)
                                    } else {
                                        val changed = nextSlice.text != editorSliceText
                                        val fullText = if (!changed) {
                                            fieldValue.text
                                        } else {
                                            buildString(
                                                fieldValue.text.length - (segEndOffset - segStartOffset) + nextSlice.text.length,
                                            ) {
                                                append(fieldValue.text, 0, segStartOffset)
                                                append(nextSlice.text)
                                                append(fieldValue.text, segEndOffset, fieldValue.text.length)
                                            }
                                        }
                                        val fullSelStart = (segStartOffset + nextSlice.selection.start).coerceIn(0, fullText.length)
                                        val fullSelEnd = (segStartOffset + nextSlice.selection.end).coerceIn(0, fullText.length)
                                        val fullComp = nextSlice.composition?.let { c ->
                                            val cs = (segStartOffset + c.start).coerceIn(0, fullText.length)
                                            val ce = (segStartOffset + c.end).coerceIn(cs, fullText.length)
                                            TextRange(cs, ce)
                                        }
                                        applyTextMutation(
                                            TextFieldValue(fullText, TextRange(fullSelStart, fullSelEnd), fullComp),
                                            pushUndo = changed,
                                        )
                                    }
                                },
                                readOnly = session.truncated,
                                textStyle = TextStyle(
                                    fontSize = fontSizeSp.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = lineHeightSp,
                                    color = editorText,
                                ),
                                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                visualTransformation = syntaxVisualTransformation,
                                onTextLayout = { textLayoutResult = it },
                                modifier = Modifier
                                    .onFocusChanged { isEditorFocused = it.isFocused }
                                    .then(
                                        if (wordWrap) Modifier.fillMaxWidth()
                                        else Modifier.widthIn(min = 340.dp),
                                    )
                                    .heightIn(min = 420.dp),
                            )
                        }
                    }

                    val dockEdgeColor = MiuixTheme.colorScheme.dividerLine
                    if (!session.truncated) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .drawBehind {
                                    drawLine(
                                        color = dockEdgeColor,
                                        start = Offset(0f, 0f),
                                        end = Offset(size.width, 0f),
                                        strokeWidth = 0.5.dp.toPx(),
                                    )
                                }
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            QUICK_CODE_SYMBOLS.forEach { (label, insertText) ->
                                TextButton(
                                    text = label,
                                    onClick = { insertAtCursor(insertText) },
                                    minWidth = 36.dp,
                                    minHeight = 30.dp,
                                    cornerRadius = 8.dp,
                                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    textStyle = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                                )
                            }
                        }
                    }

                    Surface(
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        onClick = { showGoToLineDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (session.truncated) {
                                    Modifier.drawBehind {
                                        drawLine(
                                            color = dockEdgeColor,
                                            start = Offset(0f, 0f),
                                            end = Offset(size.width, 0f),
                                            strokeWidth = 0.5.dp.toPx(),
                                        )
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 34.dp)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Ln $cursorLine, Col $cursorCol · 共 $lineCount 行",
                                style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$lineEndingLabel · ${effectiveLanguage.displayName}",
                                style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                                color = MiuixTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        // HyperOS 4 Glass Overflow Menu
        val overflowEntries = buildList {
            val editItems = buildList {
                if (isMarkdownFile && isMarkdownPreviewMode && !session.truncated) {
                    add(DropdownItem(text = "编辑源码", onClick = { isMarkdownPreviewMode = false }))
                }
                if (!isMarkdownPreviewMode) {
                    if (!session.truncated && dirty) {
                        add(DropdownItem(text = "保存修改", onClick = { saveDocument() }))
                    }
                    val canReplaceNow = !session.truncated && !isFastLargeViewMode
                    add(
                        DropdownItem(
                            text = if (canReplaceNow) "查找与替换" else "查找",
                            onClick = {
                                showFindBar = true
                                showReplaceRow = canReplaceNow
                            },
                        ),
                    )
                    add(DropdownItem(text = "跳转到行 (共 $lineCount 行)", onClick = { showGoToLineDialog = true }))
                    add(
                        DropdownItem(
                            text = "显示行号",
                            selected = showLineNumbers,
                            onClick = { showLineNumbers = !showLineNumbers },
                        ),
                    )
                    add(
                        DropdownItem(
                            text = "自动换行",
                            selected = wordWrap,
                            onClick = { wordWrap = !wordWrap },
                        ),
                    )
                    add(
                        DropdownItem(
                            text = "语法高亮",
                            summary = effectiveLanguage.displayName,
                            onClick = { showLanguageDialog = true },
                        ),
                    )
                }
            }
            if (editItems.isNotEmpty()) add(DropdownEntry(items = editItems))

            add(
                DropdownEntry(
                    items = listOf(
                        DropdownItem(
                            text = "放大字号 (${fontSizeSp}sp → ${(fontSizeSp + 1).coerceAtMost(22)}sp)",
                            onClick = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(22) },
                        ),
                        DropdownItem(
                            text = "缩小字号 (${fontSizeSp}sp → ${(fontSizeSp - 1).coerceAtLeast(10)}sp)",
                            onClick = { fontSizeSp = (fontSizeSp - 1).coerceAtLeast(10) },
                        ),
                    ),
                ),
            )
            add(
                DropdownEntry(
                    items = listOf(
                        DropdownItem(text = "填入路径到终端", onClick = { requestNavigateAway(onInsertPath) }),
                        DropdownItem(text = "复制全部文本", onClick = { onCopyAll(fieldValue.text) }),
                        DropdownItem(text = "分享文件", onClick = onShare),
                        DropdownItem(text = "用其他应用打开", onClick = onOpenExternal),
                    ),
                ),
            )
        }

        GlassIconDropdownMenu(
            show = showOverflowMenu,
            onDismissRequest = { showOverflowMenu = false },
            anchor = moreAnchor,
            anchorContent = {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            },
            entries = overflowEntries,
            backdrop = pageBackdrop,
            collapseOnSelection = true,
        )

        // Go To Line GlassDialog
        val lineInputState = rememberTextFieldState("1")
        LaunchedEffect(showGoToLineDialog) {
            if (showGoToLineDialog) {
                lineInputState.edit { replace(0, length, cursorLine.toString()) }
            }
        }
        GlassDialog(
            show = showGoToLineDialog,
            backdrop = pageBackdrop,
            title = "跳转到行",
            summary = "输入 1 ~ $lineCount 之间的行号",
            onDismissRequest = { showGoToLineDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassTextField(
                    state = lineInputState,
                    label = "行号",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    inputTransformation = InputTransformation {
                        if (!asCharSequence().all { it.isDigit() }) revertAllChanges()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = { showGoToLineDialog = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            lineInputState.text.toString().toIntOrNull()?.let { jumpToLine(it) }
                            showGoToLineDialog = false
                        },
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("跳转", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }

        // Syntax Language Picker GlassDialog
        GlassDialog(
            show = showLanguageDialog,
            backdrop = pageBackdrop,
            title = "选择语法高亮",
            summary = "当前：${effectiveLanguage.displayName}",
            onDismissRequest = { showLanguageDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        CodeLanguage.entries.forEach { lang ->
                            RadioButtonPreference(
                                title = lang.displayName,
                                selected = lang == selectedLanguage,
                                onClick = {
                                    selectedLanguage = lang
                                    showLanguageDialog = false
                                },
                            )
                        }
                    }
                }
                GlassDialogButton(
                    onClick = { showLanguageDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("关闭", style = MiuixTheme.textStyles.button)
                }
            }
        }

        // Unsaved Changes Confirmation GlassDialog
        GlassDialog(
            show = showUnsavedDialog,
            backdrop = pageBackdrop,
            title = "保存修改？",
            summary = "文件「${session.entry.name}」有尚未保存的更改。",
            onDismissRequest = {
                showUnsavedDialog = false
                pendingExitAction = null
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassDialogButton(
                    onClick = {
                        val action = pendingExitAction ?: onClose
                        showUnsavedDialog = false
                        pendingExitAction = null
                        saveDocument(onSaved = action)
                    },
                    role = GlassDialogButtonRole.Primary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("保存并继续", style = MiuixTheme.textStyles.button)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = {
                            val action = pendingExitAction ?: onClose
                            showUnsavedDialog = false
                            pendingExitAction = null
                            action()
                        },
                        role = GlassDialogButtonRole.Destructive,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("不保存", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            showUnsavedDialog = false
                            pendingExitAction = null
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactEditorSearchInput(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailingBadge: String = "",
    trailingBadgeActive: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = MiuixTheme.colorScheme.surfaceContainerHigh
    val focusColor = MiuixTheme.colorScheme.primary
    val textColor = MiuixTheme.colorScheme.onSurface
    val hintColor = MiuixTheme.colorScheme.onSurfaceVariantSummary

    BasicTextField(
        state = state,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MiuixTheme.textStyles.body2.copy(color = textColor),
        cursorBrush = SolidColor(focusColor),
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        onKeyboardAction = onImeAction?.let { action -> KeyboardActionHandler { action() } },
        modifier = modifier
            .height(34.dp)
            .onFocusChanged { focused = it.isFocused },
        decorator = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .squircleSurface(bgColor, 10.dp)
                    .then(
                        if (focused) {
                            Modifier.squircleBorder(1.5.dp, focusColor, 10.dp)
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MiuixTheme.textStyles.body2,
                            color = hintColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                if (trailingBadge.isNotEmpty()) {
                    Text(
                        text = trailingBadge,
                        style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                        color = if (trailingBadgeActive) focusColor else hintColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        },
    )
}
