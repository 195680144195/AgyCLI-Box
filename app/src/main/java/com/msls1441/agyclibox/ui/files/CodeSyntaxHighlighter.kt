package com.msls1441.agyclibox.ui.files

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import java.util.Locale

enum class CodeLanguage(val displayName: String) {
    AUTO("自动识别"),
    PLAIN("纯文本"),
    JSON("JSON"),
    YAML("YAML"),
    SHELL("Shell / Bash"),
    PYTHON("Python"),
    KOTLIN("Kotlin"),
    JAVA("Java"),
    JAVASCRIPT("JS / TS"),
    C_CPP("C / C++"),
    GO("Go"),
    RUST("Rust"),
    HTML_XML("HTML / XML"),
    CSS("CSS"),
    SQL("SQL"),
    MARKDOWN("Markdown"),
    INI_CONF("INI / Conf"),
    DOCKERFILE("Dockerfile"),
}

enum class SyntaxTokenType {
    KEYWORD,
    TYPE,
    STRING,
    NUMBER,
    COMMENT,
    PROPERTY,
    FUNCTION,
    ANNOTATION,
    HEADING,
    VARIABLE,
}

data class SyntaxToken(
    val start: Int,
    val end: Int,
    val type: SyntaxTokenType,
)

/**
 * Lightweight linear-time O(N) syntax lexer and search-match highlighter designed for mobile
 * code viewing/editing without regex catastrophic backtracking.
 */
object CodeSyntaxHighlighter {

    fun isMarkdownFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext == "md" || ext == "markdown" || ext == "mdown" || ext == "mkd"
    }

    fun detectLanguage(fileName: String): CodeLanguage {
        val lower = fileName.lowercase(Locale.ROOT)
        if (lower == "dockerfile" || lower.startsWith("dockerfile.")) return CodeLanguage.DOCKERFILE
        if (lower == "makefile") return CodeLanguage.SHELL
        if (lower in setOf(".bashrc", ".bash_profile", ".profile", ".zshrc", ".bash_logout")) {
            return CodeLanguage.SHELL
        }
        if (lower in setOf(".gitconfig", ".editorconfig", ".env", ".npmrc", "hosts", "fstab")) {
            return CodeLanguage.INI_CONF
        }
        val ext = lower.substringAfterLast('.', "")
        return when (ext) {
            "json", "jsonc" -> CodeLanguage.JSON
            "yml", "yaml" -> CodeLanguage.YAML
            "sh", "bash", "zsh", "fish" -> CodeLanguage.SHELL
            "py", "pyi" -> CodeLanguage.PYTHON
            "kt", "kts", "gradle" -> CodeLanguage.KOTLIN
            "java" -> CodeLanguage.JAVA
            "js", "jsx", "ts", "tsx", "mjs", "cjs" -> CodeLanguage.JAVASCRIPT
            "c", "h", "cpp", "hpp", "cc", "cxx" -> CodeLanguage.C_CPP
            "go" -> CodeLanguage.GO
            "rs" -> CodeLanguage.RUST
            "html", "htm", "xml", "svg", "xhtml" -> CodeLanguage.HTML_XML
            "css", "scss", "less" -> CodeLanguage.CSS
            "sql" -> CodeLanguage.SQL
            "md", "markdown", "mdown", "mkd" -> CodeLanguage.MARKDOWN
            "ini", "conf", "cfg", "toml", "properties", "env", "list", "sources", "service" ->
                CodeLanguage.INI_CONF
            else -> CodeLanguage.PLAIN
        }
    }

    fun resolveLanguage(fileName: String, selected: CodeLanguage): CodeLanguage =
        if (selected == CodeLanguage.AUTO) detectLanguage(fileName) else selected

    fun computeLineStartOffsets(text: String): IntArray {
        var count = 1
        for (i in text.indices) {
            if (text[i] == '\n') count++
        }
        val starts = IntArray(count)
        starts[0] = 0
        var idx = 1
        for (i in text.indices) {
            if (text[i] == '\n') {
                starts[idx++] = i + 1
            }
        }
        return starts
    }

    /**
     * Converts a 0-based character offset to 1-based `(line, column)` via binary search.
     */
    fun offsetToLineCol(lineStarts: IntArray, offset: Int): Pair<Int, Int> {
        if (lineStarts.isEmpty()) return 1 to 1
        val clamped = offset.coerceAtLeast(0)
        var low = 0
        var high = lineStarts.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lineStarts[mid] <= clamped) {
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        val lineIdx = (low - 1).coerceIn(0, lineStarts.lastIndex)
        return (lineIdx + 1) to (clamped - lineStarts[lineIdx] + 1)
    }

    fun findMatches(
        text: String,
        query: String,
        ignoreCase: Boolean = true,
    ): List<IntRange> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        val results = mutableListOf<IntRange>()
        var startIdx = 0
        val step = query.length.coerceAtLeast(1)
        while (startIdx <= text.length - step) {
            val found = text.indexOf(query, startIndex = startIdx, ignoreCase = ignoreCase)
            if (found < 0) break
            results += found until (found + query.length)
            startIdx = found + step
            if (results.size >= 5000) break
        }
        return results
    }

    fun replaceAllMatches(
        text: String,
        query: String,
        replacement: String,
        ignoreCase: Boolean = true,
    ): Pair<String, Int> {
        if (query.isEmpty() || text.isEmpty()) return text to 0
        val sb = StringBuilder(text.length)
        var cursor = 0
        var count = 0
        val step = query.length
        while (cursor <= text.length - step) {
            val found = text.indexOf(query, startIndex = cursor, ignoreCase = ignoreCase)
            if (found < 0) break
            sb.append(text, cursor, found)
            sb.append(replacement)
            cursor = found + step
            count++
        }
        if (count == 0) return text to 0
        if (cursor < text.length) {
            sb.append(text, cursor, text.length)
        }
        return sb.toString() to count
    }

    fun tokenize(
        text: String,
        language: CodeLanguage,
        maxLength: Int = 48_000,
    ): List<SyntaxToken> {
        if (text.isEmpty() || language == CodeLanguage.PLAIN || text.length > maxLength) {
            return emptyList()
        }
        return when (language) {
            CodeLanguage.JSON -> tokenizeJson(text)
            CodeLanguage.MARKDOWN -> tokenizeMarkdownSource(text)
            CodeLanguage.HTML_XML -> tokenizeXmlHtml(text)
            CodeLanguage.INI_CONF, CodeLanguage.YAML -> tokenizeKeyValueConfig(text, language)
            else -> tokenizeCLikeOrScript(text, language)
        }
    }

    fun buildHighlightedAnnotatedString(
        text: String,
        language: CodeLanguage,
        isDark: Boolean,
        searchMatches: List<IntRange> = emptyList(),
        activeMatchIndex: Int = -1,
    ): AnnotatedString {
        val tokens = tokenize(text, language)
        if (tokens.isEmpty() && searchMatches.isEmpty()) {
            return AnnotatedString(text)
        }
        val palette = if (isDark) DarkSyntaxPalette else LightSyntaxPalette
        return buildAnnotatedString {
            append(text)
            for (token in tokens) {
                val style = when (token.type) {
                    SyntaxTokenType.KEYWORD -> SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium)
                    SyntaxTokenType.TYPE -> SpanStyle(color = palette.type)
                    SyntaxTokenType.STRING -> SpanStyle(color = palette.string)
                    SyntaxTokenType.NUMBER -> SpanStyle(color = palette.number)
                    SyntaxTokenType.COMMENT -> SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
                    SyntaxTokenType.PROPERTY -> SpanStyle(color = palette.property)
                    SyntaxTokenType.FUNCTION -> SpanStyle(color = palette.function)
                    SyntaxTokenType.ANNOTATION -> SpanStyle(color = palette.annotation)
                    SyntaxTokenType.HEADING -> SpanStyle(color = palette.heading, fontWeight = FontWeight.Bold)
                    SyntaxTokenType.VARIABLE -> SpanStyle(color = palette.variable)
                }
                addStyle(style, token.start, token.end)
            }
            searchMatches.forEachIndexed { idx, range ->
                val start = range.first.coerceIn(0, text.length)
                val end = (range.last + 1).coerceIn(start, text.length)
                if (start < end) {
                    val isActive = idx == activeMatchIndex
                    addStyle(
                        SpanStyle(
                            background = if (isActive) palette.activeMatchBg else palette.matchBg,
                            color = if (isActive) Color.White else palette.matchFg,
                            fontWeight = if (isActive) FontWeight.Bold else null,
                        ),
                        start,
                        end,
                    )
                }
            }
        }
    }

    private fun tokenizeJson(text: String): List<SyntaxToken> {
        val tokens = ArrayList<SyntaxToken>(256)
        val n = text.length
        var i = 0
        while (i < n) {
            val c = text[i]
            when {
                c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    val end = scanLineEnd(text, i)
                    tokens += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                    i = end
                }
                c == '"' -> {
                    val end = scanQuoted(text, i, '"')
                    var look = end
                    while (look < n && (text[look] == ' ' || text[look] == '\t')) look++
                    val type = if (look < n && text[look] == ':') SyntaxTokenType.PROPERTY else SyntaxTokenType.STRING
                    tokens += SyntaxToken(i, end, type)
                    i = end
                }
                c == '-' || c.isDigit() -> {
                    val start = i
                    if (c == '-') i++
                    if (i < n && text[i].isDigit()) {
                        while (i < n && (text[i].isDigit() || text[i] == '.' || text[i] == 'e' || text[i] == 'E' || text[i] == '+' || text[i] == '-')) {
                            i++
                        }
                        tokens += SyntaxToken(start, i, SyntaxTokenType.NUMBER)
                    } else {
                        i = start + 1
                    }
                }
                c.isLetter() -> {
                    val start = i
                    while (i < n && text[i].isLetter()) i++
                    val word = text.substring(start, i)
                    if (word == "true" || word == "false" || word == "null") {
                        tokens += SyntaxToken(start, i, SyntaxTokenType.KEYWORD)
                    }
                }
                else -> i++
            }
        }
        return tokens
    }

    private fun tokenizeMarkdownSource(text: String): List<SyntaxToken> {
        val tokens = ArrayList<SyntaxToken>(256)
        val n = text.length
        var i = 0
        var inFence = false
        while (i < n) {
            val lineStart = i
            val lineEnd = scanLineEnd(text, i)
            val line = text.substring(lineStart, lineEnd)
            val trimmed = line.trimStart()

            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inFence = !inFence
                tokens += SyntaxToken(lineStart, lineEnd, SyntaxTokenType.ANNOTATION)
            } else if (inFence) {
                tokens += SyntaxToken(lineStart, lineEnd, SyntaxTokenType.STRING)
            } else if (trimmed.startsWith("#")) {
                tokens += SyntaxToken(lineStart, lineEnd, SyntaxTokenType.HEADING)
            } else if (trimmed.startsWith(">")) {
                tokens += SyntaxToken(lineStart, lineEnd, SyntaxTokenType.COMMENT)
            } else {
                // Linear-time O(N) inline markdown highlights within current line: `code`, **bold**, [link](url)
                var relP = 0
                val lineLen = line.length
                var noMoreBacktick = false
                var noMoreBold = false
                var noMoreBracket = false
                while (relP < lineLen) {
                    when (line[relP]) {
                        '`' -> {
                            if (!noMoreBacktick) {
                                val close = line.indexOf('`', relP + 1)
                                if (close > relP) {
                                    tokens += SyntaxToken(lineStart + relP, lineStart + close + 1, SyntaxTokenType.STRING)
                                    relP = close + 1
                                    continue
                                } else {
                                    noMoreBacktick = true
                                }
                            }
                            relP++
                        }
                        '*' -> {
                            if (!noMoreBold && relP + 1 < lineLen && line[relP + 1] == '*') {
                                val close = line.indexOf("**", relP + 2)
                                if (close > relP + 1) {
                                    tokens += SyntaxToken(lineStart + relP, lineStart + close + 2, SyntaxTokenType.KEYWORD)
                                    relP = close + 2
                                    continue
                                } else {
                                    noMoreBold = true
                                }
                            }
                            relP++
                        }
                        '[' -> {
                            if (!noMoreBracket) {
                                val closeBracket = line.indexOf(']', relP + 1)
                                if (closeBracket < 0) {
                                    noMoreBracket = true
                                } else if (closeBracket > relP &&
                                    closeBracket + 1 < lineLen &&
                                    line[closeBracket + 1] == '('
                                ) {
                                    val closeParen = line.indexOf(')', closeBracket + 2)
                                    if (closeParen > closeBracket + 1) {
                                        tokens += SyntaxToken(lineStart + relP, lineStart + closeBracket + 1, SyntaxTokenType.PROPERTY)
                                        tokens += SyntaxToken(lineStart + closeBracket + 1, lineStart + closeParen + 1, SyntaxTokenType.FUNCTION)
                                        relP = closeParen + 1
                                        continue
                                    }
                                }
                            }
                            relP++
                        }
                        else -> relP++
                    }
                }
            }
            i = if (lineEnd < n && text[lineEnd] == '\n') lineEnd + 1 else lineEnd
        }
        return tokens
    }

    private fun tokenizeXmlHtml(text: String): List<SyntaxToken> {
        val tokens = ArrayList<SyntaxToken>(256)
        val n = text.length
        var i = 0
        while (i < n) {
            if (text.startsWith("<!--", i)) {
                val close = text.indexOf("-->", i + 4)
                val end = if (close >= 0) close + 3 else n
                tokens += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                i = end
            } else if (text[i] == '<') {
                val tagStart = i
                i++
                if (i < n && (text[i] == '/' || text[i] == '?' || text[i] == '!')) i++
                val nameStart = i
                while (i < n && (text[i].isLetterOrDigit() || text[i] == ':' || text[i] == '-' || text[i] == '_')) i++
                if (i > nameStart) {
                    tokens += SyntaxToken(tagStart, i, SyntaxTokenType.KEYWORD)
                }
                // Parse attributes until '>'
                while (i < n && text[i] != '>') {
                    val ch = text[i]
                    when {
                        ch == '"' || ch == '\'' -> {
                            val end = scanQuoted(text, i, ch)
                            tokens += SyntaxToken(i, end, SyntaxTokenType.STRING)
                            i = end
                        }
                        ch.isLetter() || ch == '_' -> {
                            val attrStart = i
                            while (i < n && (text[i].isLetterOrDigit() || text[i] == ':' || text[i] == '-' || text[i] == '_')) i++
                            tokens += SyntaxToken(attrStart, i, SyntaxTokenType.PROPERTY)
                        }
                        else -> i++
                    }
                }
                if (i < n && text[i] == '>') {
                    tokens += SyntaxToken(i, i + 1, SyntaxTokenType.KEYWORD)
                    i++
                }
            } else {
                i++
            }
        }
        return tokens
    }

    private fun tokenizeKeyValueConfig(text: String, language: CodeLanguage): List<SyntaxToken> {
        val tokens = ArrayList<SyntaxToken>(256)
        val n = text.length
        var i = 0
        while (i < n) {
            val lineStart = i
            val lineEnd = scanLineEnd(text, i)
            var p = lineStart
            while (p < lineEnd && (text[p] == ' ' || text[p] == '\t')) p++
            if (p < lineEnd) {
                when {
                    text[p] == '#' || (language == CodeLanguage.INI_CONF && text[p] == ';') -> {
                        tokens += SyntaxToken(p, lineEnd, SyntaxTokenType.COMMENT)
                    }
                    text[p] == '[' && language == CodeLanguage.INI_CONF -> {
                        tokens += SyntaxToken(p, lineEnd, SyntaxTokenType.HEADING)
                    }
                    else -> {
                        val sep = if (language == CodeLanguage.YAML) ':' else '='
                        var sepPos = -1
                        var k = p
                        while (k < lineEnd) {
                            if (text[k] == sep) {
                                sepPos = k
                                break
                            }
                            if (text[k] == '#' || text[k] == '"' || text[k] == '\'') break
                            k++
                        }
                        if (sepPos > p) {
                            tokens += SyntaxToken(p, sepPos, SyntaxTokenType.PROPERTY)
                            scanInlineValues(text, sepPos + 1, lineEnd, hashComment = true, tokens = tokens)
                        } else {
                            scanInlineValues(text, p, lineEnd, hashComment = true, tokens = tokens)
                        }
                    }
                }
            }
            i = if (lineEnd < n && text[lineEnd] == '\n') lineEnd + 1 else lineEnd
        }
        return tokens
    }

    private fun scanInlineValues(
        text: String,
        start: Int,
        end: Int,
        hashComment: Boolean,
        tokens: MutableList<SyntaxToken>,
    ) {
        var i = start
        while (i < end) {
            val c = text[i]
            when {
                hashComment && c == '#' -> {
                    tokens += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                    return
                }
                c == '"' || c == '\'' -> {
                    val strEnd = scanQuoted(text, i, c).coerceAtMost(end)
                    tokens += SyntaxToken(i, strEnd, SyntaxTokenType.STRING)
                    i = strEnd
                }
                c.isDigit() -> {
                    val s = i
                    while (i < end && (text[i].isDigit() || text[i] == '.')) i++
                    tokens += SyntaxToken(s, i, SyntaxTokenType.NUMBER)
                }
                c.isLetter() -> {
                    val s = i
                    while (i < end && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                    val w = text.substring(s, i)
                    if (w == "true" || w == "false" || w == "null" || w == "yes" || w == "no") {
                        tokens += SyntaxToken(s, i, SyntaxTokenType.KEYWORD)
                    }
                }
                else -> i++
            }
        }
    }

    private fun tokenizeCLikeOrScript(text: String, language: CodeLanguage): List<SyntaxToken> {
        val tokens = ArrayList<SyntaxToken>(256)
        val n = text.length
        val keywords = keywordsFor(language)
        val hasHashComment = language in setOf(CodeLanguage.SHELL, CodeLanguage.PYTHON, CodeLanguage.DOCKERFILE)
        val hasSlashComment = language in setOf(
            CodeLanguage.KOTLIN, CodeLanguage.JAVA, CodeLanguage.JAVASCRIPT,
            CodeLanguage.C_CPP, CodeLanguage.GO, CodeLanguage.RUST, CodeLanguage.CSS,
        )
        val hasDashComment = language == CodeLanguage.SQL
        val hasShellVars = language == CodeLanguage.SHELL || language == CodeLanguage.DOCKERFILE
        var i = 0

        while (i < n) {
            val c = text[i]
            when {
                hasHashComment && c == '#' -> {
                    val end = scanLineEnd(text, i)
                    tokens += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                    i = end
                }
                language == CodeLanguage.C_CPP && c == '#' -> {
                    val end = scanLineEnd(text, i)
                    tokens += SyntaxToken(i, end, SyntaxTokenType.ANNOTATION)
                    i = end
                }
                hasSlashComment && c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    val end = scanLineEnd(text, i)
                    tokens += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                    i = end
                }
                hasSlashComment && c == '/' && i + 1 < n && text[i + 1] == '*' -> {
                    val close = text.indexOf("*/", i + 2)
                    val end = if (close >= 0) close + 2 else n
                    tokens += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                    i = end
                }
                hasDashComment && c == '-' && i + 1 < n && text[i + 1] == '-' -> {
                    val end = scanLineEnd(text, i)
                    tokens += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                    i = end
                }
                c == '"' || c == '\'' || (c == '`' && (language == CodeLanguage.JAVASCRIPT || language == CodeLanguage.GO || language == CodeLanguage.SHELL)) -> {
                    val end = scanQuoted(text, i, c)
                    tokens += SyntaxToken(i, end, SyntaxTokenType.STRING)
                    i = end
                }
                c == '@' && (language == CodeLanguage.KOTLIN || language == CodeLanguage.JAVA || language == CodeLanguage.PYTHON) -> {
                    val start = i
                    i++
                    while (i < n && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                    if (i > start + 1) {
                        tokens += SyntaxToken(start, i, SyntaxTokenType.ANNOTATION)
                    }
                }
                hasShellVars && c == '$' -> {
                    val start = i
                    i++
                    if (i < n && text[i] == '{') {
                        val close = text.indexOf('}', i + 1)
                        i = if (close >= 0) close + 1 else n
                    } else {
                        while (i < n && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                    }
                    if (i > start + 1) {
                        tokens += SyntaxToken(start, i, SyntaxTokenType.VARIABLE)
                    }
                }
                c.isDigit() -> {
                    val start = i
                    while (i < n && (text[i].isLetterOrDigit() || text[i] == '.' || text[i] == '_')) i++
                    tokens += SyntaxToken(start, i, SyntaxTokenType.NUMBER)
                }
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < n && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                    val word = text.substring(start, i)
                    val lookup = if (language == CodeLanguage.SQL || language == CodeLanguage.DOCKERFILE) {
                        word.uppercase(Locale.ROOT)
                    } else {
                        word
                    }
                    when {
                        lookup in keywords -> tokens += SyntaxToken(start, i, SyntaxTokenType.KEYWORD)
                        word.length >= 2 && word[0].isUpperCase() && word.any { it.isLowerCase() } ->
                            tokens += SyntaxToken(start, i, SyntaxTokenType.TYPE)
                        i < n && text[i] == '(' ->
                            tokens += SyntaxToken(start, i, SyntaxTokenType.FUNCTION)
                    }
                }
                else -> i++
            }
        }
        return tokens
    }

    private fun scanLineEnd(text: String, from: Int): Int {
        val nl = text.indexOf('\n', from)
        return if (nl >= 0) nl else text.length
    }

    private fun scanQuoted(text: String, start: Int, quote: Char): Int {
        val n = text.length
        var i = start + 1
        while (i < n) {
            val ch = text[i]
            if (ch == '\\') {
                i += 2
                continue
            }
            if (ch == quote) return i + 1
            if (ch == '\n' && quote != '`') return i
            i++
        }
        return n
    }

    private fun keywordsFor(lang: CodeLanguage): Set<String> = when (lang) {
        CodeLanguage.KOTLIN -> setOf(
            "package", "import", "class", "interface", "object", "data", "sealed", "enum",
            "fun", "val", "var", "if", "else", "when", "for", "while", "do", "return",
            "try", "catch", "finally", "throw", "private", "public", "internal", "protected",
            "override", "open", "abstract", "suspend", "inline", "companion", "lateinit",
            "true", "false", "null", "this", "super", "in", "is", "as", "by", "continue", "break",
        )
        CodeLanguage.JAVA -> setOf(
            "package", "import", "class", "interface", "enum", "record", "extends", "implements",
            "public", "private", "protected", "static", "final", "abstract", "synchronized", "volatile",
            "void", "boolean", "int", "long", "float", "double", "char", "byte", "short",
            "if", "else", "switch", "case", "default", "for", "while", "do", "return",
            "try", "catch", "finally", "throw", "throws", "new", "this", "super", "true", "false", "null",
        )
        CodeLanguage.PYTHON -> setOf(
            "def", "class", "import", "from", "as", "if", "elif", "else", "for", "while",
            "try", "except", "finally", "with", "return", "yield", "lambda", "pass", "break",
            "continue", "raise", "assert", "async", "await", "and", "or", "not", "in", "is",
            "True", "False", "None", "global", "nonlocal", "del", "match", "case",
        )
        CodeLanguage.SHELL -> setOf(
            "if", "then", "else", "elif", "fi", "for", "in", "do", "done", "while", "until",
            "case", "esac", "function", "return", "exit", "local", "export", "readonly",
            "set", "unset", "shift", "source", "echo", "printf", "cd", "pwd", "exec", "eval",
            "trap", "true", "false",
        )
        CodeLanguage.JAVASCRIPT -> setOf(
            "import", "export", "from", "default", "function", "const", "let", "var", "class",
            "extends", "implements", "interface", "type", "enum", "async", "await", "return",
            "if", "else", "switch", "case", "for", "while", "do", "try", "catch", "finally",
            "throw", "new", "this", "super", "typeof", "instanceof", "true", "false", "null", "undefined",
        )
        CodeLanguage.C_CPP -> setOf(
            "auto", "break", "case", "char", "const", "continue", "default", "do", "double",
            "else", "enum", "extern", "float", "for", "goto", "if", "inline", "int", "long",
            "namespace", "new", "delete", "nullptr", "public", "private", "protected", "return",
            "short", "signed", "sizeof", "static", "struct", "switch", "template", "this",
            "throw", "true", "false", "try", "catch", "typedef", "typename", "unsigned",
            "using", "virtual", "void", "volatile", "while", "class", "constexpr", "bool",
        )
        CodeLanguage.GO -> setOf(
            "package", "import", "func", "type", "struct", "interface", "map", "chan", "var",
            "const", "if", "else", "switch", "case", "default", "for", "range", "return",
            "go", "defer", "select", "break", "continue", "true", "false", "nil",
        )
        CodeLanguage.RUST -> setOf(
            "fn", "let", "mut", "pub", "struct", "enum", "impl", "trait", "for", "in", "while",
            "loop", "if", "else", "match", "return", "use", "mod", "crate", "self", "super",
            "async", "await", "move", "ref", "type", "where", "unsafe", "const", "static",
            "true", "false", "as", "break", "continue",
        )
        CodeLanguage.SQL -> setOf(
            "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE",
            "CREATE", "TABLE", "ALTER", "DROP", "INDEX", "VIEW", "JOIN", "LEFT", "RIGHT", "INNER",
            "OUTER", "ON", "GROUP", "BY", "ORDER", "ASC", "DESC", "LIMIT", "OFFSET", "AS",
            "AND", "OR", "NOT", "NULL", "IS", "IN", "LIKE", "DISTINCT", "PRIMARY", "KEY",
        )
        CodeLanguage.DOCKERFILE -> setOf(
            "FROM", "RUN", "CMD", "LABEL", "EXPOSE", "ENV", "ADD", "COPY", "ENTRYPOINT",
            "VOLUME", "USER", "WORKDIR", "ARG", "ONBUILD", "HEALTHCHECK", "SHELL", "AS",
        )
        CodeLanguage.CSS -> setOf(
            "important", "inherit", "initial", "unset", "none", "auto", "block", "flex", "grid",
            "inline", "relative", "absolute", "fixed", "sticky", "solid", "dashed", "transparent",
        )
        else -> emptySet()
    }

    private data class SyntaxPalette(
        val keyword: Color,
        val type: Color,
        val string: Color,
        val number: Color,
        val comment: Color,
        val property: Color,
        val function: Color,
        val annotation: Color,
        val heading: Color,
        val variable: Color,
        val matchBg: Color,
        val matchFg: Color,
        val activeMatchBg: Color,
    )

    // MT Manager / One Dark inspired crisp syntax palette
    private val DarkSyntaxPalette = SyntaxPalette(
        keyword = Color(0xFFC678DD),
        type = Color(0xFFE5C07B),
        string = Color(0xFF98C379),
        number = Color(0xFFD19A66),
        comment = Color(0xFF6B7380),
        property = Color(0xFF61AFEF),
        function = Color(0xFF56B6C2),
        annotation = Color(0xFFE06C75),
        heading = Color(0xFF61AFEF),
        variable = Color(0xFFE06C75),
        matchBg = Color(0x66F5C242),
        matchFg = Color(0xFFFFFFFF),
        activeMatchBg = Color(0xFFD97706),
    )

    private val LightSyntaxPalette = SyntaxPalette(
        keyword = Color(0xFF8E24AA),
        type = Color(0xFF00796B),
        string = Color(0xFF2E7D32),
        number = Color(0xFFC65102),
        comment = Color(0xFF8A94A6),
        property = Color(0xFF1565C0),
        function = Color(0xFF0277BD),
        annotation = Color(0xFFC62828),
        heading = Color(0xFF1565C0),
        variable = Color(0xFFD84315),
        matchBg = Color(0x55FBC02D),
        matchFg = Color(0xFF1A1A1A),
        activeMatchBg = Color(0xFFEF6C00),
    )
}
