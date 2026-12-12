package com.moj.remotecontrol.domain.gesture

import com.moj.remotecontrol.core.model.MouseButton

/**
 * Tuning constants for multi-touch gesture recognition.
 */
data class TrackpadGestureConfig(
    val tapTimeoutMs: Long = 220L,
    val doubleTapWindowMs: Long = 260L,
    val touchSlopPx: Float = 9f,
    val scrollScaleFactor: Float = 0.032f
)

/**
 * Snapshot of an active touch pointer in trackpad surface coordinates.
 */
data class PointerPosition(
    val id: Int,
    val x: Float,
    val y: Float
)

/**
 * High-level pointer actions emitted by [TrackpadGestureEngine].
 */
sealed interface TrackpadAction {
    data class Move(val dx: Int, val dy: Int) : TrackpadAction
    data class Scroll(val vertical: Int, val horizontal: Int) : TrackpadAction
    data class ButtonDown(val button: MouseButton) : TrackpadAction
    data class ButtonUp(val button: MouseButton) : TrackpadAction
    data class Click(val button: MouseButton) : TrackpadAction
}
