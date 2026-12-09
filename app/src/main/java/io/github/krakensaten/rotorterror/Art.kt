/* Original vector artwork: the Kestrel gunship, its enemies and every effect,
 * drawn resolution-independently with lit gradients and additive light.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

private const val INK = 0xff091725.toInt()

fun tint(rgb: Int, alpha: Float): Int = ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24) or (rgb and 0xffffff)

class Art {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; blendMode = BlendMode.PLUS
    }
    private val lightFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.PLUS }

    private fun glowPaint(rgb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f,
            intArrayOf(tint(rgb, 1f), tint(rgb, .42f), tint(rgb, .12f), tint(rgb, 0f)),
            floatArrayOf(0f, .28f, .62f, 1f), Shader.TileMode.CLAMP)
        blendMode = BlendMode.PLUS
    }

    val warm = glowPaint(0xffa568)
    val gold = glowPaint(0xffdc92)
    val cyan = glowPaint(0x6ff0dc)
    val pink = glowPaint(0xff5c8f)
    val white = glowPaint(0xfff4d8)
    val red = glowPaint(0xff4a3c)

    /** Sector glow colour: the low sun and the water light the underside of every hull. */
    var rim = 0xf69c7d
    /** Night sectors switch the Kestrel's nose lamp on. */
    var lamp = false
    private val lampCone = Path().apply { moveTo(30f, 2f); lineTo(185f, -30f); lineTo(185f, 44f); close() }
    private val lampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(30f, 0f, 185f, 0f, 0x30fff2d0, 0x00fff2d0, Shader.TileMode.CLAMP)
        blendMode = BlendMode.PLUS
    }

    private fun gradient(y0: Float, y1: Float, top: Int, bottom: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, y0, 0f, y1, top, bottom, Shader.TileMode.CLAMP)
    }

    private fun path(vararg p: Float): Path {
        val result = Path()
        result.moveTo(p[0], p[1])
        var i = 2
        while (i < p.size) { result.lineTo(p[i], p[i + 1]); i += 2 }
        result.close()
        return result
    }

    // --- Kestrel (also flown, mirrored and repainted, by enemy interceptors) ---
    private val hull = Path().apply {
        moveTo(-25f, 4f); lineTo(-24f, -6f); quadTo(-20f, -14f, -12f, -14.5f); lineTo(5f, -13.5f)
        quadTo(21f, -11f, 30f, -1f); quadTo(32f, 3f, 28f, 6.5f); lineTo(17f, 12f); lineTo(-17f, 11f)
        quadTo(-24f, 9f, -25f, 4f); close()
    }
    private val tail = path(-51f, -9.5f, -20f, -7f, -20f, 4f, -49f, -3.5f)
    private val fin = path(-54f, -21f, -44f, -19f, -41f, -5f, -51f, -4f)
    private val armor = path(-23f, -2f, -7f, -2f, -3f, 10.5f, -18f, 10.5f, -25f, 4f)
    private val glass = Path().apply {
        moveTo(2f, -11.5f); lineTo(12f, -10.5f); quadTo(22f, -7f, 26.5f, -1f); lineTo(22f, 2f); lineTo(4f, 0f); close()
    }
    private val glassAft = path(-7f, -11.5f, -1f, -11.5f, 2f, 0f, -9f, -1f)
    private val engine = path(-22f, -12f, -13f, -18.5f, 0f, -17.5f, 4f, -12.5f)
    private val wing = path(-14f, 3f, 8f, 3f, 15f, 9f, -18f, 8f)
    private val pod = Path().apply { addRoundRect(-9f, 9f, 11f, 15f, 3f, 3f, Path.Direction.CW) }
    private val sheen = Path().apply { moveTo(-21f, -9.6f); quadTo(-13f, -13.4f, 4f, -12.4f); quadTo(15f, -10.6f, 21f, -6.4f) }
    private val keel = Path().apply { moveTo(-23f, 7.6f); quadTo(-20f, 10.4f, -16f, 10.6f); lineTo(16.6f, 11.6f); lineTo(27f, 6.6f) }
    private val silhouette = Path().apply { addPath(hull); addPath(tail); addPath(fin); addPath(engine) }

    private val bodyPaint = arrayOf(
        gradient(-15f, 13f, 0xff7ff2e2.toInt(), 0xff1d7f8c.toInt()),
        gradient(-15f, 13f, 0xffff9f8a.toInt(), 0xff7a2f55.toInt()))
    private val glassPaint = gradient(-12f, 2f, 0xff3f8fa8.toInt(), 0xff0c1d30.toInt())
    private val mainColor = intArrayOf(0xff43d7cd.toInt(), 0xffbc4d64.toInt())
    private val lightColor = intArrayOf(0xffa2fff0.toInt(), 0xffffb59c.toInt())
    private val darkColor = intArrayOf(0xff1e717c.toInt(), 0xff652e54.toInt())

    fun helicopter(c: Canvas, x: Float, y: Float, scale: Float, angle: Float, time: Float, hostile: Boolean, flash: Float) {
        val k = if (hostile) 1 else 0
        c.save()
        c.translate(x, y)
        c.scale(if (hostile) -scale else scale, scale)
        c.rotate(angle * 57.2958f)
        if (lamp && !hostile) c.drawPath(lampCone, lampPaint)
        stroke.color = INK; stroke.strokeWidth = 3.2f
        c.drawPath(silhouette, stroke)
        // Skids and struts sit behind the fuselage.
        line(c, -15f, 11f, -19f, 19f, 0xff90bec4.toInt(), 1.3f)
        line(c, 14f, 11f, 12f, 19f, 0xff90bec4.toInt(), 1.3f)
        line(c, -27f, 19.5f, 25f, 19.5f, INK, 3.2f)
        line(c, -27f, 19.5f, 25f, 19.5f, 0xff9cc4cc.toInt(), 1.7f)
        line(c, 25f, 19.5f, 29f, 16.5f, 0xff9cc4cc.toInt(), 1.7f)
        fill.shader = null
        fill.color = darkColor[k]; c.drawPath(tail, fill)
        line(c, -49f, -8.6f, -21f, -6.4f, lightColor[k], .9f)
        fill.color = mainColor[k]; c.drawPath(fin, fill)
        line(c, -53f, -20.4f, -44.5f, -18.6f, lightColor[k], 1f)
        line(c, -48f, -6.4f, -37f, -5.6f, INK, 3f)
        line(c, -48f, -6.4f, -37f, -5.6f, mainColor[k], 1.6f)
        fill.color = 0xff274759.toInt(); c.drawPath(engine, fill)
        line(c, -20f, -12.6f, -12.6f, -17.6f, tint(lightColor[k], .7f), .9f)
        c.drawPath(hull, bodyPaint[k])
        stroke.color = 0x60ffffff; stroke.strokeWidth = 1.2f; c.drawPath(sheen, stroke)
        stroke.color = tint(rim, .7f); stroke.strokeWidth = 1f; c.drawPath(keel, stroke)
        fill.color = tint(darkColor[k], .85f); c.drawPath(armor, fill)
        c.drawPath(glass, glassPaint); c.drawPath(glassAft, glassPaint)
        // The pilot: a helmet and shoulders behind the glazing.
        fill.color = 0xff0a1524.toInt(); c.drawCircle(13.5f, -5.4f, 2.7f, fill); c.drawRect(10.6f, -3.2f, 16.6f, .4f, fill)
        line(c, 12.6f, -7.2f, 14.6f, -7.4f, 0x99bfe9ff.toInt(), .8f)
        line(c, 3.5f, -10.4f, 12f, -9.4f, 0xffd6fff2.toInt(), 1.1f)
        line(c, 13.5f, -8.8f, 22f, -3.6f, 0x996fd6e0.toInt(), .9f)
        line(c, 2.6f, -11f, 4.6f, -.4f, INK, 1.1f)
        line(c, -18f, -13.4f, -3f, -13.6f, lightColor[k], 1f)
        for (i in 0 until 4) line(c, -19f + i * 3.2f, -11f, -19.6f + i * 3.2f, -7.4f, 0xff102a3d.toInt(), .9f)
        fill.color = if (hostile) 0xff8d3d55.toInt() else 0xff308e9b.toInt(); c.drawPath(wing, fill)
        line(c, -14f, 3.2f, 8f, 3.2f, lightColor[k], .8f)
        fill.color = 0xff142c40.toInt(); c.drawPath(pod, fill)
        for (i in 0 until 3) {
            fill.color = 0xffefd1a0.toInt(); c.drawCircle(11f, 10.4f + i * 1.7f, .9f, fill)
        }
        line(c, -7f, 10.2f, 9f, 10.2f, 0x66c5c8ac, .7f)
        // Chin gun.
        line(c, 17f, 9.2f, 36f, 9.2f, INK, 3.4f)
        line(c, 17f, 9.2f, 36f, 9.2f, 0xffb6c7b7.toInt(), 1.7f)
        fill.color = 0xff22384c.toInt(); c.drawCircle(18f, 9.4f, 3.2f, fill)
        // Exhaust and beacons.
        glow(c, warm, -23f, -10f, 6f, .55f + .25f * sin(time * 40f))
        if ((time * 1.4f) % 1f < .5f) glow(c, red, -48.5f, -20.6f, 5f, .9f)
        glow(c, if (hostile) red else cyan, 27f, 2f, 3.5f, .7f)
        // Mast and rotors: a blurred disc with strobing blades.
        line(c, -10f, -15f, -10f, -24f, 0xffbbe8dc.toInt(), 1.6f)
        fill.color = 0xff263d53.toInt(); c.drawRect(-13f, -25.2f, -7f, -23.4f, fill)
        val phase = time * 46f
        fill.color = tint(lightColor[k], .06f); c.drawOval(-61f, -27.6f, 41f, -21.2f, fill)
        fill.color = tint(lightColor[k], .13f); c.drawOval(-55f, -26.2f, 35f, -22.6f, fill)
        for (blade in 0 until 2) {
            // Each blade is a blurred sweep with a hard edge and a bright tip.
            val sweep = cos(phase + blade * 1.5708f)
            val reach = abs(sweep) * 49f
            val alpha = .3f + .6f * abs(sweep)
            fill.color = tint(0xd1f3dc, alpha * .32f); c.drawOval(-10f - reach, -25.8f, -10f + reach, -23f, fill)
            line(c, -10f - reach, -24.4f, -10f + reach, -24.4f, tint(0xe6fff2, alpha * .8f), 1.1f)
            glow(c, white, -10f + reach * sign(sweep), -24.4f, 3.4f, alpha * .65f)
        }
        fill.color = 0xff1b3045.toInt(); c.drawOval(-13.6f, -26.2f, -6.4f, -22.8f, fill)
        line(c, -12.4f, -25.5f, -7.6f, -25.5f, tint(lightColor[k], .9f), .8f)
        fill.color = tint(lightColor[k], .16f); c.drawCircle(-51.5f, -7f, 8.6f, fill)
        val tx = cos(time * 60f) * 8.4f; val ty = sin(time * 60f) * 8.4f
        line(c, -51.5f - tx, -7f - ty, -51.5f + tx, -7f + ty, tint(lightColor[k], .8f), 1f)
        line(c, -51.5f + ty, -7f - tx, -51.5f - ty, -7f + tx, tint(lightColor[k], .8f), 1f)
        if (flash > 0f) { fill.color = tint(0xfff3cf, min(1f, flash) * .85f); c.drawPath(silhouette, fill) }
        c.restore()
    }

    private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) {
        stroke.color = color; stroke.strokeWidth = width
        c.drawLine(x1, y1, x2, y2, stroke)
    }

    private fun beam(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) {
        light.color = color; light.strokeWidth = width
        c.drawLine(x1, y1, x2, y2, light)
    }

    fun glow(c: Canvas, paint: Paint, x: Float, y: Float, radius: Float, alpha: Float) {
        if (alpha <= 0f || radius <= 0f) return
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.scale(radius, radius)
        c.drawCircle(0f, 0f, 1f, paint)
        c.restore()
    }

    // --- Enemies ---
    private val drone = path(-16f, 0f, -8f, -9f, 6f, -9f, 16f, 0f, 7f, 9f, -8f, 9f)
    private val dronePaint = gradient(-9f, 9f, 0xffb65a72.toInt(), 0xff4a2244.toInt())
    private val dart = path(-20f, 0f, -5f, -4.5f, 9f, -10f, 5f, -3f, 15f, 0f, 5f, 3f, 9f, 10f, -5f, 4.5f)
    private val dartPaint = gradient(-10f, 10f, 0xffffa48f.toInt(), 0xff7c2550.toInt())
    private val turretBase = path(-23f, 14f, -17f, 3f, 16f, 3f, 23f, 14f, 19f, 22f, -19f, 22f)
    private val turretDome = Path().apply { moveTo(-13f, 4f); quadTo(-12f, -13f, 0f, -13f); quadTo(12f, -13f, 13f, 4f); close() }
    private val turretPaint = gradient(-13f, 4f, 0xffc97a78.toInt(), 0xff5a2f4a.toInt())
    private val bossHull = Path().apply {
        moveTo(-70f, -4f); lineTo(-50f, -21f); lineTo(30f, -20f); quadTo(56f, -17f, 70f, 4f)
        lineTo(44f, 20f); lineTo(-38f, 20f); lineTo(-64f, 10f); close()
    }
    private val bossDeck = path(-37f, -21f, -22f, -31f, 14f, -29f, 30f, -20f)
    private val bossArmor = path(-30f, -6f, 58f, -6f, 46f, 13f, -27f, 13f)
    private val bossPaint = gradient(-21f, 20f, 0xff9a4a66.toInt(), 0xff3b1c3c.toInt())
    private val bossArmorPaint = gradient(-6f, 13f, 0xffd06f78.toInt(), 0xff7c3a5a.toInt())

    fun enemy(c: Canvas, e: Enemy, g: Game, time: Float) {
        val flash = if (e.hit > 0f) 1f else 0f
        when (e.kind) {
            INTERCEPTOR -> helicopter(c, e.x, e.y, 1.05f, sin(e.age * 3f) * .1f - .05f, time + e.serial, true, flash)
            BOSS -> boss(c, e, time, flash)
            TURRET -> turret(c, e, flash)
            MINE -> mine(c, e, time)
            DART -> dart(c, e, g, time, flash)
            else -> drone(c, e, time, flash)
        }
        if (e.kind != MINE && e.kind != DART && e.fire < .5f && e.x < g.w && e.age > .75f && e.x > g.x + 40f) {
            // Telegraph: the muzzle charges before every shot.
            val charge = 1f - e.fire / .5f
            val mx = if (e.kind == TURRET) e.x + cos(e.aim) * 24f else e.x - 20f
            val my = if (e.kind == TURRET) e.y - 6f + sin(e.aim) * 24f else e.y
            glow(c, warm, mx, my, 5f + charge * 9f, .35f + charge * .6f)
        }
        if (e.hp < e.maxHp && e.kind != BOSS) {
            val wide = e.radius * 1.5f
            fill.color = 0xaa1a1630.toInt(); c.drawRect(e.x - wide / 2f - 1f, e.y - e.radius - 15f, e.x + wide / 2f + 1f, e.y - e.radius - 11f, fill)
            fill.color = 0xffffa67d.toInt()
            c.drawRect(e.x - wide / 2f, e.y - e.radius - 14f, e.x - wide / 2f + wide * e.hp / e.maxHp, e.y - e.radius - 12f, fill)
        }
    }

    private fun drone(c: Canvas, e: Enemy, time: Float, flash: Float) {
        c.save(); c.translate(e.x, e.y); c.rotate(e.vy.coerceIn(-60f, 60f) * -.12f)
        for (side in -1..1 step 2) {
            val xx = side * 18f
            line(c, side * 8f, 0f, xx, 0f, 0xffcc9292.toInt(), 1.6f)
            fill.color = 0xff263d50.toInt(); c.drawRoundRect(xx - 4f, -4f, xx + 4f, 4f, 1.5f, 1.5f, fill)
            val spin = 6f + 5f * abs(sin(time * 50f + e.serial + side))
            fill.color = 0x40e6d5cc; c.drawOval(xx - 11f, -8.6f, xx + 11f, -5.8f, fill)
            line(c, xx - spin, -7.2f, xx + spin, -7.2f, 0xffd9bdac.toInt(), 1f)
            glow(c, warm, xx, 5f, 4.5f, .7f)
        }
        stroke.color = INK; stroke.strokeWidth = 3f; c.drawPath(drone, stroke)
        c.drawPath(drone, dronePaint)
        line(c, -8f, -8.6f, 6f, -8.6f, 0xffff9b8b.toInt(), 1.2f)
        line(c, -6f, 8.4f, 5f, 8.4f, 0x99ff8b7b.toInt(), 1f)
        fill.color = 0xff101e30.toInt(); c.drawCircle(-2f, 0f, 5.6f, fill)
        fill.color = 0xffffae73.toInt(); c.drawCircle(-3f, 0f, 2.8f, fill)
        glow(c, warm, -3f, 0f, 11f, .8f)
        if (flash > 0f) { fill.color = 0xd0fff3cf.toInt(); c.drawPath(drone, fill) }
        c.restore()
    }

    private fun mine(c: Canvas, e: Enemy, time: Float) {
        val pulse = .5f + .5f * sin(time * 9f + e.serial)
        glow(c, pink, e.x, e.y, 30f, .28f + .3f * pulse)
        c.save(); c.translate(e.x, e.y); c.rotate(time * 40f + e.serial * 30f)
        stroke.color = 0xff88546e.toInt(); stroke.strokeWidth = 1.4f
        for (i in 0 until 4) c.drawArc(-20f, -20f, 20f, 20f, i * 90f + 8f, 62f, false, stroke)
        for (i in 0 until 8) {
            val a = i * .7854f
            line(c, cos(a) * 9f, sin(a) * 9f, cos(a) * 16.5f, sin(a) * 16.5f, 0xffff8b7b.toInt(), 1.8f)
        }
        c.restore()
        fill.color = INK; c.drawCircle(e.x, e.y, 11.4f, fill)
        fill.color = 0xff3a2c52.toInt(); c.drawCircle(e.x, e.y, 10f, fill)
        fill.color = 0xff59406a.toInt(); c.drawCircle(e.x - 2.5f, e.y - 2.5f, 6f, fill)
        fill.color = if (pulse > .5f) 0xffffc3a0.toInt() else 0xffff5c79.toInt(); c.drawCircle(e.x, e.y, 4.2f, fill)
        glow(c, red, e.x, e.y, 9f, pulse)
    }

    private fun turret(c: Canvas, e: Enemy, flash: Float) {
        c.save(); c.translate(e.x, e.y)
        stroke.color = INK; stroke.strokeWidth = 3f
        c.drawPath(turretBase, stroke)
        fill.color = 0xff0f2233.toInt(); c.drawPath(turretBase, fill)
        fill.color = 0xff425365.toInt(); c.drawRoundRect(-20f, 14f, 20f, 21f, 3.5f, 3.5f, fill)
        for (i in -2..2) { fill.color = 0xff101e30.toInt(); c.drawCircle(i * 8f, 17.5f, 2.6f, fill) }
        line(c, -16.5f, 3.4f, 15.5f, 3.4f, 0x99d8a390.toInt(), 1f)
        c.save(); c.translate(0f, -6f); c.rotate(e.aim * 57.2958f)
        line(c, 4f, 0f, 27f, 0f, INK, 6.4f)
        line(c, 4f, 0f, 27f, 0f, 0xff5d6b7c.toInt(), 4f)
        line(c, 6f, -1.2f, 26f, -1.2f, 0xffd8a390.toInt(), 1f)
        line(c, 22f, 0f, 27f, 0f, 0xff22303f.toInt(), 5.4f)
        c.restore()
        c.drawPath(turretDome, stroke); c.drawPath(turretDome, turretPaint)
        fill.color = 0xffffc48b.toInt(); c.drawRoundRect(-6f, -8f, 4f, -5f, 1f, 1f, fill)
        glow(c, warm, -1f, -6.5f, 7f, .6f)
        if (flash > 0f) { fill.color = 0xd0fff3cf.toInt(); c.drawPath(turretDome, fill) }
        c.restore()
    }

    private fun dart(c: Canvas, e: Enemy, g: Game, time: Float, flash: Float) {
        if (e.state == 1) {
            // Lock-on lane: it sharpens as the dash approaches.
            val urgency = 1f - (e.timer / .95f).coerceIn(0f, 1f)
            val blink = if (e.timer < .3f) 1f else .55f + .45f * sin(time * 30f)
            beam(c, 0f, e.y, e.x - 22f, e.y, tint(0xff4a3c, (.12f + .4f * urgency) * blink), 9f - 6f * urgency)
            beam(c, 0f, e.y, e.x - 22f, e.y, tint(0xffd0b0, (.15f + .5f * urgency) * blink), .8f)
            for (i in 0 until 3) {
                val wx = 14f + i * 11f
                line(c, wx + 5f, e.y - 6f, wx, e.y, tint(0xff7067, blink), 1.6f)
                line(c, wx, e.y, wx + 5f, e.y + 6f, tint(0xff7067, blink), 1.6f)
            }
        }
        c.save(); c.translate(e.x, e.y)
        val burn = if (e.state == 2) 1f else .45f
        glow(c, warm, 18f, 0f, 9f + 12f * burn, .9f)
        beam(c, 14f, 0f, 22f + 30f * burn, 0f, 0xccffa568.toInt(), 3.5f)
        beam(c, 14f, 0f, 18f + 16f * burn, 0f, 0xfffff4c8.toInt(), 1.5f)
        stroke.color = INK; stroke.strokeWidth = 3f; c.drawPath(dart, stroke)
        c.drawPath(dart, dartPaint)
        line(c, -18f, 0f, 4f, 0f, 0xff34183a.toInt(), 2.2f)
        line(c, -13f, -.2f, -3f, -.2f, 0xffffe0ac.toInt(), 1f)
        line(c, -4f, -4.4f, 8.4f, -9.4f, 0xffffc3ad.toInt(), .9f)
        glow(c, red, -16f, 0f, 6f, .8f)
        if (flash > 0f) { fill.color = 0xd0fff3cf.toInt(); c.drawPath(dart, fill) }
        c.restore()
    }

    private fun boss(c: Canvas, e: Enemy, time: Float, flash: Float) {
        c.save(); c.translate(e.x, e.y); c.rotate(sin(e.age * 1.4f) * -2.5f)
        val wounded = e.hp < e.maxHp / 2
        for (side in -1..1 step 2) {
            val xx = side * 34f
            line(c, xx, -20f, xx, -38f, 0xff9baeba.toInt(), 2f)
            fill.color = 0x30f0e4d8; c.drawOval(xx - 46f, -41f, xx + 46f, -35f, fill)
            val r = abs(cos(time * 40f + side)) * 44f
            line(c, xx - r, -38f, xx + r, -38f, 0xe0d1d6ca.toInt(), 1.8f)
            fill.color = 0xfff4b58e.toInt(); c.drawRect(xx - 3f, -40f, xx + 3f, -36.5f, fill)
        }
        stroke.color = INK; stroke.strokeWidth = 4f
        c.drawPath(bossHull, stroke); c.drawPath(bossDeck, stroke)
        fill.color = 0xff3d5061.toInt(); c.drawPath(bossDeck, fill)
        c.drawPath(bossHull, bossPaint)
        c.drawPath(bossArmor, bossArmorPaint)
        line(c, -49f, -20.2f, 30f, -19.4f, 0xffff9b8b.toInt(), 1.3f)
        line(c, -24f, -6f, 56f, -6f, 0xffef9c89.toInt(), 1f)
        line(c, -21f, -30.2f, 13f, -28.4f, 0x99cfe0e6.toInt(), 1f)
        for (j in 0 until 3) {
            fill.color = 0xff102b3e.toInt(); c.drawRoundRect(-58f + j * 11f, -13f, -49f + j * 11f, -3f, 1.5f, 1.5f, fill)
            fill.color = 0xffffd49b.toInt(); c.drawRect(-57f + j * 11f, -12f, -50f + j * 11f, -9.5f, fill)
        }
        glow(c, gold, -46f, -9f, 14f, .35f)
        for (i in 0 until 5) {
            fill.color = 0xff412c43.toInt(); c.drawRect(-16f + i * 13f, 0f, -8f + i * 13f, 7f, fill)
            fill.color = if (wounded && (time * 9f + i).toInt() % 3 == 0) 0xffff5c4a.toInt() else 0xffffc488.toInt()
            c.drawRect(-15f + i * 13f, 1f, -11.5f + i * 13f, 3.4f, fill)
        }
        for (side in -1..1 step 2) {
            val xx = side * 33f
            fill.color = 0xff17293b.toInt(); c.drawRoundRect(xx - 13f, 18f, xx + 13f, 27f, 3f, 3f, fill)
            fill.color = 0xffc58070.toInt(); c.drawRect(xx - 8f, 25f, xx + 8f, 28f, fill)
            glow(c, warm, xx, 27f, 8f, .7f)
        }
        // Forward battery.
        line(c, -92f, 9f, -60f, 9f, INK, 7f)
        line(c, -92f, 9f, -60f, 9f, 0xff3a4c5e.toInt(), 4.6f)
        line(c, -90f, 7.6f, -62f, 7.6f, 0xffd5a18c.toInt(), 1f)
        glow(c, red, 62f, 2f, 12f, .5f + .3f * sin(time * 6f))
        if (wounded) {
            glow(c, warm, -10f + sin(time * 13f) * 6f, -18f, 16f + 5f * sin(time * 31f), .8f)
            glow(c, warm, 28f, 8f, 11f + 4f * sin(time * 23f), .7f)
        }
        if (flash > 0f) { fill.color = 0xb0fff3cf.toInt(); c.drawPath(bossHull, fill) }
        c.restore()
    }

    // --- Projectiles, pickups, effects ---
    fun shot(c: Canvas, s: Shot, time: Float) {
        if (s.rocket) {
            val a = atan2(s.vy, s.vx)
            c.save(); c.translate(s.x, s.y); c.rotate(a * 57.2958f)
            glow(c, warm, -8f, 0f, 11f, .9f)
            beam(c, -7f, 0f, -17f - 5f * sin(time * 70f), 0f, 0xffffa568.toInt(), 2.6f)
            line(c, -6f, 0f, 5f, 0f, INK, 5f)
            line(c, -6f, 0f, 5f, 0f, 0xffe9f6ee.toInt(), 3f)
            line(c, 5f, 0f, 7f, 0f, 0xffff8a6b.toInt(), 2.4f)
            line(c, -6f, -3f, -4f, 0f, 0xff86d6d7.toInt(), 1.3f); line(c, -6f, 3f, -4f, 0f, 0xff86d6d7.toInt(), 1.3f)
            c.restore()
        } else if (s.hostile) {
            val pulse = 1f + .18f * sin(time * 24f + s.x * .1f)
            glow(c, pink, s.x, s.y, 12f * pulse, .9f)
            fill.color = 0xff7a2a4c.toInt(); c.drawCircle(s.x, s.y, 4.6f, fill)
            fill.color = 0xffffa47f.toInt(); c.drawCircle(s.x, s.y, 3.2f, fill)
            fill.color = 0xfffff0cc.toInt(); c.drawCircle(s.x - .6f, s.y - .6f, 1.5f, fill)
        } else {
            val tx = s.x - s.vx * .024f; val ty = s.y - s.vy * .024f
            beam(c, tx, ty, s.x, s.y, 0x55ffa558, 5.5f)
            beam(c, tx, ty, s.x, s.y, 0xffffcd83.toInt(), 2.2f)
            beam(c, s.x - s.vx * .008f, s.y - s.vy * .008f, s.x, s.y, 0xfffff8d9.toInt(), 1.2f)
        }
    }

    private val diamond = path(0f, -8f, 6.5f, 0f, 0f, 8f, -6.5f, 0f)
    private val facet = path(0f, -8f, 6.5f, 0f, 0f, 2f)
    private val goldPaint = gradient(-8f, 8f, 0xffffedb6.toInt(), 0xffc07a34.toInt())
    private val hexagon = Path().apply {
        for (i in 0 until 6) {
            val a = i * PI.toFloat() / 3f + PI.toFloat() / 6f
            if (i == 0) moveTo(cos(a) * 10f, sin(a) * 10f) else lineTo(cos(a) * 10f, sin(a) * 10f)
        }
        close()
    }
    private val shieldGlyph = path(-4.2f, -4.6f, 4.2f, -4.6f, 4.2f, 1f, 0f, 5.6f, -4.2f, 1f)

    fun pickup(c: Canvas, p: Pickup, time: Float) {
        val bob = sin(p.age * 4f + p.x * .05f) * 2f
        c.save(); c.translate(p.x, p.y + bob)
        if (p.kind == 0) {
            glow(c, gold, 0f, 0f, 15f, .5f)
            c.scale(.45f + .55f * abs(cos(p.age * 3.2f)), 1f)
            stroke.color = 0xff543c37.toInt(); stroke.strokeWidth = 2.4f; c.drawPath(diamond, stroke)
            c.drawPath(diamond, goldPaint)
            fill.color = 0x88fff8e0.toInt(); c.drawPath(facet, fill)
        } else {
            val color = if (p.kind == 1) 0xff8ef7dc.toInt() else 0xfff58baf.toInt()
            glow(c, if (p.kind == 1) cyan else pink, 0f, 0f, 20f, .55f + .2f * sin(time * 6f))
            fill.color = 0xe6122b3b.toInt(); c.drawPath(hexagon, fill)
            stroke.color = color; stroke.strokeWidth = 1.6f; c.drawPath(hexagon, stroke)
            if (p.kind == 1) { fill.color = color; c.drawPath(shieldGlyph, fill) }
            else {
                line(c, -4f, 4f, 3f, -3f, color, 2.4f)
                line(c, 3f, -3f, 4.6f, -4.6f, 0xfffff0cc.toInt(), 2f)
                line(c, -5.4f, 2.4f, -2.4f, 5.4f, color, 1.2f)
            }
        }
        c.restore()
    }

    private val sparkColors = intArrayOf(0xfff4c8, 0xffa568, 0xffdc92, 0x8cf5df, 0xf58baf, 0xd8ecff)

    fun particle(c: Canvas, p: Particle) {
        val f = (p.life / p.maxLife).coerceIn(0f, 1f)
        when (p.type) {
            P_SPARK -> beam(c, p.x - p.vx * .035f, p.y - p.vy * .035f, p.x, p.y, tint(sparkColors[p.color % 6], f), p.size)
            P_FLASH -> glow(c, if (f > .5f) white else warm, p.x, p.y, p.size * (.45f + .55f * (1f - f)), f * .6f)
            P_FIRE -> {
                val r = p.size * (1f + (1f - f) * 1.5f)
                if (f < .55f) { fill.color = tint(0x3a2638, f * 1.1f); c.drawCircle(p.x, p.y, r * .8f, fill) }
                glow(c, if (f > .7f) white else warm, p.x, p.y, r * 1.5f, f * f * 1.2f)
            }
            P_SMOKE -> {
                fill.color = tint(if (p.color == 1) 0xa0a6b8 else 0x2b2a3d, f * (if (p.color == 1) .28f else .5f))
                val r = p.size * (1f + (1f - f) * 1.7f)
                c.drawCircle(p.x, p.y, r, fill)
                // A lit shoulder gives the smoke volume.
                fill.color = tint(rim, f * .10f); c.drawCircle(p.x - r * .28f, p.y - r * .3f, r * .6f, fill)
            }
            P_RING -> {
                if (p.color == 1) { light.color = tint(0xffb080, f * .3f); light.strokeWidth = 1f + 2f * f }
                else { light.color = tint(0xffe2b0, f * .5f); light.strokeWidth = 1f + 3.2f * f }
                c.drawCircle(p.x, p.y, p.size * (1f - f * f) + 4f, light)
            }
            P_GLINT -> {
                val r = p.size * (.6f + 2f * f)
                val color = tint(sparkColors[p.color % 6], f)
                beam(c, p.x - r, p.y, p.x + r, p.y, color, 1.2f)
                beam(c, p.x, p.y - r, p.x, p.y + r, color, 1.2f)
            }
            else -> {
                c.save(); c.translate(p.x, p.y); c.rotate(p.spin * (p.maxLife - p.life) * 120f)
                fill.color = tint(if (p.color == 0) 0x4a2a44 else 0x24384a, min(1f, f * 3f))
                c.drawRect(-p.size, -p.size * .6f, p.size, p.size * .6f, fill)
                line(c, -p.size, -p.size * .6f, p.size, -p.size * .6f, tint(0xff9b8b, min(1f, f * 3f)), .8f)
                c.restore()
            }
        }
    }

    fun player(c: Canvas, g: Game, time: Float) {
        val dead = g.phase == PH_OVER
        if (dead && g.overTime > 1.5f) return
        if (!dead && g.shield > 0f) {
            val cx = g.x - 6f; val cy = g.y - 2f
            val low = g.shield < g.shieldMax * .25f
            val hitGlow = (g.hit / .3f).coerceIn(0f, 1f)
            val spawnGlow = (g.safe - .3f).coerceIn(0f, 1f)
            stroke.color = tint(if (low) 0xd28ab4 else 0x6fd0d0, .28f + .1f * sin(time * 5f))
            stroke.strokeWidth = 1.3f
            c.drawArc(cx - 50f, cy - 36f, cx + 50f, cy + 36f, -90f, 360f * g.shield / g.shieldMax, false, stroke)
            if (hitGlow > 0f || spawnGlow > 0f) {
                val a = max(hitGlow, spawnGlow * (.5f + .5f * sin(time * 20f)))
                light.color = tint(0xc7ffeb, a); light.strokeWidth = 1.5f + 2.5f * a
                c.drawOval(cx - 52f, cy - 38f, cx + 52f, cy + 38f, light)
                c.save(); c.translate(cx, cy); c.scale(1.4f, 1f); glow(c, cyan, 0f, 0f, 46f, a * .5f); c.restore()
            }
        }
        if (g.muzzle > 0f && !dead) {
            val mx = g.x + cos(g.angle) * 40f - sin(g.angle) * 9f
            val my = g.y + sin(g.angle) * 40f + cos(g.angle) * 9f
            glow(c, white, mx, my, 11f, .95f)
            beam(c, mx, my, mx + cos(g.angle) * 12f, my + sin(g.angle) * 12f, 0xfffff5cf.toInt(), 2.4f)
            beam(c, mx - sin(g.angle) * 5f, my + cos(g.angle) * 5f, mx + sin(g.angle) * 5f, my - cos(g.angle) * 5f, 0xffffc385.toInt(), 1.2f)
        }
        val tumble = if (dead) g.overTime * 2.6f else 0f
        if (g.safe > .3f && !dead && (time * 14f).toInt() % 2 == 0) return
        helicopter(c, g.x, g.y, 1f, g.angle * .55f + g.lean + tumble, time, false, if (g.hit > .18f) 1f else 0f)
    }

    fun reticle(c: Canvas, g: Game, time: Float) {
        if (g.phase != PH_FLIGHT) return
        if (g.locked) {
            c.save(); c.translate(g.lockX, g.lockY); c.rotate(time * 90f)
            stroke.color = 0xd0ffdc92.toInt(); stroke.strokeWidth = 1.4f
            for (i in 0 until 4) c.drawArc(-17f, -17f, 17f, 17f, i * 90f + 20f, 50f, false, stroke)
            c.restore()
        } else {
            val ax = g.x + cos(g.angle) * 120f; val ay = g.y + 9f + sin(g.angle) * 120f
            val color = 0x997db3b3.toInt()
            line(c, ax - 6f, ay, ax - 2f, ay, color, 1.2f); line(c, ax + 2f, ay, ax + 6f, ay, color, 1.2f)
            line(c, ax, ay - 6f, ax, ay - 2f, color, 1.2f); line(c, ax, ay + 2f, ax, ay + 6f, color, 1.2f)
        }
    }

    /** A contact shadow on the ground line: it tightens and darkens as the craft descends. */
    fun shadow(c: Canvas, x: Float, y: Float, h: Float, radius: Float, water: Boolean) {
        val ground = h - GROUND + 2.4f
        val k = (1f - (ground - y).coerceAtLeast(0f) / 420f).coerceIn(.15f, 1f)
        val half = radius * (1.1f + (1f - k) * .8f)
        fill.color = tint(0x02060c, .40f * k)
        c.drawOval(x - half, ground - 2.2f, x + half, ground + 2.2f, fill)
        if (water) { fill.color = tint(rim, .12f * k); c.drawOval(x - half * .6f, ground + 2.8f, x + half * .6f, ground + 4.4f, fill) }
    }

    private val rock = Path()

    // Near-field ground: fast parallax gives a tangible sense of speed.
    private val groundPaint = Paint()
    private var groundKey = -1f

    fun ground(c: Canvas, w: Float, h: Float, distance: Float, sector: Int) {
        val top = h - GROUND
        if (groundKey != top + sector * 7919f) {
            groundKey = top + sector * 7919f
            val upper = intArrayOf(0xff12293a.toInt(), 0xff2a2238.toInt(), 0xff0c1730.toInt())[sector % 3]
            groundPaint.shader = LinearGradient(0f, top, 0f, h, upper, 0xff04090f.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, top, w, h, groundPaint)
        val edge = intArrayOf(0xff6f8f96.toInt(), 0xffa07f92.toInt(), 0xff5fd0d8.toInt())[sector % 3]
        fill.color = edge; c.drawRect(0f, top, w, top + 1.6f, fill)
        fill.color = 0xff243e4b.toInt(); c.drawRect(0f, top + 5f, w, top + 6.4f, fill)
        val offset = distance % 90f
        var x = -offset - 90f
        while (x < w + 90f) {
            fill.color = 0xff31444e.toInt(); c.drawRect(x, top + 6.4f, x + 2.4f, h, fill)
            fill.color = 0xff182d39.toInt(); c.drawRoundRect(x + 12f, top + 10f, x + 38f, top + 14f, 1f, 1f, fill)
            if (sector % 3 == 1) {
                // Violet Ridge has no seawall: broken rock lines the canyon rim.
                rock.rewind()
                rock.moveTo(x + 40f, top + 1f); rock.lineTo(x + 46f, top - 7f); rock.lineTo(x + 52f, top - 2.4f)
                rock.lineTo(x + 59f, top - 5f); rock.lineTo(x + 66f, top + 1f); rock.close()
                fill.color = 0xff241d30.toInt(); c.drawPath(rock, fill)
                line(c, x + 40.6f, top, x + 46f, top - 7f, tint(rim, .6f), .9f)
                line(c, x + 52f, top - 2.4f, x + 59f, top - 5f, tint(rim, .45f), .9f)
            } else if (sector % 3 == 2) {
                fill.color = 0xff7af0e6.toInt(); c.drawRect(x + 46f, top - 1.4f, x + 60f, top + .6f, fill)
                glow(c, cyan, x + 53f, top, 13f, .55f)
            } else {
                fill.color = 0xffe4b47c.toInt(); c.drawRect(x + 48f, top - 2.4f, x + 52f, top + .4f, fill)
                glow(c, gold, x + 50f, top - 1.6f, 11f, .55f)
            }
            x += 90f
        }
    }
}
