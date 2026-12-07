package ru.astra.remote.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Short, crisp haptic feedback using the predefined effects of the vibrator. */
class Haptics(context: Context) {
    var enabled = true

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun click() = effect(VibrationEffect.EFFECT_CLICK, 18)
    fun tick() = effect(VibrationEffect.EFFECT_TICK, 6)
    fun heavy() = effect(VibrationEffect.EFFECT_HEAVY_CLICK, 35)
    fun double() = effect(VibrationEffect.EFFECT_DOUBLE_CLICK, 30)

    private fun effect(id: Int, fallbackMs: Long) {
        if (!enabled) return
        val v = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                v.vibrate(VibrationEffect.createPredefined(id))
            } else {
                v.vibrate(VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
