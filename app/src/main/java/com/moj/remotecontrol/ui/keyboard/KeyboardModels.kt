package com.moj.remotecontrol.ui.keyboard

import com.moj.remotecontrol.bluetooth.hid.HidKeyCode

enum class KeyboardPage(val label: String) {
    LETTERS("ABC"),
    SYMBOLS("#+="),
    FUNCTION_NAV("Fn")
}

data class QuickShortcut(
    val label: String,
    val keyCode: Byte,
    val modifiersMask: Int = HidKeyCode.MOD_NONE
)

data class ModifierSpec(
    val label: String,
    val mask: Int
)

sealed interface KeyAction {
    data class HidKey(
        val keyCode: Byte,
        val baseModifiers: Int = HidKeyCode.MOD_NONE,
        val repeatable: Boolean = false
    ) : KeyAction

    data object ToggleShift : KeyAction
    data class SwitchPage(val page: KeyboardPage) : KeyAction
}

data class KeySpec(
    val label: String,
    val shiftedLabel: String? = null,
    val weight: Float = 1f,
    val accent: Boolean = false,
    val action: KeyAction
)

object KeyboardLayouts {

    val QUICK_SHORTCUTS = listOf(
        QuickShortcut("Alt+Tab", HidKeyCode.TAB, HidKeyCode.MOD_LEFT_ALT),
        QuickShortcut("Win+D", HidKeyCode.D, HidKeyCode.MOD_LEFT_GUI),
        QuickShortcut("Ctrl+C", HidKeyCode.C, HidKeyCode.MOD_LEFT_CTRL),
        QuickShortcut("Ctrl+V", HidKeyCode.V, HidKeyCode.MOD_LEFT_CTRL),
        QuickShortcut("Ctrl+Z", HidKeyCode.Z, HidKeyCode.MOD_LEFT_CTRL),
        QuickShortcut("Ctrl+A", HidKeyCode.A, HidKeyCode.MOD_LEFT_CTRL),
        QuickShortcut("Esc", HidKeyCode.ESCAPE),
        QuickShortcut("PrtSc", HidKeyCode.PRINT_SCREEN)
    )

    val MODIFIERS = listOf(
        ModifierSpec("Ctrl", HidKeyCode.MOD_LEFT_CTRL),
        ModifierSpec("Alt", HidKeyCode.MOD_LEFT_ALT),
        ModifierSpec("Shift", HidKeyCode.MOD_LEFT_SHIFT),
        ModifierSpec("Win", HidKeyCode.MOD_LEFT_GUI)
    )

    private fun letterKey(label: String, keyCode: Byte) = KeySpec(
        label = label,
        shiftedLabel = label.uppercase(),
        action = KeyAction.HidKey(keyCode)
    )

    private fun symbolKey(label: String, keyCode: Byte, shifted: Boolean = false) = KeySpec(
        label = label,
        action = KeyAction.HidKey(
            keyCode = keyCode,
            baseModifiers = if (shifted) HidKeyCode.MOD_LEFT_SHIFT else HidKeyCode.MOD_NONE
        )
    )

    private fun specialKey(
        label: String,
        keyCode: Byte,
        weight: Float = 1f,
        accent: Boolean = false,
        repeatable: Boolean = false
    ) = KeySpec(
        label = label,
        weight = weight,
        accent = accent,
        action = KeyAction.HidKey(keyCode = keyCode, repeatable = repeatable)
    )

    private fun bottomControlRow(switchKey: KeySpec): List<KeySpec> = listOf(
        switchKey,
        specialKey("↑", HidKeyCode.UP_ARROW, weight = 0.85f, repeatable = true),
        specialKey("↓", HidKeyCode.DOWN_ARROW, weight = 0.85f, repeatable = true),
        specialKey("Space", HidKeyCode.SPACE, weight = 4.3f, repeatable = true),
        specialKey("←", HidKeyCode.LEFT_ARROW, weight = 0.85f, repeatable = true),
        specialKey("→", HidKeyCode.RIGHT_ARROW, weight = 0.85f, repeatable = true),
        specialKey("⏎", HidKeyCode.ENTER, weight = 1.3f, accent = true)
    )

    val LETTERS_ROWS: List<List<KeySpec>> = listOf(
        listOf(
            KeySpec("1", "!", action = KeyAction.HidKey(HidKeyCode.NUM_1)),
            KeySpec("2", "@", action = KeyAction.HidKey(HidKeyCode.NUM_2)),
            KeySpec("3", "#", action = KeyAction.HidKey(HidKeyCode.NUM_3)),
            KeySpec("4", "$", action = KeyAction.HidKey(HidKeyCode.NUM_4)),
            KeySpec("5", "%", action = KeyAction.HidKey(HidKeyCode.NUM_5)),
            KeySpec("6", "^", action = KeyAction.HidKey(HidKeyCode.NUM_6)),
            KeySpec("7", "&", action = KeyAction.HidKey(HidKeyCode.NUM_7)),
            KeySpec("8", "*", action = KeyAction.HidKey(HidKeyCode.NUM_8)),
            KeySpec("9", "(", action = KeyAction.HidKey(HidKeyCode.NUM_9)),
            KeySpec("0", ")", action = KeyAction.HidKey(HidKeyCode.NUM_0))
        ),
        listOf(
            letterKey("q", HidKeyCode.Q),
            letterKey("w", HidKeyCode.W),
            letterKey("e", HidKeyCode.E),
            letterKey("r", HidKeyCode.R),
            letterKey("t", HidKeyCode.T),
            letterKey("y", HidKeyCode.Y),
            letterKey("u", HidKeyCode.U),
            letterKey("i", HidKeyCode.I),
            letterKey("o", HidKeyCode.O),
            letterKey("p", HidKeyCode.P)
        ),
        listOf(
            letterKey("a", HidKeyCode.A),
            letterKey("s", HidKeyCode.S),
            letterKey("d", HidKeyCode.D),
            letterKey("f", HidKeyCode.F),
            letterKey("g", HidKeyCode.G),
            letterKey("h", HidKeyCode.H),
            letterKey("j", HidKeyCode.J),
            letterKey("k", HidKeyCode.K),
            letterKey("l", HidKeyCode.L)
        ),
        listOf(
            KeySpec("⇧", weight = 1.4f, accent = true, action = KeyAction.ToggleShift),
            letterKey("z", HidKeyCode.Z),
            letterKey("x", HidKeyCode.X),
            letterKey("c", HidKeyCode.C),
            letterKey("v", HidKeyCode.V),
            letterKey("b", HidKeyCode.B),
            letterKey("n", HidKeyCode.N),
            letterKey("m", HidKeyCode.M),
            specialKey("⌫", HidKeyCode.BACKSPACE, weight = 1.4f, accent = true, repeatable = true)
        ),
        bottomControlRow(
            KeySpec("#+=", weight = 1.0f, accent = true, action = KeyAction.SwitchPage(KeyboardPage.SYMBOLS))
        )
    )

    val SYMBOLS_ROWS: List<List<KeySpec>> = listOf(
        listOf(
            symbolKey("!", HidKeyCode.NUM_1, shifted = true),
            symbolKey("@", HidKeyCode.NUM_2, shifted = true),
            symbolKey("#", HidKeyCode.NUM_3, shifted = true),
            symbolKey("$", HidKeyCode.NUM_4, shifted = true),
            symbolKey("%", HidKeyCode.NUM_5, shifted = true),
            symbolKey("^", HidKeyCode.NUM_6, shifted = true),
            symbolKey("&", HidKeyCode.NUM_7, shifted = true),
            symbolKey("*", HidKeyCode.NUM_8, shifted = true),
            symbolKey("(", HidKeyCode.NUM_9, shifted = true),
            symbolKey(")", HidKeyCode.NUM_0, shifted = true)
        ),
        listOf(
            symbolKey("-", HidKeyCode.MINUS),
            symbolKey("_", HidKeyCode.MINUS, shifted = true),
            symbolKey("=", HidKeyCode.EQUALS),
            symbolKey("+", HidKeyCode.EQUALS, shifted = true),
            symbolKey("[", HidKeyCode.LEFT_BRACKET),
            symbolKey("]", HidKeyCode.RIGHT_BRACKET),
            symbolKey("{", HidKeyCode.LEFT_BRACKET, shifted = true),
            symbolKey("}", HidKeyCode.RIGHT_BRACKET, shifted = true),
            symbolKey("\\", HidKeyCode.BACKSLASH),
            symbolKey("|", HidKeyCode.BACKSLASH, shifted = true)
        ),
        listOf(
            symbolKey(";", HidKeyCode.SEMICOLON),
            symbolKey(":", HidKeyCode.SEMICOLON, shifted = true),
            symbolKey("'", HidKeyCode.APOSTROPHE),
            symbolKey("\"", HidKeyCode.APOSTROPHE, shifted = true),
            symbolKey(",", HidKeyCode.COMMA),
            symbolKey(".", HidKeyCode.PERIOD),
            symbolKey("<", HidKeyCode.COMMA, shifted = true),
            symbolKey(">", HidKeyCode.PERIOD, shifted = true),
            symbolKey("/", HidKeyCode.SLASH),
            symbolKey("?", HidKeyCode.SLASH, shifted = true)
        ),
        listOf(
            KeySpec("Fn", weight = 1.2f, accent = true, action = KeyAction.SwitchPage(KeyboardPage.FUNCTION_NAV)),
            symbolKey("`", HidKeyCode.GRAVE),
            symbolKey("~", HidKeyCode.GRAVE, shifted = true),
            specialKey("Tab", HidKeyCode.TAB, weight = 1.2f, accent = true),
            specialKey("Home", HidKeyCode.HOME, weight = 1.3f),
            specialKey("End", HidKeyCode.END, weight = 1.2f),
            specialKey("Del", HidKeyCode.DELETE, weight = 1.2f, repeatable = true),
            specialKey("⌫", HidKeyCode.BACKSPACE, weight = 1.4f, accent = true, repeatable = true)
        ),
        bottomControlRow(
            KeySpec("ABC", weight = 1.0f, accent = true, action = KeyAction.SwitchPage(KeyboardPage.LETTERS))
        )
    )

    val FUNCTION_NAV_ROWS: List<List<KeySpec>> = listOf(
        listOf(
            specialKey("F1", HidKeyCode.F1),
            specialKey("F2", HidKeyCode.F2),
            specialKey("F3", HidKeyCode.F3),
            specialKey("F4", HidKeyCode.F4),
            specialKey("F5", HidKeyCode.F5),
            specialKey("F6", HidKeyCode.F6)
        ),
        listOf(
            specialKey("F7", HidKeyCode.F7),
            specialKey("F8", HidKeyCode.F8),
            specialKey("F9", HidKeyCode.F9),
            specialKey("F10", HidKeyCode.F10),
            specialKey("F11", HidKeyCode.F11),
            specialKey("F12", HidKeyCode.F12)
        ),
        listOf(
            specialKey("Esc", HidKeyCode.ESCAPE, accent = true),
            specialKey("Tab", HidKeyCode.TAB, accent = true),
            specialKey("Ins", HidKeyCode.INSERT),
            specialKey("Del", HidKeyCode.DELETE, repeatable = true),
            specialKey("Home", HidKeyCode.HOME),
            specialKey("End", HidKeyCode.END)
        ),
        listOf(
            specialKey("PgUp", HidKeyCode.PAGE_UP, repeatable = true),
            specialKey("PgDn", HidKeyCode.PAGE_DOWN, repeatable = true),
            specialKey("PrtSc", HidKeyCode.PRINT_SCREEN),
            specialKey("Caps", HidKeyCode.CAPS_LOCK),
            specialKey("⏎", HidKeyCode.ENTER, accent = true),
            specialKey("⌫", HidKeyCode.BACKSPACE, accent = true, repeatable = true)
        ),
        bottomControlRow(
            KeySpec("ABC", weight = 1.0f, accent = true, action = KeyAction.SwitchPage(KeyboardPage.LETTERS))
        )
    )

    fun rowsForPage(page: KeyboardPage): List<List<KeySpec>> = when (page) {
        KeyboardPage.LETTERS -> LETTERS_ROWS
        KeyboardPage.SYMBOLS -> SYMBOLS_ROWS
        KeyboardPage.FUNCTION_NAV -> FUNCTION_NAV_ROWS
    }
}
