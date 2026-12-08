package ru.astra.remote.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf

data class SavedPc(val host: String, val port: Int, val name: String)

/** App settings, observable from Compose and persisted to SharedPreferences. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("astra", Context.MODE_PRIVATE)

    private inner class FloatPref(private val key: String, def: Float) {
        private var state = mutableFloatStateOf(sp.getFloat(key, def))
        var value: Float
            get() = state.floatValue
            set(v) { state.floatValue = v; sp.edit().putFloat(key, v).apply() }
    }

    private inner class BoolPref(private val key: String, def: Boolean) {
        private var state = mutableStateOf(sp.getBoolean(key, def))
        var value: Boolean
            get() = state.value
            set(v) { state.value = v; sp.edit().putBoolean(key, v).apply() }
    }

    private val _sensitivity = FloatPref("sens", 1.0f)
    private val _acceleration = FloatPref("accel", 0.6f)
    private val _scrollSpeed = FloatPref("scroll", 1.0f)
    private val _airSensitivity = FloatPref("air_sens", 1.0f)
    private val _natural = BoolPref("natural", true)
    private val _haptics = BoolPref("haptics", true)
    private val _keepScreenOn = BoolPref("keep_on", true)
    private val _volumeKeys = BoolPref("vol_keys", true)
    private val _autoConnect = BoolPref("auto_connect", true)
    private val _airHold = BoolPref("air_hold", false)
    private val _orbitSens = FloatPref("orbit_sens", 1.0f)
    private val _invertZoom = BoolPref("invert_zoom", false)
    private val _navProfile = mutableStateOf(sp.getString("nav_profile", "archicad") ?: "archicad")

    var sensitivity: Float get() = _sensitivity.value; set(v) { _sensitivity.value = v }
    var acceleration: Float get() = _acceleration.value; set(v) { _acceleration.value = v }
    var scrollSpeed: Float get() = _scrollSpeed.value; set(v) { _scrollSpeed.value = v }
    var airSensitivity: Float get() = _airSensitivity.value; set(v) { _airSensitivity.value = v }
    var naturalScroll: Boolean get() = _natural.value; set(v) { _natural.value = v }
    var haptics: Boolean get() = _haptics.value; set(v) { _haptics.value = v }
    var keepScreenOn: Boolean get() = _keepScreenOn.value; set(v) { _keepScreenOn.value = v }
    var volumeKeys: Boolean get() = _volumeKeys.value; set(v) { _volumeKeys.value = v }
    var autoConnect: Boolean get() = _autoConnect.value; set(v) { _autoConnect.value = v }
    var airHoldToMove: Boolean get() = _airHold.value; set(v) { _airHold.value = v }
    var orbitSensitivity: Float get() = _orbitSens.value; set(v) { _orbitSens.value = v }
    var invertZoom: Boolean get() = _invertZoom.value; set(v) { _invertZoom.value = v }
    var navProfileId: String
        get() = _navProfile.value
        set(v) { _navProfile.value = v; sp.edit().putString("nav_profile", v).apply() }

    // ---------------------------------------------------------------- PCs
    var lastPc: SavedPc?
        get() {
            val host = sp.getString("last_host", null) ?: return null
            return SavedPc(host, sp.getInt("last_port", 39500), sp.getString("last_name", host) ?: host)
        }
        set(v) {
            sp.edit().apply {
                if (v == null) { remove("last_host"); remove("last_port"); remove("last_name") }
                else { putString("last_host", v.host); putInt("last_port", v.port); putString("last_name", v.name) }
            }.apply()
        }

    fun token(host: String): String? = sp.getString("token_$host", null)
    fun setToken(host: String, token: String?) {
        sp.edit().apply { if (token == null) remove("token_$host") else putString("token_$host", token) }.apply()
    }

    fun resetTuning() {
        sensitivity = 1.0f; acceleration = 0.6f; scrollSpeed = 1.0f; airSensitivity = 1.0f; orbitSensitivity = 1.0f
    }
}
