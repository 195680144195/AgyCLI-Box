package com.msls1441.agyclibox.ui.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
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

            if (trimmed.startsWith("#")) {
                val level = trimmed.takeWhile { it == '#' }.length
                if (level in 1..6 && (trimmed.length == level || trimmed[level] == ' ')) {
                    val text = trimmed.substring(level).trim().trimEnd('#').trim()
                    blocks += MarkdownBlock.Heading(level = level, text = text)
                    i++
                    continue
                }
            }

            if (isHorizontalRule(trimmed)) {
                blocks += MarkdownBlock.HorizontalRule
                i++
                continue
            }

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

            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < n && lines[i].trim().startsWith(">")) {
                    quoteLines += lines[i].trim().removePrefix(">").trimStart()
                    i++
                }
                blocks += MarkdownBlock.BlockQuote(quoteLines.joinToString("\n"))
                continue
            }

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

            if (trimmed.length >= 2 && (trimmed[0] == '-' || trimmed[0] == '*' || trimmed[0] == '+') && trimmed[1] == ' ') {
                blocks += MarkdownBlock.BulletItem(
                    text = trimmed.substring(2).trim(),
                    indent = indentLevel,
                )
                i++
                continue
            }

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

            val paraLines = mutableListOf<String>()
            while (i < n) {
                val cur = lines[i]
                val curTrim = cur.trim()
                if (curTrim.isEmpty() || startsNewBlock(curTrim, lines, i)) break
                paraLines += curTrim
                i++
            }
            if (paraLines.isNotEmpty()) {
                val cleaned = normalizeInlineHtml(paraLines.joinToString(" ")).trim()
                if (cleaned.isNotEmpty()) {
                    blocks += MarkdownBlock.Paragraph(cleaned)
                }
            } else {
                i++
            }
        }
        return blocks
    }

    fun normalizeInlineHtml(input: String): String {
        if (!input.contains('<') && !input.contains('&')) return input
        var out = input
        out = HTML_LINKED_IMG_REGEX.replace(out) { m ->
            val href = m.groupValues[1].trim()
            val imgAttrs = m.groupValues[2]
            val alt = HTML_ALT_ATTR_REGEX.find(imgAttrs)?.groupValues?.get(1)?.trim()
                ?.ifBlank { null }
                ?: href.substringAfterLast('/').ifBlank { "链接" }
            "[$alt]($href)"
        }
        out = HTML_ANCHOR_REGEX.replace(out) { m ->
            val href = m.groupValues[1].trim()
            val inner = HTML_ANY_TAG_REGEX.replace(m.groupValues[2], "").trim().ifBlank { href }
            "[$inner]($href)"
        }
        out = HTML_IMG_REGEX.replace(out) { m ->
            val alt = HTML_ALT_ATTR_REGEX.find(m.groupValues[1])?.groupValues?.get(1)?.trim()
            if (!alt.isNullOrBlank()) "`$alt`" else ""
        }
        out = HTML_STRONG_REGEX.replace(out) { "**${it.groupValues[1].trim()}**" }
        out = HTML_EM_REGEX.replace(out) { "*${it.groupValues[1].trim()}*" }
        out = HTML_CODE_REGEX.replace(out) { "`${it.groupValues[1]}`" }
        out = HTML_BR_REGEX.replace(out, "\n")
        out = HTML_CONTAINER_TAG_REGEX.replace(out, "")
        out = out
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        return MULTI_SPACE_REGEX.replace(out, " ")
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
    private val HTML_LINKED_IMG_REGEX =
        Regex("""<a\b[^>\n]{0,256}\bhref\s*=\s*["']([^"'\n]{1,512})["'][^>\n]{0,256}>\s*<img\b([^>\n]{0,512})/?>\s*</a>""", RegexOption.IGNORE_CASE)
    private val HTML_ANCHOR_REGEX =
        Regex("""<a\b[^>\n]{0,256}\bhref\s*=\s*["']([^"'\n]{1,512})["'][^>\n]{0,256}>([^<]{0,512}|(?:(?!</a\s*>).){0,512})</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HTML_IMG_REGEX =
        Regex("""<img\b([^>\n]{0,512})/?>""", RegexOption.IGNORE_CASE)
    private val HTML_ALT_ATTR_REGEX =
        Regex("""\balt\s*=\s*["']([^"'\n]{0,256})["']""", RegexOption.IGNORE_CASE)
    private val HTML_STRONG_REGEX =
        Regex("""<(?:b|strong)\b[^>\n]{0,64}>([^<]{0,512})</(?:b|strong)>""", RegexOption.IGNORE_CASE)
    private val HTML_EM_REGEX =
        Regex("""<(?:i|em)\b[^>\n]{0,64}>([^<]{0,512})</(?:i|em)>""", RegexOption.IGNORE_CASE)
    private val HTML_CODE_REGEX =
        Regex("""<code\b[^>\n]{0,64}>([^<]{0,512})</code>""", RegexOption.IGNORE_CASE)
    private val HTML_BR_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val HTML_CONTAINER_TAG_REGEX =
        Regex("""</?(?:p|div|center|span|picture|source|details|summary|kbd|sub|sup|mark|small|table|tr|td|th|thead|tbody)\b[^>\n]{0,256}>""", RegexOption.IGNORE_CASE)
    private val HTML_ANY_TAG_REGEX = Regex("""<[^>\n]{1,256}>""")
    private val MULTI_SPACE_REGEX = Regex("""[ \t]{2,}""")
}

/**
 * Renders parsed inline Markdown (`code`, **bold**, *italic*, ~~strike~~, [label](url))
 * in strict O(N) time even on adversarial inputs with many unclosed delimiters.
 */
fun buildMarkdownInlineText(
    source: String,
    linkColor: Color,
    codeBgColor: Color,
    codeTextColor: Color,
): AnnotatedString = buildAnnotatedString {
    val n = source.length
    var i = 0
    var noMoreBacktick = false
    var noMoreDoubleStar = false
    var noMoreDoubleUnder = false
    var noMoreStrike = false
    var noMoreStar = false
    var noMoreBracket = false
    while (i < n) {
        when {
            source[i] == '`' -> {
                if (!noMoreBacktick) {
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
                        continue
                    } else if (end < 0) {
                        noMoreBacktick = true
                    }
                }
                append(source[i++])
            }
            source.startsWith("**", i) -> {
                if (!noMoreDoubleStar) {
                    val end = source.indexOf("**", i + 2)
                    if (end > i + 2) {
                        val startOut = length
                        append(source.substring(i + 2, end))
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), startOut, length)
                        i = end + 2
                        continue
                    } else if (end < 0) {
                        noMoreDoubleStar = true
                    }
                }
                append(source[i++])
            }
            source.startsWith("__", i) -> {
                if (!noMoreDoubleUnder) {
                    val end = source.indexOf("__", i + 2)
                    if (end > i + 2) {
                        val startOut = length
                        append(source.substring(i + 2, end))
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), startOut, length)
                        i = end + 2
                        continue
                    } else if (end < 0) {
                        noMoreDoubleUnder = true
                    }
                }
                append(source[i++])
            }
            source.startsWith("~~", i) -> {
                if (!noMoreStrike) {
                    val end = source.indexOf("~~", i + 2)
                    if (end > i + 2) {
                        val startOut = length
                        append(source.substring(i + 2, end))
                        addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), startOut, length)
                        i = end + 2
                        continue
                    } else if (end < 0) {
                        noMoreStrike = true
                    }
                }
                append(source[i++])
            }
            source[i] == '*' -> {
                if (!noMoreStar) {
                    val end = source.indexOf('*', i + 1)
                    if (end > i + 1) {
                        val startOut = length
                        append(source.substring(i + 1, end))
                        addStyle(SpanStyle(fontStyle = FontStyle.Italic), startOut, length)
                        i = end + 1
                        continue
                    } else if (end < 0) {
                        noMoreStar = true
                    }
                }
                append(source[i++])
            }
            source[i] == '[' -> {
                if (!noMoreBracket) {
                    val closeBracket = source.indexOf(']', i + 1)
                    if (closeBracket < 0) {
                        noMoreBracket = true
                    } else if (closeBracket > i + 1 && closeBracket + 1 < n && source[closeBracket + 1] == '(') {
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
                            continue
                        }
                    }
                }
                append(source[i++])
            }
            else -> append(source[i++])
        }
    }
}

/**
 * Pure Miuix Markdown document viewer using [MiuixTheme] colors, [Card], [Checkbox], [HorizontalDivider],
 * and [Text].
 */
@Composable
fun MarkdownReaderView(
    markdown: String,
    fontSizeSp: Int,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val blocks by produceState<List<MarkdownBlock>?>(
        initialValue = null,
        key1 = markdown,
    ) {
        value = withContext(Dispatchers.Default) {
            MarkdownParser.parseBlocks(markdown)
        }
    }

    val textColor = MiuixTheme.colorScheme.onSurface
    val mutedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val accentColor = MiuixTheme.colorScheme.primary
    val inlineCodeBg = MiuixTheme.colorScheme.surfaceContainerHigh
    val inlineCodeFg = MiuixTheme.colorScheme.primary

    val baseBodyStyle = TextStyle(
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.58f).sp,
        color = textColor,
    )

    val parsedBlocks = blocks
    if (parsedBlocks == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            InfiniteProgressIndicator(color = accentColor)
        }
        return
    }

    if (parsedBlocks.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = "空 Markdown 文档",
                    summary = "切换至编辑模式即可开始输入内容",
                )
            }
        }
        return
    }

    SelectionContainer(
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(parsedBlocks) { _, block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val sizeSp = when (block.level) {
                            1 -> (fontSizeSp + 8).sp
                            2 -> (fontSizeSp + 5).sp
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
                            Text(
                                text = buildMarkdownInlineText(block.text, accentColor, inlineCodeBg, inlineCodeFg),
                                style = TextStyle(
                                    fontSize = sizeSp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = (sizeSp.value * 1.3f).sp,
                                    color = textColor,
                                ),
                            )
                            if (block.level <= 2) {
                                HorizontalDivider()
                            }
                        }
                    }

                    is MarkdownBlock.Paragraph -> {
                        Text(
                            text = buildMarkdownInlineText(block.text, accentColor, inlineCodeBg, inlineCodeFg),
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
                                style = TextStyle(
                                    fontSize = fontSizeSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                ),
                            )
                            Text(
                                text = buildMarkdownInlineText(block.text, accentColor, inlineCodeBg, inlineCodeFg),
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
                                style = TextStyle(
                                    fontSize = fontSizeSp.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor,
                                ),
                            )
                            Text(
                                text = buildMarkdownInlineText(block.text, accentColor, inlineCodeBg, inlineCodeFg),
                                style = baseBodyStyle,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.TaskItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 14).dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                state = ToggleableState(block.checked),
                                onClick = null,
                                enabled = false,
                            )
                            Text(
                                text = buildMarkdownInlineText(block.text, accentColor, inlineCodeBg, inlineCodeFg),
                                style = baseBodyStyle.copy(
                                    color = if (block.checked) mutedColor else textColor,
                                    textDecoration = if (block.checked) TextDecoration.LineThrough else null,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.BlockQuote -> {
                        val alertMeta = remember(block.text) { parseGithubAlertMeta(block.text) }
                        val displayBody = MarkdownParser.normalizeInlineHtml(alertMeta?.body ?: block.text)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (alertMeta != null) {
                                    Text(
                                        text = alertMeta.label,
                                        style = MiuixTheme.textStyles.headline2,
                                        color = if (alertMeta.kind == "CAUTION") {
                                            MiuixTheme.colorScheme.error
                                        } else {
                                            accentColor
                                        },
                                    )
                                }
                                Text(
                                    text = buildMarkdownInlineText(displayBody, accentColor, inlineCodeBg, inlineCodeFg),
                                    style = baseBodyStyle.copy(
                                        color = if (alertMeta != null) textColor else mutedColor,
                                    ),
                                )
                            }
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
                        Card(modifier = Modifier.fillMaxWidth()) {
                            BasicComponent(
                                title = block.language.ifBlank { "code" },
                                endActions = {
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Code Block", block.code))
                                            Toast.makeText(context, "已复制代码块", Toast.LENGTH_SHORT).show()
                                        },
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Copy),
                                            contentDescription = "复制代码块",
                                            tint = accentColor,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = highlighted,
                                    style = TextStyle(
                                        fontSize = (fontSizeSp - 1).coerceAtLeast(10).sp,
                                        lineHeight = ((fontSizeSp - 1).coerceAtLeast(10) * 1.45f).sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = textColor,
                                    ),
                                )
                            }
                        }
                    }

                    is MarkdownBlock.Table -> {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    block.headers.forEach { cell ->
                                        Text(
                                            text = cell,
                                            style = TextStyle(
                                                fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = textColor,
                                            ),
                                            modifier = Modifier.width(120.dp),
                                        )
                                    }
                                }
                                block.rows.forEach { row ->
                                    HorizontalDivider()
                                    Row(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        block.headers.indices.forEach { cIdx ->
                                            val cellText = row.getOrNull(cIdx).orEmpty()
                                            Text(
                                                text = buildMarkdownInlineText(
                                                    MarkdownParser.normalizeInlineHtml(cellText),
                                                    accentColor,
                                                    inlineCodeBg,
                                                    inlineCodeFg,
                                                ),
                                                style = TextStyle(
                                                    fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                                    color = textColor,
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
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

private data class GithubAlertMeta(
    val kind: String,
    val label: String,
    val body: String,
)

private fun parseGithubAlertMeta(text: String): GithubAlertMeta? {
    val lines = text.split('\n')
    val first = lines.firstOrNull()?.trim() ?: return null
    val m = GITHUB_ALERT_REGEX.matchEntire(first) ?: return null
    val kind = m.groupValues[1].uppercase()
    val label = when (kind) {
        "NOTE" -> "Note"
        "TIP" -> "Tip"
        "IMPORTANT" -> "Important"
        "WARNING" -> "Warning"
        "CAUTION" -> "Caution"
        else -> kind
    }
    val body = lines.drop(1).joinToString("\n").trim()
    return GithubAlertMeta(kind = kind, label = label, body = body)
}

private val GITHUB_ALERT_REGEX = Regex("""^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]$""", RegexOption.IGNORE_CASE)
