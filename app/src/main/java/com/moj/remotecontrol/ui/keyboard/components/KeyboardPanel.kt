package com.moj.remotecontrol.ui.keyboard.components

import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moj.remotecontrol.bluetooth.hid.HidKeyCode
import com.moj.remotecontrol.ui.keyboard.KeyAction
import com.moj.remotecontrol.ui.keyboard.KeySpec
import com.moj.remotecontrol.ui.keyboard.KeyboardLayouts
import com.moj.remotecontrol.ui.keyboard.KeyboardPage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full Bluetooth HID Keyboard workspace supporting:
 * - Quick Windows shortcut chips (Alt+Tab, Win+D, Ctrl+C/V/Z/A, Esc, PrtSc)
 * - Sticky modifier toggles (Ctrl, Alt, Shift, Win) & page tabs (ABC / #+= / Fn)
 * - Text & clipboard paste-to-PC input box for phone IME / voice / swipe typing
 * - Built-in tactile 5-row PC keyboard with hold-to-repeat on navigation/edit keys
 */
@Composable
fun KeyboardPanel(
    isConnected: Boolean,
    isLandscape: Boolean,
    activeModifiers: Int,
    keyboardPage: KeyboardPage,
    onToggleModifier: (Int) -> Unit,
    onSelectPage: (KeyboardPage) -> Unit,
    onKeyPress: (keyCode: Byte, baseModifiers: Int) -> Unit,
    onShortcutPress: (keyCode: Byte, modifiersMask: Int) -> Unit,
    onSendText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(ClipboardManager::class.java)
    }
    var draftText by rememberSaveable { mutableStateOf("") }
    val isShiftLatched = (activeModifiers and HidKeyCode.MOD_LEFT_SHIFT) != 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
            .padding(horizontal = 10.dp, vertical = if (isLandscape) 8.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp)
    ) {
        if (!isConnected) {
            Text(
                text = "CONNECT TO A LAPTOP TO TYPE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }

        // Quick Windows shortcut chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            KeyboardLayouts.QUICK_SHORTCUTS.forEach { shortcut ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        .clickable(enabled = isConnected) {
                            onShortcutPress(shortcut.keyCode, shortcut.modifiersMask)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = shortcut.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isConnected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        }
                    )
                }
            }
        }

        // Phone IME / clipboard paste bar (compact single row)
        if (!isLandscape) {
            TypeAndPasteBar(
                draftText = draftText,
                enabled = isConnected,
                onTextChange = { draftText = it },
                onPasteClick = {
                    val clip = clipboard?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                        .orEmpty()
                    if (clip.isNotEmpty() && isConnected) {
                        onSendText(clip)
                    }
                },
                onSendClick = {
                    if (draftText.isNotEmpty() && isConnected) {
                        onSendText(draftText)
                        draftText = ""
                    }
                }
            )
        }

        // Sticky Modifiers + Page Tabs row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KeyboardLayouts.MODIFIERS.forEach { mod ->
                val active = (activeModifiers and mod.mask) != 0
                FilterChip(
                    selected = active,
                    onClick = { onToggleModifier(mod.mask) },
                    enabled = isConnected,
                    label = {
                        Text(
                            text = mod.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            KeyboardPage.entries.forEach { page ->
                val selected = keyboardPage == page
                FilterChip(
                    selected = selected,
                    onClick = { onSelectPage(page) },
                    label = {
                        Text(
                            text = page.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }

            if (isLandscape) {
                IconButton(
                    onClick = {
                        val clip = clipboard?.primaryClip
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)
                            ?.coerceToText(context)
                            ?.toString()
                            .orEmpty()
                        if (clip.isNotEmpty() && isConnected) {
                            onSendText(clip)
                        }
                    },
                    enabled = isConnected,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = "Paste clipboard to PC",
                        tint = if (isConnected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 5-row PC Keyboard grid filling remaining height
        val rows = KeyboardLayouts.rowsForPage(keyboardPage)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 5.dp else 6.dp)
        ) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    row.forEach { key ->
                        val isShiftActive =
                            key.action is KeyAction.ToggleShift && isShiftLatched
                        val displayLabel = if (isShiftLatched && key.shiftedLabel != null) {
                            key.shiftedLabel
                        } else {
                            key.label
                        }
                        KeyboardKeyCap(
                            label = displayLabel,
                            enabled = isConnected || key.action is KeyAction.SwitchPage,
                            highlighted = isShiftActive,
                            accent = key.accent,
                            repeatable = (key.action as? KeyAction.HidKey)?.repeatable == true,
                            onPress = {
                                when (val action = key.action) {
                                    is KeyAction.HidKey -> onKeyPress(action.keyCode, action.baseModifiers)
                                    is KeyAction.ToggleShift -> onToggleModifier(HidKeyCode.MOD_LEFT_SHIFT)
                                    is KeyAction.SwitchPage -> onSelectPage(action.page)
                                }
                            },
                            modifier = Modifier
                                .weight(key.weight)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeAndPasteBar(
    draftText: String,
    enabled: Boolean,
    onTextChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onSendClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (draftText.isEmpty()) {
                Text(
                    text = "Type with phone keyboard or paste…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = draftText,
                onValueChange = onTextChange,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSendClick() }),
                modifier = Modifier.fillMaxWidth()
            )
        }

        FilledTonalIconButton(
            onClick = onPasteClick,
            enabled = enabled,
            modifier = Modifier.size(46.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = "Paste clipboard to laptop",
                modifier = Modifier.size(20.dp)
            )
        }

        FilledTonalIconButton(
            onClick = onSendClick,
            enabled = enabled && draftText.isNotEmpty(),
            modifier = Modifier.size(46.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = "Send text to laptop",
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun KeyboardKeyCap(
    label: String,
    enabled: Boolean,
    highlighted: Boolean,
    accent: Boolean,
    repeatable: Boolean,
    onPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val latestOnPress by rememberUpdatedState(onPress)
    var isPressed by remember { mutableStateOf(false) }

    val bgColor = when {
        isPressed || highlighted -> MaterialTheme.colorScheme.primaryContainer
        accent -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val borderColor = when {
        isPressed || highlighted -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    val textColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        isPressed || highlighted -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .pointerInput(enabled, repeatable) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    var repeatJob: kotlinx.coroutines.Job? = null
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val down = event.changes.any { it.pressed }
                            if (down && !isPressed) {
                                isPressed = true
                                latestOnPress()
                                if (repeatable) {
                                    repeatJob?.cancel()
                                    repeatJob = scope.launch {
                                        delay(360L)
                                        while (isPressed) {
                                            latestOnPress()
                                            delay(55L)
                                        }
                                    }
                                }
                            } else if (!down && isPressed) {
                                isPressed = false
                                repeatJob?.cancel()
                                repeatJob = null
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } finally {
                        isPressed = false
                        repeatJob?.cancel()
                    }
                }
            }
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = if (label.length > 2) 11.sp else 14.sp,
            fontWeight = if (accent || highlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
