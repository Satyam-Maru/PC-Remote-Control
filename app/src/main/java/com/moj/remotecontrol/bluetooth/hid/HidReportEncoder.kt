package com.moj.remotecontrol.bluetooth.hid

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Encodes [HidReport] instances into byte payloads matching [HidDescriptor].
 * Note: Android's `BluetoothHidDevice.sendReport(device, reportId, data)` prepends
 * the Report ID automatically, so encoded arrays exclude the Report ID byte.
 */
@Singleton
class HidReportEncoder @Inject constructor() {

    fun encode(report: HidReport): ByteArray = when (report) {
        is HidReport.Mouse -> encodeMouse(report)
        is HidReport.Keyboard -> encodeKeyboard(report)
    }

    private fun encodeMouse(report: HidReport.Mouse): ByteArray {
        return byteArrayOf(
            (report.buttonsMask and BUTTON_MASK_3_BUTTONS).toByte(),
            report.deltaX.coerceIn(AXIS_MIN, AXIS_MAX).toByte(),
            report.deltaY.coerceIn(AXIS_MIN, AXIS_MAX).toByte(),
            report.verticalScroll.coerceIn(AXIS_MIN, AXIS_MAX).toByte(),
            report.horizontalScroll.coerceIn(AXIS_MIN, AXIS_MAX).toByte()
        )
    }

    private fun encodeKeyboard(report: HidReport.Keyboard): ByteArray {
        val bytes = ByteArray(HidDescriptor.KEYBOARD_REPORT_BYTE_COUNT)
        bytes[0] = (report.modifiersMask and 0xFF).toByte()
        bytes[1] = 0x00 // Reserved byte
        val copyCount = minOf(report.keyCodes.size, 6)
        for (i in 0 until copyCount) {
            bytes[2 + i] = report.keyCodes[i]
        }
        return bytes
    }

    companion object {
        const val AXIS_MIN = -127
        const val AXIS_MAX = 127
        private const val BUTTON_MASK_3_BUTTONS = 0x07
    }
}
