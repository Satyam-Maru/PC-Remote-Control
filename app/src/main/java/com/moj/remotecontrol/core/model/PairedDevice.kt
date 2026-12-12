package com.moj.remotecontrol.core.model

/**
 * Represents a previously paired Bluetooth host (laptop/PC) available for HID connection.
 */
data class PairedDevice(
    val name: String,
    val address: String,
    val isLikelyComputer: Boolean = false
)
