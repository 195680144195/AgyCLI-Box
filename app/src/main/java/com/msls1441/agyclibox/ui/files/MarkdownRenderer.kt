package com.msls1441.agyclibox.ui.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    /**
     * Converts common inline HTML snippets in GitHub READMEs (`<p align="center">`,
     * `<a href="..."><img alt="简体中文" .../></a>`, `&nbsp;`, `<br/>`, `<b>`, `<code>`)
     * into clean Markdown links/formatting so readers never see raw HTML soup.
     */
    fun normalizeInlineHtml(input: String): String {
        if (!input.contains('<') && !input.contains('&')) return input
        var out = input
        // <a href="url"><img ... alt="Label" ... /></a> -> [Label](url)
        out = HTML_LINKED_IMG_REGEX.replace(out) { m ->
            val href = m.groupValues[1].trim()
            val imgAttrs = m.groupValues[2]
            val alt = HTML_ALT_ATTR_REGEX.find(imgAttrs)?.groupValues?.get(1)?.trim()
                ?.ifBlank { null }
                ?: href.substringAfterLast('/').ifBlank { "链接" }
            "[$alt]($href)"
        }
        // <a href="url">Text</a> -> [Text](url)
        out = HTML_ANCHOR_REGEX.replace(out) { m ->
            val href = m.groupValues[1].trim()
            val inner = HTML_ANY_TAG_REGEX.replace(m.groupValues[2], "").trim().ifBlank { href }
            "[$inner]($href)"
        }
        // Standalone <img ... alt="Label" ... /> -> [Label]
        out = HTML_IMG_REGEX.replace(out) { m ->
            val alt = HTML_ALT_ATTR_REGEX.find(m.groupValues[1])?.groupValues?.get(1)?.trim()
            if (!alt.isNullOrBlank()) "`$alt`" else ""
        }
        // Basic inline emphasis & line breaks
        out = HTML_STRONG_REGEX.replace(out) { "**${it.groupValues[1].trim()}**" }
        out = HTML_EM_REGEX.replace(out) { "*${it.groupValues[1].trim()}*" }
        out = HTML_CODE_REGEX.replace(out) { "`${it.groupValues[1]}`" }
        out = HTML_BR_REGEX.replace(out, "\n")
        // Strip remaining container tags (<p ...>, </div>, <center>, <picture>, <source>, etc.)
        out = HTML_CONTAINER_TAG_REGEX.replace(out, "")
        // Decode common HTML entities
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
        Regex("""<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>\s*<img\b([^>]*)/?>\s*</a>""", RegexOption.IGNORE_CASE)
    private val HTML_ANCHOR_REGEX =
        Regex("""<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HTML_IMG_REGEX =
        Regex("""<img\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
    private val HTML_ALT_ATTR_REGEX =
        Regex("""\balt\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val HTML_STRONG_REGEX =
        Regex("""<(?:b|strong)\b[^>]*>(.*?)</(?:b|strong)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HTML_EM_REGEX =
        Regex("""<(?:i|em)\b[^>]*>(.*?)</(?:i|em)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HTML_CODE_REGEX =
        Regex("""<code\b[^>]*>(.*?)</code>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HTML_BR_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val HTML_CONTAINER_TAG_REGEX =
        Regex("""</?(?:p|div|center|span|picture|source|details|summary|kbd|sub|sup|mark|small|table|tr|td|th|thead|tbody)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val HTML_ANY_TAG_REGEX = Regex("""<[^>]+>""")
    private val MULTI_SPACE_REGEX = Regex("""[ \t]{2,}""")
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
 * Clean, standard Markdown document viewer (no Miuix chrome), matching classic editor themes.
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
        initialValue = if (markdown.length <= 24_000) MarkdownParser.parseBlocks(markdown) else null,
        key1 = markdown,
    ) {
        if (markdown.length > 24_000) {
            value = withContext(Dispatchers.Default) {
                MarkdownParser.parseBlocks(markdown)
            }
        }
    }

    val pageBg = if (isDark) Color(0xFF181C22) else Color(0xFFFFFFFF)
    val textColor = if (isDark) Color(0xFFE2E7F0) else Color(0xFF1F2328)
    val mutedColor = if (isDark) Color(0xFF8B94A6) else Color(0xFF656D76)
    val accentColor = if (isDark) Color(0xFF58A6FF) else Color(0xFF0969DA)
    val dividerColor = if (isDark) Color(0xFF2E3542) else Color(0xFFD8DEE4)
    val quoteBg = if (isDark) Color(0xFF1E242E) else Color(0xFFF6F8FA)
    val codeBg = if (isDark) Color(0xFF13171D) else Color(0xFFF6F8FA)
    val codeHeaderBg = if (isDark) Color(0xFF202631) else Color(0xFFEBEEF3)
    val inlineCodeBg = if (isDark) Color(0xFF2B3240) else Color(0xFFEFF1F3)
    val inlineCodeFg = if (isDark) Color(0xFFE5C07B) else Color(0xFFCF222E)
    val checkGreen = if (isDark) Color(0xFF3FB950) else Color(0xFF1A7F37)

    val baseBodyStyle = TextStyle(
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.58f).sp,
        color = textColor,
    )

    val parsedBlocks = blocks
    if (parsedBlocks == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(pageBg)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "正在解析 Markdown 文档...",
                style = TextStyle(fontSize = 14.sp, color = mutedColor),
            )
        }
        return
    }

    if (parsedBlocks.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(pageBg)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "(空 Markdown 文档)",
                style = TextStyle(fontSize = 14.sp, color = mutedColor),
            )
        }
        return
    }

    SelectionContainer(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg),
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
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            BasicText(
                                text = buildMarkdownInlineText(block.text, accentColor, inlineCodeBg, inlineCodeFg),
                                style = TextStyle(
                                    fontSize = sizeSp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = (sizeSp.value * 1.3f).sp,
                                    color = textColor,
                                ),
                            )
                            if (block.level <= 2) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(dividerColor),
                                )
                            }
                        }
                    }

                    is MarkdownBlock.Paragraph -> {
                        BasicText(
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
                            BasicText(
                                text = "•",
                                style = TextStyle(
                                    fontSize = fontSizeSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                ),
                            )
                            BasicText(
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
                            BasicText(
                                text = "${block.number}.",
                                style = TextStyle(
                                    fontSize = fontSizeSp.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor,
                                ),
                            )
                            BasicText(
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
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (block.checked) checkGreen else Color.Transparent)
                                    .border(
                                        width = 1.25.dp,
                                        color = if (block.checked) checkGreen else mutedColor,
                                        shape = RoundedCornerShape(3.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (block.checked) {
                                    BasicText(
                                        text = "✓",
                                        style = TextStyle(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        ),
                                    )
                                }
                            }
                            BasicText(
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
                        val barColor = when (alertMeta?.kind) {
                            "TIP" -> checkGreen
                            "IMPORTANT" -> if (isDark) Color(0xFFA371F7) else Color(0xFF8250DF)
                            "WARNING" -> if (isDark) Color(0xFFD29922) else Color(0xFF9A6700)
                            "CAUTION" -> if (isDark) Color(0xFFF85149) else Color(0xFFCF222E)
                            else -> accentColor
                        }
                        val cardBg = if (alertMeta != null) barColor.copy(alpha = if (isDark) 0.12f else 0.08f) else quoteBg
                        val displayBody = MarkdownParser.normalizeInlineHtml(alertMeta?.body ?: block.text)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(cardBg)
                                .border(
                                    width = if (alertMeta != null) 0.75.dp else 0.dp,
                                    color = if (alertMeta != null) barColor.copy(alpha = 0.35f) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(barColor),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (alertMeta != null) {
                                    BasicText(
                                        text = alertMeta.label,
                                        style = TextStyle(
                                            fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                            fontWeight = FontWeight.Bold,
                                            color = barColor,
                                        ),
                                    )
                                }
                                BasicText(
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .border(0.75.dp, dividerColor, RoundedCornerShape(8.dp))
                                .background(codeBg),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(codeHeaderBg)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicText(
                                    text = block.language.ifBlank { "code" },
                                    style = TextStyle(
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = mutedColor,
                                    ),
                                )
                                BasicText(
                                    text = "复制",
                                    style = TextStyle(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = accentColor,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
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
                                    .padding(10.dp),
                            ) {
                                BasicText(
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .border(0.75.dp, dividerColor, RoundedCornerShape(6.dp))
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(codeHeaderBg)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                block.headers.forEach { cell ->
                                    BasicText(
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
                            block.rows.forEachIndexed { rIdx, row ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.75.dp)
                                        .background(dividerColor),
                                )
                                Row(
                                    modifier = Modifier
                                        .background(if (rIdx % 2 == 1) quoteBg else pageBg)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    val cols = maxOf(block.headers.size, row.size)
                                    for (c in 0 until cols) {
                                        BasicText(
                                            text = buildMarkdownInlineText(
                                                row.getOrElse(c) { "" },
                                                accentColor,
                                                inlineCodeBg,
                                                inlineCodeFg,
                                            ),
                                            style = TextStyle(
                                                fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                                lineHeight = (fontSizeSp * 1.35f).sp,
                                                color = textColor,
                                            ),
                                            modifier = Modifier.width(120.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is MarkdownBlock.HorizontalRule -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .height(1.dp)
                                .background(dividerColor),
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

private data class GithubAlertMeta(
    val kind: String,
    val label: String,
    val body: String,
)

private val GITHUB_ALERT_REGEX = Regex("""^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\s*(.*)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

private fun parseGithubAlertMeta(rawQuoteText: String): GithubAlertMeta? {
    val trimmed = rawQuoteText.trimStart()
    val match = GITHUB_ALERT_REGEX.matchEntire(trimmed) ?: return null
    val kind = match.groupValues[1].uppercase()
    val label = when (kind) {
        "TIP" -> "提示 · TIP"
        "IMPORTANT" -> "重要 · IMPORTANT"
        "WARNING" -> "警告 · WARNING"
        "CAUTION" -> "注意 · CAUTION"
        else -> "说明 · NOTE"
    }
    return GithubAlertMeta(
        kind = kind,
        label = label,
        body = match.groupValues[2].trimStart('\n', ' '),
    )
}
