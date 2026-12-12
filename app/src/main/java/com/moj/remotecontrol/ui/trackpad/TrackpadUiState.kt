package com.moj.remotecontrol.ui.trackpad

import com.moj.remotecontrol.core.model.BluetoothConnectionState
import com.moj.remotecontrol.core.model.MouseButton
import com.moj.remotecontrol.core.model.PairedDevice
import com.moj.remotecontrol.core.model.RemoteTab
import com.moj.remotecontrol.core.model.TrackpadSettings
import com.moj.remotecontrol.ui.keyboard.KeyboardPage

data class TrackpadUiState(
    val connectionState: BluetoothConnectionState = BluetoothConnectionState.Initializing,
    val bondedDevices: List<PairedDevice> = emptyList(),
    val lastConnectedAddress: String? = null,
    val settings: TrackpadSettings = TrackpadSettings(),
    val pressedButtons: Set<MouseButton> = emptySet(),
    val isDragActive: Boolean = false,
    val selectedTab: RemoteTab = RemoteTab.TRACKPAD,
    val activeModifiers: Int = 0,
    val keyboardPage: KeyboardPage = KeyboardPage.LETTERS
) {
    val isConnected: Boolean
        get() = connectionState is BluetoothConnectionState.Connected
}
