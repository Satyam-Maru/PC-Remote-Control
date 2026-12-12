package com.moj.remotecontrol.domain.gesture

import com.moj.remotecontrol.core.model.TrackpadSettings
import kotlin.math.hypot
import kotlin.math.min

/**
 * Smooths raw touch deltas using:
 * 1. Displacement-preserving adaptive EMA smoothing (removes capacitive finger wobble while
 *    keeping fast flicks at 0-lag alpha = 1.0).
 * 2. EMA-smoothed velocity for jitter-free pointer acceleration.
 * 3. Sub-pixel residual accumulation into discrete HID integer steps.
 */
class PointerMotionFilter(
    private val scrollScaleFactor: Float = 0.032f
) {
    private var rawTargetX: Float = 0f
    private var rawTargetY: Float = 0f
    private var filteredX: Float = 0f
    private var filteredY: Float = 0f

    private var residualMoveX: Float = 0f
    private var residualMoveY: Float = 0f
    private var residualScrollV: Float = 0f
    private var residualScrollH: Float = 0f
    private var smoothedSpeedPxPerSec: Float = 0f

    fun processMove(
        rawDx: Float,
        rawDy: Float,
        dtMs: Long,
        settings: TrackpadSettings
    ): Pair<Int, Int> {
        if (rawDx == 0f && rawDy == 0f) return 0 to 0

        val clampedDtSec = dtMs.coerceIn(3L, 50L) / 1000f
        val instantSpeed = hypot(rawDx, rawDy) / clampedDtSec
        smoothedSpeedPxPerSec = if (smoothedSpeedPxPerSec == 0f) {
            instantSpeed
        } else {
            SPEED_EMA_ALPHA * instantSpeed + (1f - SPEED_EMA_ALPHA) * smoothedSpeedPxPerSec
        }

        // Displacement-preserving adaptive low-pass filter to eliminate capacitive touch jitter.
        rawTargetX += rawDx
        rawTargetY += rawDy
        val posAlpha = computePositionAlpha(smoothedSpeedPxPerSec)
        val prevFilteredX = filteredX
        val prevFilteredY = filteredY
        filteredX += posAlpha * (rawTargetX - filteredX)
        filteredY += posAlpha * (rawTargetY - filteredY)

        val smoothDx = filteredX - prevFilteredX
        val smoothDy = filteredY - prevFilteredY

        val gain = computePointerGain(settings)
        residualMoveX += smoothDx * gain
        residualMoveY += smoothDy * gain

        val outX = residualMoveX.toInt()
        val outY = residualMoveY.toInt()
        residualMoveX -= outX
        residualMoveY -= outY

        return outX to outY
    }

    fun processScroll(
        rawDx: Float,
        rawDy: Float,
        settings: TrackpadSettings
    ): Pair<Int, Int> {
        if (rawDx == 0f && rawDy == 0f) return 0 to 0

        val directionSign = if (settings.naturalScrolling) 1f else -1f
        val scale = scrollScaleFactor * settings.scrollSensitivity

        // On Windows HID Wheel: positive = scroll up, negative = scroll down.
        residualScrollV += rawDy * scale * directionSign
        residualScrollH += rawDx * scale * (-directionSign)

        val outV = residualScrollV.toInt()
        val outH = residualScrollH.toInt()
        residualScrollV -= outV
        residualScrollH -= outH

        return outV to outH
    }

    fun resetMoveResiduals() {
        rawTargetX = 0f
        rawTargetY = 0f
        filteredX = 0f
        filteredY = 0f
        residualMoveX = 0f
        residualMoveY = 0f
        smoothedSpeedPxPerSec = 0f
    }

    fun resetScrollResiduals() {
        residualScrollV = 0f
        residualScrollH = 0f
    }

    fun resetAll() {
        resetMoveResiduals()
        resetScrollResiduals()
    }

    private fun computePositionAlpha(speedPxPerSec: Float): Float {
        // Low speeds get smooth jitter rejection (~0.55); medium-to-fast speeds approach 1.0 (zero lag).
        val t = ((speedPxPerSec - 80f) / 480f).coerceIn(0f, 1f)
        return MIN_POS_ALPHA + t * (1f - MIN_POS_ALPHA)
    }

    private fun computePointerGain(settings: TrackpadSettings): Float {
        if (!settings.pointerAcceleration) {
            return settings.pointerSensitivity
        }
        // Mild curve that pairs naturally with Windows' built-in mouse acceleration without double-spiking.
        val accelMultiplier = 0.85f + 0.35f * min(smoothedSpeedPxPerSec / 1000f, 1.7f)
        return settings.pointerSensitivity * accelMultiplier
    }

    private companion object {
        const val SPEED_EMA_ALPHA = 0.25f
        const val MIN_POS_ALPHA = 0.55f
    }
}
