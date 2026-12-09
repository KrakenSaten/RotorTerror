/* Motion control: feeds the gravity sensor into a TiltFrame, with one
 * profile for the cover display and one for the unfolded main display.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt

class Tilt(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravity: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val hinge: Sensor? = manager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)
    private val filtered = gravity?.type != Sensor.TYPE_GRAVITY
    private val frame = TiltFrame()

    val available get() = gravity != null
    @Volatile var hingeAngle = 180f; private set
    @Volatile var hasHinge = false; private set
    @Volatile var rotation = 0
    val x get() = frame.x
    val y get() = frame.y

    /** True while a settling calibration is still collecting samples. */
    val settling get() = pendingAt != 0L && settle

    private var ux = 0f; private var uy = 0f; private var uz = 1f
    private var running = false
    private var settle = false
    private var pendingAt = 1L
    private var sumX = 0f; private var sumY = 0f; private var sumZ = 0f; private var samples = 0

    /**
     * Cover: the M1 behaviour, unchanged. Main: per-axis ranges and a neutral
     * averaged over a short window, so the thumb press that starts a flight
     * does not become part of the neutral pose.
     */
    fun profile(cover: Boolean, sensitivity: Int) {
        val range = TiltFrame.RANGES[sensitivity.coerceIn(0, 4)]
        frame.rollRange = if (cover) range else range * TiltFrame.MAIN_ROLL
        frame.pitchRange = if (cover) range else range * TiltFrame.MAIN_PITCH
        settle = !cover
    }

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
        frame.centre()
    }

    /** The current pose becomes neutral: at once on the cover, after a short settle on the main display. */
    fun calibrate() {
        pendingAt = SystemClock.uptimeMillis()
        sumX = 0f; sumY = 0f; sumZ = 0f; samples = 0
        frame.centre()
    }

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
        if (filtered && pendingAt == 0L) {
            // Raw accelerometer fallback: light smoothing keeps hand tremor out.
            ux += (gx - ux) * .22f; uy += (gy - uy) * .22f; uz += (gz - uz) * .22f
        } else { ux = gx; uy = gy; uz = gz }

        if (pendingAt != 0L) {
            if (settle) {
                val waited = SystemClock.uptimeMillis() - pendingAt
                if (waited < SETTLE_DELAY) return
                sumX += gx; sumY += gy; sumZ += gz; samples++
                if (waited < SETTLE_DELAY + SETTLE_WINDOW) return
                val n = sqrt(sumX * sumX + sumY * sumY + sumZ * sumZ)
                if (n > 0f) { ux = sumX / n; uy = sumY / n; uz = sumZ / n }
            }
            pendingAt = 0L
            frame.calibrate(ux, uy, uz, rotation)
            return
        }
        frame.update(ux, uy, uz)
    }

    companion object {
        const val SETTLE_DELAY = 110L
        const val SETTLE_WINDOW = 170L
    }
}
