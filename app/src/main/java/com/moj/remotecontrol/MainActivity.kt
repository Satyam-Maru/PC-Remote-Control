package com.moj.remotecontrol

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.moj.remotecontrol.bluetooth.permission.BluetoothPermissionHelper
import com.moj.remotecontrol.ui.theme.RemoteControlTheme
import com.moj.remotecontrol.ui.trackpad.TrackpadScreen
import com.moj.remotecontrol.ui.trackpad.TrackpadViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var permissionHelper: BluetoothPermissionHelper

    private val trackpadViewModel: TrackpadViewModel by viewModels()

    private var hasPromptedPermissionsThisSession = false
    private var lastPromptedWithRationale = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        trackpadViewModel.refreshBluetoothState()
    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        trackpadViewModel.refreshBluetoothState()
    }

    private val discoverableLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        trackpadViewModel.refreshBondedDevices()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (!permissionHelper.hasRequiredBluetoothPermissions()) {
            requestBluetoothPermissions()
        }

        setContent {
            RemoteControlTheme {
                TrackpadScreen(
                    onRequestPermissions = ::handlePermissionRequestClick,
                    onEnableBluetooth = ::requestEnableBluetooth,
                    onMakeDiscoverable = ::requestDiscoverable,
                    onOpenBluetoothSettings = ::openBluetoothSettings,
                    onToggleOrientation = ::toggleOrientation,
                    viewModel = trackpadViewModel
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        trackpadViewModel.refreshBluetoothState()
    }

    private fun handlePermissionRequestClick() {
        val shouldShowRationaleNow = permissionHelper.requiredBluetoothPermissions().any { perm ->
            shouldShowRequestPermissionRationale(perm)
        }
        // If already asked and system won't show the dialog anymore, direct user to App Settings.
        if (hasPromptedPermissionsThisSession && !shouldShowRationaleNow && !lastPromptedWithRationale) {
            openAppSettings()
        } else {
            requestBluetoothPermissions()
        }
    }

    private fun requestBluetoothPermissions() {
        lastPromptedWithRationale = permissionHelper.requiredBluetoothPermissions().any { perm ->
            shouldShowRequestPermissionRationale(perm)
        }
        hasPromptedPermissionsThisSession = true
        permissionLauncher.launch(permissionHelper.allPermissionsToRequest())
    }

    @SuppressLint("MissingPermission")
    private fun requestEnableBluetooth() {
        if (!permissionHelper.hasRequiredBluetoothPermissions()) {
            handlePermissionRequestClick()
            return
        }
        runCatching {
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }.onFailure {
            openBluetoothSettings()
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestDiscoverable() {
        if (!permissionHelper.hasRequiredBluetoothPermissions()) {
            handlePermissionRequestClick()
            return
        }
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
        }
        runCatching {
            discoverableLauncher.launch(intent)
        }.onFailure {
            openBluetoothSettings()
        }
    }

    private fun openBluetoothSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    private fun toggleOrientation(currentlyLandscape: Boolean) {
        requestedOrientation = if (currentlyLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun openAppSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
            startActivity(intent)
        }
    }
}
