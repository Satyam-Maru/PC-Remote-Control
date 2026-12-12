package com.moj.remotecontrol.ui.trackpad

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moj.remotecontrol.core.model.RemoteTab
import com.moj.remotecontrol.ui.components.ConnectionStatusBanner
import com.moj.remotecontrol.ui.components.DevicePickerSheet
import com.moj.remotecontrol.ui.components.SettingsSheet
import com.moj.remotecontrol.ui.components.TabSelector
import com.moj.remotecontrol.ui.keyboard.components.KeyboardPanel
import com.moj.remotecontrol.ui.trackpad.components.MouseButtonBar
import com.moj.remotecontrol.ui.trackpad.components.TrackpadSurface

/**
 * Main Remote Control screen hosting Trackpad and Keyboard tabs in both
 * portrait (top header + tab bar) and landscape (collapsed left rail + full-height workspace).
 */
@Composable
fun TrackpadScreen(
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onToggleOrientation: (currentlyLandscape: Boolean) -> Unit,
    viewModel: TrackpadViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    var showDevicePicker by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.hapticEvents.collect {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        val isLandscape = maxWidth > maxHeight

        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ConnectionStatusBanner(
                    connectionState = uiState.connectionState,
                    isVerticalColumn = true,
                    selectedTab = uiState.selectedTab,
                    onSelectTab = viewModel::selectTab,
                    onOpenDevices = {
                        viewModel.refreshBondedDevices()
                        showDevicePicker = true
                    },
                    onOpenSettings = { showSettings = true },
                    onToggleOrientation = { onToggleOrientation(true) },
                    onRequestPermissions = onRequestPermissions,
                    onEnableBluetooth = onEnableBluetooth,
                    onCancelConnecting = viewModel::cancelConnection,
                    onRetryError = viewModel::retryConnection,
                    onDismissError = viewModel::dismissError,
                    onDisconnect = viewModel::disconnect
                )

                when (uiState.selectedTab) {
                    RemoteTab.TRACKPAD -> {
                        TrackpadSurface(
                            isConnected = uiState.isConnected,
                            isDragActive = uiState.isDragActive,
                            onPointerDown = viewModel::onPointerDown,
                            onPointerMove = viewModel::onPointerMove,
                            onPointerUp = viewModel::onPointerUp,
                            onPointerCancel = viewModel::onPointerCancel,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )

                        MouseButtonBar(
                            pressedButtons = uiState.pressedButtons,
                            enabled = uiState.isConnected,
                            onButtonChanged = viewModel::onMouseButtonChanged,
                            isVertical = true,
                            modifier = Modifier.fillMaxHeight()
                        )
                    }

                    RemoteTab.KEYBOARD -> {
                        KeyboardPanel(
                            isConnected = uiState.isConnected,
                            isLandscape = true,
                            activeModifiers = uiState.activeModifiers,
                            keyboardPage = uiState.keyboardPage,
                            onToggleModifier = viewModel::toggleModifier,
                            onSelectPage = viewModel::selectKeyboardPage,
                            onKeyPress = viewModel::onKeyPress,
                            onShortcutPress = viewModel::onShortcutPress,
                            onSendText = viewModel::onSendText,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ConnectionStatusBanner(
                    connectionState = uiState.connectionState,
                    isVerticalColumn = false,
                    onOpenDevices = {
                        viewModel.refreshBondedDevices()
                        showDevicePicker = true
                    },
                    onOpenSettings = { showSettings = true },
                    onToggleOrientation = { onToggleOrientation(false) },
                    onRequestPermissions = onRequestPermissions,
                    onEnableBluetooth = onEnableBluetooth,
                    onCancelConnecting = viewModel::cancelConnection,
                    onRetryError = viewModel::retryConnection,
                    onDismissError = viewModel::dismissError,
                    onDisconnect = viewModel::disconnect
                )

                TabSelector(
                    selectedTab = uiState.selectedTab,
                    onSelectTab = viewModel::selectTab
                )

                when (uiState.selectedTab) {
                    RemoteTab.TRACKPAD -> {
                        TrackpadSurface(
                            isConnected = uiState.isConnected,
                            isDragActive = uiState.isDragActive,
                            onPointerDown = viewModel::onPointerDown,
                            onPointerMove = viewModel::onPointerMove,
                            onPointerUp = viewModel::onPointerUp,
                            onPointerCancel = viewModel::onPointerCancel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )

                        MouseButtonBar(
                            pressedButtons = uiState.pressedButtons,
                            enabled = uiState.isConnected,
                            onButtonChanged = viewModel::onMouseButtonChanged,
                            isVertical = false
                        )
                    }

                    RemoteTab.KEYBOARD -> {
                        KeyboardPanel(
                            isConnected = uiState.isConnected,
                            isLandscape = false,
                            activeModifiers = uiState.activeModifiers,
                            keyboardPage = uiState.keyboardPage,
                            onToggleModifier = viewModel::toggleModifier,
                            onSelectPage = viewModel::selectKeyboardPage,
                            onKeyPress = viewModel::onKeyPress,
                            onShortcutPress = viewModel::onShortcutPress,
                            onSendText = viewModel::onSendText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showDevicePicker) {
        DevicePickerSheet(
            connectionState = uiState.connectionState,
            bondedDevices = uiState.bondedDevices,
            lastConnectedAddress = uiState.lastConnectedAddress,
            onConnectDevice = { device -> viewModel.connect(device.address) },
            onDisconnect = viewModel::disconnect,
            onRefreshDevices = viewModel::refreshBondedDevices,
            onMakeDiscoverable = onMakeDiscoverable,
            onOpenBluetoothSettings = onOpenBluetoothSettings,
            onDismiss = { showDevicePicker = false }
        )
    }

    if (showSettings) {
        SettingsSheet(
            settings = uiState.settings,
            onUpdateSettings = viewModel::updateSettings,
            onResetDefaults = viewModel::resetSettings,
            onDismiss = { showSettings = false }
        )
    }
}
