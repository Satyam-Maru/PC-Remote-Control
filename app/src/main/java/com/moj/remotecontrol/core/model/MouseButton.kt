package com.moj.remotecontrol.core.model

/**
 * Standard 3-button mouse inputs mapped to HID button bitmasks.
 */
enum class MouseButton(val bitMask: Int) {
    LEFT(0x01),
    RIGHT(0x02),
    MIDDLE(0x04)
}
