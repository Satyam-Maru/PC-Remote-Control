package com.moj.remotecontrol.bluetooth.hid

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HidDescriptorTest {

    @Test
    fun emptyReportForId_returnsExactByteCounts() {
        val mouseReport = HidDescriptor.emptyReportForId(HidDescriptor.REPORT_ID_MOUSE)
        val keyboardReport = HidDescriptor.emptyReportForId(HidDescriptor.REPORT_ID_KEYBOARD)
        val unknownReport = HidDescriptor.emptyReportForId(0x99)

        assertThat(mouseReport).hasLength(HidDescriptor.MOUSE_REPORT_BYTE_COUNT)
        assertThat(keyboardReport).hasLength(HidDescriptor.KEYBOARD_REPORT_BYTE_COUNT)
        assertThat(unknownReport).isNull()
    }

    @Test
    fun descriptorBytes_containsMouseAndKeyboardReportIds() {
        val bytes = HidDescriptor.DESCRIPTOR_BYTES
        assertThat(bytes.isNotEmpty()).isTrue()

        // Verify Report ID tag (0x85) appears for both Mouse (0x01) and Keyboard (0x02)
        val reportIdTag = 0x85.toByte()
        val foundIds = mutableListOf<Int>()
        for (i in 0 until bytes.size - 1) {
            if (bytes[i] == reportIdTag) {
                foundIds += bytes[i + 1].toInt() and 0xFF
            }
        }
        assertThat(foundIds).containsExactly(
            HidDescriptor.REPORT_ID_MOUSE,
            HidDescriptor.REPORT_ID_KEYBOARD
        ).inOrder()
    }
}
