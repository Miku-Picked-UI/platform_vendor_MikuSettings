/*
 * SPDX-FileCopyrightText: 2026 Miku-Picked UI
 * SPDX-License-Identifier: Apache-2.0
 */
package com.miku.exsettings.fragments

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.TwoStatePreference
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment

/**
 * [Miku-Picked UI] Dual speaker audio: play media simultaneously on any two outputs
 * (including two Classic Bluetooth A2DP speakers) in Stereo (Left/Right) or
 * Subwoofer + Mid-High (Linkwitz-Riley 4th-order crossover) mode, with master AxionFx
 * processing applied before the split.
 */
class PickedDualSpeaker : SettingsPreferenceFragment() {

    private lateinit var audioManager: AudioManager
    private var btAdapter: BluetoothAdapter? = null
    private var a2dpProxy: BluetoothA2dp? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var prefEnabled: TwoStatePreference
    private lateinit var prefStatus: Preference
    private lateinit var prefMode: ListPreference
    private lateinit var prefDevA: ListPreference
    private lateinit var prefDevB: ListPreference
    private lateinit var prefSwap: TwoStatePreference
    private lateinit var prefAutoDelay: TwoStatePreference
    private lateinit var prefCrossover: Preference
    private lateinit var prefGainA: Preference
    private lateinit var prefGainB: Preference
    private lateinit var prefDelay: Preference
    private lateinit var prefAxionFx: Preference

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = refresh()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = refresh()
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = refresh()
    }

    private val activeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    private val a2dpListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.A2DP && proxy is BluetoothA2dp) {
                a2dpProxy = proxy
                refresh()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = null
                refresh()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addPreferencesFromResource(R.xml.picked_dual_speaker)
        audioManager = requireContext().getSystemService(AudioManager::class.java)
        btAdapter = requireContext().getSystemService(BluetoothManager::class.java)?.adapter
            ?: BluetoothAdapter.getDefaultAdapter()

        prefEnabled = findPreference(KEY_ENABLED)!!
        prefStatus = findPreference("picked_dual_speaker_status")!!
        prefMode = findPreference(KEY_MODE)!!
        prefDevA = findPreference(KEY_DEV_A)!!
        prefDevB = findPreference(KEY_DEV_B)!!
        prefSwap = findPreference(KEY_SWAP)!!
        prefAutoDelay = findPreference(KEY_AUTO_DELAY)!!
        prefCrossover = findPreference("picked_dual_speaker_crossover_hz")!!
        prefGainA = findPreference("picked_dual_speaker_gain_a")!!
        prefGainB = findPreference("picked_dual_speaker_gain_b")!!
        prefDelay = findPreference("picked_dual_speaker_delay_ms")!!
        prefAxionFx = findPreference("picked_dual_speaker_axionfx")!!

        prefEnabled.setOnPreferenceChangeListener { _, v ->
            put(KEY_ENABLED, if (v as Boolean) "1" else "0")
            mainHandler.post { refresh() }
            true
        }

        prefMode.setOnPreferenceChangeListener { _, v ->
            put(KEY_MODE, v as String)
            mainHandler.post { refresh() }
            true
        }

        prefDevA.setOnPreferenceChangeListener { _, v ->
            val picked = v as String
            if (picked.isNotEmpty() && picked == get(KEY_DEV_B)) {
                put(KEY_DEV_B, get(KEY_DEV_A) ?: "")
            }
            put(KEY_DEV_A, picked)
            mainHandler.post { refresh() }
            true
        }

        prefDevB.setOnPreferenceChangeListener { _, v ->
            val picked = v as String
            if (picked.isNotEmpty() && picked == get(KEY_DEV_A)) {
                put(KEY_DEV_A, get(KEY_DEV_B) ?: "")
            }
            put(KEY_DEV_B, picked)
            mainHandler.post { refresh() }
            true
        }

        prefSwap.setOnPreferenceChangeListener { _, v ->
            put(KEY_SWAP, if (v as Boolean) "1" else "0")
            mainHandler.post { refresh() }
            true
        }

        prefAutoDelay.setOnPreferenceChangeListener { _, v ->
            put(KEY_AUTO_DELAY, if (v as Boolean) "1" else "0")
            mainHandler.post { refresh() }
            true
        }

        prefAxionFx.setOnPreferenceClickListener {
            val intent = Intent().apply {
                component = ComponentName(
                    "com.android.axion.axionfx",
                    "com.android.axion.axionfx.AxionFxActivity"
                )
            }
            runCatching { startActivity(intent) }
            true
        }
    }

    override fun onResume() {
        super.onResume()
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        runCatching {
            btAdapter?.getProfileProxy(requireContext(), a2dpListener, BluetoothProfile.A2DP)
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        requireContext().registerReceiver(btReceiver, filter)
        requireContext().contentResolver.registerContentObserver(
            Settings.System.getUriFor(KEY_ACTIVE),
            false,
            activeObserver,
            UserHandle.myUserId()
        )
        requireContext().contentResolver.registerContentObserver(
            Settings.System.getUriFor(KEY_AUTO_DELAY_MS),
            false,
            activeObserver,
            UserHandle.myUserId()
        )
        refresh()
    }

    override fun onPause() {
        super.onPause()
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        runCatching { requireContext().unregisterReceiver(btReceiver) }
        a2dpProxy?.let { proxy ->
            runCatching { btAdapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy) }
        }
        a2dpProxy = null
        requireContext().contentResolver.unregisterContentObserver(activeObserver)
    }

    private data class OutputOption(val key: String, val label: String)

    private fun refresh() {
        if (!isAdded) return
        val enabled = get(KEY_ENABLED) == "1"
        val active = get(KEY_ACTIVE) == "1"
        val mode = get(KEY_MODE) ?: "0"
        val isSubMode = mode == "1"
        val isMirrorMode = mode == "2"
        val swap = get(KEY_SWAP) == "1"

        prefEnabled.isChecked = enabled
        prefMode.value = mode
        prefSwap.isChecked = swap
        prefSwap.isEnabled = enabled && !isMirrorMode
        val autoDelay = get(KEY_AUTO_DELAY) == "1"
        prefAutoDelay.isChecked = autoDelay
        val autoDelayMs = get(KEY_AUTO_DELAY_MS)?.toIntOrNull() ?: 0
        prefAutoDelay.summary = if (autoDelay && active) {
            val signed = if (autoDelayMs > 0) "+$autoDelayMs" else "$autoDelayMs"
            getString(R.string.picked_dual_speaker_auto_delay_active, signed)
        } else {
            getString(R.string.picked_dual_speaker_auto_delay_summary)
        }
        prefDelay.summary = if (autoDelay) {
            getString(R.string.picked_dual_speaker_delay_trim_summary)
        } else {
            getString(R.string.picked_dual_speaker_delay_summary)
        }
        prefCrossover.isEnabled = enabled && isSubMode

        val roleA = when {
            isMirrorMode -> getString(R.string.picked_dual_speaker_role_stereo)
            isSubMode && !swap -> getString(R.string.picked_dual_speaker_role_sub)
            isSubMode && swap -> getString(R.string.picked_dual_speaker_role_midhigh)
            !isSubMode && !swap -> getString(R.string.picked_dual_speaker_role_left)
            else -> getString(R.string.picked_dual_speaker_role_right)
        }
        val roleB = when {
            isMirrorMode -> getString(R.string.picked_dual_speaker_role_stereo)
            isSubMode && !swap -> getString(R.string.picked_dual_speaker_role_midhigh)
            isSubMode && swap -> getString(R.string.picked_dual_speaker_role_sub)
            !isSubMode && !swap -> getString(R.string.picked_dual_speaker_role_right)
            else -> getString(R.string.picked_dual_speaker_role_left)
        }

        prefDevA.title = getString(R.string.picked_dual_speaker_dev_a_role, roleA)
        prefDevB.title = getString(R.string.picked_dual_speaker_dev_b_role, roleB)
        prefGainA.title = getString(R.string.picked_dual_speaker_gain_a_role, roleA)
        prefGainB.title = getString(R.string.picked_dual_speaker_gain_b_role, roleB)

        val options = eligibleOptions()
        val entries = ArrayList<CharSequence>(options.size + 1)
        val values = ArrayList<CharSequence>(options.size + 1)
        entries.add(getString(R.string.picked_dual_speaker_auto))
        values.add("")
        for (opt in options) {
            entries.add(opt.label)
            values.add(opt.key)
        }

        val entryArr = entries.toTypedArray()
        val valueArr = values.toTypedArray()
        prefDevA.entries = entryArr
        prefDevA.entryValues = valueArr
        prefDevB.entries = entryArr
        prefDevB.entryValues = valueArr

        val keyA = get(KEY_DEV_A) ?: ""
        val keyB = get(KEY_DEV_B) ?: ""
        prefDevA.value = if (values.contains(keyA)) keyA else ""
        prefDevB.value = if (values.contains(keyB)) keyB else ""

        prefDevA.summary = labelForKey(options, keyA)
        prefDevB.summary = labelForKey(options, keyB)

        prefStatus.summary = when {
            !enabled -> getString(R.string.picked_dual_speaker_status_off)
            options.size < 2 -> getString(R.string.picked_dual_speaker_status_need_two)
            active -> getString(R.string.picked_dual_speaker_status_active, roleA, roleB)
            else -> getString(R.string.picked_dual_speaker_status_waiting)
        }
    }

    private fun labelForKey(options: List<OutputOption>, key: String): String {
        if (key.isEmpty()) return getString(R.string.picked_dual_speaker_auto)
        return options.firstOrNull { it.key == key }?.label
            ?: getString(R.string.picked_dual_speaker_disconnected)
    }

    private fun eligibleOptions(): List<OutputOption> {
        val result = ArrayList<OutputOption>()
        val btList: List<BluetoothDevice> = runCatching {
            a2dpProxy?.connectedDevices.orEmpty()
        }.getOrDefault(emptyList())
        val hasBtList = btList.isNotEmpty()
        val btTypeLabel = getString(R.string.picked_dual_speaker_type_bt)

        if (hasBtList) {
            for (bt in btList) {
                val addr = bt.address ?: continue
                val name = runCatching { bt.alias ?: bt.name }.getOrNull()?.trim().orEmpty()
                val label = if (name.isNotEmpty()) "$name ($btTypeLabel)" else "$addr ($btTypeLabel)"
                result.add(OutputOption("$BT_A2DP_PREFIX$addr", label))
            }
        }

        for (d in audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (!d.isSink) continue
            if (hasBtList && d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) continue
            val eligible = when (d.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_LINE_ANALOG,
                AudioDeviceInfo.TYPE_LINE_DIGITAL,
                AudioDeviceInfo.TYPE_AUX_LINE,
                AudioDeviceInfo.TYPE_HDMI,
                AudioDeviceInfo.TYPE_HDMI_ARC,
                AudioDeviceInfo.TYPE_HDMI_EARC -> true
                else -> false
            }
            if (eligible) {
                result.add(OutputOption(deviceKey(d), formatDevice(d)))
            }
        }
        return result
    }

    private fun deviceKey(d: AudioDeviceInfo): String =
        "${d.type}:${d.address ?: ""}"

    private fun formatDevice(d: AudioDeviceInfo): String {
        val typeName = when (d.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ->
                getString(R.string.picked_dual_speaker_type_phone)
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ->
                getString(R.string.picked_dual_speaker_type_bt)
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_HEADSET ->
                getString(R.string.picked_dual_speaker_type_ble)
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY ->
                getString(R.string.picked_dual_speaker_type_usb)
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE ->
                getString(R.string.picked_dual_speaker_type_wired)
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI_EARC ->
                getString(R.string.picked_dual_speaker_type_hdmi)
            else -> getString(R.string.picked_dual_speaker_type_other)
        }
        if (d.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) return typeName
        val name = d.productName?.toString()?.trim().orEmpty()
        return if (name.isNotEmpty()) "$name ($typeName)" else typeName
    }

    private fun get(key: String): String? =
        Settings.System.getStringForUser(
            requireContext().contentResolver, key, UserHandle.myUserId()
        )

    private fun put(key: String, value: String) {
        Settings.System.putStringForUser(
            requireContext().contentResolver, key, value, UserHandle.myUserId()
        )
    }

    override fun getMetricsCategory(): Int = MetricsEvent.MIKU

    companion object {
        private const val KEY_ENABLED = "picked_dual_speaker_enabled"
        private const val KEY_ACTIVE = "picked_dual_speaker_active"
        private const val KEY_MODE = "picked_dual_speaker_mode"
        private const val KEY_DEV_A = "picked_dual_speaker_dev_a"
        private const val KEY_DEV_B = "picked_dual_speaker_dev_b"
        private const val KEY_SWAP = "picked_dual_speaker_swap"
        private const val KEY_AUTO_DELAY = "picked_dual_speaker_auto_delay"
        private const val KEY_AUTO_DELAY_MS = "picked_dual_speaker_auto_delay_ms"
        private const val BT_A2DP_PREFIX = "bt_a2dp:"
    }
}
