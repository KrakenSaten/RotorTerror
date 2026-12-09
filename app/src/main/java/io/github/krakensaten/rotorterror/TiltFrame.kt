/* Tilt mathematics, free of Android types so it can be tested on the JVM.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign

/**
 * Converts a gravity direction (device coordinates, pointing away from the
 * ground, as Android's gravity sensor reports it) into stick-like x/y.
 *
 * The screen frame (up, right, normal) is derived from gravity at calibration
 * rather than from a fixed sensor-to-display mapping. A flip phone's cover
 * display faces the opposite way from the main display and the sensor may sit
 * in either half, so a fixed mapping would be wrong on one of them; "which way
 * is down on the glass right now" is always right.
 */
class TiltFrame {
    /** Degrees of tilt for full deflection, per axis. */
    var rollRange = 16f
    var pitchRange = 16f

    var x = 0f; private set          // +1: right edge lowered
    var y = 0f; private set          // +1: top edge raised towards the player

    private var upX = 0f; private var upY = 1f
    private var normal = 1f
    private var pitch0 = 0f; private var roll0 = 0f

    /** Makes the pose [ux],[uy],[uz] neutral. [rotation] is the display rotation, 0..3. */
    fun calibrate(ux: Float, uy: Float, uz: Float, rotation: Int) {
        if (abs(uz) > .15f) normal = sign(uz)
        if (hypot(ux, uy) > .26f) {
            if (abs(ux) > abs(uy)) { upX = sign(ux); upY = 0f } else { upX = 0f; upY = sign(uy) }
        } else when (rotation) {
            // Held flat: gravity cannot tell which edge is the top, so trust the display.
            1 -> { upX = 1f; upY = 0f }
            3 -> { upX = -1f; upY = 0f }
            2 -> { upX = 0f; upY = -1f }
            else -> { upX = 0f; upY = 1f }
        }
        pitch0 = pitch(ux, uy, uz); roll0 = roll(ux, uy, uz)
        x = 0f; y = 0f
    }

    fun update(ux: Float, uy: Float, uz: Float) {
        val toRadians = Math.PI.toFloat() / 180f
        x = shape(-(roll(ux, uy, uz) - roll0) / (rollRange * toRadians))
        y = shape(-wrap(pitch(ux, uy, uz) - pitch0) / (pitchRange * toRadians))
    }

    fun centre() { x = 0f; y = 0f }

    // right = up × normal, with up in the display plane and normal along ±z.
    private fun roll(ux: Float, uy: Float, uz: Float): Float {
        val right = ux * (upY * normal) + uy * (-upX * normal)
        val along = ux * upX + uy * upY
        return atan2(right, hypot(along, uz))
    }

    private fun pitch(ux: Float, uy: Float, uz: Float) = atan2(uz * normal, ux * upX + uy * upY)

    private fun wrap(a: Float): Float {
        var v = a
        while (v > Math.PI) v -= (2 * Math.PI).toFloat()
        while (v < -Math.PI) v += (2 * Math.PI).toFloat()
        return v
    }

    companion object {
        /** Full-deflection angles for the five sensitivity steps. */
        val RANGES = floatArrayOf(26f, 21f, 16f, 12.5f, 9.5f)

        /**
         * On the unfolded main display the view is 2.4 times wider than it is
         * tall, so one degree of tilt crosses a far larger share of the screen
         * vertically than horizontally, and rolling a long phone moves the
         * hands much further than pitching it. The main profile therefore asks
         * for less roll and more pitch. The cover profile is the M1 mapping.
         */
        const val MAIN_ROLL = .78f
        const val MAIN_PITCH = 1.25f

        /** Small dead zone, then a gentle curve: precise near centre, full authority at the edge. */
        fun shape(v: Float): Float {
            val magnitude = ((abs(v) - .06f) / .94f).coerceIn(0f, 1f)
            return sign(v) * magnitude.pow(1.25f)
        }
    }
}
