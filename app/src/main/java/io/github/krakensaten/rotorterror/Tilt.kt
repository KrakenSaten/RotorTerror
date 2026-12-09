/* Motion control: gravity-relative tilt that calibrates itself to the way the
 * device is held, on either display of a foldable.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * The screen frame (up, right, normal) is derived from gravity at calibration
 * rather than from a fixed sensor-to-display mapping. A flip phone's cover
 * display faces the opposite way from the main display and the sensor may sit
 * in either half, so a fixed mapping would be wrong on one of them; "which way
 * is down on the glass right now" is always right.
 */
class Tilt(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravity: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val hinge: Sensor? = manager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)
    private val filtered = gravity?.type != Sensor.TYPE_GRAVITY

    val available get() = gravity != null
    @Volatile var hingeAngle = 180f; private set
    @Volatile var hasHinge = false; private set
    @Volatile var x = 0f; private set          // +1: right edge lowered
    @Volatile var y = 0f; private set          // +1: top edge raised towards the player
    @Volatile var rotation = Surface.ROTATION_0
    @Volatile var rangeDegrees = 16f
    @Volatile private var pending = true

    private var ux = 0f; private var uy = 0f; private var uz = 1f
    private var upX = 0f; private var upY = 1f
    private var normal = 1f
    private var pitch0 = 0f; private var roll0 = 0f
    private var running = false

    fun start() {
        if (running) return
        running = true
        gravity?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST) }
        hinge?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() {
        if (!running) return
        running = false
        manager.unregisterListener(this)
        x = 0f; y = 0f
    }

    /** The current pose becomes neutral at the next sensor sample. */
    fun calibrate() { pending = true; x = 0f; y = 0f }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_HINGE_ANGLE) {
            hingeAngle = event.values[0]; hasHinge = true
            return
        }
        var gx = event.values[0]; var gy = event.values[1]; var gz = event.values[2]
        val length = sqrt(gx * gx + gy * gy + gz * gz)
        if (length < 1f) return
        gx /= length; gy /= length; gz /= length
        if (filtered) {
            // Raw accelerometer fallback: light smoothing keeps hand tremor out.
            ux += (gx - ux) * .22f; uy += (gy - uy) * .22f; uz += (gz - uz) * .22f
        } else { ux = gx; uy = gy; uz = gz }

        if (pending) {
            pending = false
            if (filtered) { ux = gx; uy = gy; uz = gz }
            if (abs(uz) > .15f) normal = sign(uz)
            if (hypot(ux, uy) > .26f) {
                if (abs(ux) > abs(uy)) { upX = sign(ux); upY = 0f } else { upX = 0f; upY = sign(uy) }
            } else when (rotation) {
                // Held flat: gravity cannot tell which edge is the top, so trust the display.
                Surface.ROTATION_90 -> { upX = 1f; upY = 0f }
                Surface.ROTATION_270 -> { upX = -1f; upY = 0f }
                Surface.ROTATION_180 -> { upX = 0f; upY = -1f }
                else -> { upX = 0f; upY = 1f }
            }
            pitch0 = pitch(); roll0 = roll()
        }
        val range = rangeDegrees * (Math.PI.toFloat() / 180f)
        x = shape(-(roll() - roll0) / range)
        y = shape(-(wrap(pitch() - pitch0)) / range)
    }

    // right = up × normal, with up in the display plane and normal along ±z.
    private fun roll(): Float {
        val right = ux * (upY * normal) + uy * (-upX * normal)
        val along = ux * upX + uy * upY
        return atan2(right, hypot(along, uz))
    }

    private fun pitch() = atan2(uz * normal, ux * upX + uy * upY)

    private fun wrap(a: Float): Float {
        var v = a
        while (v > Math.PI) v -= (2 * Math.PI).toFloat()
        while (v < -Math.PI) v += (2 * Math.PI).toFloat()
        return v
    }

    /** Small dead zone, then a gentle curve: precise near centre, full authority at the edge. */
    private fun shape(v: Float): Float {
        val magnitude = ((abs(v) - .06f) / .94f).coerceIn(0f, 1f)
        return sign(v) * magnitude.pow(1.25f)
    }
}
