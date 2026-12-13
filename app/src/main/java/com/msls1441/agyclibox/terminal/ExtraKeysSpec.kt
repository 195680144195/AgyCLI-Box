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
    SCROLL_LOCK("滚动", "Touch Scroll Lock"),
    AGY_QUICK("agy", "Launch Antigravity CLI"),
    URLS("URL", "Open Detected URLs"),
    PASTE("粘贴", "Paste Clipboard"),
    ENTER("回车", "Enter"),
    EXPAND("展开", "Expand Extra Keys"),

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
     * Builds the PTY command sent to bash when launching `agy`, normalizing custom CLI flags:
     * strips newlines/CR (preventing accidental multi-command injection) and strips a redundant
     * leading `agy` token if the user typed the full command.
     */
    fun buildAgyLaunchCommand(rawArgs: String?): String {
        val singleLine = rawArgs
            .orEmpty()
            .replace('\r', ' ')
            .replace('\n', ' ')
            .trim()
        val stripped = when {
            singleLine.equals("agy", ignoreCase = true) -> ""
            singleLine.startsWith("agy ", ignoreCase = true) ||
                singleLine.startsWith("agy\t", ignoreCase = true) -> singleLine.substring(3).trim()
            else -> singleLine
        }
        return if (stripped.isEmpty()) QUICK_AGY_COMMAND else "agy $stripped\r"
    }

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
        ExtraKeyId.URLS,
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
        ExtraKeyId.SCROLL_LOCK,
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
     * [altActive], and [shiftActive] into account. Returns null for UI-only keys.
     */
    fun resolveSequence(
        keyId: ExtraKeyId,
        ctrlActive: Boolean = false,
        altActive: Boolean = false,
        shiftActive: Boolean = false,
    ): String? {
        val base = when (keyId) {
            ExtraKeyId.ESC -> "\u001B"
            ExtraKeyId.TAB -> if (shiftActive && !ctrlActive) "\u001B[Z" else "\t"
            ExtraKeyId.ENTER -> "\r"
            ExtraKeyId.LEFT -> modifierArrow('D', ctrlActive, altActive, shiftActive)
            ExtraKeyId.DOWN -> modifierArrow('B', ctrlActive, altActive, shiftActive)
            ExtraKeyId.UP -> modifierArrow('A', ctrlActive, altActive, shiftActive)
            ExtraKeyId.RIGHT -> modifierArrow('C', ctrlActive, altActive, shiftActive)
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
            ExtraKeyId.URLS,
            ExtraKeyId.PASTE,
            ExtraKeyId.EXPAND,
            -> return null
        }
        return if (altActive && (keyId == ExtraKeyId.TAB || keyId == ExtraKeyId.ENTER)) {
            "\u001B$base"
        } else {
            base
        }
    }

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
    ): String {
        val mod = modifierParam(ctrlActive, altActive, shiftActive)
        return if (mod == 1) "\u001B[$direction" else "\u001B[1;$mod$direction"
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
