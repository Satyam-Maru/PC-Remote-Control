package com.moj.remotecontrol.core.model

/**
 * Lifecycle state of the Bluetooth HID device profile and active host connection.
 */
sealed interface BluetoothConnectionState {
    /** Bluetooth adapter is unavailable on this hardware. */
    data object Unsupported : BluetoothConnectionState

    /** Required runtime Bluetooth permissions have not been granted yet. */
    data object PermissionsRequired : BluetoothConnectionState

    /** Bluetooth is currently turned off. */
    data object BluetoothDisabled : BluetoothConnectionState

    /** Registering the HID profile with the Android Bluetooth stack. */
    data object Initializing : BluetoothConnectionState

    /** HID app is registered and ready to connect or accept incoming connections. */
    data object Disconnected : BluetoothConnectionState

    /** Connection handshake in progress with a host device. */
    data class Connecting(val device: PairedDevice) : BluetoothConnectionState

    /** Actively connected to a host and streaming HID reports. */
    data class Connected(val device: PairedDevice) : BluetoothConnectionState

    /** Recoverable error encountered during registration, connection, or active session. */
    data class Error(
        val message: String,
        val failedDevice: PairedDevice? = null,
        val canRetry: Boolean = true
    ) : BluetoothConnectionState
}
