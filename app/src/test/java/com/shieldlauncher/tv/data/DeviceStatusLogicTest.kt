package com.shieldlauncher.tv.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceStatusLogicTest {

    @Test
    fun bluetoothAudioOutputType_filtersOnlyBluetoothAudioTypes() {
        assertTrue(DeviceStatusLogic.isBluetoothAudioOutputType(DeviceStatusLogic.TYPE_BLUETOOTH_A2DP))
        assertTrue(DeviceStatusLogic.isBluetoothAudioOutputType(DeviceStatusLogic.TYPE_BLE_HEADSET))
        assertTrue(DeviceStatusLogic.isBluetoothAudioOutputType(DeviceStatusLogic.TYPE_BLE_SPEAKER))
        assertTrue(DeviceStatusLogic.isBluetoothAudioOutputType(DeviceStatusLogic.TYPE_HEARING_AID))

        // Non-Bluetooth outputs must return false
        assertFalse(DeviceStatusLogic.isBluetoothAudioOutputType(2)) // TYPE_BUILTIN_SPEAKER
        assertFalse(DeviceStatusLogic.isBluetoothAudioOutputType(9)) // TYPE_HDMI
        assertFalse(DeviceStatusLogic.isBluetoothAudioOutputType(11)) // TYPE_USB_DEVICE
        assertFalse(DeviceStatusLogic.hasBluetoothAudioOutput(listOf(2, 9, 11)))
        assertTrue(DeviceStatusLogic.hasBluetoothAudioOutput(listOf(9, DeviceStatusLogic.TYPE_BLUETOOTH_A2DP)))
    }

    @Test
    fun lowBatteryThreshold_isStrictlyOneToNineteen() {
        assertFalse(DeviceStatusLogic.isLowBatteryPercent(-1))
        assertFalse(DeviceStatusLogic.isLowBatteryPercent(0))
        assertTrue(DeviceStatusLogic.isLowBatteryPercent(1))
        assertTrue(DeviceStatusLogic.isLowBatteryPercent(10))
        assertTrue(DeviceStatusLogic.isLowBatteryPercent(19))
        assertFalse(DeviceStatusLogic.isLowBatteryPercent(20))
        assertFalse(DeviceStatusLogic.isLowBatteryPercent(50))
        assertFalse(DeviceStatusLogic.isLowBatteryPercent(100))
    }

    @Test
    fun hasLowRemoteBattery_ignoresDisconnectedAndNonPeripheralDevices() {
        val disconnectedRemote = PeripheralBatterySnapshot(
            id = "AA:BB:CC:DD:EE:01",
            name = "SHIELD Remote",
            isPeripheralClass = true,
            isConnected = false,
            batteryPercent = 12,
        )
        assertFalse(DeviceStatusLogic.hasLowRemoteBattery(listOf(disconnectedRemote)))

        val healthyConnectedRemote = disconnectedRemote.copy(
            isConnected = true,
            batteryPercent = 20,
        )
        assertFalse(DeviceStatusLogic.hasLowRemoteBattery(listOf(healthyConnectedRemote)))

        val unknownBatteryRemote = disconnectedRemote.copy(
            isConnected = true,
            batteryPercent = -1,
        )
        assertFalse(DeviceStatusLogic.hasLowRemoteBattery(listOf(unknownBatteryRemote)))

        val connectedNonPeripheral = PeripheralBatterySnapshot(
            id = "AA:BB:CC:DD:EE:02",
            name = "Sony WH-1000XM5",
            isPeripheralClass = false,
            isConnected = true,
            batteryPercent = 10,
        )
        assertFalse(DeviceStatusLogic.hasLowRemoteBattery(listOf(connectedNonPeripheral)))

        val connectedLowRemoteByClass = PeripheralBatterySnapshot(
            id = "AA:BB:CC:DD:EE:03",
            name = "Generic HID",
            isPeripheralClass = true,
            isConnected = true,
            batteryPercent = 15,
        )
        assertTrue(DeviceStatusLogic.hasLowRemoteBattery(listOf(connectedLowRemoteByClass)))

        val connectedLowRemoteByName = PeripheralBatterySnapshot(
            id = "AA:BB:CC:DD:EE:04",
            name = "SHIELD Remote",
            isPeripheralClass = false,
            isConnected = true,
            batteryPercent = 5,
        )
        assertTrue(DeviceStatusLogic.hasLowRemoteBattery(listOf(connectedLowRemoteByName)))
    }
}
