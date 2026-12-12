package com.moj.remotecontrol.bluetooth.hid

/**
 * Strongly typed HID input reports sent over the Bluetooth HID interrupt channel.
 */
sealed interface HidReport {
    val reportId: Int

    /**
     * Mouse movement, button state, and 2D wheel report (Report ID 1).
     */
    data class Mouse(
        val buttonsMask: Int = 0,
        val deltaX: Int = 0,
        val deltaY: Int = 0,
        val verticalScroll: Int = 0,
        val horizontalScroll: Int = 0
    ) : HidReport {
        override val reportId: Int = HidDescriptor.REPORT_ID_MOUSE
    }

    /**
     * Standard 6KRO keyboard report (Report ID 2) prepared for Phase 2.
     */
    data class Keyboard(
        val modifiersMask: Int = 0,
        val keyCodes: ByteArray = ByteArray(6)
    ) : HidReport {
        override val reportId: Int = HidDescriptor.REPORT_ID_KEYBOARD

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Keyboard) return false
            return modifiersMask == other.modifiersMask && keyCodes.contentEquals(other.keyCodes)
        }

        override fun hashCode(): Int {
            var result = modifiersMask
            result = 31 * result + keyCodes.contentHashCode()
            return result
        }
    }
}
