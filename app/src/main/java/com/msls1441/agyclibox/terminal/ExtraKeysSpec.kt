package com.msls1441.agyclibox.terminal

/**
 * Touch vertical scroll mode for [AgyTerminalView].
 */
enum class TouchScrollMode {
    AUTO,
    WHEEL_LOCK,
}

/**
 * Keyboard input mode for the terminal screen:
 * - [DIRECT]: Direct key/char forwarding into PTY (ideal for English CLI, TUI shortcuts, Ctrl/Alt).
 * - [IME]: Enables the HyperOS 1-line IME text composer bar for full Chinese / multi-word IME input.
 */
enum class TerminalInputMode(val label: String) {
    DIRECT("直输"),
    IME("输入法"),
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
    INPUT_MODE("直输", "Toggle Direct / IME Input"),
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
        ExtraKeyId.SCROLL_LOCK,
        ExtraKeyId.PGUP,
        ExtraKeyId.LEFT,
        ExtraKeyId.DOWN,
        ExtraKeyId.RIGHT,
        ExtraKeyId.PGDN,
        ExtraKeyId.INPUT_MODE,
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
     * Resolves the byte/UTF-8 sequence for a non-modifier extra key, taking [ctrlActive] and
     * [altActive] into account. Returns null for UI-only keys.
     */
    fun resolveSequence(
        keyId: ExtraKeyId,
        ctrlActive: Boolean = false,
        altActive: Boolean = false,
    ): String? {
        val base = when (keyId) {
            ExtraKeyId.ESC -> "\u001B"
            ExtraKeyId.TAB -> "\t"
            ExtraKeyId.ENTER -> "\r"
            ExtraKeyId.LEFT -> modifierArrow('D', ctrlActive, altActive)
            ExtraKeyId.DOWN -> modifierArrow('B', ctrlActive, altActive)
            ExtraKeyId.UP -> modifierArrow('A', ctrlActive, altActive)
            ExtraKeyId.RIGHT -> modifierArrow('C', ctrlActive, altActive)
            ExtraKeyId.SLASH -> return applyModifiersToChar('/', ctrlActive, altActive)
            ExtraKeyId.MINUS -> return applyModifiersToChar('-', ctrlActive, altActive)
            ExtraKeyId.PGUP -> modifierTilde(5, ctrlActive, altActive)
            ExtraKeyId.PGDN -> modifierTilde(6, ctrlActive, altActive)
            ExtraKeyId.AGY_QUICK -> QUICK_AGY_COMMAND
            ExtraKeyId.TILDE -> return applyModifiersToChar('~', ctrlActive, altActive)
            ExtraKeyId.PIPE -> return applyModifiersToChar('|', ctrlActive, altActive)
            ExtraKeyId.BACKSLASH -> return applyModifiersToChar('\\', ctrlActive, altActive)
            ExtraKeyId.UNDERSCORE -> return applyModifiersToChar('_', ctrlActive, altActive)
            ExtraKeyId.COLON -> return applyModifiersToChar(':', ctrlActive, altActive)
            ExtraKeyId.DQUOTE -> return applyModifiersToChar('"', ctrlActive, altActive)
            ExtraKeyId.SQUOTE -> return applyModifiersToChar('\'', ctrlActive, altActive)
            ExtraKeyId.EQUALS -> return applyModifiersToChar('=', ctrlActive, altActive)
            ExtraKeyId.LPAREN -> return applyModifiersToChar('(', ctrlActive, altActive)
            ExtraKeyId.RPAREN -> return applyModifiersToChar(')', ctrlActive, altActive)
            ExtraKeyId.LBRACKET -> return applyModifiersToChar('[', ctrlActive, altActive)
            ExtraKeyId.RBRACKET -> return applyModifiersToChar(']', ctrlActive, altActive)
            ExtraKeyId.LBRACE -> return applyModifiersToChar('{', ctrlActive, altActive)
            ExtraKeyId.RBRACE -> return applyModifiersToChar('}', ctrlActive, altActive)
            ExtraKeyId.CTRL_C -> "\u0003"
            ExtraKeyId.CTRL_D -> "\u0004"
            ExtraKeyId.CTRL,
            ExtraKeyId.ALT,
            ExtraKeyId.SCROLL_LOCK,
            ExtraKeyId.URLS,
            ExtraKeyId.PASTE,
            ExtraKeyId.INPUT_MODE,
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
     * Encodes a printable character or ASCII symbol with optional Ctrl / Alt modifiers.
     */
    fun applyModifiersToChar(
        ch: Char,
        ctrlActive: Boolean,
        altActive: Boolean,
    ): String {
        val encodedChar: Char = if (ctrlActive) {
            when (ch) {
                in 'a'..'z' -> (ch.code - 'a'.code + 1).toChar()
                in 'A'..'Z' -> (ch.code - 'A'.code + 1).toChar()
                '[' -> '\u001B'
                '\\' -> '\u001C'
                ']' -> '\u001D'
                '^', '~' -> '\u001E'
                '/', '_' -> '\u001F'
                ' ' -> '\u0000'
                '?' -> '\u007F'
                else -> ch
            }
        } else {
            ch
        }
        return if (altActive) "\u001B$encodedChar" else encodedChar.toString()
    }

    private fun modifierParam(ctrlActive: Boolean, altActive: Boolean): Int {
        var mod = 1
        if (altActive) mod += 2
        if (ctrlActive) mod += 4
        return mod
    }

    private fun modifierArrow(direction: Char, ctrlActive: Boolean, altActive: Boolean): String {
        val mod = modifierParam(ctrlActive, altActive)
        return if (mod == 1) "\u001B[$direction" else "\u001B[1;$mod$direction"
    }

    private fun modifierTilde(code: Int, ctrlActive: Boolean, altActive: Boolean): String {
        val mod = modifierParam(ctrlActive, altActive)
        return if (mod == 1) "\u001B[$code~" else "\u001B[$code;$mod~"
    }
}
