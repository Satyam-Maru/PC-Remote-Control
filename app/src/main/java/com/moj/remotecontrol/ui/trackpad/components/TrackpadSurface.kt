package com.moj.remotecontrol.ui.trackpad.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.moj.remotecontrol.domain.gesture.PointerPosition

/**
 * Multi-touch trackpad surface capturing raw pointer down/move/up events without gesture delays,
 * reusing buffers to avoid per-frame GC allocations during long sessions and keeping the screen
 * awake while connected.
 */
@Composable
fun TrackpadSurface(
    isConnected: Boolean,
    isDragActive: Boolean,
    onPointerDown: (pointerId: Int, x: Float, y: Float, activePointers: List<PointerPosition>, eventTimeMs: Long) -> Unit,
    onPointerMove: (activePointers: List<PointerPosition>, eventTimeMs: Long) -> Unit,
    onPointerUp: (pointerId: Int, remainingPointers: List<PointerPosition>, eventTimeMs: Long) -> Unit,
    onPointerCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    DisposableEffect(view, isConnected) {
        view.keepScreenOn = isConnected
        onDispose {
            view.keepScreenOn = false
        }
    }

    var isTouching by remember { mutableStateOf(false) }
    val touchOffsets = remember { ArrayList<Offset>(4) }
    var touchDrawTick by remember { mutableIntStateOf(0) }

    val surfaceShape = RoundedCornerShape(24.dp)
    val borderColor = when {
        isDragActive -> MaterialTheme.colorScheme.primary
        isConnected -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    }

    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
    val glowColor = MaterialTheme.colorScheme.primary
    val glowOuterColor = remember(glowColor) { glowColor.copy(alpha = 0.09f) }
    val glowMidColor = remember(glowColor) { glowColor.copy(alpha = 0.22f) }
    val glowCoreColor = remember(glowColor) { glowColor.copy(alpha = 0.55f) }

    Box(
        modifier = modifier
            .clip(surfaceShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(width = if (isDragActive) 1.5.dp else 1.dp, color = borderColor, shape = surfaceShape)
            .systemGestureExclusion()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    val previousPressedIds = HashSet<Long>(4)
                    val currentPressedIds = HashSet<Long>(4)
                    val activePointers = ArrayList<PointerPosition>(4)
                    val addedPointers = ArrayList<PointerInputChange>(4)
                    val removedPointers = ArrayList<PointerInputChange>(4)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val changes = event.changes

                            activePointers.clear()
                            touchOffsets.clear()
                            currentPressedIds.clear()
                            addedPointers.clear()
                            removedPointers.clear()

                            var anyMoved = false
                            for (i in changes.indices) {
                                val change = changes[i]
                                if (change.pressed) {
                                    val idLong = change.id.value
                                    currentPressedIds.add(idLong)
                                    activePointers.add(
                                        PointerPosition(
                                            id = idLong.toInt(),
                                            x = change.position.x,
                                            y = change.position.y
                                        )
                                    )
                                    touchOffsets.add(change.position)
                                    if (!previousPressedIds.contains(idLong)) {
                                        addedPointers.add(change)
                                    }
                                    if (change.position != change.previousPosition) {
                                        anyMoved = true
                                    }
                                } else if (previousPressedIds.contains(change.id.value)) {
                                    removedPointers.add(change)
                                }
                            }

                            touchDrawTick++
                            val nowTouching = activePointers.isNotEmpty()
                            if (nowTouching != isTouching) {
                                isTouching = nowTouching
                            }

                            val eventTimeMs = changes.firstOrNull()?.uptimeMillis
                                ?: android.os.SystemClock.uptimeMillis()

                            for (i in addedPointers.indices) {
                                val pointer = addedPointers[i]
                                onPointerDown(
                                    pointer.id.value.toInt(),
                                    pointer.position.x,
                                    pointer.position.y,
                                    activePointers,
                                    eventTimeMs
                                )
                            }

                            for (i in removedPointers.indices) {
                                val pointer = removedPointers[i]
                                onPointerUp(pointer.id.value.toInt(), activePointers, eventTimeMs)
                            }

                            if (addedPointers.isEmpty() && removedPointers.isEmpty() && anyMoved) {
                                onPointerMove(activePointers, eventTimeMs)
                            }

                            for (i in changes.indices) {
                                changes[i].consume()
                            }

                            previousPressedIds.clear()
                            previousPressedIds.addAll(currentPressedIds)
                        }
                    } finally {
                        touchOffsets.clear()
                        touchDrawTick++
                        isTouching = false
                        onPointerCancel()
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subscribe to draw-phase invalidation without allocating lists or recomposing.
            touchDrawTick

            val spacingPx = 28.dp.toPx()
            val dotRadius = 1.25.dp.toPx()
            var x = spacingPx
            while (x < size.width) {
                var y = spacingPx
                while (y < size.height) {
                    drawCircle(
                        color = dotColor,
                        radius = dotRadius,
                        center = Offset(x, y)
                    )
                    y += spacingPx
                }
                x += spacingPx
            }

            val outerRadius = 46.dp.toPx()
            val midRadius = 24.dp.toPx()
            val innerRadius = 11.dp.toPx()
            for (i in touchOffsets.indices) {
                val touchOffset = touchOffsets[i]
                drawCircle(
                    color = glowOuterColor,
                    radius = outerRadius,
                    center = touchOffset
                )
                drawCircle(
                    color = glowMidColor,
                    radius = midRadius,
                    center = touchOffset
                )
                drawCircle(
                    color = glowCoreColor,
                    radius = innerRadius,
                    center = touchOffset
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val statusLabel = when {
                isDragActive -> "DRAGGING"
                !isConnected -> "CONNECT TO A LAPTOP TO CONTROL CURSOR"
                else -> "TRACKPAD"
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (isDragActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                }
            )
        }

        if (!isTouching) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "1 finger: move / tap / double-tap drag  •  2 fingers: scroll / tap right-click",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }
        }
    }
}
