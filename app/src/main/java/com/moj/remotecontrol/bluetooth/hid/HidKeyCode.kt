package com.moj.remotecontrol.bluetooth.hid

/**
 * USB/Bluetooth HID Usage Page 0x07 (Keyboard/Keypad) modifier masks, key codes,
 * and US-QWERTY character-to-keystroke mapping matching [HidDescriptor.REPORT_ID_KEYBOARD].
 */
object HidKeyCode {
    // Modifier bitmasks (Report byte 0)
    const val MOD_NONE: Int = 0x00
    const val MOD_LEFT_CTRL: Int = 0x01
    const val MOD_LEFT_SHIFT: Int = 0x02
    const val MOD_LEFT_ALT: Int = 0x04
    const val MOD_LEFT_GUI: Int = 0x08 // Windows key
    const val MOD_RIGHT_CTRL: Int = 0x10
    const val MOD_RIGHT_SHIFT: Int = 0x20
    const val MOD_RIGHT_ALT: Int = 0x40
    const val MOD_RIGHT_GUI: Int = 0x80

    // Letters (A-Z: 0x04..0x1D)
    const val A: Byte = 0x04
    const val B: Byte = 0x05
    const val C: Byte = 0x06
    const val D: Byte = 0x07
    const val E: Byte = 0x08
    const val F: Byte = 0x09
    const val G: Byte = 0x0A
    const val H: Byte = 0x0B
    const val I: Byte = 0x0C
    const val J: Byte = 0x0D
    const val K: Byte = 0x0E
    const val L: Byte = 0x0F
    const val M: Byte = 0x10
    const val N: Byte = 0x11
    const val O: Byte = 0x12
    const val P: Byte = 0x13
    const val Q: Byte = 0x14
    const val R: Byte = 0x15
    const val S: Byte = 0x16
    const val T: Byte = 0x17
    const val U: Byte = 0x18
    const val V: Byte = 0x19
    const val W: Byte = 0x1A
    const val X: Byte = 0x1B
    const val Y: Byte = 0x1C
    const val Z: Byte = 0x1D

    // Number row (1-9, 0: 0x1E..0x27)
    const val NUM_1: Byte = 0x1E
    const val NUM_2: Byte = 0x1F
    const val NUM_3: Byte = 0x20
    const val NUM_4: Byte = 0x21
    const val NUM_5: Byte = 0x22
    const val NUM_6: Byte = 0x23
    const val NUM_7: Byte = 0x24
    const val NUM_8: Byte = 0x25
    const val NUM_9: Byte = 0x26
    const val NUM_0: Byte = 0x27

    // Control & whitespace
    const val ENTER: Byte = 0x28
    const val ESCAPE: Byte = 0x29
    const val BACKSPACE: Byte = 0x2A
    const val TAB: Byte = 0x2B
    const val SPACE: Byte = 0x2C

    // Punctuation
    const val MINUS: Byte = 0x2D
    const val EQUALS: Byte = 0x2E
    const val LEFT_BRACKET: Byte = 0x2F
    const val RIGHT_BRACKET: Byte = 0x30
    const val BACKSLASH: Byte = 0x31
    const val SEMICOLON: Byte = 0x33
    const val APOSTROPHE: Byte = 0x34
    const val GRAVE: Byte = 0x35
    const val COMMA: Byte = 0x36
    const val PERIOD: Byte = 0x37
    const val SLASH: Byte = 0x38
    const val CAPS_LOCK: Byte = 0x39

    // Function keys
    const val F1: Byte = 0x3A
    const val F2: Byte = 0x3B
    const val F3: Byte = 0x3C
    const val F4: Byte = 0x3D
    const val F5: Byte = 0x3E
    const val F6: Byte = 0x3F
    const val F7: Byte = 0x40
    const val F8: Byte = 0x41
    const val F9: Byte = 0x42
    const val F10: Byte = 0x43
    const val F11: Byte = 0x44
    const val F12: Byte = 0x45

    // Navigation & system
    const val PRINT_SCREEN: Byte = 0x46
    const val INSERT: Byte = 0x49
    const val HOME: Byte = 0x4A
    const val PAGE_UP: Byte = 0x4B
    const val DELETE: Byte = 0x4C
    const val END: Byte = 0x4D
    const val PAGE_DOWN: Byte = 0x4E
    const val RIGHT_ARROW: Byte = 0x4F
    const val LEFT_ARROW: Byte = 0x50
    const val DOWN_ARROW: Byte = 0x51
    const val UP_ARROW: Byte = 0x52
}

data class HidKeyStroke(
    val keyCode: Byte,
    val modifiersMask: Int = HidKeyCode.MOD_NONE
)

/**
 * Maps characters and text strings into sequences of US-QWERTY [HidKeyStroke]s.
 */
object HidKeyMapper {

    private val shiftedSymbols: Map<Char, Byte> = mapOf(
        '!' to HidKeyCode.NUM_1,
        '@' to HidKeyCode.NUM_2,
        '#' to HidKeyCode.NUM_3,
        '$' to HidKeyCode.NUM_4,
        '%' to HidKeyCode.NUM_5,
        '^' to HidKeyCode.NUM_6,
        '&' to HidKeyCode.NUM_7,
        '*' to HidKeyCode.NUM_8,
        '(' to HidKeyCode.NUM_9,
        ')' to HidKeyCode.NUM_0,
        '_' to HidKeyCode.MINUS,
        '+' to HidKeyCode.EQUALS,
        '{' to HidKeyCode.LEFT_BRACKET,
        '}' to HidKeyCode.RIGHT_BRACKET,
        '|' to HidKeyCode.BACKSLASH,
        ':' to HidKeyCode.SEMICOLON,
        '"' to HidKeyCode.APOSTROPHE,
        '~' to HidKeyCode.GRAVE,
        '<' to HidKeyCode.COMMA,
        '>' to HidKeyCode.PERIOD,
        '?' to HidKeyCode.SLASH
    )

    private val unshiftedSymbols: Map<Char, Byte> = mapOf(
        ' ' to HidKeyCode.SPACE,
        '\n' to HidKeyCode.ENTER,
        '\t' to HidKeyCode.TAB,
        '-' to HidKeyCode.MINUS,
        '=' to HidKeyCode.EQUALS,
        '[' to HidKeyCode.LEFT_BRACKET,
        ']' to HidKeyCode.RIGHT_BRACKET,
        '\\' to HidKeyCode.BACKSLASH,
        ';' to HidKeyCode.SEMICOLON,
        '\'' to HidKeyCode.APOSTROPHE,
        '`' to HidKeyCode.GRAVE,
        ',' to HidKeyCode.COMMA,
        '.' to HidKeyCode.PERIOD,
        '/' to HidKeyCode.SLASH
    )

    fun charToKeyStroke(ch: Char): HidKeyStroke? {
        return when (ch) {
            in 'a'..'z' -> HidKeyStroke(
                keyCode = (HidKeyCode.A + (ch - 'a')).toByte(),
                modifiersMask = HidKeyCode.MOD_NONE
            )

            in 'A'..'Z' -> HidKeyStroke(
                keyCode = (HidKeyCode.A + (ch - 'A')).toByte(),
                modifiersMask = HidKeyCode.MOD_LEFT_SHIFT
            )

            in '1'..'9' -> HidKeyStroke(
                keyCode = (HidKeyCode.NUM_1 + (ch - '1')).toByte(),
                modifiersMask = HidKeyCode.MOD_NONE
            )

            '0' -> HidKeyStroke(
                keyCode = HidKeyCode.NUM_0,
                modifiersMask = HidKeyCode.MOD_NONE
            )

            else -> {
                shiftedSymbols[ch]?.let { code ->
                    HidKeyStroke(keyCode = code, modifiersMask = HidKeyCode.MOD_LEFT_SHIFT)
                } ?: unshiftedSymbols[ch]?.let { code ->
                    HidKeyStroke(keyCode = code, modifiersMask = HidKeyCode.MOD_NONE)
                }
            }
        }
    }

    fun textToKeyStrokes(text: String): List<HidKeyStroke> =
        text.mapNotNull(::charToKeyStroke)
}
