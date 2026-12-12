package com.moj.remotecontrol.domain.gesture

import com.google.common.truth.Truth.assertThat
import com.moj.remotecontrol.core.model.TrackpadSettings
import org.junit.Test

class PointerMotionFilterTest {

    @Test
    fun processMove_accumulatesSubPixelDeltasUntilWholePixel() {
        val filter = PointerMotionFilter()
        val settings = TrackpadSettings(
            pointerSensitivity = 1.0f,
            pointerAcceleration = false
        )

        var totalOutX = 0
        repeat(10) {
            val (dx, dy) = filter.processMove(0.4f, 0.0f, dtMs = 16L, settings = settings)
            assertThat(dy).isEqualTo(0)
            totalOutX += dx
        }

        // 10 * 0.4 = 4.0 raw pixels; adaptive smoothing preserves displacement cleanly.
        assertThat(totalOutX).isAtLeast(3)
        assertThat(totalOutX).isAtMost(4)
    }

    @Test
    fun processMove_withAccelerationProducesHigherGainAtHighVelocity() {
        val filter = PointerMotionFilter()
        val settings = TrackpadSettings(
            pointerSensitivity = 1.0f,
            pointerAcceleration = true
        )

        val (slowDx, _) = filter.processMove(rawDx = 5f, rawDy = 0f, dtMs = 30L, settings = settings)
        filter.resetAll()
        val (fastDx, _) = filter.processMove(rawDx = 50f, rawDy = 0f, dtMs = 8L, settings = settings)

        // Fast movement should scale significantly more than 10x raw ratio because of acceleration.
        assertThat(fastDx).isGreaterThan(slowDx * 12)
    }

    @Test
    fun processScroll_respectsClassicVsNaturalScrolling() {
        val filter = PointerMotionFilter(scrollScaleFactor = 0.1f)
        val classicSettings = TrackpadSettings(
            scrollSensitivity = 1.0f,
            naturalScrolling = false
        )
        val naturalSettings = classicSettings.copy(naturalScrolling = true)

        // Dragging fingers down (+dy): classic scrolls down (-), natural scrolls up (+)
        val (classicV, _) = filter.processScroll(rawDx = 0f, rawDy = 20f, settings = classicSettings)
        filter.resetAll()
        val (naturalV, _) = filter.processScroll(rawDx = 0f, rawDy = 20f, settings = naturalSettings)

        assertThat(classicV).isEqualTo(-2)
        assertThat(naturalV).isEqualTo(2)
    }
}
