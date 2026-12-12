package com.moj.remotecontrol.core.model

/**
 * User-configurable trackpad behavior persisted locally.
 */
data class TrackpadSettings(
    val pointerSensitivity: Float = DEFAULT_POINTER_SENSITIVITY,
    val scrollSensitivity: Float = DEFAULT_SCROLL_SENSITIVITY,
    val cursorSmoothing: Float = DEFAULT_CURSOR_SMOOTHING,
    val pointerAcceleration: Boolean = true,
    val naturalScrolling: Boolean = false,
    val tapToClick: Boolean = true,
    val tapAndDrag: Boolean = true,
    val twoFingerRightClick: Boolean = true,
    val hapticFeedback: Boolean = true
) {
    companion object {
        const val MIN_POINTER_SENSITIVITY = 0.4f
        const val MAX_POINTER_SENSITIVITY = 3.0f
        const val DEFAULT_POINTER_SENSITIVITY = 1.25f

        const val MIN_SCROLL_SENSITIVITY = 0.25f
        const val MAX_SCROLL_SENSITIVITY = 2.5f
        const val DEFAULT_SCROLL_SENSITIVITY = 0.80f

        const val MIN_CURSOR_SMOOTHING = 0.0f
        const val MAX_CURSOR_SMOOTHING = 1.0f
        const val DEFAULT_CURSOR_SMOOTHING = 0.60f
    }
}
