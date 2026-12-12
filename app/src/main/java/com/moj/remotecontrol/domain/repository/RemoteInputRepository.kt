package com.moj.remotecontrol.domain.repository

import com.moj.remotecontrol.bluetooth.hid.HidDeviceManager
import com.moj.remotecontrol.bluetooth.hid.HidKeyMapper
import com.moj.remotecontrol.bluetooth.hid.HidReport
import com.moj.remotecontrol.core.model.BluetoothConnectionState
import com.moj.remotecontrol.core.model.MouseButton
import com.moj.remotecontrol.core.model.PairedDevice
import com.moj.remotecontrol.core.model.TrackpadSettings
import com.moj.remotecontrol.core.preferences.SettingsRepository
import com.moj.remotecontrol.domain.gesture.CursorGlideSmoother
import com.moj.remotecontrol.domain.gesture.TrackpadAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates Bluetooth HID device connections and translates domain trackpad
 * actions and physical button bar inputs into composite HID mouse reports.
 */
interface RemoteInputRepository {
    val connectionState: StateFlow<BluetoothConnectionState>
    val bondedDevices: StateFlow<List<PairedDevice>>

    fun refreshBluetoothState()
    fun refreshBondedDevices()
    fun connect(deviceAddress: String)
    fun cancelConnection()
    fun retryFromError()
    fun dismissError()
    fun disconnect()
    fun setFingerActive(active: Boolean)
    fun dispatchTrackpadActions(actions: List<TrackpadAction>)
    fun setHardwareButtonPressed(button: MouseButton, pressed: Boolean)
    fun sendKeyTap(keyCode: Byte, modifiersMask: Int = 0)
    fun sendText(text: String)
    fun releaseAllButtons()
}

@Singleton
class BluetoothRemoteInputRepository @Inject constructor(
    private val hidDeviceManager: HidDeviceManager,
    private val settingsRepository: SettingsRepository
) : RemoteInputRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val connectionState: StateFlow<BluetoothConnectionState> =
        hidDeviceManager.connectionState

    override val bondedDevices: StateFlow<List<PairedDevice>> =
        hidDeviceManager.bondedDevices

    private val glideSmoother = CursorGlideSmoother()
    private val pacerLock = Any()
    private val pacerExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "cursor-glide-pacer").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }
    private var pacerTask: ScheduledFuture<*>? = null
    private var keepaliveTask: ScheduledFuture<*>? = null
    private var consecutiveCongestions: Int = 0
    private var lastInputAtMs: Long = 0L
    private var lastPacketSentAtMs: Long = 0L

    @Volatile
    private var currentSmoothing: Float = TrackpadSettings.DEFAULT_CURSOR_SMOOTHING

    @Volatile
    private var isFingerDown: Boolean = false

    @Volatile
    private var gestureButtonsMask: Int = 0

    @Volatile
    private var hardwareButtonsMask: Int = 0

    private val buttonLock = Any()

    init {
        repoScope.launch {
            settingsRepository.settings.collect { settings ->
                currentSmoothing = settings.cursorSmoothing
            }
        }
        repoScope.launch {
            connectionState.collect { state ->
                if (state is BluetoothConnectionState.Connected) {
                    settingsRepository.setLastConnectedAddress(state.device.address)
                } else if (state is BluetoothConnectionState.Disconnected || state is BluetoothConnectionState.Error) {
                    synchronized(buttonLock) {
                        gestureButtonsMask = 0
                        hardwareButtonsMask = 0
                    }
                    stopPacerAndClear()
                }
            }
        }
    }

    override fun refreshBluetoothState() {
        hidDeviceManager.refreshState()
    }

    override fun refreshBondedDevices() {
        hidDeviceManager.refreshBondedDevices()
    }

    override fun connect(deviceAddress: String) {
        hidDeviceManager.connect(deviceAddress)
    }

    override fun cancelConnection() {
        stopPacerAndClear()
        hidDeviceManager.cancelConnection()
    }

    override fun retryFromError() {
        val current = connectionState.value
        val failedDevice = (current as? BluetoothConnectionState.Error)?.failedDevice
        if (failedDevice != null) {
            hidDeviceManager.connect(failedDevice.address)
        } else {
            hidDeviceManager.clearError()
        }
    }

    override fun dismissError() {
        hidDeviceManager.clearError()
    }

    override fun disconnect() {
        stopPacerAndClear()
        releaseAllButtons()
        hidDeviceManager.disconnect()
    }

    override fun setFingerActive(active: Boolean) {
        isFingerDown = active
        if (!active) return

        val now = nowMs()
        val shouldSendWakePacket: Boolean
        synchronized(pacerLock) {
            lastInputAtMs = now
            consecutiveCongestions = 0
            shouldSendWakePacket =
                (now - lastPacketSentAtMs) >= KEEPALIVE_INTERVAL_MS &&
                connectionState.value is BluetoothConnectionState.Connected
            if (connectionState.value is BluetoothConnectionState.Connected) {
                ensureKeepaliveRunningLocked()
            }
        }
        if (shouldSendWakePacket) {
            // Nudge Bluetooth link out of Sniff Mode immediately when finger touches down.
            pacerExecutor.execute(::sendZeroKeepaliveReport)
        }
    }

    override fun dispatchTrackpadActions(actions: List<TrackpadAction>) {
        if (actions.isEmpty()) return
        for (action in actions) {
            when (action) {
                is TrackpadAction.Move -> {
                    synchronized(pacerLock) {
                        lastInputAtMs = nowMs()
                        glideSmoother.pushDelta(action.dx, action.dy)
                        ensurePacerRunningLocked()
                        ensureKeepaliveRunningLocked()
                    }
                }

                is TrackpadAction.Scroll -> {
                    synchronized(pacerLock) {
                        lastInputAtMs = nowMs()
                        ensureKeepaliveRunningLocked()
                    }
                    val mask = synchronized(buttonLock) { effectiveMaskLocked() }
                    hidDeviceManager.queueMouseScroll(mask, action.vertical, action.horizontal)
                }

                is TrackpadAction.ButtonDown -> updateGestureButton(action.button, pressed = true)
                is TrackpadAction.ButtonUp -> updateGestureButton(action.button, pressed = false)
                is TrackpadAction.Click -> sendClick(action.button)
            }
        }
    }

    override fun setHardwareButtonPressed(button: MouseButton, pressed: Boolean) {
        val mask = synchronized(buttonLock) {
            hardwareButtonsMask = if (pressed) {
                hardwareButtonsMask or button.bitMask
            } else {
                hardwareButtonsMask and button.bitMask.inv()
            }
            effectiveMaskLocked()
        }
        hidDeviceManager.sendReport(HidReport.Mouse(buttonsMask = mask))
    }

    override fun sendKeyTap(keyCode: Byte, modifiersMask: Int) {
        hidDeviceManager.sendKeyTap(keyCode, modifiersMask)
    }

    override fun sendText(text: String) {
        val strokes = HidKeyMapper.textToKeyStrokes(text)
        if (strokes.isNotEmpty()) {
            hidDeviceManager.sendKeyStrokes(strokes)
        }
    }

    override fun releaseAllButtons() {
        synchronized(buttonLock) {
            gestureButtonsMask = 0
            hardwareButtonsMask = 0
        }
        hidDeviceManager.sendReport(HidReport.Mouse(buttonsMask = 0))
        hidDeviceManager.sendReport(HidReport.Keyboard())
    }

    private fun ensurePacerRunningLocked() {
        if (pacerTask != null) return
        pacerTask = pacerExecutor.schedule(::runGlideTick, 0L, TimeUnit.MILLISECONDS)
    }

    private fun ensureKeepaliveRunningLocked() {
        if (keepaliveTask != null) return
        keepaliveTask = pacerExecutor.schedule(
            ::runKeepaliveTick,
            KEEPALIVE_INTERVAL_MS,
            TimeUnit.MILLISECONDS
        )
    }

    private fun runGlideTick() {
        val stepX: Int
        val stepY: Int
        synchronized(pacerLock) {
            pacerTask = null
            if (!glideSmoother.hasPendingMotion()) {
                consecutiveCongestions = 0
                return
            }
            val (dx, dy) = glideSmoother.stepTick(
                smoothing = currentSmoothing,
                isFingerDown = isFingerDown
            )
            stepX = dx
            stepY = dy
            if (stepX == 0 && stepY == 0) {
                if (glideSmoother.hasPendingMotion()) {
                    pacerTask = pacerExecutor.schedule(
                        ::runGlideTick,
                        PACER_INTERVAL_MS,
                        TimeUnit.MILLISECONDS
                    )
                }
                return
            }
        }

        val sendStartMs = nowMs()
        val mask = synchronized(buttonLock) { effectiveMaskLocked() }
        val sent = hidDeviceManager.sendMouseReportDirect(
            HidReport.Mouse(
                buttonsMask = mask,
                deltaX = stepX,
                deltaY = stepY
            )
        )
        val now = nowMs()
        val sendDurationMs = (now - sendStartMs).coerceAtLeast(0L)

        synchronized(pacerLock) {
            val nextDelayMs = if (sent) {
                consecutiveCongestions = 0
                lastPacketSentAtMs = now
                (PACER_INTERVAL_MS - sendDurationMs).coerceAtLeast(MIN_PACER_DELAY_MS)
            } else {
                consecutiveCongestions++
                if (consecutiveCongestions == 1) {
                    // Single transient miss on wake: preserve delta and retry quickly.
                    glideSmoother.pushDelta(stepX, stepY)
                    CONGESTION_FIRST_RETRY_MS
                } else {
                    glideSmoother.onTransportCongested()
                    minOf(
                        CONGESTION_MAX_BACKOFF_MS,
                        CONGESTION_BASE_BACKOFF_MS * (consecutiveCongestions - 1)
                    )
                }
            }

            if (pacerTask == null && glideSmoother.hasPendingMotion()) {
                pacerTask = pacerExecutor.schedule(
                    ::runGlideTick,
                    nextDelayMs,
                    TimeUnit.MILLISECONDS
                )
            }
        }
    }

    private fun runKeepaliveTick() {
        val shouldSendNow: Boolean
        synchronized(pacerLock) {
            keepaliveTask = null
            val now = nowMs()
            val withinActiveWindow = (now - lastInputAtMs) < KEEPALIVE_WINDOW_MS
            val isConnected = connectionState.value is BluetoothConnectionState.Connected
            if (!withinActiveWindow || !isConnected) {
                return
            }
            shouldSendNow =
                !isFingerDown &&
                !glideSmoother.hasPendingMotion() &&
                (now - lastPacketSentAtMs) >= KEEPALIVE_INTERVAL_MS
        }

        if (shouldSendNow) {
            sendZeroKeepaliveReport()
        }

        synchronized(pacerLock) {
            if (keepaliveTask == null &&
                (nowMs() - lastInputAtMs) < KEEPALIVE_WINDOW_MS &&
                connectionState.value is BluetoothConnectionState.Connected
            ) {
                keepaliveTask = pacerExecutor.schedule(
                    ::runKeepaliveTick,
                    KEEPALIVE_INTERVAL_MS,
                    TimeUnit.MILLISECONDS
                )
            }
        }
    }

    private fun sendZeroKeepaliveReport() {
        val mask = synchronized(buttonLock) { effectiveMaskLocked() }
        val sent = hidDeviceManager.sendMouseReportDirect(HidReport.Mouse(buttonsMask = mask))
        if (sent) {
            synchronized(pacerLock) {
                lastPacketSentAtMs = nowMs()
            }
        }
    }

    private fun stopPacerAndClear() {
        synchronized(pacerLock) {
            pacerTask?.cancel(false)
            pacerTask = null
            keepaliveTask?.cancel(false)
            keepaliveTask = null
            consecutiveCongestions = 0
            glideSmoother.clear()
        }
    }

    private fun updateGestureButton(button: MouseButton, pressed: Boolean) {
        val mask = synchronized(buttonLock) {
            gestureButtonsMask = if (pressed) {
                gestureButtonsMask or button.bitMask
            } else {
                gestureButtonsMask and button.bitMask.inv()
            }
            effectiveMaskLocked()
        }
        hidDeviceManager.sendReport(HidReport.Mouse(buttonsMask = mask))
    }

    private fun sendClick(button: MouseButton) {
        val baseMask: Int
        val downMask: Int
        synchronized(buttonLock) {
            baseMask = effectiveMaskLocked()
            downMask = baseMask or button.bitMask
        }
        hidDeviceManager.sendReport(HidReport.Mouse(buttonsMask = downMask))
        hidDeviceManager.sendReport(HidReport.Mouse(buttonsMask = baseMask))
    }

    private fun effectiveMaskLocked(): Int = gestureButtonsMask or hardwareButtonsMask

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    private companion object {
        const val PACER_INTERVAL_MS = 12L
        const val MIN_PACER_DELAY_MS = 4L
        const val CONGESTION_FIRST_RETRY_MS = 12L
        const val CONGESTION_BASE_BACKOFF_MS = 18L
        const val CONGESTION_MAX_BACKOFF_MS = 36L
        const val KEEPALIVE_INTERVAL_MS = 70L
        const val KEEPALIVE_WINDOW_MS = 15_000L
    }
}
