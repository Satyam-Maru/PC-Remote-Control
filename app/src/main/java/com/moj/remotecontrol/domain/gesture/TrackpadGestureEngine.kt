package com.moj.remotecontrol.domain.gesture

import com.moj.remotecontrol.core.model.MouseButton
import com.moj.remotecontrol.core.model.TrackpadSettings
import kotlin.math.hypot

/**
 * Pure Kotlin state machine translating multi-touch trackpad events into [TrackpadAction]s.
 *
 * Supported gestures:
 * - Single-finger move (with sub-pixel smoothing & pointer acceleration)
 * - Single-finger tap-to-click
 * - Double-tap (two rapid taps)
 * - Tap-and-drag (tap, lift, quick second press + move holds Left button until release)
 * - Two-finger tap -> Right-click
 * - Two-finger drag -> Vertical & horizontal scrolling
 */
class TrackpadGestureEngine(
    private val config: TrackpadGestureConfig = TrackpadGestureConfig(),
    private val motionFilter: PointerMotionFilter = PointerMotionFilter(config.scrollScaleFactor),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private enum class GestureState {
        IDLE,
        SINGLE_DOWN,
        SINGLE_MOVING,
        TAP_DRAG_CANDIDATE,
        TAP_DRAGGING,
        TWO_FINGER_CANDIDATE,
        TWO_FINGER_SCROLLING,
        COOLDOWN
    }

    private var state: GestureState = GestureState.IDLE
    private var gestureStartTimeMs: Long = 0L
    private var lastSingleTapTimeMs: Long = 0L
    private var lastEventTimeMs: Long = 0L

    private var primaryPointerId: Int = -1
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var lastX: Float = 0f
    private var lastY: Float = 0f

    private var lastCentroidX: Float = 0f
    private var lastCentroidY: Float = 0f
    private var twoFingerDownCentroidX: Float = 0f
    private var twoFingerDownCentroidY: Float = 0f

    fun onPointerDown(
        pointerId: Int,
        x: Float,
        y: Float,
        activePointers: List<PointerPosition>,
        settings: TrackpadSettings,
        eventTimeMs: Long = clock()
    ): List<TrackpadAction> {
        lastEventTimeMs = eventTimeMs

        return when (activePointers.size) {
            1 -> {
                primaryPointerId = pointerId
                downX = x
                downY = y
                lastX = x
                lastY = y
                gestureStartTimeMs = eventTimeMs
                motionFilter.resetMoveResiduals()

                val isWithinDoubleTapWindow =
                    settings.tapToClick &&
                        settings.tapAndDrag &&
                        (eventTimeMs - lastSingleTapTimeMs) <= config.doubleTapWindowMs

                state = if (isWithinDoubleTapWindow) {
                    GestureState.TAP_DRAG_CANDIDATE
                } else {
                    GestureState.SINGLE_DOWN
                }
                emptyList()
            }

            2 -> {
                val (cx, cy) = centroid(activePointers)
                twoFingerDownCentroidX = cx
                twoFingerDownCentroidY = cy
                lastCentroidX = cx
                lastCentroidY = cy
                motionFilter.resetScrollResiduals()

                // If a tap-drag was already holding the left button, release it cleanly.
                val actions = mutableListOf<TrackpadAction>()
                if (state == GestureState.TAP_DRAGGING) {
                    actions += TrackpadAction.ButtonUp(MouseButton.LEFT)
                }

                state = if (
                    state == GestureState.SINGLE_DOWN ||
                    state == GestureState.TAP_DRAG_CANDIDATE ||
                    state == GestureState.IDLE
                ) {
                    gestureStartTimeMs = eventTimeMs
                    GestureState.TWO_FINGER_CANDIDATE
                } else {
                    // Second finger added after already moving cursor -> allow immediate scroll
                    GestureState.TWO_FINGER_SCROLLING
                }
                actions
            }

            else -> {
                val actions = mutableListOf<TrackpadAction>()
                if (state == GestureState.TAP_DRAGGING) {
                    actions += TrackpadAction.ButtonUp(MouseButton.LEFT)
                }
                state = GestureState.COOLDOWN
                actions
            }
        }
    }

    fun onPointerMove(
        activePointers: List<PointerPosition>,
        settings: TrackpadSettings,
        eventTimeMs: Long = clock()
    ): List<TrackpadAction> {
        if (activePointers.isEmpty()) return emptyList()
        val dtMs = (eventTimeMs - lastEventTimeMs).coerceAtLeast(1L)
        lastEventTimeMs = eventTimeMs

        return when (state) {
            GestureState.IDLE,
            GestureState.COOLDOWN -> emptyList()

            GestureState.SINGLE_DOWN,
            GestureState.TAP_DRAG_CANDIDATE -> {
                if (activePointers.size != 1) return emptyList()
                val pointer = activePointers.first()
                val totalDistance = hypot(pointer.x - downX, pointer.y - downY)
                if (totalDistance < config.touchSlopPx) {
                    return emptyList()
                }

                val actions = mutableListOf<TrackpadAction>()
                if (state == GestureState.TAP_DRAG_CANDIDATE) {
                    actions += TrackpadAction.ButtonDown(MouseButton.LEFT)
                    state = GestureState.TAP_DRAGGING
                } else {
                    state = GestureState.SINGLE_MOVING
                }

                // Trim the initial slop crossing so cursor motion starts smoothly with zero jump.
                val excessRatio = (totalDistance - config.touchSlopPx) / totalDistance
                val dx = (pointer.x - downX) * excessRatio
                val dy = (pointer.y - downY) * excessRatio
                lastX = pointer.x
                lastY = pointer.y

                emitMoveIfNonZero(dx, dy, dtMs, settings, actions)
                actions
            }

            GestureState.SINGLE_MOVING,
            GestureState.TAP_DRAGGING -> {
                if (activePointers.size != 1) return emptyList()
                val pointer = activePointers.firstOrNull { it.id == primaryPointerId }
                    ?: activePointers.first()
                val dx = pointer.x - lastX
                val dy = pointer.y - lastY
                lastX = pointer.x
                lastY = pointer.y

                val actions = mutableListOf<TrackpadAction>()
                emitMoveIfNonZero(dx, dy, dtMs, settings, actions)
                actions
            }

            GestureState.TWO_FINGER_CANDIDATE -> {
                if (activePointers.size < 2) return emptyList()
                val (cx, cy) = centroid(activePointers)
                val totalDistance = hypot(cx - twoFingerDownCentroidX, cy - twoFingerDownCentroidY)
                if (totalDistance < config.touchSlopPx) {
                    return emptyList()
                }

                state = GestureState.TWO_FINGER_SCROLLING
                val dx = cx - lastCentroidX
                val dy = cy - lastCentroidY
                lastCentroidX = cx
                lastCentroidY = cy

                val actions = mutableListOf<TrackpadAction>()
                emitScrollIfNonZero(dx, dy, settings, actions)
                actions
            }

            GestureState.TWO_FINGER_SCROLLING -> {
                if (activePointers.size < 2) return emptyList()
                val (cx, cy) = centroid(activePointers)
                val dx = cx - lastCentroidX
                val dy = cy - lastCentroidY
                lastCentroidX = cx
                lastCentroidY = cy

                val actions = mutableListOf<TrackpadAction>()
                emitScrollIfNonZero(dx, dy, settings, actions)
                actions
            }
        }
    }

    fun onPointerUp(
        pointerId: Int,
        remainingPointers: List<PointerPosition>,
        settings: TrackpadSettings,
        eventTimeMs: Long = clock()
    ): List<TrackpadAction> {
        lastEventTimeMs = eventTimeMs
        val elapsedMs = eventTimeMs - gestureStartTimeMs
        val actions = mutableListOf<TrackpadAction>()

        when (state) {
            GestureState.SINGLE_DOWN -> {
                if (remainingPointers.isEmpty()) {
                    if (settings.tapToClick && elapsedMs <= config.tapTimeoutMs) {
                        actions += TrackpadAction.Click(MouseButton.LEFT)
                        lastSingleTapTimeMs = eventTimeMs
                    }
                    resetToIdle()
                }
            }

            GestureState.TAP_DRAG_CANDIDATE -> {
                if (remainingPointers.isEmpty()) {
                    // Quick second tap without dragging completes a double-click.
                    if (settings.tapToClick && elapsedMs <= config.tapTimeoutMs) {
                        actions += TrackpadAction.Click(MouseButton.LEFT)
                    }
                    lastSingleTapTimeMs = 0L
                    resetToIdle()
                }
            }

            GestureState.TAP_DRAGGING -> {
                if (remainingPointers.isEmpty()) {
                    actions += TrackpadAction.ButtonUp(MouseButton.LEFT)
                    lastSingleTapTimeMs = 0L
                    resetToIdle()
                }
            }

            GestureState.SINGLE_MOVING -> {
                if (remainingPointers.isEmpty()) {
                    resetToIdle()
                }
            }

            GestureState.TWO_FINGER_CANDIDATE -> {
                if (remainingPointers.isEmpty()) {
                    if (settings.twoFingerRightClick && elapsedMs <= config.tapTimeoutMs) {
                        actions += TrackpadAction.Click(MouseButton.RIGHT)
                    }
                    resetToIdle()
                }
                // If 1 finger remains, stay in TWO_FINGER_CANDIDATE until the second finger lifts
                // (or enters cooldown if it drags) so two-finger tap works naturally.
            }

            GestureState.TWO_FINGER_SCROLLING -> {
                state = if (remainingPointers.isEmpty()) {
                    motionFilter.resetAll()
                    GestureState.IDLE
                } else {
                    GestureState.COOLDOWN
                }
            }

            GestureState.COOLDOWN,
            GestureState.IDLE -> {
                if (remainingPointers.isEmpty()) {
                    resetToIdle()
                }
            }
        }

        if (pointerId == primaryPointerId && remainingPointers.size == 1) {
            val remaining = remainingPointers.first()
            primaryPointerId = remaining.id
            lastX = remaining.x
            lastY = remaining.y
        }

        return actions
    }

    fun reset(): List<TrackpadAction> {
        val actions = mutableListOf<TrackpadAction>()
        if (state == GestureState.TAP_DRAGGING) {
            actions += TrackpadAction.ButtonUp(MouseButton.LEFT)
        }
        resetToIdle()
        return actions
    }

    private fun resetToIdle() {
        state = GestureState.IDLE
        primaryPointerId = -1
        motionFilter.resetAll()
    }

    private fun emitMoveIfNonZero(
        dx: Float,
        dy: Float,
        dtMs: Long,
        settings: TrackpadSettings,
        out: MutableList<TrackpadAction>
    ) {
        val (outX, outY) = motionFilter.processMove(dx, dy, dtMs, settings)
        if (outX != 0 || outY != 0) {
            out += TrackpadAction.Move(outX, outY)
        }
    }

    private fun emitScrollIfNonZero(
        dx: Float,
        dy: Float,
        settings: TrackpadSettings,
        out: MutableList<TrackpadAction>
    ) {
        val (outV, outH) = motionFilter.processScroll(dx, dy, settings)
        if (outV != 0 || outH != 0) {
            out += TrackpadAction.Scroll(vertical = outV, horizontal = outH)
        }
    }

    private fun centroid(pointers: List<PointerPosition>): Pair<Float, Float> {
        var sumX = 0f
        var sumY = 0f
        for (p in pointers) {
            sumX += p.x
            sumY += p.y
        }
        val count = pointers.size.coerceAtLeast(1)
        return (sumX / count) to (sumY / count)
    }
}
