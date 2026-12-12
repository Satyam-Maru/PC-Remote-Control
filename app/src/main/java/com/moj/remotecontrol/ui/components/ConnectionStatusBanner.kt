package com.moj.remotecontrol.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moj.remotecontrol.core.model.BluetoothConnectionState
import com.moj.remotecontrol.core.model.RemoteTab
import com.moj.remotecontrol.ui.theme.StatusAmber
import com.moj.remotecontrol.ui.theme.StatusGreen
import com.moj.remotecontrol.ui.theme.StatusRed

/**
 * Bluetooth HID status header and quick-action bar.
 * Renders as a compact top row in portrait, or a full-height vertical column in landscape
 * so the trackpad gets maximum horizontal and vertical space.
 */
@Composable
fun ConnectionStatusBanner(
    connectionState: BluetoothConnectionState,
    isVerticalColumn: Boolean,
    selectedTab: RemoteTab = RemoteTab.TRACKPAD,
    onSelectTab: (RemoteTab) -> Unit = {},
    onOpenDevices: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleOrientation: () -> Unit,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onCancelConnecting: () -> Unit,
    onRetryError: () -> Unit,
    onDismissError: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor by animateColorAsState(
        targetValue = when (connectionState) {
            is BluetoothConnectionState.Connected -> StatusGreen
            is BluetoothConnectionState.Connecting,
            is BluetoothConnectionState.Initializing -> StatusAmber
            is BluetoothConnectionState.Error,
            is BluetoothConnectionState.BluetoothDisabled,
            is BluetoothConnectionState.PermissionsRequired,
            is BluetoothConnectionState.Unsupported -> StatusRed
            is BluetoothConnectionState.Disconnected -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "statusDotColor"
    )

    val titleText = when (connectionState) {
        is BluetoothConnectionState.Connected -> connectionState.device.name
        is BluetoothConnectionState.Connecting -> "Connecting…"
        is BluetoothConnectionState.Disconnected -> "Not connected"
        is BluetoothConnectionState.Initializing -> "Starting HID…"
        is BluetoothConnectionState.BluetoothDisabled -> "Bluetooth off"
        is BluetoothConnectionState.PermissionsRequired -> "Permission needed"
        is BluetoothConnectionState.Unsupported -> "No Bluetooth"
        is BluetoothConnectionState.Error -> connectionState.failedDevice?.let {
            "Failed: ${it.name}"
        } ?: "Connection error"
    }

    val subtitleText = when (connectionState) {
        is BluetoothConnectionState.Connected -> "Bluetooth HID active"
        is BluetoothConnectionState.Connecting -> connectionState.device.name
        is BluetoothConnectionState.Disconnected -> "Tap to select laptop"
        is BluetoothConnectionState.Initializing -> "Registering profile"
        is BluetoothConnectionState.BluetoothDisabled -> "Turn on Bluetooth"
        is BluetoothConnectionState.PermissionsRequired -> "Grant Bluetooth access"
        is BluetoothConnectionState.Unsupported -> "Hardware unsupported"
        is BluetoothConnectionState.Error -> "Retry or pick device"
    }

    val onHeaderClick = {
        when (connectionState) {
            is BluetoothConnectionState.PermissionsRequired -> onRequestPermissions()
            is BluetoothConnectionState.BluetoothDisabled -> onEnableBluetooth()
            else -> onOpenDevices()
        }
    }

    if (isVerticalColumn) {
        VerticalBluetoothColumn(
            connectionState = connectionState,
            dotColor = dotColor,
            selectedTab = selectedTab,
            onSelectTab = onSelectTab,
            onHeaderClick = onHeaderClick,
            onOpenDevices = onOpenDevices,
            onOpenSettings = onOpenSettings,
            onToggleOrientation = onToggleOrientation,
            onRequestPermissions = onRequestPermissions,
            onEnableBluetooth = onEnableBluetooth,
            onCancelConnecting = onCancelConnecting,
            onRetryError = onRetryError,
            modifier = modifier
        )
    } else {
        HorizontalBluetoothRow(
            connectionState = connectionState,
            dotColor = dotColor,
            titleText = titleText,
            subtitleText = subtitleText,
            onHeaderClick = onHeaderClick,
            onOpenDevices = onOpenDevices,
            onOpenSettings = onOpenSettings,
            onToggleOrientation = onToggleOrientation,
            onRequestPermissions = onRequestPermissions,
            onEnableBluetooth = onEnableBluetooth,
            onCancelConnecting = onCancelConnecting,
            onRetryError = onRetryError,
            onDismissError = onDismissError,
            onDisconnect = onDisconnect,
            modifier = modifier
        )
    }
}

@Composable
private fun HorizontalBluetoothRow(
    connectionState: BluetoothConnectionState,
    dotColor: Color,
    titleText: String,
    subtitleText: String,
    onHeaderClick: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleOrientation: () -> Unit,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onCancelConnecting: () -> Unit,
    onRetryError: () -> Unit,
    onDismissError: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                .clickable(
                    enabled = connectionState !is BluetoothConnectionState.Unsupported,
                    onClick = onHeaderClick
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusIconBadge(connectionState = connectionState, dotColor = dotColor)

            Column(modifier = Modifier.weight(1f)) {
                StatusTitleRow(dotColor = dotColor, titleText = titleText, maxLines = 1)
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            PrimaryConnectionAction(
                connectionState = connectionState,
                fillWidth = false,
                onOpenDevices = onOpenDevices,
                onRequestPermissions = onRequestPermissions,
                onEnableBluetooth = onEnableBluetooth,
                onCancelConnecting = onCancelConnecting,
                onDisconnect = onDisconnect
            )

            IconButton(
                onClick = onToggleOrientation,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ScreenRotation,
                    contentDescription = "Switch to Landscape",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Trackpad Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(visible = connectionState is BluetoothConnectionState.Error) {
            val error = connectionState as? BluetoothConnectionState.Error ?: return@AnimatedVisibility
            ErrorRecoveryCard(
                error = error,
                onRetryError = onRetryError,
                onDismissError = onDismissError,
                onOpenDevices = onOpenDevices
            )
        }
    }
}

@Composable
private fun VerticalBluetoothColumn(
    connectionState: BluetoothConnectionState,
    dotColor: Color,
    selectedTab: RemoteTab,
    onSelectTab: (RemoteTab) -> Unit,
    onHeaderClick: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleOrientation: () -> Unit,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onCancelConnecting: () -> Unit,
    onRetryError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    val shortStatus = when (connectionState) {
        is BluetoothConnectionState.Connected -> "Live"
        is BluetoothConnectionState.Connecting -> "Wait…"
        is BluetoothConnectionState.Initializing -> "Init…"
        is BluetoothConnectionState.BluetoothDisabled -> "Off"
        is BluetoothConnectionState.PermissionsRequired -> "Allow"
        is BluetoothConnectionState.Unsupported -> "N/A"
        is BluetoothConnectionState.Error -> "Error"
        is BluetoothConnectionState.Disconnected -> "Idle"
    }

    Column(
        modifier = modifier
            .width(68.dp)
            .fillMaxHeight()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = connectionState !is BluetoothConnectionState.Unsupported) {
                        when (connectionState) {
                            is BluetoothConnectionState.Connected -> onOpenDevices()
                            is BluetoothConnectionState.Error -> onRetryError()
                            else -> onHeaderClick()
                        }
                    }
                    .padding(vertical = 4.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = shortStatus,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (connectionState is BluetoothConnectionState.Connecting) {
                RailActionButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Cancel connecting",
                    tint = dotColor,
                    onClick = onCancelConnecting
                )
            } else if (connectionState is BluetoothConnectionState.Error && connectionState.canRetry) {
                RailActionButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Retry Bluetooth connection",
                    tint = dotColor,
                    onClick = onRetryError
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RailActionButton(
                icon = if (selectedTab == RemoteTab.TRACKPAD) {
                    Icons.Rounded.Keyboard
                } else {
                    Icons.Rounded.TouchApp
                },
                contentDescription = if (selectedTab == RemoteTab.TRACKPAD) {
                    "Switch to Keyboard"
                } else {
                    "Switch to Trackpad"
                },
                tint = MaterialTheme.colorScheme.primary,
                highlighted = selectedTab == RemoteTab.KEYBOARD,
                onClick = {
                    val next = if (selectedTab == RemoteTab.TRACKPAD) {
                        RemoteTab.KEYBOARD
                    } else {
                        RemoteTab.TRACKPAD
                    }
                    onSelectTab(next)
                }
            )

            RailActionButton(
                icon = when (connectionState) {
                    is BluetoothConnectionState.Connected -> Icons.Rounded.BluetoothConnected
                    is BluetoothConnectionState.BluetoothDisabled -> Icons.Rounded.BluetoothDisabled
                    else -> Icons.Rounded.Bluetooth
                },
                contentDescription = "Bluetooth Devices",
                tint = when (connectionState) {
                    is BluetoothConnectionState.Connected -> StatusGreen
                    is BluetoothConnectionState.Error,
                    is BluetoothConnectionState.BluetoothDisabled,
                    is BluetoothConnectionState.PermissionsRequired -> StatusRed
                    else -> MaterialTheme.colorScheme.primary
                },
                highlighted = connectionState is BluetoothConnectionState.Connected,
                onClick = {
                    when (connectionState) {
                        is BluetoothConnectionState.PermissionsRequired -> onRequestPermissions()
                        is BluetoothConnectionState.BluetoothDisabled -> onEnableBluetooth()
                        else -> onOpenDevices()
                    }
                }
            )

            RailActionButton(
                icon = Icons.Rounded.ScreenRotation,
                contentDescription = "Switch to Portrait",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onToggleOrientation
            )

            RailActionButton(
                icon = Icons.Rounded.Tune,
                contentDescription = "Trackpad Settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun RailActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (highlighted) {
                    tint.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun StatusIconBadge(
    connectionState: BluetoothConnectionState,
    dotColor: Color
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when (connectionState) {
            is BluetoothConnectionState.Connecting,
            is BluetoothConnectionState.Initializing -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = dotColor
                )
            }

            is BluetoothConnectionState.Connected -> {
                Icon(
                    imageVector = Icons.Rounded.BluetoothConnected,
                    contentDescription = null,
                    tint = dotColor,
                    modifier = Modifier.size(19.dp)
                )
            }

            is BluetoothConnectionState.BluetoothDisabled -> {
                Icon(
                    imageVector = Icons.Rounded.BluetoothDisabled,
                    contentDescription = null,
                    tint = dotColor,
                    modifier = Modifier.size(19.dp)
                )
            }

            is BluetoothConnectionState.Error -> {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = dotColor,
                    modifier = Modifier.size(19.dp)
                )
            }

            else -> {
                Icon(
                    imageVector = Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = dotColor,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusTitleRow(
    dotColor: Color,
    titleText: String,
    maxLines: Int
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = titleText,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PrimaryConnectionAction(
    connectionState: BluetoothConnectionState,
    fillWidth: Boolean,
    onOpenDevices: () -> Unit,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onCancelConnecting: () -> Unit,
    onDisconnect: () -> Unit
) {
    val buttonModifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier
    val compactPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

    when (connectionState) {
        is BluetoothConnectionState.Connected -> {
            FilledTonalButton(
                onClick = onDisconnect,
                contentPadding = compactPadding,
                modifier = buttonModifier
            ) {
                Text("Disconnect", style = MaterialTheme.typography.labelMedium)
            }
        }

        is BluetoothConnectionState.Connecting -> {
            OutlinedButton(
                onClick = onCancelConnecting,
                contentPadding = compactPadding,
                modifier = buttonModifier
            ) {
                Text("Cancel", style = MaterialTheme.typography.labelMedium)
            }
        }

        is BluetoothConnectionState.PermissionsRequired -> {
            FilledTonalButton(
                onClick = onRequestPermissions,
                contentPadding = compactPadding,
                modifier = buttonModifier
            ) {
                Text("Allow", style = MaterialTheme.typography.labelMedium)
            }
        }

        is BluetoothConnectionState.BluetoothDisabled -> {
            FilledTonalButton(
                onClick = onEnableBluetooth,
                contentPadding = compactPadding,
                modifier = buttonModifier
            ) {
                Text("Turn On", style = MaterialTheme.typography.labelMedium)
            }
        }

        else -> {
            if (fillWidth) {
                FilledTonalButton(
                    onClick = onOpenDevices,
                    contentPadding = compactPadding,
                    modifier = buttonModifier
                ) {
                    Text("Connect", style = MaterialTheme.typography.labelMedium)
                }
            } else {
                IconButton(
                    onClick = onOpenDevices,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bluetooth,
                        contentDescription = "Devices",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorRecoveryCard(
    error: BluetoothConnectionState.Error,
    onRetryError: () -> Unit,
    onDismissError: () -> Unit,
    onOpenDevices: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StatusRed.copy(alpha = 0.12f))
            .border(1.dp, StatusRed.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = error.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onDismissError,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text("Dismiss", style = MaterialTheme.typography.labelMedium)
            }
            Spacer(modifier = Modifier.width(4.dp))
            if (error.canRetry) {
                FilledTonalButton(
                    onClick = onRetryError,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Retry", style = MaterialTheme.typography.labelMedium)
                }
            } else {
                FilledTonalButton(
                    onClick = onOpenDevices,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Devices", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
