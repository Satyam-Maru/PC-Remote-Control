package com.moj.remotecontrol.bluetooth.hid

import com.google.common.truth.Truth.assertThat
import com.moj.remotecontrol.core.model.MouseButton
import org.junit.Test

class HidReportEncoderTest {

    private val encoder = HidReportEncoder()

    @Test
    fun encodeMouse_encodesButtonsMovementAndScroll() {
        val report = HidReport.Mouse(
            buttonsMask = MouseButton.LEFT.bitMask or MouseButton.RIGHT.bitMask,
            deltaX = 42,
            deltaY = -15,
            verticalScroll = 3,
            horizontalScroll = -2
        )

        val bytes = encoder.encode(report)

        assertThat(bytes).hasLength(HidDescriptor.MOUSE_REPORT_BYTE_COUNT)
        assertThat(bytes[0]).isEqualTo(0x03.toByte())
        assertThat(bytes[1]).isEqualTo(42.toByte())
        assertThat(bytes[2]).isEqualTo((-15).toByte())
        assertThat(bytes[3]).isEqualTo(3.toByte())
        assertThat(bytes[4]).isEqualTo((-2).toByte())
    }

    @Test
    fun encodeMouse_clampsOutOfRangeAxesAndMasksExtraButtonBits() {
        val report = HidReport.Mouse(
            buttonsMask = 0xFF,
            deltaX = 500,
            deltaY = -500,
            verticalScroll = 200,
            horizontalScroll = -200
        )

        val bytes = encoder.encode(report)

        assertThat(bytes[0]).isEqualTo(0x07.toByte())
        assertThat(bytes[1]).isEqualTo(127.toByte())
        assertThat(bytes[2]).isEqualTo((-127).toByte())
        assertThat(bytes[3]).isEqualTo(127.toByte())
        assertThat(bytes[4]).isEqualTo((-127).toByte())
    }

    @Test
    fun encodeKeyboard_encodesModifiersReservedZeroAndKeys() {
        val report = HidReport.Keyboard(
            modifiersMask = 0x05,
            keyCodes = byteArrayOf(0x04, 0x05)
        )

        val bytes = encoder.encode(report)

        assertThat(bytes).hasLength(HidDescriptor.KEYBOARD_REPORT_BYTE_COUNT)
        assertThat(bytes[0]).isEqualTo(0x05.toByte())
        assertThat(bytes[1]).isEqualTo(0x00.toByte())
        assertThat(bytes[2]).isEqualTo(0x04.toByte())
        assertThat(bytes[3]).isEqualTo(0x05.toByte())
        assertThat(bytes[4]).isEqualTo(0x00.toByte())
    }
}
