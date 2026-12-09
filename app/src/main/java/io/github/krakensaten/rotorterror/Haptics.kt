/* Haptic vocabulary: crisp primitives where the actuator supports them.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.content.Context
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class Haptics(context: Context) {
    private val vibrator: Vibrator? =
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    private val attributes = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA)
    private val rich = vibrator?.areAllPrimitivesSupported(
        VibrationEffect.Composition.PRIMITIVE_CLICK,
        VibrationEffect.Composition.PRIMITIVE_TICK,
        VibrationEffect.Composition.PRIMITIVE_THUD,
        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE) == true
    private val amplitude = vibrator?.hasAmplitudeControl() == true
    private var busyUntil = 0L
    var enabled = true

    private fun primitive(id: Int, scale: Float, fallbackMs: Long, fallbackAmp: Int, hold: Long) {
        val v = vibrator ?: return
        val now = SystemClock.uptimeMillis()
        if (!enabled || now < busyUntil || !v.hasVibrator()) return
        busyUntil = now + hold
        val effect = if (rich) VibrationEffect.startComposition().addPrimitive(id, scale).compose()
        else VibrationEffect.createOneShot(fallbackMs, if (amplitude) fallbackAmp else VibrationEffect.DEFAULT_AMPLITUDE)
        v.vibrate(effect, attributes)
    }

    private fun wave(timings: LongArray, amps: IntArray, hold: Long) {
        val v = vibrator ?: return
        if (!enabled || !v.hasVibrator()) return
        busyUntil = SystemClock.uptimeMillis() + hold
        val effect = if (amplitude) VibrationEffect.createWaveform(timings, amps, -1)
        else VibrationEffect.createOneShot(timings.sum(), VibrationEffect.DEFAULT_AMPLITUDE)
        v.vibrate(effect, attributes)
    }

    fun play(event: Int) {
        when (event) {
            EV_BOOM -> primitive(VibrationEffect.Composition.PRIMITIVE_CLICK, .7f, 18, 150, 45)
            EV_BIGBOOM -> wave(longArrayOf(30, 40, 60, 90), intArrayOf(255, 150, 200, 70), 200)
            EV_DEFLECT -> primitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 25, 200, 80)
            EV_HULL -> primitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f, 60, 255, 140)
            EV_DEATH -> wave(longArrayOf(60, 50, 120, 60, 260), intArrayOf(255, 90, 255, 120, 60), 600)
            EV_LAUNCH -> primitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, .8f, 30, 140, 90)
            EV_SALVAGE -> primitive(VibrationEffect.Composition.PRIMITIVE_TICK, .5f, 8, 60, 30)
            EV_POWER, EV_BUY -> primitive(VibrationEffect.Composition.PRIMITIVE_CLICK, .6f, 14, 120, 60)
            EV_DENY -> wave(longArrayOf(20, 40, 20), intArrayOf(120, 0, 120), 100)
            EV_WAVE_CLEAR -> wave(longArrayOf(25, 70, 25, 70, 60), intArrayOf(140, 0, 170, 0, 230), 260)
            EV_BOSS_WARN -> wave(longArrayOf(90, 110, 90, 110, 90), intArrayOf(180, 0, 180, 0, 180), 500)
            EV_UI -> primitive(VibrationEffect.Composition.PRIMITIVE_TICK, .8f, 10, 90, 30)
        }
    }

    fun cancel() { vibrator?.cancel() }
}
