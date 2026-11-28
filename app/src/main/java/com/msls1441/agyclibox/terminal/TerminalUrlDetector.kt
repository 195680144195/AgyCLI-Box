package com.msls1441.agyclibox.terminal

/**
 * Extracts clickable HTTP/HTTPS URLs from terminal buffer text or tapped words,
 * including hard-wrapped multi-line URLs (such as Google OAuth URLs printed by `agy`).
 */
object TerminalUrlDetector {

    private val URL_REGEX = Regex(
        pattern = """https?://[^\s<>"'`{}\[\]|\\^]+""",
        option = RegexOption.IGNORE_CASE,
    )

    private val PURE_URL_LINE_REGEX = Regex(
        pattern = """^[A-Za-z0-9._~:/?#\[\]@!$&'()*+,;=%-]+$""",
    )

    private val CONTROL_CHARS_REGEX = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]""")

    private val BOX_TRAILING_SPACE_REGEX = Regex("""\s+[│┃]$""")

    private val PROSE_SENTENCE_WORD_REGEX = Regex("""^[A-Za-z]+[.!?,;:]$""")

    private val TRAILING_PUNCTUATION = setOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'', '"', '>')

    /**
     * Extracts normalized URLs from [text] in order of appearance, deduplicated while preserving order.
     * Reconstructs URLs that are hard-wrapped across multiple terminal lines with explicit newlines.
     */
    fun extractUrls(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val sanitized = text
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(CONTROL_CHARS_REGEX, "")
        val rawLines = sanitized.split('\n')

        val seen = LinkedHashSet<String>()
        var lineIndex = 0
        while (lineIndex < rawLines.size) {
            val line = rawLines[lineIndex].trimEnd().trimEnd('│', '┃').trimEnd()
            val matches = URL_REGEX.findAll(line).toList()
            if (matches.isEmpty()) {
                lineIndex++
                continue
            }

            var consumedNextLines = 0
            for (match in matches) {
                val reachesLineEnd = match.range.last == line.lastIndex
                val rawUrl = if (reachesLineEnd) {
                    val sb = StringBuilder(match.value)
                    var nextIdx = lineIndex + 1
                    while (nextIdx < rawLines.size) {
                        val rawNext = rawLines[nextIdx].trimEnd()
                        val endedBeforeBoxBorder = BOX_TRAILING_SPACE_REGEX.containsMatchIn(rawNext)
                        val nextLine = rawNext
                            .trim()
                            .trimStart('│', '┃')
                            .trimEnd('│', '┃')
                            .trim()
                        if (nextLine.isNotEmpty() &&
                            PURE_URL_LINE_REGEX.matches(nextLine) &&
                            !PROSE_SENTENCE_WORD_REGEX.matches(nextLine) &&
                            !nextLine.startsWith("http://", ignoreCase = true) &&
                            !nextLine.startsWith("https://", ignoreCase = true)
                        ) {
                            sb.append(nextLine)
                            consumedNextLines++
                            nextIdx++
                            if (endedBeforeBoxBorder) break
                        } else {
                            break
                        }
                    }
                    sb.toString()
                } else {
                    match.value
                }

                val cleaned = trimTrailingPunctuation(rawUrl)
                if (isValidHttpUrl(cleaned)) {
                    seen.add(cleaned)
                }
            }

            lineIndex += 1 + consumedNextLines
        }
        return seen.toList()
    }

    /**
     * Extracts the first URL found in [wordAtTap], or falls back to scanning [lineText] around [column].
     */
    fun extractUrlAt(wordAtTap: String?, lineText: String? = null, column: Int = 0): String? {
        if (!wordAtTap.isNullOrBlank()) {
            val fromWord = extractUrls(wordAtTap).firstOrNull()
            if (fromWord != null) return fromWord
        }
        if (lineText.isNullOrBlank()) return null

        val matches = URL_REGEX.findAll(lineText).toList()
        if (matches.isEmpty()) return null

        val clampedCol = column.coerceIn(0, (lineText.length - 1).coerceAtLeast(0))
        for (match in matches) {
            if (clampedCol in match.range) {
                val cleaned = trimTrailingPunctuation(match.value)
                if (isValidHttpUrl(cleaned)) return cleaned
            }
        }
        return null
    }

    /**
     * Extracts all distinct URLs from a full terminal transcript, ordered most-recent first
     * while prioritizing Google OAuth / login URLs at the top.
     */
    fun extractUrlsFromBuffer(transcript: String, maxResults: Int = 20): List<String> {
        if (transcript.isBlank()) return emptyList()
        val ordered = extractUrls(transcript).asReversed()
        val oauthUrls = ordered.filter { isOAuthUrl(it) }
        val otherUrls = ordered.filterNot { isOAuthUrl(it) }
        return (oauthUrls + otherUrls).take(maxResults)
    }

    /**
     * Returns true if [url] looks like a Google OAuth login or local OAuth redirect URL.
     */
    fun isOAuthUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("accounts.google.com") ||
            lower.contains("oauth2") ||
            lower.contains("googleapis.com") ||
            lower.contains("antigravity") ||
            lower.startsWith("http://localhost") ||
            lower.startsWith("http://127.0.0.1")
    }

    internal fun trimTrailingPunctuation(raw: String): String {
        var end = raw.length
        while (end > 0 && raw[end - 1] in TRAILING_PUNCTUATION) {
            if (raw[end - 1] == ')') {
                val sub = raw.substring(0, end)
                val openCount = sub.count { it == '(' }
                val closeCount = sub.count { it == ')' }
                if (openCount >= closeCount) break
            }
            end--
        }
        return raw.substring(0, end)
    }

    private fun isValidHttpUrl(candidate: String): Boolean {
        val lower = candidate.lowercase()
        val afterScheme = when {
            lower.startsWith("https://") -> candidate.substring(8)
            lower.startsWith("http://") -> candidate.substring(7)
            else -> return false
        }
        return afterScheme.isNotEmpty() && !afterScheme.startsWith("/")
    }
}
