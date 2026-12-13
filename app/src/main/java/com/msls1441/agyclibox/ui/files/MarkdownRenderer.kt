package com.msls1441.agyclibox.ui.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class BlockQuote(val text: String) : MarkdownBlock()
    data class BulletItem(val text: String, val indent: Int = 0) : MarkdownBlock()
    data class OrderedItem(val number: String, val text: String, val indent: Int = 0) : MarkdownBlock()
    data class TaskItem(val checked: Boolean, val text: String, val indent: Int = 0) : MarkdownBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()
    data object HorizontalRule : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
}

/**
 * Pure Kotlin block-level Markdown parser supporting headings, fenced code blocks,
 * task lists, ordered/unordered lists, blockquotes, horizontal rules, tables, and paragraphs.
 */
object MarkdownParser {

    fun parseBlocks(markdown: String): List<MarkdownBlock> {
        if (markdown.isBlank()) return emptyList()
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0
        val n = lines.size

        while (i < n) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code block (``` or ~~~)
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val fenceChar = trimmed[0]
                val fenceLen = trimmed.takeWhile { it == fenceChar }.length
                val lang = trimmed.substring(fenceLen).trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < n) {
                    val cur = lines[i].trim()
                    if (cur.length >= fenceLen && cur.all { it == fenceChar }) {
                        i++
                        break
                    }
                    codeLines += lines[i]
                    i++
                }
                blocks += MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n"))
                continue
            }

            // ATX Heading (# .. ######)
            if (trimmed.startsWith("#")) {
                val level = trimmed.takeWhile { it == '#' }.length
                if (level in 1..6 && (trimmed.length == level || trimmed[level] == ' ')) {
                    val text = trimmed.substring(level).trim().trimEnd('#').trim()
                    blocks += MarkdownBlock.Heading(level = level, text = text)
                    i++
                    continue
                }
            }

            // Horizontal rule (---, ***, ___)
            if (isHorizontalRule(trimmed)) {
                blocks += MarkdownBlock.HorizontalRule
                i++
                continue
            }

            // Pipe table (header + separator row)
            if (trimmed.contains('|') && i + 1 < n && isTableSeparatorRow(lines[i + 1].trim())) {
                val headers = splitTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < n && lines[i].trim().contains('|') && lines[i].trim().isNotEmpty()) {
                    rows += splitTableRow(lines[i].trim())
                    i++
                }
                blocks += MarkdownBlock.Table(headers = headers, rows = rows)
                continue
            }

            // Blockquote (> ...)
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < n && lines[i].trim().startsWith(">")) {
                    quoteLines += lines[i].trim().removePrefix(">").trimStart()
                    i++
                }
                blocks += MarkdownBlock.BlockQuote(quoteLines.joinToString("\n"))
                continue
            }

            // Task list item (- [ ] / - [x] / * [X])
            val leadingSpaces = line.takeWhile { it == ' ' || it == '\t' }.length
            val indentLevel = (leadingSpaces / 2).coerceIn(0, 4)
            val taskMatch = TASK_REGEX.matchEntire(trimmed)
            if (taskMatch != null) {
                val checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
                blocks += MarkdownBlock.TaskItem(
                    checked = checked,
                    text = taskMatch.groupValues[2],
                    indent = indentLevel,
                )
                i++
                continue
            }

            // Unordered list item (- / * / +)
            if (trimmed.length >= 2 && (trimmed[0] == '-' || trimmed[0] == '*' || trimmed[0] == '+') && trimmed[1] == ' ') {
                blocks += MarkdownBlock.BulletItem(
                    text = trimmed.substring(2).trim(),
                    indent = indentLevel,
                )
                i++
                continue
            }

            // Ordered list item (1. / 2) )
            val orderedMatch = ORDERED_REGEX.matchEntire(trimmed)
            if (orderedMatch != null) {
                blocks += MarkdownBlock.OrderedItem(
                    number = orderedMatch.groupValues[1],
                    text = orderedMatch.groupValues[2],
                    indent = indentLevel,
                )
                i++
                continue
            }

            // Paragraph (collect contiguous plain lines)
            val paraLines = mutableListOf<String>()
            while (i < n) {
                val cur = lines[i]
                val curTrim = cur.trim()
                if (curTrim.isEmpty() || startsNewBlock(curTrim, lines, i)) break
                paraLines += curTrim
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks += MarkdownBlock.Paragraph(paraLines.joinToString(" "))
            } else {
                i++
            }
        }
        return blocks
    }

    private fun startsNewBlock(trimmed: String, lines: List<String>, index: Int): Boolean {
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) return true
        if (trimmed.startsWith(">")) return true
        if (isHorizontalRule(trimmed)) return true
        if (trimmed.startsWith("#")) {
            val level = trimmed.takeWhile { it == '#' }.length
            if (level in 1..6 && (trimmed.length == level || trimmed[level] == ' ')) return true
        }
        if (TASK_REGEX.matches(trimmed)) return true
        if (trimmed.length >= 2 && (trimmed[0] == '-' || trimmed[0] == '*' || trimmed[0] == '+') && trimmed[1] == ' ') {
            return true
        }
        if (ORDERED_REGEX.matches(trimmed)) return true
        if (trimmed.contains('|') && index + 1 < lines.size && isTableSeparatorRow(lines[index + 1].trim())) {
            return true
        }
        return false
    }

    private fun isHorizontalRule(trimmed: String): Boolean {
        if (trimmed.length < 3) return false
        val stripped = trimmed.replace(" ", "")
        return stripped.length >= 3 && (stripped.all { it == '-' } || stripped.all { it == '*' } || stripped.all { it == '_' })
    }

    private fun isTableSeparatorRow(trimmed: String): Boolean {
        if (!trimmed.contains('-') || !trimmed.contains('|')) return false
        val cells = splitTableRow(trimmed)
        return cells.isNotEmpty() && cells.all { cell ->
            val clean = cell.trim().removePrefix(":").removeSuffix(":")
            clean.length >= 2 && clean.all { it == '-' }
        }
    }

    private fun splitTableRow(row: String): List<String> =
        row.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

    private val TASK_REGEX = Regex("""^[-*+]\s+\[([ xX])]\s+(.*)$""")
    private val ORDERED_REGEX = Regex("""^(\d+)[.)]\s+(.*)$""")
}

/**
 * Renders parsed inline Markdown (`code`, **bold**, *italic*, ~~strike~~, [label](url)).
 */
fun buildMarkdownInlineText(
    source: String,
    linkColor: Color,
    codeBgColor: Color,
    codeTextColor: Color,
): AnnotatedString = buildAnnotatedString {
    val n = source.length
    var i = 0
    while (i < n) {
        when {
            source[i] == '`' -> {
                val end = source.indexOf('`', i + 1)
                if (end > i + 1) {
                    val startOut = length
                    append(source.substring(i + 1, end))
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBgColor,
                            color = codeTextColor,
                        ),
                        startOut,
                        length,
                    )
                    i = end + 1
                } else {
                    append(source[i++])
                }
            }
            source.startsWith("**", i) || source.startsWith("__", i) -> {
                val delim = source.substring(i, i + 2)
                val end = source.indexOf(delim, i + 2)
                if (end > i + 2) {
                    val startOut = length
                    append(source.substring(i + 2, end))
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), startOut, length)
                    i = end + 2
                } else {
                    append(source[i++])
                }
            }
            source.startsWith("~~", i) -> {
                val end = source.indexOf("~~", i + 2)
                if (end > i + 2) {
                    val startOut = length
                    append(source.substring(i + 2, end))
                    addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), startOut, length)
                    i = end + 2
                } else {
                    append(source[i++])
                }
            }
            source[i] == '*' -> {
                val end = source.indexOf('*', i + 1)
                if (end > i + 1) {
                    val startOut = length
                    append(source.substring(i + 1, end))
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startOut, length)
                    i = end + 1
                } else {
                    append(source[i++])
                }
            }
            source[i] == '[' -> {
                val closeBracket = source.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < n && source[closeBracket + 1] == '(') {
                    val closeParen = source.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = source.substring(i + 1, closeBracket)
                        val url = source.substring(closeBracket + 2, closeParen).trim()
                        val startOut = length
                        append(label)
                        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                            addLink(
                                LinkAnnotation.Url(
                                    url = url,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = linkColor,
                                            textDecoration = TextDecoration.Underline,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    ),
                                ),
                                startOut,
                                length,
                            )
                        } else {
                            addStyle(
                                SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                                startOut,
                                length,
                            )
                        }
                        i = closeParen + 1
                    } else {
                        append(source[i++])
                    }
                } else {
                    append(source[i++])
                }
            }
            else -> append(source[i++])
        }
    }
}

/**
 * Native Compose Markdown reader styled seamlessly with Miuix dark/light surfaces.
 */
@Composable
fun MarkdownReaderView(
    markdown: String,
    fontSizeSp: Int,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val blocks = remember(markdown) { MarkdownParser.parseBlocks(markdown) }
    val primary = MiuixTheme.colorScheme.primary
    val onSurface = MiuixTheme.colorScheme.onSurface
    val muted = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val codeBg = if (isDark) Color(0xFF1F242D) else Color(0xFFF0F3F8)
    val inlineCodeBg = if (isDark) Color(0xFF2B3240) else Color(0xFFE7ECF4)
    val inlineCodeFg = if (isDark) Color(0xFFE5C07B) else Color(0xFFAD1457)
    val baseBodyStyle = TextStyle(
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.55f).sp,
        color = onSurface,
    )

    if (blocks.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "(空 Markdown 文档)",
                fontSize = 14.sp,
                color = muted,
            )
        }
        return
    }

    SelectionContainer(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(blocks) { _, block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val sizeSp = when (block.level) {
                            1 -> (fontSizeSp + 9).sp
                            2 -> (fontSizeSp + 6).sp
                            3 -> (fontSizeSp + 3).sp
                            4 -> (fontSizeSp + 1).sp
                            else -> fontSizeSp.sp
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = if (block.level <= 2) 6.dp else 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BasicText(
                                text = buildMarkdownInlineText(block.text, primary, inlineCodeBg, inlineCodeFg),
                                style = TextStyle(
                                    fontSize = sizeSp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = (sizeSp.value * 1.32f).sp,
                                    color = onSurface,
                                ),
                            )
                            if (block.level <= 2) {
                                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                            }
                        }
                    }

                    is MarkdownBlock.Paragraph -> {
                        BasicText(
                            text = buildMarkdownInlineText(block.text, primary, inlineCodeBg, inlineCodeFg),
                            style = baseBodyStyle,
                        )
                    }

                    is MarkdownBlock.BulletItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 14).dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "•",
                                fontSize = fontSizeSp.sp,
                                fontWeight = FontWeight.Bold,
                                color = primary,
                            )
                            BasicText(
                                text = buildMarkdownInlineText(block.text, primary, inlineCodeBg, inlineCodeFg),
                                style = baseBodyStyle,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.OrderedItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 14).dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "${block.number}.",
                                fontSize = fontSizeSp.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primary,
                            )
                            BasicText(
                                text = buildMarkdownInlineText(block.text, primary, inlineCodeBg, inlineCodeFg),
                                style = baseBodyStyle,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.TaskItem -> {
                        val running = AgySemanticColors.runningColor()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 14).dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (block.checked) running else Color.Transparent)
                                    .border(
                                        width = 1.25.dp,
                                        color = if (block.checked) running else muted,
                                        shape = RoundedCornerShape(4.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (block.checked) {
                                    Text(
                                        text = "✓",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                    )
                                }
                            }
                            BasicText(
                                text = buildMarkdownInlineText(block.text, primary, inlineCodeBg, inlineCodeFg),
                                style = baseBodyStyle.copy(
                                    color = if (block.checked) muted else onSurface,
                                    textDecoration = if (block.checked) TextDecoration.LineThrough else null,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.BlockQuote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(primary),
                            )
                            BasicText(
                                text = buildMarkdownInlineText(block.text, primary, inlineCodeBg, inlineCodeFg),
                                style = baseBodyStyle.copy(color = muted),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.CodeBlock -> {
                        val lang = remember(block.language) {
                            if (block.language.isBlank()) CodeLanguage.PLAIN
                            else CodeSyntaxHighlighter.detectLanguage("snippet.${block.language}")
                        }
                        val highlighted = remember(block.code, lang, isDark) {
                            CodeSyntaxHighlighter.buildHighlightedAnnotatedString(
                                text = block.code,
                                language = lang,
                                isDark = isDark,
                            )
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = codeBg,
                            border = BorderStroke(
                                0.5.dp,
                                MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                            ),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = block.language.ifBlank { "code" },
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium,
                                        color = muted,
                                    )
                                    Text(
                                        text = "复制代码",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("Code Block", block.code))
                                                Toast.makeText(context, "已复制代码块", Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(12.dp),
                                ) {
                                    BasicText(
                                        text = highlighted,
                                        style = TextStyle(
                                            fontSize = (fontSizeSp - 1).coerceAtLeast(10).sp,
                                            lineHeight = ((fontSizeSp - 1).coerceAtLeast(10) * 1.45f).sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = onSurface,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    is MarkdownBlock.Table -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MiuixTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.28f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .background(primary.copy(alpha = 0.12f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    block.headers.forEach { cell ->
                                        Text(
                                            text = cell,
                                            fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = onSurface,
                                            modifier = Modifier.width(120.dp),
                                        )
                                    }
                                }
                                block.rows.forEachIndexed { rIdx, row ->
                                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                                    Row(
                                        modifier = Modifier
                                            .background(
                                                if (rIdx % 2 == 1) MiuixTheme.colorScheme.surface.copy(alpha = 0.45f)
                                                else Color.Transparent,
                                            )
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        val cols = maxOf(block.headers.size, row.size)
                                        for (c in 0 until cols) {
                                            BasicText(
                                                text = buildMarkdownInlineText(
                                                    row.getOrElse(c) { "" },
                                                    primary,
                                                    inlineCodeBg,
                                                    inlineCodeFg,
                                                ),
                                                style = TextStyle(
                                                    fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                                    lineHeight = (fontSizeSp * 1.35f).sp,
                                                    color = onSurface,
                                                ),
                                                modifier = Modifier.width(120.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is MarkdownBlock.HorizontalRule -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            color = MiuixTheme.colorScheme.dividerLine,
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
