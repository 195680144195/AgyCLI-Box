package com.msls1441.agyclibox.terminal

/**
 * Touch vertical scroll mode for [AgyTerminalView].
 */
enum class TouchScrollMode {
    AUTO,
    WHEEL_LOCK,
}

enum class ExtraKeyId(
    val label: String,
    val contentDescription: String,
    val isStickyModifier: Boolean = false,
) {
    ESC("ESC", "Escape"),
    TAB("TAB", "Tab"),
    CTRL("CTRL", "Control", isStickyModifier = true),
    ALT("ALT", "Alt", isStickyModifier = true),
    SHIFT("SHIFT", "Shift", isStickyModifier = true),
    LEFT("←", "Left Arrow"),
    DOWN("↓", "Down Arrow"),
    UP("↑", "Up Arrow"),
    RIGHT("→", "Right Arrow"),
    SLASH("/", "Slash"),
    MINUS("-", "Minus"),
    PGUP("PgUp", "Page Up"),
    PGDN("PgDn", "Page Down"),
    HOME("HOME", "Home"),
    END("END", "End"),
    SCROLL_LOCK("滚动", "Touch Scroll Lock"),
    AGY_QUICK("agy", "Launch Antigravity CLI"),
    ATTACH_FILE("文件", "Attach File or Image"),
    PASTE("粘贴", "Paste Clipboard"),
    ENTER("回车", "Enter"),
    EXPAND("展开", "Expand Extra Keys"),
    HIDE_KEYS("隐藏", "Hide Extra Keys"),
    EXIT_FULLSCREEN("退出", "Exit Fullscreen"),

    // Expanded common programming / shell symbols & shortcuts (16 keys)
    TILDE("~", "Tilde"),
    PIPE("|", "Pipe"),
    BACKSLASH("\\", "Backslash"),
    UNDERSCORE("_", "Underscore"),
    COLON(":", "Colon"),
    DQUOTE("\"", "Double Quote"),
    SQUOTE("'", "Single Quote"),
    EQUALS("=", "Equals"),
    LPAREN("(", "Left Parenthesis"),
    RPAREN(")", "Right Parenthesis"),
    LBRACKET("[", "Left Bracket"),
    RBRACKET("]", "Right Bracket"),
    LBRACE("{", "Left Brace"),
    RBRACE("}", "Right Brace"),
    CTRL_C("^C", "Interrupt (Ctrl+C)"),
    CTRL_D("^D", "EOF (Ctrl+D)"),
}

/**
 * Pure ANSI / control-character sequence generator for extra-key bar buttons and sticky modifiers.
 */
object TerminalKeySequences {

    const val QUICK_AGY_COMMAND = "agy\r"

    /**
     * Builds the PTY command sent to bash when launching any CLI agent, normalizing custom flags:
     * strips newlines/CR (preventing accidental multi-command injection) and strips a redundant
     * leading command token if the user typed the full command (e.g. `codex --no-daemon`).
     */
    fun buildAgentLaunchCommand(command: String, rawArgs: String?): String {
        val bin = command.trim().ifEmpty { "agy" }
        val singleLine = rawArgs
            .orEmpty()
            .replace('\r', ' ')
            .replace('\n', ' ')
            .trim()
        val stripped = when {
            singleLine.equals(bin, ignoreCase = true) -> ""
            singleLine.startsWith("$bin ", ignoreCase = true) ||
                singleLine.startsWith("$bin\t", ignoreCase = true) -> singleLine.substring(bin.length).trim()
            else -> singleLine
        }
        return if (stripped.isEmpty()) "$bin\r" else "$bin $stripped\r"
    }

    /**
     * Builds the PTY command sent to bash when launching `agy`.
     */
    fun buildAgyLaunchCommand(rawArgs: String?): String =
        buildAgentLaunchCommand("agy", rawArgs)

    /**
     * Primary 2x9 HyperOS extra-keys layout with inverted-T arrows (`UP` at index 4 directly above `DOWN`).
     */
    val EXTRA_KEYS_ROW_1 = listOf(
        ExtraKeyId.ESC,
        ExtraKeyId.TAB,
        ExtraKeyId.CTRL,
        ExtraKeyId.SLASH,
        ExtraKeyId.UP,
        ExtraKeyId.MINUS,
        ExtraKeyId.PASTE,
        ExtraKeyId.SCROLL_LOCK,
        ExtraKeyId.EXPAND,
    )

    val EXTRA_KEYS_ROW_2 = listOf(
        ExtraKeyId.ALT,
        ExtraKeyId.SHIFT,
        ExtraKeyId.PGUP,
        ExtraKeyId.LEFT,
        ExtraKeyId.DOWN,
        ExtraKeyId.RIGHT,
        ExtraKeyId.PGDN,
        ExtraKeyId.ATTACH_FILE,
        ExtraKeyId.ENTER,
    )

    /**
     * Fullscreen 3x9 layout embedding Hide/Exit controls directly inside the extra-keys bar
     * (no floating corner pill) plus extra high-frequency developer keys (`HOME`, `END`, `^C`, `^D`,
     * `~`, `|`, `_`) while preserving inverted-T arrows (`UP` at index 4 above `DOWN`).
     */
    val EXTRA_KEYS_FULLSCREEN_ROW_1 = listOf(
        ExtraKeyId.ESC,
        ExtraKeyId.TAB,
        ExtraKeyId.CTRL,
        ExtraKeyId.HOME,
        ExtraKeyId.END,
        ExtraKeyId.CTRL_C,
        ExtraKeyId.CTRL_D,
        ExtraKeyId.HIDE_KEYS,
        ExtraKeyId.EXIT_FULLSCREEN,
    )

    val EXTRA_KEYS_FULLSCREEN_ROW_2 = listOf(
        ExtraKeyId.ALT,
        ExtraKeyId.TILDE,
        ExtraKeyId.PIPE,
        ExtraKeyId.SLASH,
        ExtraKeyId.UP,
        ExtraKeyId.MINUS,
        ExtraKeyId.PASTE,
        ExtraKeyId.SCROLL_LOCK,
        ExtraKeyId.EXPAND,
    )

    val EXTRA_KEYS_FULLSCREEN_ROW_3 = listOf(
        ExtraKeyId.SHIFT,
        ExtraKeyId.UNDERSCORE,
        ExtraKeyId.PGUP,
        ExtraKeyId.LEFT,
        ExtraKeyId.DOWN,
        ExtraKeyId.RIGHT,
        ExtraKeyId.PGDN,
        ExtraKeyId.ATTACH_FILE,
        ExtraKeyId.ENTER,
    )

    /**
     * Expandable 2x8 common symbol & control-shortcut rows.
     */
    val EXTRA_KEYS_EXPAND_ROW_1 = listOf(
        ExtraKeyId.TILDE,
        ExtraKeyId.PIPE,
        ExtraKeyId.BACKSLASH,
        ExtraKeyId.UNDERSCORE,
        ExtraKeyId.COLON,
        ExtraKeyId.DQUOTE,
        ExtraKeyId.SQUOTE,
        ExtraKeyId.EQUALS,
    )

    val EXTRA_KEYS_EXPAND_ROW_2 = listOf(
        ExtraKeyId.LPAREN,
        ExtraKeyId.RPAREN,
        ExtraKeyId.LBRACKET,
        ExtraKeyId.RBRACKET,
        ExtraKeyId.LBRACE,
        ExtraKeyId.RBRACE,
        ExtraKeyId.CTRL_C,
        ExtraKeyId.CTRL_D,
    )

    /**
     * Resolves the byte/UTF-8 sequence for a non-modifier extra key, taking [ctrlActive],
     * [altActive], [shiftActive], and terminal DECCKM [applicationCursorKeys] mode into account.
     * Returns null for UI-only keys.
     */
    fun resolveSequence(
        keyId: ExtraKeyId,
        ctrlActive: Boolean = false,
        altActive: Boolean = false,
        shiftActive: Boolean = false,
        applicationCursorKeys: Boolean = false,
    ): String? {
        val base = when (keyId) {
            ExtraKeyId.ESC -> "\u001B"
            ExtraKeyId.TAB -> if (shiftActive && !ctrlActive) "\u001B[Z" else "\t"
            ExtraKeyId.ENTER -> "\r"
            ExtraKeyId.LEFT -> modifierArrow('D', ctrlActive, altActive, shiftActive, applicationCursorKeys)
            ExtraKeyId.DOWN -> modifierArrow('B', ctrlActive, altActive, shiftActive, applicationCursorKeys)
            ExtraKeyId.UP -> modifierArrow('A', ctrlActive, altActive, shiftActive, applicationCursorKeys)
            ExtraKeyId.RIGHT -> modifierArrow('C', ctrlActive, altActive, shiftActive, applicationCursorKeys)
            ExtraKeyId.HOME -> modifierArrow('H', ctrlActive, altActive, shiftActive, applicationCursorKeys)
            ExtraKeyId.END -> modifierArrow('F', ctrlActive, altActive, shiftActive, applicationCursorKeys)
            ExtraKeyId.SLASH -> return applyModifiersToChar('/', ctrlActive, altActive, shiftActive)
            ExtraKeyId.MINUS -> return applyModifiersToChar('-', ctrlActive, altActive, shiftActive)
            ExtraKeyId.PGUP -> modifierTilde(5, ctrlActive, altActive, shiftActive)
            ExtraKeyId.PGDN -> modifierTilde(6, ctrlActive, altActive, shiftActive)
            ExtraKeyId.AGY_QUICK -> QUICK_AGY_COMMAND
            ExtraKeyId.TILDE -> return applyModifiersToChar('~', ctrlActive, altActive, shiftActive)
            ExtraKeyId.PIPE -> return applyModifiersToChar('|', ctrlActive, altActive, shiftActive)
            ExtraKeyId.BACKSLASH -> return applyModifiersToChar('\\', ctrlActive, altActive, shiftActive)
            ExtraKeyId.UNDERSCORE -> return applyModifiersToChar('_', ctrlActive, altActive, shiftActive)
            ExtraKeyId.COLON -> return applyModifiersToChar(':', ctrlActive, altActive, shiftActive)
            ExtraKeyId.DQUOTE -> return applyModifiersToChar('"', ctrlActive, altActive, shiftActive)
            ExtraKeyId.SQUOTE -> return applyModifiersToChar('\'', ctrlActive, altActive, shiftActive)
            ExtraKeyId.EQUALS -> return applyModifiersToChar('=', ctrlActive, altActive, shiftActive)
            ExtraKeyId.LPAREN -> return applyModifiersToChar('(', ctrlActive, altActive, shiftActive)
            ExtraKeyId.RPAREN -> return applyModifiersToChar(')', ctrlActive, altActive, shiftActive)
            ExtraKeyId.LBRACKET -> return applyModifiersToChar('[', ctrlActive, altActive, shiftActive)
            ExtraKeyId.RBRACKET -> return applyModifiersToChar(']', ctrlActive, altActive, shiftActive)
            ExtraKeyId.LBRACE -> return applyModifiersToChar('{', ctrlActive, altActive, shiftActive)
            ExtraKeyId.RBRACE -> return applyModifiersToChar('}', ctrlActive, altActive, shiftActive)
            ExtraKeyId.CTRL_C -> "\u0003"
            ExtraKeyId.CTRL_D -> "\u0004"
            ExtraKeyId.CTRL,
            ExtraKeyId.ALT,
            ExtraKeyId.SHIFT,
            ExtraKeyId.SCROLL_LOCK,
            ExtraKeyId.ATTACH_FILE,
            ExtraKeyId.PASTE,
            ExtraKeyId.EXPAND,
            ExtraKeyId.HIDE_KEYS,
            ExtraKeyId.EXIT_FULLSCREEN,
            -> return null
        }
        return if (altActive && (keyId == ExtraKeyId.TAB || keyId == ExtraKeyId.ENTER)) {
            "\u001B$base"
        } else {
            base
        }
    }

    /**
     * Quotes a POSIX path safely for shell/CLI cursor insertion: simple ASCII paths without spaces
     * or shell metacharacters are emitted verbatim, while anything else is single-quoted.
     */
    fun quoteShellPath(path: String): String {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return ""
        val isSafeUnquoted = trimmed.all { ch ->
            ch in 'A'..'Z' ||
                ch in 'a'..'z' ||
                ch in '0'..'9' ||
                ch == '.' || ch == '_' || ch == '/' || ch == '@' || ch == ':' || ch == '+' || ch == '-'
        }
        return if (isSafeUnquoted) {
            trimmed
        } else {
            "'${trimmed.replace("'", "'\\''")}'"
        }
    }

    /**
     * Formats one or more container paths for direct insertion at the active terminal cursor.
     */
    fun formatPathsForTerminal(paths: List<String>): String =
        paths.mapNotNull { raw ->
            quoteShellPath(raw).takeIf { it.isNotEmpty() }
        }.joinToString(" ")

    /**
     * Encodes a printable character or ASCII symbol with optional Ctrl / Alt / Shift modifiers.
     */
    fun applyModifiersToChar(
        ch: Char,
        ctrlActive: Boolean,
        altActive: Boolean,
        shiftActive: Boolean = false,
    ): String {
        val shiftedChar = if (shiftActive && !ctrlActive) {
            when (ch) {
                in 'a'..'z' -> ch.uppercaseChar()
                '/' -> '?'
                '-' -> '_'
                '=' -> '+'
                '[' -> '{'
                ']' -> '}'
                '\\' -> '|'
                '\'' -> '"'
                else -> ch
            }
        } else {
            ch
        }
        val encodedChar: Char = if (ctrlActive) {
            when (shiftedChar) {
                in 'a'..'z' -> (shiftedChar.code - 'a'.code + 1).toChar()
                in 'A'..'Z' -> (shiftedChar.code - 'A'.code + 1).toChar()
                '[' -> '\u001B'
                '\\' -> '\u001C'
                ']' -> '\u001D'
                '^', '~' -> '\u001E'
                '/', '_' -> '\u001F'
                ' ' -> '\u0000'
                '?' -> '\u007F'
                else -> shiftedChar
            }
        } else {
            shiftedChar
        }
        return if (altActive) "\u001B$encodedChar" else encodedChar.toString()
    }

    private fun modifierParam(
        ctrlActive: Boolean,
        altActive: Boolean,
        shiftActive: Boolean = false,
    ): Int {
        var mod = 1
        if (shiftActive) mod += 1
        if (altActive) mod += 2
        if (ctrlActive) mod += 4
        return mod
    }

    private fun modifierArrow(
        direction: Char,
        ctrlActive: Boolean,
        altActive: Boolean,
        shiftActive: Boolean = false,
        applicationCursorKeys: Boolean = false,
    ): String {
        val mod = modifierParam(ctrlActive, altActive, shiftActive)
        return when {
            mod != 1 -> "\u001B[1;$mod$direction"
            applicationCursorKeys -> "\u001BO$direction"
            else -> "\u001B[$direction"
        }
    }

    private fun modifierTilde(
        code: Int,
        ctrlActive: Boolean,
        altActive: Boolean,
        shiftActive: Boolean = false,
    ): String {
        val mod = modifierParam(ctrlActive, altActive, shiftActive)
        return if (mod == 1) "\u001B[$code~" else "\u001B[$code;$mod~"
    }
}
