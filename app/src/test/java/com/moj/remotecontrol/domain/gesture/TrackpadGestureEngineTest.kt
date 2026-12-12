package com.moj.remotecontrol.domain.gesture

import com.google.common.truth.Truth.assertThat
import com.moj.remotecontrol.core.model.MouseButton
import com.moj.remotecontrol.core.model.TrackpadSettings
import org.junit.Test

class TrackpadGestureEngineTest {

    private var nowMs = 1_000L
    private val config = TrackpadGestureConfig(
        tapTimeoutMs = 200L,
        doubleTapWindowMs = 260L,
        touchSlopPx = 10f,
        scrollScaleFactor = 0.1f
    )
    private val engine = TrackpadGestureEngine(
        config = config,
        motionFilter = PointerMotionFilter(config.scrollScaleFactor),
        clock = { nowMs }
    )
    private val defaultSettings = TrackpadSettings(
        pointerSensitivity = 1.0f,
        scrollSensitivity = 1.0f,
        pointerAcceleration = false,
        naturalScrolling = false,
        tapToClick = true,
        tapAndDrag = true,
        twoFingerRightClick = true
    )

    @Test
    fun singleTap_emitsLeftClick() {
        val p1 = PointerPosition(1, 100f, 100f)
        assertThat(engine.onPointerDown(1, 100f, 100f, listOf(p1), defaultSettings)).isEmpty()

        nowMs += 80L
        val actions = engine.onPointerUp(1, emptyList(), defaultSettings)

        assertThat(actions).containsExactly(TrackpadAction.Click(MouseButton.LEFT))
    }

    @Test
    fun singleTap_whenDisabled_emitsNothing() {
        val p1 = PointerPosition(1, 100f, 100f)
        val settings = defaultSettings.copy(tapToClick = false)
        engine.onPointerDown(1, 100f, 100f, listOf(p1), settings)
        nowMs += 80L

        val actions = engine.onPointerUp(1, emptyList(), settings)
        assertThat(actions).isEmpty()
    }

    @Test
    fun singleFingerMove_emitsMoveAfterExceedingSlop() {
        val p1Start = PointerPosition(1, 100f, 100f)
        engine.onPointerDown(1, 100f, 100f, listOf(p1Start), defaultSettings)

        nowMs += 16L
        // Inside slop -> ignored
        assertThat(
            engine.onPointerMove(listOf(PointerPosition(1, 103f, 104f)), defaultSettings)
        ).isEmpty()

        nowMs += 16L
        // Beyond slop (20px right, slop=10px -> excess 10px) -> smooth start with zero jump
        val moveActions = engine.onPointerMove(listOf(PointerPosition(1, 120f, 100f)), defaultSettings)
        assertThat(moveActions).containsExactly(TrackpadAction.Move(10, 0))

        nowMs += 16L
        // Subsequent move emits full delta
        val nextMoveActions = engine.onPointerMove(listOf(PointerPosition(1, 135f, 112f)), defaultSettings)
        assertThat(nextMoveActions).containsExactly(TrackpadAction.Move(15, 12))

        nowMs += 16L
        val upActions = engine.onPointerUp(1, emptyList(), defaultSettings)
        assertThat(upActions).isEmpty()
    }

    @Test
    fun tapAndDrag_holdsLeftButtonDuringDragAndReleasesOnUp() {
        val p1 = PointerPosition(1, 100f, 100f)
        engine.onPointerDown(1, 100f, 100f, listOf(p1), defaultSettings)
        nowMs += 60L
        val firstTap = engine.onPointerUp(1, emptyList(), defaultSettings)
        assertThat(firstTap).containsExactly(TrackpadAction.Click(MouseButton.LEFT))

        // Second press within double-tap window
        nowMs += 100L
        engine.onPointerDown(2, 100f, 100f, listOf(PointerPosition(2, 100f, 100f)), defaultSettings)

        nowMs += 16L
        val dragStart = engine.onPointerMove(listOf(PointerPosition(2, 130f, 100f)), defaultSettings)
        assertThat(dragStart).containsExactly(
            TrackpadAction.ButtonDown(MouseButton.LEFT),
            TrackpadAction.Move(20, 0)
        ).inOrder()

        nowMs += 16L
        val release = engine.onPointerUp(2, emptyList(), defaultSettings)
        assertThat(release).containsExactly(TrackpadAction.ButtonUp(MouseButton.LEFT))
    }

    @Test
    fun twoFingerTap_withStaggeredRelease_emitsRightClick() {
        val p1 = PointerPosition(1, 100f, 100f)
        val p2 = PointerPosition(2, 160f, 100f)
        engine.onPointerDown(1, 100f, 100f, listOf(p1), defaultSettings)
        nowMs += 15L
        engine.onPointerDown(2, 160f, 100f, listOf(p1, p2), defaultSettings)

        // Finger 2 lifts slightly earlier than Finger 1
        nowMs += 50L
        val firstUp = engine.onPointerUp(2, listOf(p1), defaultSettings)
        assertThat(firstUp).isEmpty()

        nowMs += 20L
        val secondUp = engine.onPointerUp(1, emptyList(), defaultSettings)
        assertThat(secondUp).containsExactly(TrackpadAction.Click(MouseButton.RIGHT))
    }

    @Test
    fun twoFingerDrag_emitsScrollAndSuppressesPhantomMoveWhenOneFingerLifts() {
        val p1 = PointerPosition(1, 100f, 100f)
        val p2 = PointerPosition(2, 160f, 100f)
        engine.onPointerDown(1, 100f, 100f, listOf(p1), defaultSettings)
        engine.onPointerDown(2, 160f, 100f, listOf(p1, p2), defaultSettings)

        nowMs += 20L
        val scrollActions = engine.onPointerMove(
            listOf(PointerPosition(1, 100f, 130f), PointerPosition(2, 160f, 130f)),
            defaultSettings
        )
        assertThat(scrollActions).containsExactly(TrackpadAction.Scroll(vertical = -3, horizontal = 0))

        // Lift one finger and move the remaining finger -> should stay in cooldown (no cursor jump)
        nowMs += 20L
        engine.onPointerUp(2, listOf(PointerPosition(1, 100f, 130f)), defaultSettings)
        nowMs += 16L
        val cooldownMove = engine.onPointerMove(
            listOf(PointerPosition(1, 120f, 150f)),
            defaultSettings
        )
        assertThat(cooldownMove).isEmpty()
    }
}
