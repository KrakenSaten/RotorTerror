/* Frame loop, input, HUD and menus. One adaptive layout serves the main display,
 * the cover display and the half-folded tabletop posture.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val B_FLY = 1
private const val B_DIFF = 2          // +0..2
private const val B_SETTINGS = 5
private const val B_HOWTO = 6
private const val B_CLOSE = 7
private const val B_PAUSE = 8
private const val B_RESUME = 9
private const val B_RECAL = 10
private const val B_MENU = 11
private const val B_LAUNCH = 16
private const val B_AGAIN = 17
private const val B_TITLE = 18
private const val B_CONTROL = 19
private const val B_SOUND = 20
private const val B_HAPTIC = 21
private const val B_INVERT = 22
private const val B_RANGE = 23
private const val B_MOTION = 24
private const val B_CONTINUE = 25
private const val B_CENTRE = 26
private const val B_EXIT = 27
private const val B_BUY = 30          // +0..4

private const val OV_NONE = 0
private const val OV_HOWTO = 1
private const val OV_SETTINGS = 2

private const val CYAN = 0xff86e3cc.toInt()
private const val AQUA = 0xff43d7cd.toInt()
private const val CORAL = 0xffff8b7b.toInt()
private const val GOLD = 0xffffdc92.toInt()
private const val PAPER = 0xffeaf6f0.toInt()
private const val MUTED = 0xff9fb6bd.toInt()
private const val NIGHT = 0xff091725.toInt()

/** The run outlives the activity: a recreated window resumes the same flight, paused. */
object Session {
    val game = Game()
}

class GameView(private val host: MainActivity) : View(host), GameEvents {
    val game = Session.game
    val tilt = Tilt(host)
    val synth = Synth()
    val haptics = Haptics(host)
    private val art = Art()
    private val backdrop = Backdrop()
    private val input = Input()
    private val prefs = host.getSharedPreferences("rotorterror", Context.MODE_PRIVATE)

    // Settings and records.
    private var useTilt = prefs.getBoolean("tilt", true)
    private var sound = prefs.getBoolean("sound", true)
    private var haptic = prefs.getBoolean("haptic", true)
    private var invert = prefs.getBoolean("invert", false)
    private var range = prefs.getInt("range", 2)                       // cover display; the M1 setting
    private var rangeMain = prefs.getInt("rangeMain", prefs.getInt("range", 2))
    private var cover = false
    private var reduced = prefs.getBoolean("reduced", false)
    private var difficulty = prefs.getInt("difficulty", 0)
    private val best = IntArray(3) { prefs.getInt("best$it", 0) }
    private val bestWave = IntArray(3) { prefs.getInt("wave$it", 0) }
    private var newBest = false
    private var recordCalled = false

    // The saved checkpoint, if any, and what the title needs to describe it.
    private var saved: String? = null
    private var savedWave = 0; private var savedLevel = 0
    private var checkpointed = false
    private val confirmNew = Confirm()
    private val confirmMenu = Confirm()

    // Presentation timers.
    private var fade = 0f; private var fadeRate = 2.6f
    private var lastPhase = Session.game.phase
    private var lastPlace = -1
    private var entering = false
    private val bought = FloatArray(5)
    private val denied = FloatArray(5)
    private var recorded = Session.game.phase == PH_OVER
    private var turn = -1

    // Frame state.
    private var running = false
    private var last = 0L
    private var time = 0f
    private var overlay = OV_NONE
    private var toast = ""; private var toastTime = 0f
    private var tabletop = false
    private var insetL = 0f; private var insetT = 0f; private var insetR = 0f; private var insetB = 0f
    private var u = 1f; private var uw = 360f; private var uh = 360f
    private var sl = 0f; private var st = 0f; private var sr = 0f; private var sb = 0f
    private var playH = 0f; private var originY = 0f

    // Pointers and keys.
    private var stickId = -1; private var stickOX = 0f; private var stickOY = 0f
    private var stickX = 0f; private var stickY = 0f
    private var rocketId = -1
    private var rocketTap = false; private var tapStep = 0
    private var pressed = 0; private var pressedPointer = -1
    private var keyX = 0f; private var keyY = 0f; private var keyRocket = false
    private var padX = 0f; private var padY = 0f
    private val ids = IntArray(40); private val rects = FloatArray(160); private var count = 0

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val shape = Path()
    private val label = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val body = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val logo = Typeface.create("sans-serif-black", Typeface.ITALIC)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val vignette = Paint().apply {
        shader = RadialGradient(.5f, .5f, .75f, intArrayOf(0x00ff3528, 0x00ff3528, 0xddff3528.toInt()),
            floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
    }
    private val logoCool = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, -1f, 0f, 0f, 0xffeafff8.toInt(), AQUA, Shader.TileMode.CLAMP)
    }

    // Cached HUD strings: nothing is formatted unless its value changed.
    private var scoreShown = -1; private var scoreText = ""
    private var creditsShown = -1; private var creditsText = ""
    private var waveShown = -1; private var waveText = ""
    private var comboShown = -1; private var comboText = ""

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        keepScreenOn = true
        game.events = this
        game.reducedMotion = reduced
        synth.enabled = sound
        haptics.enabled = haptic
        applyRange()
        adopt(prefs.getString("run", null))
        checkpointed = game.phase == PH_HANGAR
    }

    /** Accepts a stored checkpoint only if it parses; a damaged or foreign save is dropped quietly. */
    private fun adopt(save: String?) {
        val probe = Game()
        if (probe.restore(save)) { saved = save; savedWave = probe.wave; savedLevel = probe.difficulty }
        else { saved = null; if (save != null) prefs.edit().remove("run").apply() }
    }

    private fun store() {
        val save = game.checkpoint()
        saved = save; savedWave = game.wave; savedLevel = game.difficulty
        prefs.edit().putString("run", save).apply()
    }

    private fun discard() {
        if (saved == null) return
        saved = null
        prefs.edit().remove("run").apply()
    }

    private fun save() {
        prefs.edit().putBoolean("tilt", useTilt).putBoolean("sound", sound).putBoolean("haptic", haptic)
            .putBoolean("invert", invert).putInt("range", range).putInt("rangeMain", rangeMain).putBoolean("reduced", reduced)
            .putInt("difficulty", difficulty).apply()
    }

    private fun applyRange() = tilt.profile(cover, if (cover) range else rangeMain)

    fun resume() {
        if (running) return
        running = true
        last = 0L
        tilt.start()
        synth.start()
        invalidate()
    }

    fun halt() {
        running = false
        pause()
        tilt.stop()
        synth.stop()
        haptics.cancel()
    }

    fun pause() {
        if (game.phase == PH_FLIGHT && !game.paused) { game.paused = true; overlay = OV_NONE; confirmMenu.cancel() }
        release()
    }

    private fun release() { stickId = -1; rocketId = -1; stickX = 0f; stickY = 0f; keyRocket = false; rocketTap = false }

    /** Returns false when the activity should handle Back itself. */
    fun back(): Boolean {
        when {
            overlay != OV_NONE -> overlay = OV_NONE
            game.phase == PH_FLIGHT && !game.paused -> pause()
            game.phase == PH_FLIGHT -> unpause()
            game.phase == PH_TITLE -> return false
            else -> toTitle()
        }
        return true
    }

    private fun unpause() { game.paused = false; overlay = OV_NONE; tilt.calibrate(); last = 0L }

    private fun startRun() {
        game.reducedMotion = reduced
        game.start(difficulty, (System.nanoTime() and 0x7fffffff).toInt() or 1)
        recorded = false; newBest = false; recordCalled = false; overlay = OV_NONE
        discard()
        tilt.calibrate()
        release()
    }

    private fun continueRun() {
        if (!game.restore(saved)) { discard(); toast = "THE SAVED RUN COULD NOT BE LOADED"; toastTime = 2.4f; return }
        recorded = false; newBest = false; recordCalled = false; overlay = OV_NONE
        checkpointed = true
        release()
    }

    /**
     * Back to the main menu. The checkpoint written in the last hangar is kept, so CONTINUE
     * resumes from there; a wave left half flown is flown again.
     */
    private fun toTitle() {
        game.reset(0); overlay = OV_NONE; release()
        confirmNew.cancel(); confirmMenu.cancel()
    }

    /** EXIT GAME: nothing is in flight on the title, and the checkpoint, records and settings are already stored. */
    private fun exit() {
        prefs.edit().commit()
        host.exit()
    }

    override fun on(event: Int, pan: Float) {
        synth.play(event, pan)
        if (event != EV_GUN && event != EV_HIT) haptics.play(event)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val safe = insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout())
        insetL = safe.left.toFloat(); insetT = safe.top.toFloat()
        insetR = safe.right.toFloat(); insetB = safe.bottom.toFloat()
        return super.onApplyWindowInsets(insets)
    }

    // ------------------------------------------------------------------ frame

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else min(.1f, (now - last) / 1e9f)
        last = now
        time += dt
        layout()
        update(dt)
        drawWorld(canvas)
        count = 0
        canvas.save()
        canvas.translate(0f, originY)
        canvas.scale(u, u)
        when (game.phase) {
            PH_TITLE -> title(canvas)
            PH_FLIGHT -> { hud(canvas); if (game.paused && overlay == OV_NONE) pauseMenu(canvas) }
            PH_HANGAR -> hangar(canvas)
            else -> { hud(canvas); if (game.overTime > 1.3f) gameOver(canvas) }
        }
        if (overlay == OV_HOWTO) howTo(canvas)
        if (overlay == OV_SETTINGS) settings(canvas)
        if (toastTime > 0f) {
            toastTime -= dt
            centered(canvas, toast, (sl + sr) / 2f, sb - 30f, 11f, tint(PAPER, min(1f, toastTime * 2f)), label, .12f)
        }
        canvas.restore()
        if (fade > 0f) {
            fill.shader = null; fill.color = tint(0x03070e, fade * fade)
            canvas.drawRect(0f, 0f, width.toFloat(), playH, fill)
        }
        if (tabletop) deck(canvas)
        if (running) postInvalidateOnAnimation()
    }

    private fun layout() {
        val vw = width.toFloat(); val vh = height.toFloat()
        // Half-folded and upright: the top half is the sky, the bottom half the flight deck.
        val halfOpen = tilt.hasHinge && tilt.hingeAngle > (if (tabletop) 45f else 60f) && tilt.hingeAngle < (if (tabletop) 162f else 150f)
        host.setTabletop(halfOpen)
        tabletop = halfOpen && vh > vw * 1.15f
        playH = if (tabletop) vh * .5f else vh
        originY = 0f
        val worldW = max(560f, 360f * vw / playH)
        game.resize(worldW, playH * worldW / vw)
        u = min(vw, playH) / 360f
        uw = vw / u; uh = playH / u
        sl = insetL / u + 12f; st = insetT / u + 9f
        sr = uw - insetR / u - 12f
        sb = uh - (if (tabletop) 0f else insetB / u) - 9f
        // The cover display keeps the M1 tilt mapping; the main display has its own profile.
        val nowCover = (display?.displayId ?: 0) != 0 || (tilt.hasHinge && tilt.hingeAngle < 45f)
        if (nowCover != cover) {
            cover = nowCover
            applyRange()
            pause()
            tilt.calibrate()
        }
        val turned = display?.rotation ?: 0
        if (turned != turn) {
            // A 180° flip raises no configuration change, but it reverses the tilt frame.
            if (turn >= 0) pause()
            turn = turned
            tilt.rotation = turned
            tilt.calibrate()
        }
    }

    private fun update(dt: Float) {
        val flying = game.phase == PH_FLIGHT && !game.paused
        val motion = useTilt && tilt.available && !tabletop
        var mx = keyX + padX; var my = keyY + padY
        if (stickId >= 0) { mx += stickX; my += stickY }
        else if (motion && flying) { mx += tilt.x; my += if (invert) -tilt.y else tilt.y }
        input.move = mx.coerceIn(-1f, 1f); input.lift = my.coerceIn(-1f, 1f)
        // A tap shorter than a frame still launches: it is held until the simulation has seen it.
        if (rocketTap && game.steps != tapStep) rocketTap = false
        input.rocket = rocketTap || keyRocket
        game.advance(input, dt)

        if (game.phase != lastPhase) {
            // Every change of scene arrives through a short fade; a new sector takes a longer one.
            val place = game.sector * 2 + game.variant
            entering = game.phase == PH_FLIGHT && place != lastPlace
            if (game.phase == PH_FLIGHT) lastPlace = place
            fade = 1f; fadeRate = if (entering) 1.1f else 2.8f
            lastPhase = game.phase
        }
        if (fade > 0f) fade -= dt * fadeRate
        confirmNew.tick(dt); confirmMenu.tick(dt)
        for (i in 0 until 5) {
            if (bought[i] > 0f) bought[i] -= dt * 2.2f
            if (denied[i] > 0f) denied[i] -= dt * 1.5f
        }
        if (game.phase == PH_FLIGHT) checkpointed = false
        if (game.phase == PH_HANGAR && !checkpointed) { checkpointed = true; store() }
        val record = best[game.difficulty]
        if (flying && !recordCalled && record > 0 && game.score > record) {
            recordCalled = true
            toast = "NEW RECORD"; toastTime = 2.2f
            on(EV_POWER, 0f)
        }

        if (game.phase == PH_OVER && !recorded) {
            recorded = true
            val d = game.difficulty
            newBest = game.score > best[d]
            if (newBest) best[d] = game.score
            if (game.wave > bestWave[d]) bestWave[d] = game.wave
            prefs.edit().putInt("best$d", best[d]).putInt("wave$d", bestWave[d]).apply()
            discard()
            release()
        }
        synth.sector = game.sector
        synth.mode = when {
            game.phase == PH_TITLE -> MUSIC_TITLE
            game.phase == PH_HANGAR -> MUSIC_HANGAR
            game.phase == PH_OVER -> if (game.overTime > 1.2f) MUSIC_HANGAR else MUSIC_OFF
            game.paused -> MUSIC_OFF
            game.bossAlive -> MUSIC_BOSS
            else -> MUSIC_FLIGHT
        }
        synth.rotor = if (flying) 1f else if (game.phase == PH_TITLE) .25f else 0f
        synth.load = min(1f, hypot(game.vx, game.vy) / 240f)
    }

    private fun drawWorld(c: Canvas) {
        val g = game
        val scale = width / g.w
        c.save()
        c.clipRect(0f, 0f, width.toFloat(), playH)
        c.scale(scale, scale)
        val sector = if (g.phase == PH_TITLE) 0 else g.sector
        val variant = if (g.phase == PH_TITLE) 0 else g.variant
        art.rim = backdrop.glow(sector, variant)
        art.lamp = sector == 2 || variant == 1 && sector == 0
        backdrop.draw(c, g.w, g.h, time, g.distance, sector, variant, g.flash, g.phase == PH_TITLE)
        if (g.shake > 0f && g.phase != PH_TITLE)
            c.translate(sin(time * 97f) * g.shakeMag * min(1f, g.shake * 5f), sin(time * 131f + 2f) * g.shakeMag * .7f * min(1f, g.shake * 5f))
        art.ground(c, g.w, g.h, g.distance, sector)
        if (g.phase != PH_TITLE) {
            for (e in g.enemies) if (e.active && e.kind != TURRET) art.shadow(c, e.x, e.y, g.h, e.radius, sector != 1)
            if (g.phase == PH_FLIGHT) art.shadow(c, g.x, g.y, g.h, 34f, sector != 1)
            for (p in g.particles) if (p.life > 0f && p.type == P_SMOKE) art.particle(c, p)
            for (p in g.pickups) if (p.active) art.pickup(c, p, time)
            for (e in g.enemies) if (e.active) art.enemy(c, e, g, time)
            for (s in g.shots) if (s.active) art.shot(c, s, time)
            if (g.phase != PH_HANGAR) { art.player(c, g, time); art.reticle(c, g, time) }
            for (p in g.particles) if (p.life > 0f && p.type != P_SMOKE) art.particle(c, p)
            text.typeface = label; text.textAlign = Paint.Align.CENTER; text.letterSpacing = .04f
            for (p in g.popups) if (p.life > 0f) {
                text.textSize = if (p.gold) 9f else 11f
                text.color = tint(if (p.gold) GOLD else PAPER, min(1f, p.life * 2.5f))
                c.drawText(popupText(p.value), p.x, p.y, text)
            }
        }
        c.restore()
        if (g.phase == PH_FLIGHT || g.phase == PH_OVER) {
            val danger = if (g.hull < 35 && g.phase == PH_FLIGHT) .25f + .2f * sin(time * 6f) else 0f
            val alpha = max(danger, if (g.hit > 0f && g.shield <= 0f) g.hit * 2.2f else 0f)
            if (alpha > 0f) {
                vignette.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
                c.save(); c.scale(width.toFloat(), playH); c.drawRect(0f, 0f, 1f, 1f, vignette); c.restore()
            }
        }
    }

    private val popupCache = HashMap<Int, String>()
    private fun popupText(value: Int) = popupCache.getOrPut(value) { "+$value" }

    // ------------------------------------------------------------- UI helpers

    private fun write(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, face: Typeface, spacing: Float, align: Paint.Align) {
        text.shader = null
        text.typeface = face; text.textSize = size; text.color = color; text.letterSpacing = spacing; text.textAlign = align
        c.drawText(s, x, y, text)
    }

    private fun left(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, face: Typeface = label, spacing: Float = .06f) =
        write(c, s, x, y, size, color, face, spacing, Paint.Align.LEFT)

    private fun right(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, face: Typeface = label, spacing: Float = .06f) =
        write(c, s, x, y, size, color, face, spacing, Paint.Align.RIGHT)

    private fun centered(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, face: Typeface = label, spacing: Float = .06f) =
        write(c, s, x, y, size, color, face, spacing, Paint.Align.CENTER)

    private fun paragraph(c: Canvas, s: String, x: Float, y: Float, width: Float, size: Float, color: Int, center: Boolean = false): Float {
        text.shader = null
        text.typeface = body; text.textSize = size; text.color = color; text.letterSpacing = .01f
        text.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        var line = ""; var yy = y
        for (word in s.split(' ')) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (text.measureText(next) > width && line.isNotEmpty()) {
                c.drawText(line, x, yy, text); yy += size * 1.38f; line = word
            } else line = next
        }
        if (line.isNotEmpty()) { c.drawText(line, x, yy, text); yy += size * 1.38f }
        return yy
    }

    private fun chamfer(l: Float, t: Float, r: Float, b: Float, k: Float) {
        shape.rewind()
        shape.moveTo(l + k, t); shape.lineTo(r, t); shape.lineTo(r, b - k); shape.lineTo(r - k, b)
        shape.lineTo(l, b); shape.lineTo(l, t + k); shape.close()
    }

    private fun register(id: Int, l: Float, t: Float, r: Float, b: Float) {
        if (count >= ids.size) return
        ids[count] = id
        rects[count * 4] = l * u; rects[count * 4 + 1] = t * u + originY
        rects[count * 4 + 2] = r * u; rects[count * 4 + 3] = b * u + originY
        count++
    }

    /** style 0: primary, 1: quiet, 2: selected, 3: danger. */
    private fun button(c: Canvas, id: Int, l: Float, t: Float, r: Float, b: Float, caption: String, style: Int = 1, size: Float = 13f, enabled: Boolean = true) {
        if (enabled) register(id, l, t, r, b)
        val down = pressed == id
        chamfer(l, t, r, b, min(9f, (b - t) * .3f))
        fill.shader = null
        fill.color = when {
            !enabled -> 0x99101c2a.toInt()
            style == 0 -> if (down) 0xffc9fff4.toInt() else AQUA
            style == 2 -> if (down) 0xff2f8f95.toInt() else 0xff1f6f78.toInt()
            else -> if (down) 0xee1d4152.toInt() else 0xd90c1d2c.toInt()
        }
        c.drawPath(shape, fill)
        stroke.strokeWidth = 1f
        stroke.color = when {
            !enabled -> 0x4086e3cc
            style == 3 -> CORAL
            style == 0 -> 0xffeafff8.toInt()
            style == 2 -> CYAN
            else -> 0x8086e3cc.toInt()
        }
        c.drawPath(shape, stroke)
        val color = if (!enabled) 0x809fb6bd.toInt() else if (style == 0) NIGHT else if (style == 3) CORAL else PAPER
        centered(c, caption, (l + r) / 2f, (t + b) / 2f + size * .36f, size, color, label, .1f)
    }

    private fun panel(c: Canvas, l: Float, t: Float, r: Float, b: Float) {
        fill.shader = null
        fill.color = 0x99040a14.toInt(); c.drawRect(0f, 0f, uw, uh, fill)
        chamfer(l, t, r, b, 14f)
        fill.color = 0xf20a1826.toInt(); c.drawPath(shape, fill)
        stroke.color = 0x9086e3cc.toInt(); stroke.strokeWidth = 1.2f; c.drawPath(shape, stroke)
        fill.color = AQUA; c.drawRect(l + 14f, t, l + 60f, t + 2.4f, fill)
    }

    private fun bar(c: Canvas, l: Float, t: Float, w: Float, h: Float, fraction: Float, color: Int) {
        shape.rewind(); shape.moveTo(l + 3f, t); shape.lineTo(l + w + 3f, t); shape.lineTo(l + w, t + h); shape.lineTo(l, t + h); shape.close()
        fill.shader = null; fill.color = 0xb30a1826.toInt(); c.drawPath(shape, fill)
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            shape.rewind(); shape.moveTo(l + 3f, t); shape.lineTo(l + w * f + 3f, t); shape.lineTo(l + w * f, t + h); shape.lineTo(l, t + h); shape.close()
            fill.color = color; c.drawPath(shape, fill)
            fill.color = 0x55ffffff; c.drawRect(l + 3f, t, l + w * f + 2f, t + 1.2f, fill)
        }
    }

    // -------------------------------------------------------------------- HUD

    private fun hud(c: Canvas) {
        val g = game
        val cx = (sl + sr) / 2f
        val bw = min(96f, (sr - sl) * .2f)
        fill.shader = LinearGradient(0f, 0f, 0f, st + 46f, 0x99040a14.toInt(), 0x00040a14, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, uw, st + 46f, fill); fill.shader = null

        val critical = g.hull < 35 && (time * 5f).toInt() % 2 == 0
        left(c, "HULL", sl, st + 8f, 8f, if (critical) CORAL else MUTED)
        bar(c, sl + 27f, st + 1.5f, bw, 7f, g.hull / 100f, if (g.hull < 35) 0xffff5c4a.toInt() else CORAL)
        left(c, "SHLD", sl, st + 20f, 8f, MUTED)
        bar(c, sl + 27f, st + 13.5f, bw * g.shieldMax / (g.shieldMax + 40f) + bw * .28f, 7f, g.shield / g.shieldMax,
            if (g.hurt > 0f && g.shield < g.shieldMax) 0xff5fb2b6.toInt() else CYAN)
        // An empty rack is called out: rockets are a stock now, not a cooldown.
        left(c, "RKT", sl, st + 32f, 8f, if (g.rockets == 0 && (time * 3f).toInt() % 2 == 0) 0xfff58baf.toInt() else MUTED)
        for (i in 0 until g.rocketMax) {
            val x = sl + 27f + i * 12f
            val f = if (i < g.rockets) 1f else if (i == g.rockets) g.reloadFraction else 0f
            bar(c, x, st + 26f, 8.5f, 6f, f, if (i < g.rockets) 0xfff58baf.toInt() else 0x80f58baf.toInt())
        }

        // Pause.
        register(B_PAUSE, sr - 34f, st - 6f, sr + 6f, st + 34f)
        chamfer(sr - 26f, st, sr, st + 26f, 6f)
        fill.color = if (pressed == B_PAUSE) 0xee1d4152.toInt() else 0xb30a1826.toInt(); c.drawPath(shape, fill)
        stroke.color = 0x8086e3cc.toInt(); stroke.strokeWidth = 1f; c.drawPath(shape, stroke)
        fill.color = PAPER; c.drawRect(sr - 17.5f, st + 8f, sr - 14.5f, st + 18f, fill); c.drawRect(sr - 11.5f, st + 8f, sr - 8.5f, st + 18f, fill)

        if (g.score != scoreShown) { scoreShown = g.score; scoreText = String.format("%07d", g.score) }
        if (g.credits != creditsShown) { creditsShown = g.credits; creditsText = g.credits.toString() }
        right(c, scoreText, sr - 34f, st + 14f, 17f, PAPER, label, .08f)
        right(c, creditsText, sr - 34f, st + 28f, 11f, GOLD)
        val cw = text.measureText(creditsText)
        shape.rewind(); val dx = sr - 34f - cw - 8f; val dy = st + 24f
        shape.moveTo(dx, dy - 4.5f); shape.lineTo(dx + 3.6f, dy); shape.lineTo(dx, dy + 4.5f); shape.lineTo(dx - 3.6f, dy); shape.close()
        fill.color = GOLD; c.drawPath(shape, fill)
        if (g.combo > 1) {
            if (g.combo != comboShown) { comboShown = g.combo; comboText = "COMBO x${g.combo}" }
            right(c, comboText, sr - 34f, st + 42f, 11f + min(3f, (g.comboTime - 2.5f).coerceAtLeast(0f) * 10f), CORAL)
            fill.color = CORAL; c.drawRect(sr - 34f - 50f * g.comboTime / 2.8f, st + 45f, sr - 34f, st + 46.4f, fill)
        }

        // Wave progress stays independent from the score cluster.
        val key = g.wave * 4 + g.sector
        if (key != waveShown) { waveShown = key; waveText = if (sr - sl < 372f) "WAVE ${g.wave}" else "WAVE ${g.wave}  ·  ${Game.SECTORS[g.sector]}" }
        val half = min(62f, (sr - sl) * .15f)
        centered(c, waveText, cx, st + 8f, 8f, MUTED, label, .14f)
        fill.color = 0xb30a1826.toInt(); c.drawRect(cx - half, st + 12f, cx + half, st + 15f, fill)
        fill.color = CYAN; c.drawRect(cx - half, st + 12f, cx - half + 2f * half * g.waveFraction, st + 15f, fill)
        if (g.bossAlive) {
            val wide = min(110f, (sr - sl) * .24f)
            centered(c, "HEAVY GUNSHIP", cx, st + 27f, 8f, CORAL, label, .2f)
            bar(c, cx - wide, st + 30f, wide * 2f, 6f, g.bossHp, 0xffff957c.toInt())
        }

        if (g.phase == PH_FLIGHT && !g.paused) {
            if (g.banner > 0f) {
                val a = min(1f, min(g.banner * 2f, (2.4f - g.banner) * 4f)).coerceAtLeast(0f)
                val y = st + (sb - st) * .34f
                if (entering) centered(c, "ENTERING", cx, y - 34f, 9.5f, tint(MUTED, a), label, .5f)
                centered(c, "WAVE ${g.wave}", cx, y, 34f, tint(PAPER, a), logo, .04f)
                centered(c, place(g.sector, g.variant), cx, y + 17f, 12f, tint(CYAN, a), label, .34f)
                if (g.kind != W_PATROL && g.kind != W_GUNSHIP)
                    centered(c, Game.WAVES[g.kind], cx, y + 33f, 10.5f, tint(GOLD, a), label, .3f)
                if (g.wave == 1) centered(c, if (useTilt && tilt.available && !tabletop) "TILT TO FLY  ·  TAP FOR ROCKETS" else "LEFT THUMB FLIES  ·  RIGHT THUMB FIRES ROCKETS",
                    cx, y + 36f, 9.5f, tint(PAPER, a * .9f), label, .16f)
            }
            if (g.actBanner > 0f && g.banner <= 0f) {
                // A second front opening mid-wave is announced like everything else.
                val a = min(1f, min(g.actBanner * 2f, (2.2f - g.actBanner) * 4f)).coerceAtLeast(0f)
                val y = st + (sb - st) * .30f
                centered(c, if (g.act == 1) "SECOND FRONT" else "NEXT FRONT", cx, y - 14f, 9f, tint(MUTED, a), label, .5f)
                centered(c, Game.WAVES[g.theme], cx, y + 4f, 17f, tint(GOLD, a), label, .26f)
            }
            if (g.bossBanner > 0f) {
                val a = min(1f, g.bossBanner * 2f) * (.65f + .35f * sin(time * 18f))
                val y = st + (sb - st) * .30f
                fill.color = tint(0xff4a3c, a * .22f); c.drawRect(0f, y - 17f, uw, y + 9f, fill)
                fill.color = tint(0xff8b7b, a); c.drawRect(0f, y - 17f, uw, y - 15.6f, fill); c.drawRect(0f, y + 7.6f, uw, y + 9f, fill)
                centered(c, "HEAVY GUNSHIP INBOUND", cx, y + 1f, 15f, tint(0xfff0e0, a), label, .26f)
            }
            if (useTilt && tilt.available && !tabletop && stickId < 0) {
                // Tilt meter: shows where neutral is and how much authority is left.
                val ty = sb - 15f
                register(B_CENTRE, cx - 24f, ty - 22f, cx + 24f, sb + 9f)
                stroke.color = 0x6686e3cc; stroke.strokeWidth = 1f
                c.drawCircle(cx, ty, 11f, stroke)
                c.drawLine(cx - 3f, ty, cx + 3f, ty, stroke); c.drawLine(cx, ty - 3f, cx, ty + 3f, stroke)
                fill.color = if (pressed == B_CENTRE || tilt.settling) PAPER else CYAN; c.drawCircle(cx + tilt.x * 9f, ty + (if (invert) -tilt.y else tilt.y) * 9f, 3f, fill)
            }
            if (stickId >= 0 && !tabletop) {
                val ox = stickOX / u; val oy = (stickOY - originY) / u
                stroke.color = 0x5586e3cc; stroke.strokeWidth = 1.4f; c.drawCircle(ox, oy, 46f, stroke)
                fill.color = 0x7086e3cc; c.drawCircle(ox + stickX * 46f, oy + stickY * 46f, 17f, fill)
            }
        }
    }

    // ------------------------------------------------------------------ title

    private fun title(c: Canvas) {
        val wide = sr - sl >= 500f
        val cx = (sl + sr) / 2f
        if (wide) {
            val x0 = sl + 22f
            val base = max(st, (st + sb) / 2f - 158f)
            val hx = (x0 + 258f + sr) / 2f + 14f
            val hs = min(3.3f, (sr - x0 - 258f) / 118f)
            hero(c, hx, base + 150f, hs)
            wordmark(c, "ROTOR", x0, base + 62f, 60f, true)
            wordmark(c, "TERROR", x0 + 20f, base + 114f, 60f, false)
            left(c, "OWN THE HORIZON.", x0 + 2f, base + 135f, 12f, PAPER, label, .34f)
            options(c, x0, base + 152f, 258f)
        } else {
            val base = max(st, (st + sb) / 2f - 166f)
            val wide2 = min(300f, sr - sl)
            text.typeface = logo; text.textSize = 40f; text.letterSpacing = 0f
            val a = text.measureText("ROTOR "); val b = text.measureText("TERROR")
            wordmark(c, "ROTOR", cx - (a + b) / 2f, base + 42f, 40f, true)
            wordmark(c, "TERROR", cx - (a + b) / 2f + a, base + 42f, 40f, false)
            centered(c, "OWN THE HORIZON.", cx, base + 59f, 10.5f, PAPER, label, .34f)
            hero(c, cx + 8f, base + 122f, 1.8f)
            options(c, cx - wide2 / 2f, base + 174f, wide2)
        }
    }

    private fun wordmark(c: Canvas, word: String, x: Float, y: Float, size: Float, cool: Boolean) {
        text.typeface = logo; text.textSize = size; text.letterSpacing = 0f; text.textAlign = Paint.Align.LEFT
        text.shader = null; text.color = 0xcc050b16.toInt()
        c.drawText(word, x + size * .05f, y + size * .06f, text)
        if (cool) {
            text.shader = LinearGradient(0f, y - size * .75f, 0f, y, 0xffeafff8.toInt(), AQUA, Shader.TileMode.CLAMP)
        } else text.shader = LinearGradient(0f, y - size * .75f, 0f, y, 0xffffd0a8.toInt(), 0xffff6f6a.toInt(), Shader.TileMode.CLAMP)
        c.drawText(word, x, y, text)
        text.shader = null
    }

    private fun hero(c: Canvas, x: Float, y: Float, scale: Float) {
        val bob = sin(time * 1.7f) * 4f
        stroke.strokeWidth = 1f
        stroke.color = 0x5586e3cc; c.drawArc(x - 78f * scale * .6f, y - 60f * scale * .6f, x + 78f * scale * .6f, y + 60f * scale * .6f, time * 20f, 250f, false, stroke)
        stroke.color = 0x33eaf6f0; c.drawArc(x - 92f * scale * .6f, y - 72f * scale * .6f, x + 92f * scale * .6f, y + 72f * scale * .6f, -time * 14f, 200f, false, stroke)
        for (i in 0 until 6) {
            val sx = x - 90f * scale * .5f - ((time * 90f + i * 57f) % 160f)
            val sy = y + (i - 2.5f) * 9f * scale * .5f + bob
            fill.color = tint(0xeaf6f0, .16f); c.drawRect(sx, sy, sx + 26f + i * 5f, sy + .9f, fill)
        }
        art.helicopter(c, x, y + bob, scale, -.09f + sin(time * 1.1f) * .03f, time, false, 0f)
    }

    private fun options(c: Canvas, x: Float, y: Float, w: Float) {
        val chip = (w - 12f) / 3f
        for (i in 0 until 3)
            button(c, B_DIFF + i, x + i * (chip + 6f), y, x + i * (chip + 6f) + chip, y + 28f, Game.LEVELS[i], if (difficulty == i) 2 else 1, 12f)
        var row = y + 100f
        if (saved != null) {
            // A checkpoint exists: continuing is the main action, a new game the deliberate one.
            button(c, B_CONTINUE, x, y + 35f, x + w, y + 73f, "CONTINUE  ·  WAVE ${savedWave + 1}  ·  ${Game.LEVELS[savedLevel]}", 0, 14f)
            button(c, B_FLY, x, y + 79f, x + w, y + 103f, if (confirmNew.armed) "TAP AGAIN TO DISCARD THE SAVED RUN" else "NEW GAME  ·  ${Game.LEVELS[difficulty]}",
                if (confirmNew.armed) 3 else 1, if (confirmNew.armed) 10f else 11.5f)
            row = y + 109f
        } else {
            left(c, Game.LEVEL_NOTES[difficulty], x + 2f, y + 42f, 10.5f, MUTED, body, .01f)
            button(c, B_FLY, x, y + 50f, x + w, y + 92f, "TAKE OFF", 0, 17f)
        }
        // Three equal doors out of the menu; EXIT GAME closes the game and returns to the launcher.
        for (i in 0 until 3)
            button(c, intArrayOf(B_HOWTO, B_SETTINGS, B_EXIT)[i], x + i * (chip + 6f), row, x + i * (chip + 6f) + chip, row + 26f,
                arrayOf("HOW TO FLY", "SETTINGS", "EXIT GAME")[i], 1, 10.5f)
        if (best[difficulty] > 0)
            left(c, "BEST ${String.format("%07d", best[difficulty])}  ·  WAVE ${bestWave[difficulty]}", x + 2f, row + 42f, 10f, GOLD, label, .14f)
        else left(c, if (useTilt && tilt.available) "MOTION CONTROL READY" else "TOUCH CONTROL", x + 2f, row + 42f, 10f, MUTED, label, .14f)
    }

    // ----------------------------------------------------------------- hangar

    private val upgradeNames = arrayOf("SHIELD", "CANNON", "ROCKETS", "REPAIR", "REARM")
    private val upgradeNotes = arrayOf(
        "More capacity, faster recharge, wider salvage pull.",
        "Heavier rounds, faster fire. Extra barrels at II and IV.",
        "A tube at I, III and V. A wider blast at II, IV and VI.")
    private val accents = intArrayOf(CYAN, GOLD, 0xfff58baf.toInt(), CORAL, 0xfff58baf.toInt())

    private fun hangar(c: Canvas) {
        val g = game
        fill.shader = null; fill.color = 0xb3040a14.toInt(); c.drawRect(0f, 0f, uw, uh, fill)
        val cx = (sl + sr) / 2f
        val wide = sr - sl >= 500f
        val w = min(if (wide) 620f else 340f, sr - sl)
        val x = cx - w / 2f
        val blockH = if (wide) 254f else 322f
        val y = max(st, (st + sb) / 2f - blockH / 2f)
        left(c, "REARM. REBUILD.", x, y + 22f, 24f, PAPER, logo, .02f)
        if (g.score != scoreShown) { scoreShown = g.score; scoreText = String.format("%07d", g.score) }
        left(c, "WAVE ${g.wave} CLEARED  ·  ${g.waveKills} DOWN  ·  SCORE $scoreText", x + 1f, y + 37f, 9.5f, CYAN, label, .1f)
        // Salvage is the only thing spent here; it is named, and it flashes when it falls short.
        var short = 0f
        for (i in 0 until 5) short = max(short, denied[i])
        val gold = if (short > 0f && (time * 12f).toInt() % 2 == 0) CORAL else GOLD
        right(c, g.credits.toString(), x + w, y + 22f, 22f, gold, label, .06f)
        val nx = x + w - text.measureText(g.credits.toString()) - 9f
        shape.rewind(); shape.moveTo(nx, y + 6.5f); shape.lineTo(nx + 5.4f, y + 14f); shape.lineTo(nx, y + 21.5f); shape.lineTo(nx - 5.4f, y + 14f); shape.close()
        fill.color = gold; c.drawPath(shape, fill)
        right(c, "SALVAGE", nx - 11f, y + 21f, 9f, MUTED, label, .2f)
        right(c, if (g.flawless) "FLAWLESS  +${g.waveBonus}" else "WAVE BONUS  +${g.waveBonus}", x + w, y + 37f, 9f,
            if (g.flawless) GOLD else MUTED, label, .1f)
        val top = y + 48f
        val columns = if (wide) 4 else 2
        val cw = (w - (columns - 1) * 8f) / columns
        val ch = if (wide) 124f else 88f
        for (i in 0 until 4) {
            val l = x + (i % columns) * (cw + 8f)
            val t = top + (i / columns) * (ch + 8f)
            if (i < 3) card(c, i, l, t, l + cw, t + ch, wide)
            else {
                // The fourth bay is the service bay: hull and rockets, bought as needed.
                val half = (ch - 6f) / 2f
                service(c, UP_REPAIR, l, t, l + cw, t + half)
                service(c, UP_REARM, l, t + half + 6f, l + cw, t + ch)
            }
        }
        val by = top + (if (wide) ch else ch * 2f + 8f) + 10f
        val next = g.wave + 1
        val where = place((next - 1) / 3 % 3, (next - 1) / 9 % 2)
        button(c, B_LAUNCH, x, by, x + w, by + 38f, "LAUNCH WAVE $next  ·  $where", 0, if (wide || where.length < 14) 15f else 11.5f)
        // The forecast: every wave is announced before it is flown, with its length and any second front.
        val kind = Game.waveKind(next)
        val second = Game.secondKind(next)
        val danger = kind == W_GUNSHIP
        val blink = !danger || (time * 2.4f).toInt() % 2 == 0
        val length = "${(Game.waveSeconds(next) + .5f).toInt()} S"
        left(c, (if (danger) "WARNING  ·  ${Game.WAVES[kind]}" else if (second != kind) "NEXT  ·  ${Game.WAVES[kind]}  ›  ${Game.WAVES[second]}"
            else "NEXT  ·  ${Game.WAVES[kind]}") + "  ·  $length", x + 1f, by + 53f, 9.5f,
            if (danger) tint(CORAL, if (blink) 1f else .55f) else GOLD, label, .2f)
        val intel = Game.intel(next, g.difficulty)
        if (intel != null) paragraph(c, "New this wave: ${intel.lowercase()}.", x + 1f, by + 66f, w - 2f, 9.5f, CORAL)
        else paragraph(c, Game.WAVE_NOTES[kind], x + 1f, by + 66f, w - 2f, 9.5f, MUTED)
    }

    private fun rate(level: Int) = String.format("%.1f", 1f / Game.CANNON_INTERVAL[level])

    /** What the next level changes, in numbers. */
    private fun stat(item: Int): String {
        val n = game.level[item]
        val top = n >= Game.MAX_LEVEL
        return when (item) {
            UP_SHIELD -> if (top) "Capacity ${Game.SHIELD_CAP[n]}" else "Capacity ${Game.SHIELD_CAP[n]} → ${Game.SHIELD_CAP[n + 1]}"
            UP_CANNON -> if (top) "Damage ${Game.CANNON_DAMAGE[n]}  ·  ${rate(n)}/s"
                else "Damage ${Game.CANNON_DAMAGE[n]} → ${Game.CANNON_DAMAGE[n + 1]}  ·  ${rate(n)} → ${rate(n + 1)}/s"
            else -> when {
                top -> "Tubes ${Game.TUBES[n]}  ·  warhead ${Game.WARHEAD[n]}"
                Game.TUBES[n + 1] > Game.TUBES[n] -> "Tubes ${Game.TUBES[n]} → ${Game.TUBES[n + 1]}  ·  warhead ${Game.WARHEAD[n]} → ${Game.WARHEAD[n + 1]}"
                else -> "Blast ${Game.BLAST[n].toInt()} → ${Game.BLAST[n + 1].toInt()}  ·  warhead ${Game.WARHEAD[n]} → ${Game.WARHEAD[n + 1]}"
            }
        }
    }

    /** Draws the frame every hangar bay shares and returns its horizontal shake when a purchase was refused. */
    private fun bay(c: Canvas, item: Int, l: Float, t: Float, r: Float, b: Float, affordable: Boolean, live: Boolean): Float {
        val flash = bought[item].coerceIn(0f, 1f)
        val no = denied[item].coerceIn(0f, 1f)
        val accent = accents[item]
        val dx = if (no > 0f && !reduced) sin(no * 28f) * 3f * no else 0f
        if (live) register(B_BUY + item, l, t, r, b)
        chamfer(l + dx, t, r + dx, b, min(10f, (b - t) * .2f))
        fill.shader = null
        fill.color = if (pressed == B_BUY + item) 0xf01d4152.toInt() else 0xe60c1d2c.toInt(); c.drawPath(shape, fill)
        // A purchase lights the whole bay in its own colour; a refusal flashes it red and shakes it.
        if (flash > 0f) { fill.color = tint(accent, flash * flash * .5f); c.drawPath(shape, fill) }
        if (no > 0f) { fill.color = tint(0xff5c4a, no * .28f); c.drawPath(shape, fill) }
        stroke.strokeWidth = 1f + max(flash, no) * 1.5f
        stroke.color = if (no > 0f) CORAL else if (flash > 0f) accent else if (affordable) CYAN else 0x5086e3cc; c.drawPath(shape, stroke)
        fill.color = accent; c.drawRect(l + dx + 10f, t, l + dx + 34f, t + 2.2f, fill)
        return dx
    }

    private fun pill(c: Canvas, l: Float, t: Float, r: Float, b: Float, caption: String, accent: Int, affordable: Boolean, short: Boolean) {
        chamfer(l, t, r, b, 5f)
        fill.color = if (affordable) tint(accent, .92f) else 0x33eaf6f0; c.drawPath(shape, fill)
        centered(c, caption, (l + r) / 2f, (t + b) / 2f + 3.8f, 10.5f, if (affordable) NIGHT else if (short) PAPER else MUTED, label, .12f)
    }

    private fun card(c: Canvas, item: Int, l: Float, t: Float, r: Float, b: Float, tall: Boolean) {
        val g = game
        val price = g.price(item)
        val affordable = price in 1..g.credits
        val flash = bought[item].coerceIn(0f, 1f)
        val accent = accents[item]
        val dx = bay(c, item, l, t, r, b, affordable, price > 0)
        left(c, upgradeNames[item], l + dx + 10f, t + 20f, 14f, PAPER, label, .12f)
        for (i in 0 until Game.MAX_LEVEL) {
            val grow = if (i == g.level[item] - 1) flash * 2.5f else 0f
            fill.color = if (i < g.level[item]) accent else 0x40eaf6f0
            val px = r + dx - 11f - (Game.MAX_LEVEL - 1 - i) * 7.5f
            c.drawRect(px - 5f - grow, t + 12f - grow, px + grow, t + 19f + grow, fill)
        }
        if (tall) paragraph(c, upgradeNotes[item], l + dx + 10f, t + 35f, r - l - 20f, 9.5f, MUTED)
        paragraph(c, stat(item), l + dx + 10f, if (tall) b - 48f else t + 34f, r - l - 20f, 9f, accent)
        // The price is always on the card; when salvage is short the card says by how much.
        val caption = when {
            price == 0 -> "FULLY UPGRADED"
            affordable -> "BUY  ·  $price"
            else -> "$price  ·  NEED ${price - g.credits}"
        }
        pill(c, l + dx + 10f, b - 26f, r + dx - 10f, b - 8f, caption, accent, affordable, price > 0)
    }

    /** Repair and rearm: half-height bays, priced by what is actually missing. */
    private fun service(c: Canvas, item: Int, l: Float, t: Float, r: Float, b: Float) {
        val g = game
        val price = g.price(item)
        val affordable = price in 1..g.credits
        val accent = accents[item]
        val dx = bay(c, item, l, t, r, b, affordable, price > 0)
        left(c, upgradeNames[item], l + dx + 10f, t + 15.5f, 12f, PAPER, label, .12f)
        val state = if (item == UP_REPAIR) "HULL ${g.hull}%" else "${g.rockets} / ${g.rocketMax}"
        right(c, state, r + dx - 10f, t + 15.5f, 10f, if (item == UP_REARM) accent else if (g.hull < 35) CORAL else if (g.hull < 100) PAPER else MUTED, label, .1f)
        val caption = when {
            price == 0 -> if (item == UP_REPAIR) "HULL AT 100%" else "RACK FULL"
            !affordable -> "$price  ·  NEED ${price - g.credits}"
            item == UP_REPAIR -> "+${g.repairPoints}%  ·  $price"
            else -> "+${g.rearmCount}  ·  $price"
        }
        pill(c, l + dx + 10f, b - 21f, r + dx - 10f, b - 5f, caption, accent, affordable, price > 0)
    }

    // --------------------------------------------------------------- overlays

    private fun pauseMenu(c: Canvas) {
        val cx = (sl + sr) / 2f; val cy = (st + sb) / 2f
        val motion = useTilt && tilt.available && !tabletop
        val rows = if (motion) 4 else 3
        val h = 62f + rows * 40f
        val l = cx - 130f; val t = max(st, cy - h / 2f)
        panel(c, l, t, cx + 130f, t + h)
        left(c, "FLIGHT PAUSED.", l + 18f, t + 34f, 22f, PAPER, logo, .02f)
        var y = t + 50f
        button(c, B_RESUME, l + 18f, y, cx + 112f, y + 34f, "RESUME", 0, 15f); y += 40f
        if (motion) { button(c, B_RECAL, l + 18f, y, cx + 112f, y + 34f, "SET TILT NEUTRAL", 1); y += 40f }
        button(c, B_SETTINGS, l + 18f, y, cx + 112f, y + 34f, "SETTINGS", 1); y += 40f
        // Leaving costs the wave in progress, so it asks twice and says what happens to the run.
        val caption = when {
            !confirmMenu.armed -> "MAIN MENU"
            saved != null -> "TAP AGAIN  ·  WAVE ${game.wave} WILL RESTART"
            else -> "TAP AGAIN  ·  THIS RUN WILL BE LOST"
        }
        button(c, B_MENU, l + 18f, y, cx + 112f, y + 34f, caption, if (confirmMenu.armed) 3 else 1, if (confirmMenu.armed) 9.5f else 13f)
    }

    private fun gameOver(c: Canvas) {
        val g = game
        val cx = (sl + sr) / 2f; val cy = (st + sb) / 2f
        val l = cx - 140f; val t = max(st, cy - 128f)
        panel(c, l, t, cx + 140f, t + 256f)
        left(c, "SIGNAL LOST.", l + 18f, t + 36f, 26f, CORAL, logo, .02f)
        left(c, if (newBest) "A NEW HORIZON. PERSONAL BEST." else "FLY FURTHER NEXT TIME.", l + 19f, t + 52f, 9.5f, if (newBest) GOLD else MUTED, label, .2f)
        left(c, String.format("%07d", g.score), l + 18f, t + 92f, 36f, PAPER, label, .06f)
        right(c, Game.LEVELS[g.difficulty], cx + 122f, t + 92f, 11f, CYAN, label, .2f)
        val labels = arrayOf("WAVE", "KILLS", "BEST COMBO", "RECORD")
        val values = arrayOf(g.wave.toString(), g.kills.toString(), "x${g.bestCombo}", String.format("%07d", best[g.difficulty]))
        for (i in 0 until 4) {
            val x = l + 18f + floatArrayOf(0f, 50f, 100f, 180f)[i]
            left(c, labels[i], x, t + 114f, 8f, MUTED, label, .16f)
            left(c, values[i], x, t + 130f, 13f, if (i == 3) GOLD else PAPER, label, .06f)
        }
        button(c, B_AGAIN, l + 18f, t + 148f, cx + 122f, t + 190f, "FLY AGAIN", 0, 16f)
        button(c, B_TITLE, l + 18f, t + 198f, cx + 122f, t + 232f, "TITLE", 1)
    }

    private fun howTo(c: Canvas) {
        val cx = (sl + sr) / 2f; val cy = (st + sb) / 2f
        val w = min(330f, sr - sl); val l = cx - w / 2f; val t = max(st, cy - 160f)
        panel(c, l, t, l + w, t + 320f)
        left(c, "HOW TO FLY", l + 18f, t + 34f, 22f, PAPER, logo, .02f)
        val lines = arrayOf(
            "TILT" to "Lower an edge of the phone and the Kestrel flies toward it. Your grip at take-off is neutral; tap the tilt meter to reset it.",
            "CANNON" to "Fires on its own and tracks the nearest target ahead of the nose.",
            "ROCKETS" to "One tap, one homing rocket. The rack refills slowly in flight; rearm in the hangar.",
            "SALVAGE" to "Fly through gold to collect it. It buys upgrades, repairs and rockets in the hangar, where the run is saved.",
            "DECK" to "Half-fold the phone on a table for a stick and trigger on the lower screen.")
        var y = t + 56f
        for ((head, note) in lines) {
            left(c, head, l + 18f, y, 9.5f, CYAN, label, .2f)
            y = paragraph(c, note, l + 76f, y, w - 94f, 9.4f, PAPER) + 4f
        }
        button(c, B_CLOSE, l + 18f, t + 278f, l + w - 18f, t + 308f, "GOT IT", 0, 14f)
    }

    private fun settings(c: Canvas) {
        val cx = (sl + sr) / 2f; val cy = (st + sb) / 2f
        val w = min(320f, sr - sl); val l = cx - w / 2f; val t = max(st, cy - 158f)
        panel(c, l, t, l + w, t + 316f)
        left(c, "SETTINGS", l + 18f, t + 34f, 22f, PAPER, logo, .02f)
        val names = arrayOf("CONTROLS", if (cover) "TILT  ·  COVER DISPLAY" else "TILT  ·  MAIN DISPLAY", "INVERT CLIMB", "SOUND", "HAPTICS", "REDUCED MOTION")
        val values = arrayOf(
            if (!tilt.available) "TOUCH ONLY" else if (useTilt) "TILT" else "TOUCH",
            "${(if (cover) range else rangeMain) + 1} / 5", onOff(invert), onOff(sound), onOff(haptic), onOff(reduced))
        val buttons = intArrayOf(B_CONTROL, B_RANGE, B_INVERT, B_SOUND, B_HAPTIC, B_MOTION)
        for (i in 0 until 6) {
            val y = t + 48f + i * 36f
            register(buttons[i], l + 14f, y, l + w - 14f, y + 31f)
            chamfer(l + 14f, y, l + w - 14f, y + 31f, 7f)
            fill.color = if (pressed == buttons[i]) 0xee1d4152.toInt() else 0xd90c1d2c.toInt(); c.drawPath(shape, fill)
            stroke.color = 0x5086e3cc; stroke.strokeWidth = 1f; c.drawPath(shape, stroke)
            left(c, names[i], l + 26f, y + 20f, 11.5f, PAPER, label, .12f)
            right(c, values[i], l + w - 26f, y + 20f, 11.5f, CYAN, label, .12f)
        }
        button(c, B_CLOSE, l + 14f, t + 270f, l + w - 14f, t + 302f, "DONE", 0, 14f)
    }

    private fun onOff(v: Boolean) = if (v) "ON" else "OFF"

    private val places = arrayOf("EMBER COAST", "VIOLET RIDGE", "ION CITY",
        "EMBER COAST  ·  MIDNIGHT", "VIOLET RIDGE  ·  DAWN", "ION CITY  ·  STORM")
    private fun place(sector: Int, variant: Int) = places[sector % 3 + 3 * (variant % 2)]

    // Tabletop flight deck: the lower half of a half-folded display.
    private fun deck(c: Canvas) {
        val top = playH; val h = height - playH; val w = width.toFloat()
        fill.shader = LinearGradient(0f, top, 0f, top + h, 0xff0d2031.toInt(), 0xff050b14.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, top, w, top + h, fill); fill.shader = null
        fill.color = CYAN; c.drawRect(0f, top, w, top + 2f * u, fill)
        stroke.color = 0x1486e3cc; stroke.strokeWidth = u
        var gx = 0f
        while (gx < w) { c.drawLine(gx, top, gx, top + h, stroke); gx += 30f * u }
        val sx = w * .31f; val sy = top + h * .5f; val r = min(w * .24f, h * .34f)
        stroke.color = 0x9086e3cc.toInt(); stroke.strokeWidth = 1.6f * u; c.drawCircle(sx, sy, r, stroke)
        stroke.color = 0x4086e3cc; c.drawCircle(sx, sy, r * .5f, stroke)
        val active = stickId >= 0
        fill.color = if (active) AQUA else 0xb343d7cd.toInt(); c.drawCircle(sx + stickX * r * .7f, sy + stickY * r * .7f, r * .36f, fill)
        val rx = w * .77f; val rr = min(w * .17f, h * .26f)
        fill.color = if (rocketId >= 0) 0xffff8b7b.toInt() else 0xd9a03c55.toInt(); c.drawCircle(rx, sy, rr, fill)
        stroke.color = 0xffffd0c0.toInt(); c.drawCircle(rx, sy, rr, stroke)
        c.save(); c.scale(u, u)
        centered(c, "ROCKET", rx / u, sy / u + 4f, 12f, NIGHT, label, .16f)
        centered(c, "FLIGHT DECK", w / u / 2f, top / u + 18f, 9f, MUTED, label, .34f)
        c.restore()
    }

    // ------------------------------------------------------------------ input

    private fun hit(x: Float, y: Float): Int {
        for (i in count - 1 downTo 0)
            if (x >= rects[i * 4] && x <= rects[i * 4 + 2] && y >= rects[i * 4 + 1] && y <= rects[i * 4 + 3]) return ids[i]
        return 0
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        val id = event.getPointerId(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = event.getX(index); val y = event.getY(index)
                val button = hit(x, y)
                if (button != 0) { pressed = button; pressedPointer = id }
                else if (game.phase == PH_FLIGHT && !game.paused && overlay == OV_NONE) {
                    val stickZone = when {
                        tabletop -> y > playH && x < width * .6f
                        useTilt && tilt.available -> false
                        else -> x < width * .5f
                    }
                    if (stickZone && stickId < 0) {
                        stickId = id
                        if (tabletop) { stickOX = width * .31f; stickOY = playH + (height - playH) * .5f; moveStick(x, y) }
                        else { stickOX = x; stickOY = y; stickX = 0f; stickY = 0f }
                    } else if (!stickZone) { rocketId = id; rocketTap = true; tapStep = game.steps }
                }
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount)
                if (event.getPointerId(i) == stickId) moveStick(event.getX(i), event.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (id == pressedPointer) {
                    val button = pressed
                    pressed = 0; pressedPointer = -1
                    if (hit(event.getX(index), event.getY(index)) == button) activate(button)
                }
                if (id == stickId) { stickId = -1; stickX = 0f; stickY = 0f }
                if (id == rocketId) rocketId = -1
            }
            MotionEvent.ACTION_CANCEL -> { pressed = 0; pressedPointer = -1; release() }
        }
        return true
    }

    private fun moveStick(x: Float, y: Float) {
        val reach = (if (tabletop) min(width * .24f, (height - playH) * .34f) * .7f else 46f * u)
        var dx = (x - stickOX) / reach; var dy = (y - stickOY) / reach
        val length = hypot(dx, dy)
        if (length > 1f) {
            dx /= length; dy /= length
            // A floating stick follows the thumb instead of losing it at the rim.
            if (!tabletop) { stickOX = x - dx * reach; stickOY = y - dy * reach }
        }
        stickX = dx; stickY = dy
    }

    private fun activate(id: Int) {
        if (id !in B_BUY..B_BUY + 4) on(EV_UI, 0f)
        when (id) {
            B_FLY -> if (confirmNew.tap(saved != null)) startRun()
            B_EXIT -> exit()
            B_AGAIN -> startRun()
            B_CONTINUE -> continueRun()
            B_CENTRE -> { tilt.calibrate(); toast = "TILT NEUTRAL SET"; toastTime = 1.4f }
            in B_DIFF..B_DIFF + 2 -> { difficulty = id - B_DIFF; save() }
            B_SETTINGS -> overlay = OV_SETTINGS
            B_HOWTO -> overlay = OV_HOWTO
            B_CLOSE -> overlay = OV_NONE
            B_PAUSE -> pause()
            B_RESUME -> unpause()
            B_RECAL -> { tilt.calibrate(); toast = "TILT NEUTRAL SET"; toastTime = 1.6f; unpause() }
            B_MENU -> if (confirmMenu.tap()) toTitle()
            B_TITLE -> toTitle()
            in B_BUY..B_BUY + 4 -> {
                val item = id - B_BUY
                if (game.buy(item)) { bought[item] = 1f; denied[item] = 0f; store() }
                else { denied[item] = 1f; toast = "NOT ENOUGH SALVAGE"; toastTime = 1.6f }
            }
            B_LAUNCH -> { game.nextWave(); tilt.calibrate(); release(); last = 0L }
            B_CONTROL -> { if (tilt.available) useTilt = !useTilt; tilt.calibrate(); save() }
            B_RANGE -> { if (cover) range = (range + 1) % 5 else rangeMain = (rangeMain + 1) % 5; applyRange(); save() }
            B_INVERT -> { invert = !invert; save() }
            B_SOUND -> { sound = !sound; synth.enabled = sound; save() }
            B_HAPTIC -> { haptic = !haptic; haptics.enabled = haptic; save(); haptics.play(EV_UI) }
            B_MOTION -> { reduced = !reduced; game.reducedMotion = reduced; save() }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount > 0) return key(keyCode, true, false)
        return key(keyCode, true, true) || super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent) = key(keyCode, false, false) || super.onKeyUp(keyCode, event)

    private fun key(code: Int, down: Boolean, fresh: Boolean): Boolean {
        val v = if (down) 1f else 0f
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> keyY = -v
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> keyY = v
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> keyX = -v
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> keyX = v
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_ENTER -> {
                keyRocket = down && game.phase == PH_FLIGHT && !game.paused
                if (fresh && keyRocket) { rocketTap = true; tapStep = game.steps }
                if (fresh && overlay == OV_NONE) when {
                    game.phase == PH_TITLE -> activate(if (saved != null) B_CONTINUE else B_FLY)
                    game.phase == PH_HANGAR -> activate(B_LAUNCH)
                    game.phase == PH_OVER && game.overTime > 1.3f -> activate(B_AGAIN)
                    game.paused -> activate(B_RESUME)
                }
            }
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_P -> if (fresh) back()
            else -> return false
        }
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK && event.action == MotionEvent.ACTION_MOVE) {
            val x = event.getAxisValue(MotionEvent.AXIS_X) + event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val y = event.getAxisValue(MotionEvent.AXIS_Y) + event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            padX = if (abs(x) > .15f) x else 0f; padY = if (abs(y) > .15f) y else 0f
            return true
        }
        return super.onGenericMotionEvent(event)
    }
}
