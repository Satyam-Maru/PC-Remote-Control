package com.moj.remotecontrol.bluetooth.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Centralizes Android version-specific Bluetooth and notification permission checks.
 */
@Singleton
class BluetoothPermissionHelper @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    /**
     * Permissions strictly required to operate as a Bluetooth HID device.
     */
    fun requiredBluetoothPermissions(): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
        } else {
            listOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }

    /**
     * Optional notification permission for Android 13+ foreground service visibility.
     */
    fun optionalNotificationPermission(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        }

    fun allPermissionsToRequest(): Array<String> = buildList {
        addAll(requiredBluetoothPermissions())
        optionalNotificationPermission()?.let { add(it) }
    }.toTypedArray()

    fun hasRequiredBluetoothPermissions(): Boolean =
        requiredBluetoothPermissions().all { permission ->
            ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED
        }
}
