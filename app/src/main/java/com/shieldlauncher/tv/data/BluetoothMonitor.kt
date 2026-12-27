package com.shieldlauncher.tv.data

import android.Manifest
import android.bluetooth.BluetoothAdapter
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
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class BluetoothStatus {
    AUDIO_CONNECTED,
    CONNECTED,
    ON_IDLE,
    OFF,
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
