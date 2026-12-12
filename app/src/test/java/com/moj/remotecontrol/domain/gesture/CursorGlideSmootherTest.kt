package com.moj.remotecontrol.domain.gesture

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CursorGlideSmootherTest {

    @Test
    fun zeroSmoothing_drainsFullDeltaImmediately() {
        val smoother = CursorGlideSmoother()
        smoother.pushDelta(32, -18)

        val (dx, dy) = smoother.stepTick(smoothing = 0.0f, isFingerDown = true)

        assertThat(dx).isEqualTo(32)
        assertThat(dy).isEqualTo(-18)
        assertThat(smoother.hasPendingMotion()).isFalse()
    }

    @Test
    fun activeSmoothing_spreadsBurstAcrossMultipleTicksAndConsumesExcess() {
        val smoother = CursorGlideSmoother()
        smoother.pushDelta(50, 0)

        val steps = mutableListOf<Int>()
        repeat(6) {
            val (dx, _) = smoother.stepTick(smoothing = 0.60f, isFingerDown = true)
            steps += dx
        }

        // First step should be smaller than raw 50, monotonically decaying across ticks.
        assertThat(steps.first()).isGreaterThan(0)
        assertThat(steps.first()).isLessThan(50)
        assertThat(steps[1]).isGreaterThan(0)
        assertThat(steps[1]).isLessThan(steps[0])

        // Some excess backlog is intentionally bled for smoother glide (< 50 total).
        assertThat(steps.sum()).isLessThan(50)
        assertThat(steps.sum()).isGreaterThan(30)
    }

    @Test
    fun fingerLift_settlesBufferCleanlyWithoutEndlessDrift() {
        val smoother = CursorGlideSmoother()
        smoother.pushDelta(24, 12)

        repeat(6) {
            smoother.stepTick(smoothing = 0.70f, isFingerDown = false)
        }

        assertThat(smoother.hasPendingMotion()).isFalse()
    }

    @Test
    fun hugeStallBacklog_isBoundedToPreventRubberBanding() {
        val smoother = CursorGlideSmoother()
        smoother.pushDelta(1000, 0)

        var totalEmitted = 0
        repeat(20) {
            val (dx, _) = smoother.stepTick(smoothing = 0.60f, isFingerDown = false)
            totalEmitted += dx
        }

        assertThat(totalEmitted).isAtMost(160)
    }

    @Test
    fun transportCongested_decaysBacklogAndClearsTinyResiduals() {
        val smoother = CursorGlideSmoother()
        smoother.pushDelta(100, 0)

        smoother.onTransportCongested()
        val (afterOneCongestion, _) = smoother.stepTick(smoothing = 0.0f, isFingerDown = true)
        assertThat(afterOneCongestion).isEqualTo(55)

        // Tiny delta below threshold clears completely under congestion
        smoother.pushDelta(2, 0)
        smoother.onTransportCongested()
        assertThat(smoother.hasPendingMotion()).isFalse()
    }
}
