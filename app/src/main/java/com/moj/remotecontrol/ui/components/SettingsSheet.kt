package com.moj.remotecontrol.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.moj.remotecontrol.core.model.TrackpadSettings
import kotlin.math.roundToInt

/**
 * Bottom sheet for customizing trackpad sensitivity, acceleration, scrolling, and gestures.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: TrackpadSettings,
    onUpdateSettings: ((TrackpadSettings) -> TrackpadSettings) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Trackpad Settings",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = onResetDefaults) {
                    Text("Reset")
                }
            }

            SensitivitySlider(
                label = "Pointer Sensitivity",
                value = settings.pointerSensitivity,
                valueRange = TrackpadSettings.MIN_POINTER_SENSITIVITY..TrackpadSettings.MAX_POINTER_SENSITIVITY,
                onValueChange = { newValue ->
                    onUpdateSettings { it.copy(pointerSensitivity = newValue) }
                }
            )

            SensitivitySlider(
                label = "Scroll Speed",
                value = settings.scrollSensitivity,
                valueRange = TrackpadSettings.MIN_SCROLL_SENSITIVITY..TrackpadSettings.MAX_SCROLL_SENSITIVITY,
                onValueChange = { newValue ->
                    onUpdateSettings { it.copy(scrollSensitivity = newValue) }
                }
            )

            PercentageSlider(
                label = "Cursor Smoothing",
                subtitle = "Trades slight latency for smoother cursor glide",
                value = settings.cursorSmoothing,
                onValueChange = { newValue ->
                    onUpdateSettings { it.copy(cursorSmoothing = newValue) }
                }
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outline
            )

            SettingsToggleRow(
                title = "Pointer Acceleration",
                subtitle = "Boost cursor speed on fast finger flicks",
                checked = settings.pointerAcceleration,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(pointerAcceleration = checked) }
                }
            )

            SettingsToggleRow(
                title = "Natural Scrolling",
                subtitle = "Content moves in the same direction as your fingers",
                checked = settings.naturalScrolling,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(naturalScrolling = checked) }
                }
            )

            SettingsToggleRow(
                title = "Tap to Click",
                subtitle = "Single tap performs a left click",
                checked = settings.tapToClick,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(tapToClick = checked) }
                }
            )

            SettingsToggleRow(
                title = "Tap and Drag",
                subtitle = "Double-tap and hold on the second tap to drag windows",
                checked = settings.tapAndDrag,
                enabled = settings.tapToClick,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(tapAndDrag = checked) }
                }
            )

            SettingsToggleRow(
                title = "Two-Finger Right Click",
                subtitle = "Tap with two fingers for context menu",
                checked = settings.twoFingerRightClick,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(twoFingerRightClick = checked) }
                }
            )

            SettingsToggleRow(
                title = "Haptic Feedback",
                subtitle = "Subtle vibration on clicks and drag lock",
                checked = settings.hapticFeedback,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(hapticFeedback = checked) }
                }
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SensitivitySlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${((value * 100).roundToInt() / 100f)}x",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}

@Composable
private fun PercentageSlider(
    label: String,
    subtitle: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${(value * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = TrackpadSettings.MIN_CURSOR_SMOOTHING..TrackpadSettings.MAX_CURSOR_SMOOTHING
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}
