package com.shieldlauncher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun sanitizeBatteryPercent_acceptsOneToHundredAndRejectsInvalid() {
        assertNull(DeviceStatusLogic.sanitizeBatteryPercent(-1))
        assertNull(DeviceStatusLogic.sanitizeBatteryPercent(0))
        assertEquals(1, DeviceStatusLogic.sanitizeBatteryPercent(1))
        assertEquals(85, DeviceStatusLogic.sanitizeBatteryPercent(85))
        assertEquals(100, DeviceStatusLogic.sanitizeBatteryPercent(100))
        assertNull(DeviceStatusLogic.sanitizeBatteryPercent(101))
    }

    @Test
    fun resolveConnectedAudioBatteryPercent_prefersActiveAudioAndIgnoresDisconnectedOrUnknown() {
        val disconnectedHeadphones = AudioDeviceBatterySnapshot(
            id = "AA:BB:CC:00:00:01",
            name = "Sony WH-1000XM5",
            isAudioVideoClass = true,
            matchesActiveAudioOutput = false,
            isConnected = false,
            batteryPercent = 85,
        )
        assertNull(DeviceStatusLogic.resolveConnectedAudioBatteryPercent(listOf(disconnectedHeadphones)))

        val unknownBatteryHeadphones = disconnectedHeadphones.copy(
            isConnected = true,
            matchesActiveAudioOutput = true,
            batteryPercent = -1,
        )
        assertNull(DeviceStatusLogic.resolveConnectedAudioBatteryPercent(listOf(unknownBatteryHeadphones)))

        val connectedAudioOther = AudioDeviceBatterySnapshot(
            id = "AA:BB:CC:00:00:02",
            name = "Soundbar",
            isAudioVideoClass = true,
            matchesActiveAudioOutput = false,
            isConnected = true,
            batteryPercent = 40,
        )
        val activeHeadphones = AudioDeviceBatterySnapshot(
            id = "AA:BB:CC:00:00:03",
            name = "AirPods Max",
            isAudioVideoClass = true,
            matchesActiveAudioOutput = true,
            isConnected = true,
            batteryPercent = 82,
        )
        assertEquals(
            82,
            DeviceStatusLogic.resolveConnectedAudioBatteryPercent(listOf(connectedAudioOther, activeHeadphones)),
        )

        // Connected non-audio device (e.g., Shield Remote) must not be reported as headphones battery
        val connectedRemote = AudioDeviceBatterySnapshot(
            id = "AA:BB:CC:00:00:04",
            name = "SHIELD Remote",
            isAudioVideoClass = false,
            matchesActiveAudioOutput = false,
            isConnected = true,
            batteryPercent = 15,
        )
        assertNull(DeviceStatusLogic.resolveConnectedAudioBatteryPercent(listOf(connectedRemote)))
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

    @Test
    fun hasMountedRemovableStorage_detectsOnlyMountedRemovableExternalVolumes() {
        val internalPrimary = StorageVolumeSnapshot(
            isPrimary = true,
            isRemovable = false,
            state = "mounted",
        )
        val unmountedUsb = StorageVolumeSnapshot(
            isPrimary = false,
            isRemovable = true,
            state = "unmounted",
        )
        val ejectedUsb = StorageVolumeSnapshot(
            isPrimary = false,
            isRemovable = true,
            state = "ejected",
        )
        val mountedUsb = StorageVolumeSnapshot(
            isPrimary = false,
            isRemovable = true,
            state = "mounted",
        )

        assertFalse(DeviceStatusLogic.hasMountedRemovableStorage(emptyList()))
        assertFalse(DeviceStatusLogic.hasMountedRemovableStorage(listOf(internalPrimary)))
        assertFalse(DeviceStatusLogic.hasMountedRemovableStorage(listOf(internalPrimary, unmountedUsb, ejectedUsb)))
        assertTrue(DeviceStatusLogic.hasMountedRemovableStorage(listOf(internalPrimary, mountedUsb)))
    }

    @Test
    fun bluetoothDeviceSorter_prioritizesAudioAndConnectedDevicesFirst() {
        val remote = PairedBluetoothDevice(
            address = "00:01",
            name = "SHIELD Remote",
            isAudioDevice = false,
            connectionState = BtConnectionState.CONNECTED,
            batteryPercent = 80,
        )
        val disconnectedHeadphones = PairedBluetoothDevice(
            address = "00:02",
            name = "Sony WH-1000XM5",
            isAudioDevice = true,
            connectionState = BtConnectionState.DISCONNECTED,
        )
        val connectingSpeaker = PairedBluetoothDevice(
            address = "00:03",
            name = "JBL Flip",
            isAudioDevice = true,
            connectionState = BtConnectionState.CONNECTING,
        )
        val connectedEarbuds = PairedBluetoothDevice(
            address = "00:04",
            name = "AirPods Pro",
            isAudioDevice = true,
            connectionState = BtConnectionState.CONNECTED,
            batteryPercent = 92,
        )

        val sorted = BluetoothDeviceSorter.sortForQuickMenu(
            listOf(remote, disconnectedHeadphones, connectingSpeaker, connectedEarbuds),
        )
        assertEquals(
            listOf("AirPods Pro", "JBL Flip", "Sony WH-1000XM5", "SHIELD Remote"),
            sorted.map { it.name },
        )
    }
}
