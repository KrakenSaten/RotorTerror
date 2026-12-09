/* SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

class TiltFrameTest {
    private val rad = (Math.PI / 180.0).toFloat()

    /** Gravity "up" in device coordinates for a screen with the given up and normal, leaned back and rolled. */
    private fun pose(up: FloatArray, normal: FloatArray, lean: Float, rightDown: Float): FloatArray {
        val right = floatArrayOf(
            up[1] * normal[2] - up[2] * normal[1], up[2] * normal[0] - up[0] * normal[2], up[0] * normal[1] - up[1] * normal[0])
        val c = cos(lean * rad); val s = sin(lean * rad)
        val cr = cos(rightDown * rad); val sr = sin(rightDown * rad)
        return FloatArray(3) { (up[it] * c + normal[it] * s) * cr - right[it] * sr }
    }

    private fun frame(up: FloatArray, normal: FloatArray, rotation: Int, lean: Float = 45f) =
        TiltFrame().also { val u = pose(up, normal, lean, 0f); it.calibrate(u[0], u[1], u[2], rotation) }

    private fun TiltFrame.at(up: FloatArray, normal: FloatArray, lean: Float, rightDown: Float): TiltFrame {
        val u = pose(up, normal, lean, rightDown); update(u[0], u[1], u[2]); return this
    }

    private val mainUp = floatArrayOf(1f, 0f, 0f); private val mainNormal = floatArrayOf(0f, 0f, 1f)
    private val coverNormal = floatArrayOf(0f, 0f, -1f)

    @Test fun neutralPoseIsCentred() {
        val f = frame(mainUp, mainNormal, 1).at(mainUp, mainNormal, 45f, 0f)
        assertEquals(0f, f.x, 1e-4f); assertEquals(0f, f.y, 1e-4f)
    }

    @Test fun loweringTheRightEdgeSteersRightOnTheMainDisplay() {
        val f = frame(mainUp, mainNormal, 1)
        assertTrue(f.at(mainUp, mainNormal, 45f, 10f).x > .3f)
        assertTrue(f.at(mainUp, mainNormal, 45f, -10f).x < -.3f)
    }

    @Test fun layingTheScreenFlatterClimbs() {
        val f = frame(mainUp, mainNormal, 1)
        assertTrue(f.at(mainUp, mainNormal, 55f, 0f).y < -.3f)   // top edge away: lift is negative, the craft climbs
        assertTrue(f.at(mainUp, mainNormal, 35f, 0f).y > .3f)
    }

    @Test fun theCoverDisplayFacingTheOtherWayKeepsTheSameSenses() {
        for (up in arrayOf(floatArrayOf(1f, 0f, 0f), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, -1f, 0f))) {
            val f = frame(up, coverNormal, 0)
            assertTrue(f.at(up, coverNormal, 45f, 10f).x > .3f)
            assertTrue(f.at(up, coverNormal, 45f, -10f).x < -.3f)
            assertTrue(f.at(up, coverNormal, 55f, 0f).y < -.3f)
            assertTrue(f.at(up, coverNormal, 35f, 0f).y > .3f)
        }
    }

    @Test fun everyMainRotationKeepsTheSameSenses() {
        for (up in arrayOf(floatArrayOf(1f, 0f, 0f), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, -1f, 0f))) {
            val f = frame(up, mainNormal, 0)
            assertTrue(f.at(up, mainNormal, 45f, 8f).x > 0f)
            assertTrue(f.at(up, mainNormal, 52f, 0f).y < 0f)
        }
    }

    @Test fun heldFlatTheDisplayRotationNamesTheTopEdge() {
        // Flat on its back gravity has no in-plane part; rotation 1 means device +x is screen-up.
        val f = TiltFrame().also { it.calibrate(0f, 0f, 1f, 1) }
        val u = pose(mainUp, mainNormal, 90f, 12f)
        f.update(u[0], u[1], u[2])
        assertTrue(f.x > .3f)
    }

    @Test fun rollAndPitchDoNotLeakIntoEachOther() {
        val f = frame(mainUp, mainNormal, 1)
        assertEquals(0f, f.at(mainUp, mainNormal, 45f, 12f).y, .05f)
        assertEquals(0f, f.at(mainUp, mainNormal, 57f, 0f).x, .05f)
    }

    @Test fun deadZoneAndSaturation() {
        val f = frame(mainUp, mainNormal, 1)
        assertEquals(0f, f.at(mainUp, mainNormal, 45f, .8f).x, 0f)
        assertEquals(1f, f.at(mainUp, mainNormal, 45f, 30f).x, 0f)
        assertEquals(0f, TiltFrame.shape(.05f), 0f)
        assertEquals(-1f, TiltFrame.shape(-3f), 0f)
    }

    /** The cover profile must stay exactly the mapping accepted on the device in M1. */
    @Test fun coverProfileMatchesTheM1Mapping() {
        fun m1(v: Float): Float { val m = ((abs(v) - .06f) / .94f).coerceIn(0f, 1f); return sign(v) * m.pow(1.25f) }
        val up = floatArrayOf(1f, 0f, 0f)
        val f = frame(up, coverNormal, 0, 40f)
        val neutral = pose(up, coverNormal, 40f, 0f)
        // M1, written out: up = +x, normal = -z, so right = up x normal = +y.
        fun roll(u: FloatArray) = atan2(u[1], hypot(u[0], u[2]))
        fun pitch(u: FloatArray) = atan2(-u[2], u[0])
        for (lean in listOf(28f, 36f, 40f, 47f, 58f)) for (side in listOf(-14f, -5f, 0f, 3f, 11f)) {
            val u = pose(up, coverNormal, lean, side)
            f.update(u[0], u[1], u[2])
            assertEquals(m1(-(roll(u) - roll(neutral)) / (16f * rad)), f.x, 1e-4f)
            assertEquals(m1(-(pitch(u) - pitch(neutral)) / (16f * rad)), f.y, 1e-4f)
        }
    }

    @Test fun mainProfileAsksForLessRollAndMorePitch() {
        val cover = frame(mainUp, mainNormal, 1)
        val main = frame(mainUp, mainNormal, 1).also {
            it.rollRange = 16f * TiltFrame.MAIN_ROLL; it.pitchRange = 16f * TiltFrame.MAIN_PITCH
        }
        assertTrue(main.at(mainUp, mainNormal, 45f, 6f).x > cover.at(mainUp, mainNormal, 45f, 6f).x)
        assertTrue(abs(main.at(mainUp, mainNormal, 51f, 0f).y) < abs(cover.at(mainUp, mainNormal, 51f, 0f).y))
    }
}
