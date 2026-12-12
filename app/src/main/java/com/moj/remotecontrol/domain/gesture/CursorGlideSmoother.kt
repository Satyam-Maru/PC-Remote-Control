package com.moj.remotecontrol.domain.gesture

import com.moj.remotecontrol.bluetooth.hid.HidReportEncoder
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Fixed-cadence leaky-integrator motion smoother.
 *
 * Smooths bursty touch or Bluetooth intervals into a steady per-tick cursor stream by:
 * - Buffering incoming movement deltas and draining a controlled fraction each tick.
 * - Bleeding a small fraction of stale backlog energy when smoothing is active, trading
 *   a bit of raw 1:1 displacement for jitter-free, non-rubber-banding cursor glide.
 */
class CursorGlideSmoother {

    private var bufX: Float = 0f
    private var bufY: Float = 0f
    private var residualX: Float = 0f
    private var residualY: Float = 0f

    fun pushDelta(dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        bufX += dx
        bufY += dy

        val magnitude = hypot(bufX, bufY)
        if (magnitude > MAX_BACKLOG_PX) {
            val scale = MAX_BACKLOG_PX / magnitude
            bufX *= scale
            bufY *= scale
        }
    }

    fun stepTick(smoothing: Float, isFingerDown: Boolean): Pair<Int, Int> {
        val s = smoothing.coerceIn(0f, 1f)
        if (s <= 0.01f) {
            val outX = bufX.toInt().coerceIn(HidReportEncoder.AXIS_MIN, HidReportEncoder.AXIS_MAX)
            val outY = bufY.toInt().coerceIn(HidReportEncoder.AXIS_MIN, HidReportEncoder.AXIS_MAX)
            bufX -= outX
            bufY -= outY
            residualX = 0f
            residualY = 0f
            if (abs(bufX) < 0.05f) bufX = 0f
            if (abs(bufY) < 0.05f) bufY = 0f
            return outX to outY
        }

        val drainFraction = if (isFingerDown) {
            1.0f - 0.62f * s
        } else {
            maxOf(0.68f, 1.0f - 0.35f * s)
        }
        val bleedFraction = if (isFingerDown) {
            0.14f * s
        } else {
            0.45f
        }

        val stepX = bufX * drainFraction
        val stepY = bufY * drainFraction

        bufX = (bufX - stepX) * (1f - bleedFraction)
        bufY = (bufY - stepY) * (1f - bleedFraction)

        residualX += stepX
        residualY += stepY

        val outX = residualX.toInt().coerceIn(HidReportEncoder.AXIS_MIN, HidReportEncoder.AXIS_MAX)
        val outY = residualY.toInt().coerceIn(HidReportEncoder.AXIS_MIN, HidReportEncoder.AXIS_MAX)
        residualX -= outX
        residualY -= outY

        if (!isFingerDown && hypot(bufX, bufY) < LIFT_SETTLE_THRESHOLD) {
            bufX = 0f
            bufY = 0f
            residualX = 0f
            residualY = 0f
        } else if (outX == 0 && outY == 0 && hypot(bufX, bufY) < IDLE_EPSILON) {
            bufX = 0f
            bufY = 0f
        }

        return outX to outY
    }

    fun hasPendingMotion(): Boolean =
        abs(bufX) >= IDLE_EPSILON ||
            abs(bufY) >= IDLE_EPSILON ||
            abs(residualX) >= 1f ||
            abs(residualY) >= 1f

    /**
     * Damps buffered deltas when the Bluetooth transport reports congestion so stale
     * motion does not accumulate into multi-second cursor lag.
     */
    fun onTransportCongested() {
        bufX *= CONGESTION_DECAY_FACTOR
        bufY *= CONGESTION_DECAY_FACTOR
        residualX *= CONGESTION_DECAY_FACTOR
        residualY *= CONGESTION_DECAY_FACTOR
        if (hypot(bufX, bufY) < LIFT_SETTLE_THRESHOLD) {
            clear()
        }
    }

    fun clear() {
        bufX = 0f
        bufY = 0f
        residualX = 0f
        residualY = 0f
    }

    private companion object {
        const val MAX_BACKLOG_PX = 160f
        const val LIFT_SETTLE_THRESHOLD = 1.25f
        const val IDLE_EPSILON = 0.25f
        const val CONGESTION_DECAY_FACTOR = 0.55f
    }
}
