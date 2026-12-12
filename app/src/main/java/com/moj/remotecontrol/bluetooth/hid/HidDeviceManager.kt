package com.moj.remotecontrol.bluetooth.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.moj.remotecontrol.bluetooth.permission.BluetoothPermissionHelper
import com.moj.remotecontrol.bluetooth.service.HidForegroundService
import com.moj.remotecontrol.core.model.BluetoothConnectionState
import com.moj.remotecontrol.core.model.PairedDevice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages the Android [BluetoothHidDevice] profile lifecycle, host connections,
 * bonded device discovery, connection timeouts/recovery, and HID report transmission.
 */
@Singleton
class HidDeviceManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val permissionHelper: BluetoothPermissionHelper,
    private val reportEncoder: HidReportEncoder
) {
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(BluetoothManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val hidExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "bt-hid-worker").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }

    private val timeoutExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "bt-hid-timeouts").apply { isDaemon = true }
    }

    private val _connectionState = MutableStateFlow<BluetoothConnectionState>(
        BluetoothConnectionState.Initializing
    )
    val connectionState: StateFlow<BluetoothConnectionState> = _connectionState.asStateFlow()

    private val _bondedDevices = MutableStateFlow<List<PairedDevice>>(emptyList())
    val bondedDevices: StateFlow<List<PairedDevice>> = _bondedDevices.asStateFlow()

    @Volatile
    private var hidDevice: BluetoothHidDevice? = null

    @Volatile
    private var activeHost: BluetoothDevice? = null

    @Volatile
    private var isConnected: Boolean = false

    @Volatile
    private var isAppRegistered: Boolean = false

    @Volatile
    private var isRegisteringApp: Boolean = false

    @Volatile
    private var isProfileBindingInProgress: Boolean = false

    @Volatile
    private var isReceiverRegistered: Boolean = false

    @Volatile
    private var isConnectingAttempt: Boolean = false

    @Volatile
    private var isExplicitDisconnect: Boolean = false

    private val timeoutLock = Any()
    private var initTimeoutTask: ScheduledFuture<*>? = null
    private var connectTimeoutTask: ScheduledFuture<*>? = null

    private val motionLock = Any()
    private val reportSendLock = Any()
    private var pendingButtonsMask: Int = 0
    private var pendingDeltaX: Int = 0
    private var pendingDeltaY: Int = 0
    private var pendingScrollV: Int = 0
    private var pendingScrollH: Int = 0
    private var isMotionFlushScheduled: Boolean = false
    private var lastMotionSentAtMs: Long = 0L

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> refreshState()
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> refreshBondedDevices()
            }
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            isProfileBindingInProgress = false
            cancelInitTimeout()
            val deviceProxy = proxy as? BluetoothHidDevice ?: run {
                _connectionState.value = BluetoothConnectionState.Error(
                    message = "Bluetooth HID Device profile is unavailable on this phone.",
                    canRetry = false
                )
                return
            }
            hidDevice = deviceProxy
            registerHidApp(deviceProxy)
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            isProfileBindingInProgress = false
            cancelAllTimeouts()
            hidDevice = null
            activeHost = null
            isConnected = false
            isAppRegistered = false
            isRegisteringApp = false
            isConnectingAttempt = false
            HidForegroundService.stop(context)
            refreshState()
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            isRegisteringApp = false
            isAppRegistered = registered
            cancelInitTimeout()

            if (!registered) {
                activeHost = null
                isConnected = false
                isConnectingAttempt = false
                cancelConnectTimeout()
                HidForegroundService.stop(context)
                if (_connectionState.value !is BluetoothConnectionState.Error) {
                    refreshState()
                }
                return
            }

            refreshBondedDevices()

            if (pluggedDevice != null && permissionHelper.hasRequiredBluetoothPermissions()) {
                val proxy = hidDevice
                val state = runCatching { proxy?.getConnectionState(pluggedDevice) }.getOrNull()
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    activeHost = pluggedDevice
                    isConnected = true
                    isConnectingAttempt = false
                    cancelConnectTimeout()
                    val paired = pluggedDevice.toPairedDevice()
                    _connectionState.value = BluetoothConnectionState.Connected(paired)
                    HidForegroundService.startOrUpdate(context, paired.name, isConnecting = false)
                    return
                }
            }

            if (activeHost == null && _connectionState.value !is BluetoothConnectionState.Error) {
                _connectionState.value = BluetoothConnectionState.Disconnected
            }
        }

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            if (!permissionHelper.hasRequiredBluetoothPermissions()) {
                cancelAllTimeouts()
                _connectionState.value = BluetoothConnectionState.PermissionsRequired
                return
            }

            val paired = device.toPairedDevice()
            when (state) {
                BluetoothProfile.STATE_CONNECTING -> {
                    activeHost = device
                    isConnected = false
                    isConnectingAttempt = true
                    isExplicitDisconnect = false
                    scheduleConnectTimeout(device, paired)
                    _connectionState.value = BluetoothConnectionState.Connecting(paired)
                    HidForegroundService.startOrUpdate(context, paired.name, isConnecting = true)
                }

                BluetoothProfile.STATE_CONNECTED -> {
                    cancelConnectTimeout()
                    activeHost = device
                    isConnected = true
                    isConnectingAttempt = false
                    isExplicitDisconnect = false
                    _connectionState.value = BluetoothConnectionState.Connected(paired)
                    HidForegroundService.startOrUpdate(context, paired.name, isConnecting = false)
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    cancelConnectTimeout()
                    val wasConnecting = isConnectingAttempt
                    val wasConnected = isConnected
                    val wasExplicit = isExplicitDisconnect

                    if (activeHost?.address == device.address) {
                        activeHost = null
                        isConnected = false
                    }
                    isConnectingAttempt = false
                    isExplicitDisconnect = false
                    clearPendingMotion()
                    HidForegroundService.stop(context)

                    _connectionState.value = when {
                        wasExplicit -> BluetoothConnectionState.Disconnected
                        wasConnecting -> BluetoothConnectionState.Error(
                            message = "Could not connect to ${paired.name}. Make sure laptop Bluetooth is on, or unpair on both devices and pair again.",
                            failedDevice = paired,
                            canRetry = true
                        )
                        wasConnected -> BluetoothConnectionState.Error(
                            message = "Disconnected from ${paired.name}.",
                            failedDevice = paired,
                            canRetry = true
                        )
                        else -> BluetoothConnectionState.Disconnected
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onGetReport(
            device: BluetoothDevice,
            type: Byte,
            id: Byte,
            bufferSize: Int
        ) {
            val proxy = hidDevice ?: return
            if (!permissionHelper.hasRequiredBluetoothPermissions()) return
            val emptyPayload = HidDescriptor.emptyReportForId(id.toInt() and 0xFF)
            runCatching {
                if (emptyPayload != null) {
                    proxy.replyReport(device, type, id, emptyPayload)
                } else {
                    proxy.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onVirtualCableUnplug(device: BluetoothDevice) {
            cancelConnectTimeout()
            val paired = device.toPairedDevice()
            if (activeHost?.address == device.address) {
                activeHost = null
                isConnected = false
            }
            isConnectingAttempt = false
            isExplicitDisconnect = false
            clearPendingMotion()
            HidForegroundService.stop(context)
            _connectionState.value = BluetoothConnectionState.Error(
                message = "${paired.name} removed the HID connection. Re-pair if reconnecting fails.",
                failedDevice = paired,
                canRetry = true
            )
        }
    }

    /**
     * Evaluates permissions, Bluetooth adapter status, and initializes the HID profile proxy.
     * Safe to call repeatedly (e.g. after permission grant or Bluetooth toggle).
     */
    @SuppressLint("MissingPermission")
    fun refreshState() {
        ensureReceiverRegistered()

        val adapter = bluetoothAdapter
        if (adapter == null) {
            cancelAllTimeouts()
            _connectionState.value = BluetoothConnectionState.Unsupported
            return
        }

        if (!permissionHelper.hasRequiredBluetoothPermissions()) {
            cancelAllTimeouts()
            _connectionState.value = BluetoothConnectionState.PermissionsRequired
            _bondedDevices.value = emptyList()
            return
        }

        if (!adapter.isEnabled) {
            cancelAllTimeouts()
            activeHost = null
            isConnected = false
            isAppRegistered = false
            isRegisteringApp = false
            isProfileBindingInProgress = false
            isConnectingAttempt = false
            clearPendingMotion()
            _bondedDevices.value = emptyList()
            _connectionState.value = BluetoothConnectionState.BluetoothDisabled
            HidForegroundService.stop(context)
            return
        }

        refreshBondedDevices()

        val proxy = hidDevice
        if (proxy == null) {
            if (!isProfileBindingInProgress) {
                isProfileBindingInProgress = true
                _connectionState.value = BluetoothConnectionState.Initializing
                scheduleInitTimeout(
                    "Bluetooth HID service did not respond. This device may not support Bluetooth HID Device mode."
                )
                val requested = runCatching {
                    adapter.getProfileProxy(
                        context,
                        profileListener,
                        BluetoothProfile.HID_DEVICE
                    )
                }.getOrDefault(false)
                if (!requested) {
                    isProfileBindingInProgress = false
                    cancelInitTimeout()
                    _connectionState.value = BluetoothConnectionState.Error(
                        message = "Bluetooth HID Device profile is not supported on this device.",
                        canRetry = false
                    )
                }
            }
            return
        }

        if (!isAppRegistered) {
            if (!isRegisteringApp) {
                _connectionState.value = BluetoothConnectionState.Initializing
                registerHidApp(proxy)
            }
            return
        }

        val currentHost = activeHost
        val currentState = runCatching {
            if (currentHost != null) proxy.getConnectionState(currentHost) else BluetoothProfile.STATE_DISCONNECTED
        }.getOrDefault(BluetoothProfile.STATE_DISCONNECTED)

        if (currentHost != null && currentState == BluetoothProfile.STATE_CONNECTED) {
            isConnected = true
            _connectionState.value = BluetoothConnectionState.Connected(currentHost.toPairedDevice())
        } else if (_connectionState.value !is BluetoothConnectionState.Connecting &&
            _connectionState.value !is BluetoothConnectionState.Error
        ) {
            _connectionState.value = BluetoothConnectionState.Disconnected
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled || !permissionHelper.hasRequiredBluetoothPermissions()) {
            _bondedDevices.value = emptyList()
            return
        }

        val devices = runCatching { adapter.bondedDevices.orEmpty() }
            .getOrDefault(emptySet())
            .map { it.toPairedDevice() }
            .sortedWith(
                compareByDescending<PairedDevice> { it.isLikelyComputer }
                    .thenBy { it.name.lowercase() }
            )
        _bondedDevices.value = devices
    }

    @SuppressLint("MissingPermission")
    fun connect(deviceAddress: String) {
        if (!permissionHelper.hasRequiredBluetoothPermissions()) {
            _connectionState.value = BluetoothConnectionState.PermissionsRequired
            return
        }
        val adapter = bluetoothAdapter ?: run {
            _connectionState.value = BluetoothConnectionState.Unsupported
            return
        }
        if (!adapter.isEnabled) {
            _connectionState.value = BluetoothConnectionState.BluetoothDisabled
            return
        }
        val proxy = hidDevice ?: run {
            refreshState()
            return
        }
        if (!isAppRegistered) {
            registerHidApp(proxy)
            return
        }

        val device = runCatching { adapter.getRemoteDevice(deviceAddress) }.getOrNull()
        if (device == null) {
            _connectionState.value = BluetoothConnectionState.Error(
                message = "Invalid Bluetooth device address.",
                canRetry = false
            )
            return
        }

        val existingHost = activeHost
        if (existingHost != null && existingHost.address != device.address) {
            isExplicitDisconnect = true
            runCatching { proxy.disconnect(existingHost) }
        }

        val paired = device.toPairedDevice()
        isConnectingAttempt = true
        isExplicitDisconnect = false
        _connectionState.value = BluetoothConnectionState.Connecting(paired)
        HidForegroundService.startOrUpdate(context, paired.name, isConnecting = true)
        scheduleConnectTimeout(device, paired)

        val initiated = runCatching { proxy.connect(device) }.getOrDefault(false)
        if (!initiated) {
            cancelConnectTimeout()
            isConnectingAttempt = false
            HidForegroundService.stop(context)
            _connectionState.value = BluetoothConnectionState.Error(
                message = "Could not start connection to ${paired.name}. Make sure Bluetooth is active on your laptop.",
                failedDevice = paired,
                canRetry = true
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun cancelConnection() {
        if (!permissionHelper.hasRequiredBluetoothPermissions()) return
        cancelConnectTimeout()
        val proxy = hidDevice
        val host = activeHost
        isExplicitDisconnect = true
        isConnectingAttempt = false
        isConnected = false
        activeHost = null
        clearPendingMotion()
        if (proxy != null && host != null) {
            runCatching { proxy.disconnect(host) }
        }
        _connectionState.value = BluetoothConnectionState.Disconnected
        HidForegroundService.stop(context)
    }

    fun clearError() {
        if (_connectionState.value is BluetoothConnectionState.Error) {
            _connectionState.value = BluetoothConnectionState.Disconnected
            refreshState()
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        if (!permissionHelper.hasRequiredBluetoothPermissions()) return
        cancelConnectTimeout()
        val proxy = hidDevice ?: return
        val host = activeHost ?: return

        isExplicitDisconnect = true
        isConnectingAttempt = false
        isConnected = false
        activeHost = null
        clearPendingMotion()

        // Release any held mouse buttons and keyboard modifiers before disconnecting.
        hidExecutor.execute {
            synchronized(reportSendLock) {
                runCatching {
                    proxy.sendReport(
                        host,
                        HidDescriptor.REPORT_ID_MOUSE,
                        reportEncoder.encode(HidReport.Mouse())
                    )
                    proxy.sendReport(
                        host,
                        HidDescriptor.REPORT_ID_KEYBOARD,
                        reportEncoder.encode(HidReport.Keyboard())
                    )
                }
            }
            runCatching { proxy.disconnect(host) }
        }
        _connectionState.value = BluetoothConnectionState.Disconnected
        HidForegroundService.stop(context)
    }

    /**
     * Sends a single pre-paced mouse report immediately on the HID worker (returning false if congested).
     */
    @SuppressLint("MissingPermission")
    fun sendMouseReportDirect(report: HidReport.Mouse): Boolean {
        if (!isConnected) return false
        val proxy = hidDevice ?: return false
        val host = activeHost ?: return false
        if (!permissionHelper.hasRequiredBluetoothPermissions()) return false

        val payload = reportEncoder.encode(report)
        val sent = synchronized(reportSendLock) {
            runCatching {
                proxy.sendReport(host, HidDescriptor.REPORT_ID_MOUSE, payload)
            }.getOrDefault(false)
        }
        if (!sent) {
            Log.w(TAG, "Direct mouse sendReport congested")
        }
        return sent
    }

    /**
     * Sends a single keyboard key press + release (supporting modifier combos like Ctrl+C / Win+D).
     */
    @SuppressLint("MissingPermission")
    fun sendKeyTap(keyCode: Byte, modifiersMask: Int = HidKeyCode.MOD_NONE) {
        if (!isConnected) return
        val proxy = hidDevice ?: return
        val host = activeHost ?: return
        if (!permissionHelper.hasRequiredBluetoothPermissions()) return

        hidExecutor.execute {
            drainPendingMotion(respectPacing = false)
            if (!isConnected) return@execute
            sendSingleStrokeLocked(proxy, host, HidKeyStroke(keyCode, modifiersMask))
        }
    }

    /**
     * Streams a sequence of keyboard keystrokes cleanly on the HID worker with short pacing
     * so pasted text and repeated characters arrive reliably on Windows.
     */
    @SuppressLint("MissingPermission")
    fun sendKeyStrokes(strokes: List<HidKeyStroke>) {
        if (!isConnected || strokes.isEmpty()) return
        val proxy = hidDevice ?: return
        val host = activeHost ?: return
        if (!permissionHelper.hasRequiredBluetoothPermissions()) return

        hidExecutor.execute {
            drainPendingMotion(respectPacing = false)
            for (i in strokes.indices) {
                if (!isConnected) return@execute
                sendSingleStrokeLocked(proxy, host, strokes[i])
                if (i < strokes.lastIndex) {
                    try {
                        Thread.sleep(TEXT_KEY_INTERVAL_MS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return@execute
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendSingleStrokeLocked(
        proxy: BluetoothHidDevice,
        host: BluetoothDevice,
        stroke: HidKeyStroke
    ) {
        val pressBytes = reportEncoder.encode(
            HidReport.Keyboard(
                modifiersMask = stroke.modifiersMask,
                keyCodes = byteArrayOf(stroke.keyCode, 0, 0, 0, 0, 0)
            )
        )
        val releaseBytes = reportEncoder.encode(HidReport.Keyboard())

        synchronized(reportSendLock) {
            if (stroke.modifiersMask != HidKeyCode.MOD_NONE) {
                val modOnlyBytes = reportEncoder.encode(
                    HidReport.Keyboard(modifiersMask = stroke.modifiersMask)
                )
                runCatching {
                    proxy.sendReport(host, HidDescriptor.REPORT_ID_KEYBOARD, modOnlyBytes)
                }
            }
            val downOk = runCatching {
                proxy.sendReport(host, HidDescriptor.REPORT_ID_KEYBOARD, pressBytes)
            }.getOrDefault(false)
            val upOk = runCatching {
                proxy.sendReport(host, HidDescriptor.REPORT_ID_KEYBOARD, releaseBytes)
            }.getOrDefault(false)
            if (!downOk || !upOk) {
                Log.w(TAG, "Keyboard sendReport failed (down=$downOk, up=$upOk)")
            }
        }
    }

    /**
     * Flushes any coalesced motion first, then sends a discrete HID report (e.g. clicks/buttons)
     * on the single-threaded HID worker to preserve exact chronological ordering.
     */
    @SuppressLint("MissingPermission")
    fun sendReport(report: HidReport) {
        if (!isConnected) return
        val proxy = hidDevice ?: return
        val host = activeHost ?: return
        if (!permissionHelper.hasRequiredBluetoothPermissions()) return

        val payload = reportEncoder.encode(report)
        val reportId = report.reportId
        hidExecutor.execute {
            drainPendingMotion(respectPacing = false)
            if (isConnected) {
                val sent = synchronized(reportSendLock) {
                    runCatching {
                        proxy.sendReport(host, reportId, payload)
                    }.getOrDefault(false)
                }
                if (!sent) {
                    Log.w(TAG, "sendReport returned false for reportId=$reportId")
                }
            }
        }
    }

    /**
     * Coalesces high-frequency pointer movement deltas so slow Bluetooth intervals never
     * build up a stale packet backlog.
     */
    @SuppressLint("MissingPermission")
    fun queueMouseMotion(buttonsMask: Int, deltaX: Int, deltaY: Int) {
        if (!isConnected || (deltaX == 0 && deltaY == 0)) return
        if (!permissionHelper.hasRequiredBluetoothPermissions()) return

        var shouldSchedule = false
        synchronized(motionLock) {
            pendingButtonsMask = buttonsMask
            pendingDeltaX += deltaX
            pendingDeltaY += deltaY
            if (!isMotionFlushScheduled) {
                isMotionFlushScheduled = true
                shouldSchedule = true
            }
        }
        if (shouldSchedule) {
            hidExecutor.execute(::drainPendingMotion)
        }
    }

    /**
     * Coalesces high-frequency two-finger scroll deltas cleanly into HID wheel reports.
     */
    @SuppressLint("MissingPermission")
    fun queueMouseScroll(buttonsMask: Int, vertical: Int, horizontal: Int) {
        if (!isConnected || (vertical == 0 && horizontal == 0)) return
        if (!permissionHelper.hasRequiredBluetoothPermissions()) return

        var shouldSchedule = false
        synchronized(motionLock) {
            pendingButtonsMask = buttonsMask
            pendingScrollV += vertical
            pendingScrollH += horizontal
            if (!isMotionFlushScheduled) {
                isMotionFlushScheduled = true
                shouldSchedule = true
            }
        }
        if (shouldSchedule) {
            hidExecutor.execute(::drainPendingMotion)
        }
    }

    @SuppressLint("MissingPermission")
    private fun drainPendingMotion(respectPacing: Boolean = true) {
        while (true) {
            if (respectPacing) {
                val elapsed = SystemClock.elapsedRealtime() - lastMotionSentAtMs
                val waitMs = MOTION_REPORT_INTERVAL_MS - elapsed
                if (waitMs > 0L) {
                    try {
                        Thread.sleep(waitMs)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return
                    }
                }
            }

            val stepX: Int
            val stepY: Int
            val stepV: Int
            val stepH: Int
            val mask: Int

            synchronized(motionLock) {
                if (!isConnected ||
                    (pendingDeltaX == 0 && pendingDeltaY == 0 && pendingScrollV == 0 && pendingScrollH == 0)
                ) {
                    isMotionFlushScheduled = false
                    return
                }
                stepX = pendingDeltaX.coerceIn(HidReportEncoder.AXIS_MIN, HidReportEncoder.AXIS_MAX)
                stepY = pendingDeltaY.coerceIn(HidReportEncoder.AXIS_MIN, HidReportEncoder.AXIS_MAX)
                stepV = pendingScrollV.coerceIn(HidReportEncoder.AXIS_MIN, HidReportEncoder.AXIS_MAX)
                stepH = pendingScrollH.coerceIn(HidReportEncoder.AXIS_MIN, HidReportEncoder.AXIS_MAX)
                pendingDeltaX -= stepX
                pendingDeltaY -= stepY
                pendingScrollV -= stepV
                pendingScrollH -= stepH
                mask = pendingButtonsMask
            }

            val proxy = hidDevice ?: return
            val host = activeHost ?: return
            val payload = reportEncoder.encode(
                HidReport.Mouse(
                    buttonsMask = mask,
                    deltaX = stepX,
                    deltaY = stepY,
                    verticalScroll = stepV,
                    horizontalScroll = stepH
                )
            )
            val sent = synchronized(reportSendLock) {
                runCatching {
                    proxy.sendReport(host, HidDescriptor.REPORT_ID_MOUSE, payload)
                }.getOrDefault(false)
            }

            lastMotionSentAtMs = SystemClock.elapsedRealtime()

            if (!sent) {
                Log.w(TAG, "Mouse sendReport congested; backing off ${CONGESTION_BACKOFF_MS}ms")
                synchronized(motionLock) {
                    pendingDeltaX += stepX
                    pendingDeltaY += stepY
                    pendingScrollV += stepV
                    pendingScrollH += stepH
                }
                if (respectPacing) {
                    try {
                        Thread.sleep(CONGESTION_BACKOFF_MS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return
                    }
                } else {
                    return
                }
            }
        }
    }

    private fun clearPendingMotion() {
        synchronized(motionLock) {
            pendingDeltaX = 0
            pendingDeltaY = 0
            pendingScrollV = 0
            pendingScrollH = 0
            isMotionFlushScheduled = false
        }
    }

    @SuppressLint("MissingPermission")
    fun release() {
        cancelAllTimeouts()
        if (isReceiverRegistered) {
            runCatching { context.unregisterReceiver(bluetoothStateReceiver) }
            isReceiverRegistered = false
        }
        val proxy = hidDevice
        if (proxy != null && permissionHelper.hasRequiredBluetoothPermissions()) {
            runCatching {
                activeHost?.let { proxy.disconnect(it) }
                proxy.unregisterApp()
                bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
            }
        }
        hidDevice = null
        activeHost = null
        isConnected = false
        isAppRegistered = false
        isRegisteringApp = false
        isProfileBindingInProgress = false
        HidForegroundService.stop(context)
    }

    @SuppressLint("MissingPermission")
    private fun registerHidApp(proxy: BluetoothHidDevice) {
        if (!permissionHelper.hasRequiredBluetoothPermissions()) {
            _connectionState.value = BluetoothConnectionState.PermissionsRequired
            return
        }
        if (isRegisteringApp) return

        isRegisteringApp = true
        scheduleInitTimeout(
            "Bluetooth HID registration timed out. Another remote control app may be active—try toggling Bluetooth off and on."
        )

        val sdpSettings = BluetoothHidDeviceAppSdpSettings(
            "Remote Control Trackpad",
            "Wireless Bluetooth HID Trackpad & Keyboard",
            "Moj",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidDescriptor.DESCRIPTOR_BYTES
        )

        val candidates: List<Triple<String, BluetoothHidDeviceAppQosSettings?, BluetoothHidDeviceAppQosSettings?>> = listOf(
            Triple(
                "out-7.5ms",
                null,
                BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                    800,
                    9,
                    -1,
                    7500,
                    BluetoothHidDeviceAppQosSettings.MAX
                )
            ),
            Triple(
                "out-11.2ms",
                null,
                BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                    800,
                    9,
                    1000,
                    11250,
                    BluetoothHidDeviceAppQosSettings.MAX
                )
            ),
            Triple(
                "out-best",
                null,
                BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                    800,
                    9,
                    -1,
                    -1,
                    -1
                )
            ),
            Triple(
                "dual-guaranteed",
                BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_GUARANTEED,
                    800,
                    9,
                    1000,
                    11250,
                    BluetoothHidDeviceAppQosSettings.MAX
                ),
                BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_GUARANTEED,
                    800,
                    9,
                    1000,
                    11250,
                    BluetoothHidDeviceAppQosSettings.MAX
                )
            ),
            Triple(
                "dual-best",
                BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                    800,
                    9,
                    1000,
                    -1,
                    -1
                ),
                BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                    800,
                    9,
                    1000,
                    -1,
                    -1
                )
            ),
            Triple("default", null, null)
        )

        var registered = false
        for ((name, inQos, outQos) in candidates) {
            val ok = runCatching {
                proxy.registerApp(sdpSettings, inQos, outQos, hidExecutor, hidCallback)
            }.getOrDefault(false)
            if (ok) {
                registered = true
                Log.d(TAG, "Registered HID app with QoS profile: $name")
                break
            } else {
                Log.w(TAG, "QoS profile rejected: $name")
            }
        }

        if (!registered) {
            isRegisteringApp = false
            cancelInitTimeout()
            _connectionState.value = BluetoothConnectionState.Error(
                message = "Could not register Bluetooth HID profile. Another remote app may be active—try toggling Bluetooth off and on.",
                canRetry = true
            )
        }
    }

    private fun scheduleInitTimeout(timeoutMessage: String) {
        synchronized(timeoutLock) {
            initTimeoutTask?.cancel(false)
            initTimeoutTask = timeoutExecutor.schedule({
                if (!isAppRegistered) {
                    isProfileBindingInProgress = false
                    isRegisteringApp = false
                    _connectionState.value = BluetoothConnectionState.Error(
                        message = timeoutMessage,
                        canRetry = true
                    )
                }
            }, INIT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun cancelInitTimeout() {
        synchronized(timeoutLock) {
            initTimeoutTask?.cancel(false)
            initTimeoutTask = null
        }
    }

    @SuppressLint("MissingPermission")
    private fun scheduleConnectTimeout(device: BluetoothDevice, paired: PairedDevice) {
        synchronized(timeoutLock) {
            connectTimeoutTask?.cancel(false)
            connectTimeoutTask = timeoutExecutor.schedule({
                if (isConnectingAttempt && !isConnected) {
                    isExplicitDisconnect = true
                    isConnectingAttempt = false
                    activeHost = null
                    runCatching { hidDevice?.disconnect(device) }
                    HidForegroundService.stop(context)
                    _connectionState.value = BluetoothConnectionState.Error(
                        message = "Connection to ${paired.name} timed out. Make sure laptop Bluetooth is on and in range.",
                        failedDevice = paired,
                        canRetry = true
                    )
                }
            }, CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun cancelConnectTimeout() {
        synchronized(timeoutLock) {
            connectTimeoutTask?.cancel(false)
            connectTimeoutTask = null
        }
    }

    private fun cancelAllTimeouts() {
        cancelInitTimeout()
        cancelConnectTimeout()
    }

    private fun ensureReceiverRegistered() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(bluetoothStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(bluetoothStateReceiver, filter)
        }
        isReceiverRegistered = true
    }

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.toPairedDevice(): PairedDevice {
        val majorClass = bluetoothClass?.majorDeviceClass
        val isComputer = majorClass == BluetoothClass.Device.Major.COMPUTER
        return PairedDevice(
            name = name?.takeIf { it.isNotBlank() } ?: address,
            address = address,
            isLikelyComputer = isComputer
        )
    }

    private companion object {
        const val TAG = "HidDeviceManager"
        const val MOTION_REPORT_INTERVAL_MS = 7L
        const val CONGESTION_BACKOFF_MS = 12L
        const val TEXT_KEY_INTERVAL_MS = 8L
        const val INIT_TIMEOUT_MS = 6_000L
        const val CONNECT_TIMEOUT_MS = 12_000L
    }
}
