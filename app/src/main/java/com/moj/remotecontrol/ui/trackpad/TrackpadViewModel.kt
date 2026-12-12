package com.moj.remotecontrol.ui.trackpad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moj.remotecontrol.core.model.BluetoothConnectionState
import com.moj.remotecontrol.core.model.MouseButton
import com.moj.remotecontrol.core.model.PairedDevice
import com.moj.remotecontrol.core.model.RemoteTab
import com.moj.remotecontrol.core.model.TrackpadSettings
import com.moj.remotecontrol.core.preferences.SettingsRepository
import com.moj.remotecontrol.domain.gesture.PointerPosition
import com.moj.remotecontrol.domain.gesture.TrackpadAction
import com.moj.remotecontrol.domain.gesture.TrackpadGestureEngine
import com.moj.remotecontrol.domain.repository.RemoteInputRepository
import com.moj.remotecontrol.ui.keyboard.KeyboardPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Coordinates Bluetooth HID connection actions, trackpad gesture processing,
 * keyboard input & shortcuts, mouse button states, and persistent preferences.
 */
@HiltViewModel
class TrackpadViewModel @Inject constructor(
    private val repository: RemoteInputRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val gestureEngine = TrackpadGestureEngine()

    private val pressedButtons = MutableStateFlow<Set<MouseButton>>(emptySet())
    private val isDragActive = MutableStateFlow(false)
    private val selectedTab = MutableStateFlow(RemoteTab.TRACKPAD)
    private val activeModifiers = MutableStateFlow(0)
    private val keyboardPage = MutableStateFlow(KeyboardPage.LETTERS)

    private val _hapticEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val hapticEvents: SharedFlow<Unit> = _hapticEvents.asSharedFlow()

    private val baseTrackpadState = combine(
        repository.connectionState,
        repository.bondedDevices,
        settingsRepository.lastConnectedAddress,
        settingsRepository.settings,
        pressedButtons,
        isDragActive
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        TrackpadUiState(
            connectionState = values[0] as BluetoothConnectionState,
            bondedDevices = values[1] as List<PairedDevice>,
            lastConnectedAddress = values[2] as String?,
            settings = values[3] as TrackpadSettings,
            pressedButtons = values[4] as Set<MouseButton>,
            isDragActive = values[5] as Boolean
        )
    }

    val uiState: StateFlow<TrackpadUiState> = combine(
        baseTrackpadState,
        selectedTab,
        activeModifiers,
        keyboardPage
    ) { base, tab, mods, page ->
        base.copy(
            selectedTab = tab,
            activeModifiers = mods,
            keyboardPage = page
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrackpadUiState()
    )

    fun refreshBluetoothState() {
        repository.refreshBluetoothState()
    }

    fun refreshBondedDevices() {
        repository.refreshBondedDevices()
    }

    fun connect(address: String) {
        repository.connect(address)
    }

    fun cancelConnection() {
        repository.cancelConnection()
    }

    fun retryConnection() {
        repository.retryFromError()
    }

    fun dismissError() {
        repository.dismissError()
    }

    fun disconnect() {
        pressedButtons.value = emptySet()
        isDragActive.value = false
        activeModifiers.value = 0
        gestureEngine.reset()
        repository.disconnect()
    }

    fun selectTab(tab: RemoteTab) {
        if (selectedTab.value == tab) return
        if (tab != RemoteTab.TRACKPAD) {
            gestureEngine.reset()
            isDragActive.value = false
            repository.setFingerActive(false)
        }
        selectedTab.value = tab
    }

    fun toggleModifier(mask: Int) {
        activeModifiers.update { current -> current xor mask }
        if (uiState.value.settings.hapticFeedback) {
            _hapticEvents.tryEmit(Unit)
        }
    }

    fun selectKeyboardPage(page: KeyboardPage) {
        keyboardPage.value = page
    }

    fun onKeyPress(keyCode: Byte, baseModifiers: Int) {
        val state = uiState.value
        if (!state.isConnected) return
        val combinedModifiers = state.activeModifiers or baseModifiers
        repository.sendKeyTap(keyCode, combinedModifiers)
        activeModifiers.value = 0
        if (state.settings.hapticFeedback) {
            _hapticEvents.tryEmit(Unit)
        }
    }

    fun onShortcutPress(keyCode: Byte, modifiersMask: Int) {
        val state = uiState.value
        if (!state.isConnected) return
        repository.sendKeyTap(keyCode, modifiersMask)
        if (state.settings.hapticFeedback) {
            _hapticEvents.tryEmit(Unit)
        }
    }

    fun onSendText(text: String) {
        val state = uiState.value
        if (!state.isConnected || text.isEmpty()) return
        repository.sendText(text)
        if (state.settings.hapticFeedback) {
            _hapticEvents.tryEmit(Unit)
        }
    }

    fun onPointerDown(
        pointerId: Int,
        x: Float,
        y: Float,
        activePointers: List<PointerPosition>,
        eventTimeMs: Long
    ) {
        repository.setFingerActive(true)
        val currentSettings = uiState.value.settings
        val actions = gestureEngine.onPointerDown(
            pointerId,
            x,
            y,
            activePointers,
            currentSettings,
            eventTimeMs
        )
        handleGestureActions(actions, currentSettings)
    }

    fun onPointerMove(
        activePointers: List<PointerPosition>,
        eventTimeMs: Long
    ) {
        val currentSettings = uiState.value.settings
        val actions = gestureEngine.onPointerMove(activePointers, currentSettings, eventTimeMs)
        handleGestureActions(actions, currentSettings)
    }

    fun onPointerUp(
        pointerId: Int,
        remainingPointers: List<PointerPosition>,
        eventTimeMs: Long
    ) {
        if (remainingPointers.isEmpty()) {
            repository.setFingerActive(false)
        }
        val currentSettings = uiState.value.settings
        val actions = gestureEngine.onPointerUp(
            pointerId,
            remainingPointers,
            currentSettings,
            eventTimeMs
        )
        handleGestureActions(actions, currentSettings)
    }

    fun onPointerCancel() {
        repository.setFingerActive(false)
        val currentSettings = uiState.value.settings
        val actions = gestureEngine.reset()
        handleGestureActions(actions, currentSettings)
    }

    fun onMouseButtonChanged(button: MouseButton, pressed: Boolean) {
        pressedButtons.update { current ->
            if (pressed) current + button else current - button
        }
        repository.setHardwareButtonPressed(button, pressed)
        if (pressed && uiState.value.settings.hapticFeedback) {
            _hapticEvents.tryEmit(Unit)
        }
    }

    fun updateSettings(transform: (TrackpadSettings) -> TrackpadSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun resetSettings() {
        viewModelScope.launch {
            settingsRepository.resetToDefaults()
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.releaseAllButtons()
    }

    private fun handleGestureActions(
        actions: List<TrackpadAction>,
        settings: TrackpadSettings
    ) {
        if (actions.isEmpty()) return
        for (action in actions) {
            when (action) {
                is TrackpadAction.ButtonDown -> {
                    isDragActive.value = true
                    if (settings.hapticFeedback) _hapticEvents.tryEmit(Unit)
                }

                is TrackpadAction.ButtonUp -> {
                    isDragActive.value = false
                }

                is TrackpadAction.Click -> {
                    if (settings.hapticFeedback) _hapticEvents.tryEmit(Unit)
                }

                is TrackpadAction.Move,
                is TrackpadAction.Scroll -> Unit
            }
        }
        if (uiState.value.isConnected) {
            repository.dispatchTrackpadActions(actions)
        }
    }
}
