package com.shieldlauncher.tv.data

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class BluetoothStatus {
    AUDIO_CONNECTED,
    CONNECTED,
    ON_IDLE,
    OFF,
}

enum class BtConnectionState {
    CONNECTED,
    CONNECTING,
    DISCONNECTED,
}

data class PairedBluetoothDevice(
    val address: String,
    val name: String,
    val isAudioDevice: Boolean,
    val connectionState: BtConnectionState,
    val batteryPercent: Int? = null,
    val device: BluetoothDevice? = null,
)

data class BluetoothQuickMenuState(
    val bluetoothEnabled: Boolean = true,
    val hasPermission: Boolean = true,
    val devices: List<PairedBluetoothDevice> = emptyList(),
    val statusMessage: String? = null,
)

/**
 * Pure-Kotlin sorter for the Quick Bluetooth Audio Menu:
 * 1. Audio devices (`AUDIO_VIDEO`) always appear above non-audio peripherals.
 * 2. Connected -> Connecting -> Disconnected.
 * 3. Alphabetical by display name.
 */
object BluetoothDeviceSorter {

    fun sortForQuickMenu(devices: Collection<PairedBluetoothDevice>): List<PairedBluetoothDevice> {
        return devices.sortedWith(
            compareByDescending<PairedBluetoothDevice> { it.isAudioDevice }
                .thenBy { stateRank(it.connectionState) }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )
    }

    private fun stateRank(state: BtConnectionState): Int = when (state) {
        BtConnectionState.CONNECTED -> 0
        BtConnectionState.CONNECTING -> 1
        BtConnectionState.DISCONNECTED -> 2
    }
}

class BluetoothMonitor(
    private val context: Context,
) {
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun observeStatus(): Flow<BluetoothStatus> = callbackFlow {
        fun emitCurrent() {
            trySend(readCurrentStatus())
        }

        emitCurrent()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                emitCurrent()
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        }

        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, filter)
            }
        }.isSuccess

        awaitClose {
            if (registered) {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }.distinctUntilChanged()

    private fun readCurrentStatus(): BluetoothStatus {
        // 1. Check active Bluetooth audio outputs via AudioManager (safe without BLUETOOTH_CONNECT on Android 11–14)
        val hasAudioDevice = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { device ->
                val type = device.type
                type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        (type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
            } == true
        }.getOrDefault(false)

        if (hasAudioDevice) return BluetoothStatus.AUDIO_CONNECTED

        // 2. Query BluetoothAdapter profiles safely (guarding Android 12+ BLUETOOTH_CONNECT & SecurityException)
        val adapter = bluetoothAdapter ?: return BluetoothStatus.OFF
        val isEnabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!isEnabled) return BluetoothStatus.OFF

        if (!hasBluetoothConnectPermission()) {
            return BluetoothStatus.ON_IDLE
        }

        return try {
            val a2dpState = adapter.getProfileConnectionState(BluetoothProfile.A2DP)
            val headsetState = adapter.getProfileConnectionState(BluetoothProfile.HEADSET)
            if (a2dpState == BluetoothProfile.STATE_CONNECTED ||
                headsetState == BluetoothProfile.STATE_CONNECTED
            ) {
                BluetoothStatus.AUDIO_CONNECTED
            } else {
                val hasBondedConnected = adapter.bondedDevices.orEmpty().any { device ->
                    isDeviceConnectedReflective(device)
                }
                if (hasBondedConnected) BluetoothStatus.CONNECTED else BluetoothStatus.ON_IDLE
            }
        } catch (_: SecurityException) {
            BluetoothStatus.ON_IDLE
        } catch (_: Throwable) {
            BluetoothStatus.ON_IDLE
        }
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun isDeviceConnectedReflective(device: BluetoothDevice): Boolean {
        return runCatching {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        }.getOrDefault(false)
    }
}

/**
 * Lifecycle-scoped controller for `BluetoothQuickMenuDialog`.
 * - Acquires `BluetoothProfile.A2DP` proxy ONLY while the dialog is open and closes it on `stop()`.
 * - Keeps the paired device list live-updated via ACL / A2DP / battery broadcasts.
 * - Attempts 1-click A2DP connect/disconnect via safe reflection, falling back cleanly to
 *   Android TV's Bluetooth settings if the OS restricts direct profile switching.
 */
class BluetoothA2dpQuickController(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val bluetoothAdapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _state = MutableStateFlow(BluetoothQuickMenuState())
    val state: StateFlow<BluetoothQuickMenuState> = _state.asStateFlow()

    @Volatile
    private var a2dpProxy: BluetoothA2dp? = null
    private var receiverRegistered = false
    private var started = false

    private val aclConnectedAddresses = ConcurrentHashMap.newKeySet<String>()
    private val pendingConnectingAddresses = ConcurrentHashMap.newKeySet<String>()
    private val broadcastBatteryLevels = ConcurrentHashMap<String, Int>()

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.A2DP && proxy is BluetoothA2dp) {
                if (!started) {
                    runCatching { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy) }
                    return
                }
                a2dpProxy = proxy
                refreshDevices()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = null
                refreshDevices()
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent == null) return
            val device = extractBluetoothDevice(intent)
            val address = runCatching { device?.address }.getOrNull()

            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    if (address != null) {
                        aclConnectedAddresses.add(address)
                        pendingConnectingAddresses.remove(address)
                    }
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (address != null) {
                        aclConnectedAddresses.remove(address)
                        pendingConnectingAddresses.remove(address)
                        broadcastBatteryLevels.remove(address)
                    }
                }

                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                    val connState = intent.getIntExtra(
                        BluetoothA2dp.EXTRA_STATE,
                        BluetoothA2dp.STATE_DISCONNECTED,
                    )
                    if (address != null) {
                        when (connState) {
                            BluetoothA2dp.STATE_CONNECTED -> {
                                aclConnectedAddresses.add(address)
                                pendingConnectingAddresses.remove(address)
                            }

                            BluetoothA2dp.STATE_CONNECTING -> {
                                pendingConnectingAddresses.add(address)
                            }

                            BluetoothA2dp.STATE_DISCONNECTED -> {
                                aclConnectedAddresses.remove(address)
                                pendingConnectingAddresses.remove(address)
                                broadcastBatteryLevels.remove(address)
                            }
                        }
                    }
                }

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

                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val btState = intent.getIntExtra(
                        BluetoothAdapter.EXTRA_STATE,
                        BluetoothAdapter.STATE_OFF,
                    )
                    if (btState == BluetoothAdapter.STATE_OFF || btState == BluetoothAdapter.STATE_TURNING_OFF) {
                        aclConnectedAddresses.clear()
                        pendingConnectingAddresses.clear()
                        broadcastBatteryLevels.clear()
                    }
                }
            }
            refreshDevices()
        }
    }

    fun start() {
        if (started) return
        started = true

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
        }

        receiverRegistered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(receiver, filter)
            }
        }.isSuccess

        val adapter = bluetoothAdapter
        if (adapter != null && hasBluetoothConnectPermission()) {
            runCatching {
                adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.A2DP)
            }
        }

        refreshDevices()
    }

    fun stop() {
        started = false
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        val proxy = a2dpProxy
        a2dpProxy = null
        if (proxy != null) {
            runCatching { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy) }
        }
        aclConnectedAddresses.clear()
        pendingConnectingAddresses.clear()
        broadcastBatteryLevels.clear()
    }

    fun refreshDevices(clearStatusMessage: Boolean = false) {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _state.value = BluetoothQuickMenuState(
                bluetoothEnabled = false,
                hasPermission = true,
                devices = emptyList(),
                statusMessage = if (clearStatusMessage) null else _state.value.statusMessage,
            )
            return
        }

        val hasPerm = hasBluetoothConnectPermission()
        if (!hasPerm) {
            _state.value = BluetoothQuickMenuState(
                bluetoothEnabled = true,
                hasPermission = false,
                devices = emptyList(),
                statusMessage = "Trūksta Bluetooth leidimo – naudokite sistemos nustatymus",
            )
            return
        }

        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!enabled) {
            _state.value = BluetoothQuickMenuState(
                bluetoothEnabled = false,
                hasPermission = true,
                devices = emptyList(),
                statusMessage = "Bluetooth išjungtas",
            )
            return
        }

        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val proxy = a2dpProxy
        val items = ArrayList<PairedBluetoothDevice>(bonded.size)

        for (btDevice in bonded) {
            val address = runCatching { btDevice.address }.getOrNull() ?: continue
            val name = runCatching { btDevice.name }.getOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: address

            val isAudio = runCatching {
                btDevice.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
            }.getOrDefault(false)

            val proxyConnState = runCatching { proxy?.getConnectionState(btDevice) }.getOrNull()
            val connectionState = when {
                proxyConnState == BluetoothProfile.STATE_CONNECTED -> BtConnectionState.CONNECTED
                proxyConnState == BluetoothProfile.STATE_CONNECTING ||
                    proxyConnState == BluetoothProfile.STATE_DISCONNECTING -> BtConnectionState.CONNECTING

                address in pendingConnectingAddresses -> BtConnectionState.CONNECTING
                isDeviceConnectedReflective(btDevice) || address in aclConnectedAddresses -> BtConnectionState.CONNECTED
                else -> BtConnectionState.DISCONNECTED
            }

            val reflectedBattery = getBatteryLevelReflective(btDevice)
            val batteryPercent = when {
                reflectedBattery in 1..100 -> reflectedBattery
                else -> broadcastBatteryLevels[address]?.takeIf { it in 1..100 }
            }

            items.add(
                PairedBluetoothDevice(
                    address = address,
                    name = name,
                    isAudioDevice = isAudio,
                    connectionState = connectionState,
                    batteryPercent = batteryPercent,
                    device = btDevice,
                ),
            )
        }

        _state.value = BluetoothQuickMenuState(
            bluetoothEnabled = true,
            hasPermission = true,
            devices = BluetoothDeviceSorter.sortForQuickMenu(items),
            statusMessage = if (clearStatusMessage) null else _state.value.statusMessage,
        )
    }

    /**
     * Attempts 1-click A2DP connect/disconnect via safe reflection.
     * Falls back cleanly to [onFallbackToSystemSettings] if the OS blocks direct control.
     */
    fun toggleDeviceConnection(
        item: PairedBluetoothDevice,
        onFallbackToSystemSettings: () -> Unit,
    ) {
        val btDevice = item.device
        val proxy = a2dpProxy
        if (btDevice == null || proxy == null || !hasBluetoothConnectPermission()) {
            _state.value = _state.value.copy(
                statusMessage = "Atidaromi sistemos Bluetooth nustatymai…",
            )
            onFallbackToSystemSettings()
            return
        }

        val shouldDisconnect = item.connectionState == BtConnectionState.CONNECTED
        val methodName = if (shouldDisconnect) "disconnect" else "connect"

        if (!shouldDisconnect) {
            pendingConnectingAddresses.add(item.address)
            refreshDevices()
        }

        val invokedOk = runCatching {
            val method = proxy.javaClass.getMethod(methodName, BluetoothDevice::class.java)
            (method.invoke(proxy, btDevice) as? Boolean) == true
        }.getOrDefault(false)

        if (!invokedOk) {
            pendingConnectingAddresses.remove(item.address)
            refreshDevices()
            _state.value = _state.value.copy(
                statusMessage = "Sistema riboja tiesioginį valdymą – atidaromi Bluetooth nustatymai…",
            )
            onFallbackToSystemSettings()
            return
        }

        _state.value = _state.value.copy(
            statusMessage = if (shouldDisconnect) {
                "Atjungiama: ${item.name}…"
            } else {
                "Jungiamasi prie ${item.name}…"
            },
        )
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
