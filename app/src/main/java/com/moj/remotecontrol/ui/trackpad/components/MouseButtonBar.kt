package com.moj.remotecontrol.ui.trackpad.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.moj.remotecontrol.core.model.MouseButton

private data class MouseButtonSpec(
    val button: MouseButton,
    val label: String,
    val weight: Float
)

private val BUTTON_SPECS = listOf(
    MouseButtonSpec(MouseButton.LEFT, "Left", 2f),
    MouseButtonSpec(MouseButton.MIDDLE, "Middle", 1f),
    MouseButtonSpec(MouseButton.RIGHT, "Right", 2f)
)

/**
 * Physical-style Left, Middle, and Right mouse buttons supporting press-and-hold
 * in both horizontal (portrait) and vertical (landscape) layouts.
 */
@Composable
fun MouseButtonBar(
    pressedButtons: Set<MouseButton>,
    enabled: Boolean,
    onButtonChanged: (MouseButton, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isVertical: Boolean = false
) {
    if (isVertical) {
        Column(
            modifier = modifier.width(92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BUTTON_SPECS.forEach { spec ->
                PhysicalMouseButton(
                    label = spec.label,
                    isPressed = spec.button in pressedButtons,
                    enabled = enabled,
                    onPressedChange = { pressed -> onButtonChanged(spec.button, pressed) },
                    modifier = Modifier
                        .weight(spec.weight)
                        .fillMaxWidth()
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(64.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BUTTON_SPECS.forEach { spec ->
                PhysicalMouseButton(
                    label = spec.label,
                    isPressed = spec.button in pressedButtons,
                    enabled = enabled,
                    onPressedChange = { pressed -> onButtonChanged(spec.button, pressed) },
                    modifier = Modifier
                        .weight(spec.weight)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun PhysicalMouseButton(
    label: String,
    isPressed: Boolean,
    enabled: Boolean,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor by animateColorAsState(
        targetValue = when {
            isPressed -> MaterialTheme.colorScheme.primaryContainer
            enabled -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.surface
        },
        label = "buttonBgColor"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isPressed) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline
        },
        label = "buttonBorderColor"
    )
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    var wasDown = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val isDown = event.changes.any { it.pressed }
                            if (isDown != wasDown) {
                                wasDown = isDown
                                onPressedChange(isDown)
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } finally {
                        if (wasDown) {
                            onPressedChange(false)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            }
        )
    }
}
