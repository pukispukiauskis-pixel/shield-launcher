package com.shieldlauncher.tv.data

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.input.InputManager
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.storage.StorageManager
import android.view.InputDevice
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Reactive, zero-polling monitor for minimalist Top Bar status indicators:
 * 1. Bluetooth audio/headphones via [AudioManager.registerAudioDeviceCallback].
 * 2. Real-time connected Bluetooth headphones battery percentage (`1..100` or `null`).
 * 3. Connected Bluetooth remote/peripheral low battery (< 20%) via broadcast receiver,
 *    safe reflective bonded-device queries, and API 31+ InputDevice.batteryState fallback.
 *
 * Collect inside `repeatOnLifecycle(Lifecycle.State.STARTED)` so all callbacks and receivers
 * unregister cleanly whenever the launcher stops or goes to background.
 */
class DeviceStatusMonitor(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val bluetoothAdapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val inputManager =
        appContext.getSystemService(Context.INPUT_SERVICE) as? InputManager
    private val storageManager =
        appContext.getSystemService(Context.STORAGE_SERVICE) as? StorageManager

    fun observeIndicators(): Flow<TopBarDeviceIndicators> = callbackFlow {
        val broadcastBatteryLevels = ConcurrentHashMap<String, Int>()
        val aclConnectedAddresses = ConcurrentHashMap.newKeySet<String>()
        var delayedUsbRecheckJob: Job? = null

        fun emitCurrent() {
            val activeAudioOutputs = readActiveBluetoothAudioOutputs()
            val isAudioConnected = activeAudioOutputs.isNotEmpty()
            val audioBatteryPercent = if (isAudioConnected) {
                readConnectedAudioBatteryPercent(
                    activeAudioOutputs = activeAudioOutputs,
                    broadcastBatteryLevels = broadcastBatteryLevels,
                    aclConnectedAddresses = aclConnectedAddresses,
                )
            } else {
                null
            }
            val remoteLow = readRemoteBatteryLow(
                broadcastBatteryLevels = broadcastBatteryLevels,
                aclConnectedAddresses = aclConnectedAddresses,
            )
            val usbStorageConnected = readUsbStorageConnected()
            trySend(
                TopBarDeviceIndicators(
                    bluetoothAudioConnected = isAudioConnected,
                    connectedAudioBatteryPercent = audioBatteryPercent,
                    remoteBatteryLow = remoteLow,
                    isUsbStorageConnected = usbStorageConnected,
                ),
            )
        }

        // Initial snapshot
        emitCurrent()

        // 1. Reactive AudioDeviceCallback for Bluetooth audio outputs (zero polling)
        val audioCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                emitCurrent()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                emitCurrent()
            }
        }
        val audioCallbackRegistered = runCatching {
            audioManager?.registerAudioDeviceCallback(audioCallback, null)
            audioManager != null
        }.getOrDefault(false)

        // 2. Reactive BroadcastReceiver for Bluetooth battery, ACL, and A2DP connection state
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent == null) return
                val device = extractBluetoothDevice(intent)
                val address = runCatching { device?.address }.getOrNull()

                when (intent.action) {
                    ACTION_BATTERY_LEVEL_CHANGED -> {
                        val level = intent.getIntExtra(EXTRA_BATTERY_LEVEL, BATTERY_LEVEL_UNKNOWN)
                        if (address != null) {
                            if (level in 1..100) {
                                broadcastBatteryLevels[address] = level
                            } else {
                                broadcastBatteryLevels.remove(address)
                            }
                        }
                    }

                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        if (address != null) {
                            aclConnectedAddresses.add(address)
                        }
                    }

                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        if (address != null) {
                            aclConnectedAddresses.remove(address)
                            broadcastBatteryLevels.remove(address)
                        }
                    }

                    BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                        val state = intent.getIntExtra(
                            BluetoothA2dp.EXTRA_STATE,
                            BluetoothA2dp.STATE_DISCONNECTED,
                        )
                        if (address != null) {
                            if (state == BluetoothA2dp.STATE_CONNECTED) {
                                aclConnectedAddresses.add(address)
                            } else if (state == BluetoothA2dp.STATE_DISCONNECTED) {
                                aclConnectedAddresses.remove(address)
                                broadcastBatteryLevels.remove(address)
                            }
                        }
                    }

                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        val state = intent.getIntExtra(
                            BluetoothAdapter.EXTRA_STATE,
                            BluetoothAdapter.STATE_OFF,
                        )
                        if (state == BluetoothAdapter.STATE_OFF ||
                            state == BluetoothAdapter.STATE_TURNING_OFF
                        ) {
                            aclConnectedAddresses.clear()
                            broadcastBatteryLevels.clear()
                        }
                    }
                }
                emitCurrent()
            }
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }

        val receiverRegistered = registerSafeReceiver(receiver, filter)

        // 3. Reactive BroadcastReceiver for removable media mount/unmount events (requires file:// scheme)
        val mediaReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                emitCurrent()
            }
        }
        val mediaFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
            addDataScheme("file")
        }
        val mediaReceiverRegistered = registerSafeReceiver(mediaReceiver, mediaFilter)

        // 4. Reactive BroadcastReceiver for USB attach/detach (with a single delayed re-check for mount completion)
        val usbReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                emitCurrent()
                delayedUsbRecheckJob?.cancel()
                delayedUsbRecheckJob = launch {
                    delay(1_500L)
                    emitCurrent()
                }
            }
        }
        val usbFilter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        val usbReceiverRegistered = registerSafeReceiver(usbReceiver, usbFilter)

        awaitClose {
            delayedUsbRecheckJob?.cancel()
            if (audioCallbackRegistered) {
                runCatching { audioManager?.unregisterAudioDeviceCallback(audioCallback) }
            }
            if (receiverRegistered) {
                runCatching { appContext.unregisterReceiver(receiver) }
            }
            if (mediaReceiverRegistered) {
                runCatching { appContext.unregisterReceiver(mediaReceiver) }
            }
            if (usbReceiverRegistered) {
                runCatching { appContext.unregisterReceiver(usbReceiver) }
            }
        }
    }.distinctUntilChanged()

    private fun registerSafeReceiver(receiver: BroadcastReceiver, filter: IntentFilter): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(receiver, filter)
            }
        }.isSuccess
    }

    private fun readUsbStorageConnected(): Boolean {
        return runCatching {
            val volumes = storageManager?.storageVolumes.orEmpty().map { volume ->
                StorageVolumeSnapshot(
                    isPrimary = volume.isPrimary,
                    isRemovable = volume.isRemovable,
                    state = volume.state,
                )
            }
            DeviceStatusLogic.hasMountedRemovableStorage(volumes)
        }.getOrDefault(false)
    }

    private data class ActiveAudioOutput(
        val address: String?,
        val productName: String?,
    )

    private fun readActiveBluetoothAudioOutputs(): List<ActiveAudioOutput> {
        return runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                ?.filter { DeviceStatusLogic.isBluetoothAudioOutputType(it.type) }
                ?.map { info ->
                    ActiveAudioOutput(
                        address = runCatching { info.address }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() },
                        productName = runCatching { info.productName?.toString() }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() },
                    )
                }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun readConnectedAudioBatteryPercent(
        activeAudioOutputs: List<ActiveAudioOutput>,
        broadcastBatteryLevels: Map<String, Int>,
        aclConnectedAddresses: Set<String>,
    ): Int? {
        val adapter = bluetoothAdapter ?: return null
        if (!hasBluetoothConnectPermission()) return null
        val isEnabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!isEnabled) return null

        val activeAddresses = activeAudioOutputs.mapNotNullTo(HashSet()) { it.address?.lowercase(Locale.ROOT) }
        val activeNames = activeAudioOutputs.mapNotNullTo(HashSet()) { it.productName?.lowercase(Locale.ROOT) }

        val snapshots = ArrayList<AudioDeviceBatterySnapshot>()
        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        for (device in bonded) {
            val address = runCatching { device.address }.getOrNull() ?: continue
            val name = runCatching { device.name }.getOrNull()
            val isAudioVideoClass = runCatching {
                device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
            }.getOrDefault(false)

            val matchesActiveOutput = address.lowercase(Locale.ROOT) in activeAddresses ||
                (name != null && name.trim().lowercase(Locale.ROOT) in activeNames)

            val connected = isDeviceConnectedReflective(device) ||
                (address in aclConnectedAddresses) ||
                matchesActiveOutput

            val reflectedLevel = getBatteryLevelReflective(device)
            val effectiveLevel = when {
                reflectedLevel in 1..100 -> reflectedLevel
                else -> broadcastBatteryLevels[address] ?: BATTERY_LEVEL_UNKNOWN
            }

            snapshots.add(
                AudioDeviceBatterySnapshot(
                    id = address,
                    name = name,
                    isAudioVideoClass = isAudioVideoClass,
                    matchesActiveAudioOutput = matchesActiveOutput,
                    isConnected = connected,
                    batteryPercent = effectiveLevel,
                ),
            )
        }

        return DeviceStatusLogic.resolveConnectedAudioBatteryPercent(snapshots)
    }

    private fun readRemoteBatteryLow(
        broadcastBatteryLevels: Map<String, Int>,
        aclConnectedAddresses: Set<String>,
    ): Boolean {
        val snapshots = ArrayList<PeripheralBatterySnapshot>()

        // Source A: Bonded Bluetooth peripherals (safe on Shield TV Android 11; permission-guarded on API 31+)
        val adapter = bluetoothAdapter
        if (adapter != null && hasBluetoothConnectPermission()) {
            val isEnabled = runCatching { adapter.isEnabled }.getOrDefault(false)
            if (isEnabled) {
                val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
                for (device in bonded) {
                    val address = runCatching { device.address }.getOrNull() ?: continue
                    val name = runCatching { device.name }.getOrNull()
                    val isPeripheralClass = runCatching {
                        device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.PERIPHERAL
                    }.getOrDefault(false)

                    val connected = isDeviceConnectedReflective(device) || (address in aclConnectedAddresses)
                    val reflectedLevel = getBatteryLevelReflective(device)
                    val effectiveLevel = when {
                        reflectedLevel in 1..100 -> reflectedLevel
                        else -> broadcastBatteryLevels[address] ?: BATTERY_LEVEL_UNKNOWN
                    }

                    snapshots.add(
                        PeripheralBatterySnapshot(
                            id = address,
                            name = name,
                            isPeripheralClass = isPeripheralClass,
                            isConnected = connected,
                            batteryPercent = effectiveLevel,
                        ),
                    )
                }
            }
        }

        // Source B: API 31+ InputDevice.batteryState fallback (no Bluetooth permission required)
        val im = inputManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && im != null) {
            runCatching {
                for (id in im.inputDeviceIds) {
                    val inputDevice = im.getInputDevice(id) ?: continue
                    if (inputDevice.isVirtual) continue
                    val batteryState = inputDevice.batteryState
                    if (!batteryState.isPresent) continue
                    val capacity = batteryState.capacity
                    if (capacity <= 0f || capacity.isNaN()) continue
                    val percent = (capacity * 100f).toInt().coerceIn(1, 100)
                    val isRemoteSource = (inputDevice.sources and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD ||
                        (inputDevice.sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                        (inputDevice.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
                    snapshots.add(
                        PeripheralBatterySnapshot(
                            id = "input_$id",
                            name = inputDevice.name,
                            isPeripheralClass = isRemoteSource,
                            isConnected = true,
                            batteryPercent = percent,
                        ),
                    )
                }
            }
        }

        return DeviceStatusLogic.hasLowRemoteBattery(snapshots)
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun isDeviceConnectedReflective(device: BluetoothDevice): Boolean {
        return try {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        } catch (_: Throwable) {
            false
        }
    }

    private fun getBatteryLevelReflective(device: BluetoothDevice): Int {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            (method.invoke(device) as? Int) ?: BATTERY_LEVEL_UNKNOWN
        } catch (_: Throwable) {
            BATTERY_LEVEL_UNKNOWN
        }
    }

    @Suppress("DEPRECATION")
    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
        }.getOrNull()
    }

    companion object {
        private const val ACTION_BATTERY_LEVEL_CHANGED =
            "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BATTERY_LEVEL =
            "android.bluetooth.device.extra.BATTERY_LEVEL"
        private const val BATTERY_LEVEL_UNKNOWN = -1
    }
}
