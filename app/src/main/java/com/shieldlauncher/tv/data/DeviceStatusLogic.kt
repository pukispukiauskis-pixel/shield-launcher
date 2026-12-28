package com.shieldlauncher.tv.data

import java.util.Locale

data class TopBarDeviceIndicators(
    val bluetoothAudioConnected: Boolean = false,
    val connectedAudioBatteryPercent: Int? = null,
    val remoteBatteryLow: Boolean = false,
    val isUsbStorageConnected: Boolean = false,
)

data class StorageVolumeSnapshot(
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val state: String?,
)

data class PeripheralBatterySnapshot(
    val id: String,
    val name: String?,
    val isPeripheralClass: Boolean,
    val isConnected: Boolean,
    val batteryPercent: Int,
)

data class AudioDeviceBatterySnapshot(
    val id: String,
    val name: String?,
    val isAudioVideoClass: Boolean,
    val matchesActiveAudioOutput: Boolean,
    val isConnected: Boolean,
    val batteryPercent: Int,
)

/**
 * Pure, unit-testable filtering and threshold logic for minimalist Top Bar status indicators:
 * 1. Connected Bluetooth audio output devices (A2DP, BLE headset/speaker, hearing aid).
 * 2. Connected Bluetooth headphones/audio device battery percentage (valid 1..100, else null).
 * 3. Connected Bluetooth remote/peripheral low-battery alert strictly in 1..19%.
 */
object DeviceStatusLogic {

    // Mirrors android.media.AudioDeviceInfo constants for pure JVM testability
    const val TYPE_BLUETOOTH_A2DP: Int = 8
    const val TYPE_HEARING_AID: Int = 23
    const val TYPE_BLE_HEADSET: Int = 26
    const val TYPE_BLE_SPEAKER: Int = 27

    const val LOW_BATTERY_MIN_PERCENT: Int = 1
    const val LOW_BATTERY_MAX_PERCENT: Int = 19
    const val MEDIA_STATE_MOUNTED: String = "mounted"

    fun hasMountedRemovableStorage(volumes: Collection<StorageVolumeSnapshot>): Boolean {
        return volumes.any { volume ->
            volume.isRemovable &&
                !volume.isPrimary &&
                volume.state.equals(MEDIA_STATE_MOUNTED, ignoreCase = true)
        }
    }

    fun isBluetoothAudioOutputType(deviceType: Int): Boolean {
        return deviceType == TYPE_BLUETOOTH_A2DP ||
            deviceType == TYPE_BLE_HEADSET ||
            deviceType == TYPE_BLE_SPEAKER ||
            deviceType == TYPE_HEARING_AID
    }

    fun hasBluetoothAudioOutput(outputDeviceTypes: Collection<Int>): Boolean {
        return outputDeviceTypes.any(::isBluetoothAudioOutputType)
    }

    fun sanitizeBatteryPercent(batteryPercent: Int): Int? {
        return batteryPercent.takeIf { it in 1..100 }
    }

    fun resolveConnectedAudioBatteryPercent(
        devices: Collection<AudioDeviceBatterySnapshot>,
    ): Int? {
        val candidates = devices.filter { device ->
            device.isConnected &&
                (device.matchesActiveAudioOutput || device.isAudioVideoClass) &&
                sanitizeBatteryPercent(device.batteryPercent) != null
        }
        val preferred = candidates.firstOrNull { it.matchesActiveAudioOutput }
            ?: candidates.firstOrNull()
        return preferred?.let { sanitizeBatteryPercent(it.batteryPercent) }
    }

    fun isRemoteOrPeripheral(name: String?, isPeripheralClass: Boolean): Boolean {
        if (isPeripheralClass) return true
        val norm = name?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (norm.isEmpty()) return false
        return norm.contains("shield") ||
            norm.contains("remote") ||
            norm.contains("controller") ||
            norm.contains("gamepad")
    }

    /**
     * Triggers low-battery warning ONLY for valid percentages strictly in 1..19.
     * Ignores unknown (-1), invalid (0), and healthy (>= 20) levels.
     */
    fun isLowBatteryPercent(batteryPercent: Int): Boolean {
        return batteryPercent in LOW_BATTERY_MIN_PERCENT..LOW_BATTERY_MAX_PERCENT
    }

    fun hasLowRemoteBattery(devices: Collection<PeripheralBatterySnapshot>): Boolean {
        return devices.any { device ->
            device.isConnected &&
                isRemoteOrPeripheral(device.name, device.isPeripheralClass) &&
                isLowBatteryPercent(device.batteryPercent)
        }
    }
}
