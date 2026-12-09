/* Balance laboratory: a scripted pilot flies the deterministic simulation so that
 * economy and difficulty can be measured and compared between versions.
 * It estimates trends; it is not a substitute for playing on a device.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A competent but imperfect pilot. It re-plans a few times a second from what is on
 * screen: it leaves lanes that shots, mines and darts are about to cross, drifts
 * toward salvage, and spends rockets on gunships and on crowded skies.
 */
class Bot(private val g: Game, private val reaction: Int = 8) {
    val input = Input()
    var fired = 0
    private var frame = 0
    private var lane = 0f
    private var hold = 0
    private var trigger = 0

    fun think() {
        if (trigger > 0 && --trigger == 0) input.rocket = false
        if (hold > 0) hold--
        if (frame++ % reaction == 0) plan()
        input.lift = ((lane - g.y) / 36f).coerceIn(-1f, 1f)
        input.move = ((130f - g.x) / 40f).coerceIn(-1f, 1f)
    }

    private fun plan() {
        val top = 56f; val bottom = g.h - GROUND - 46f
        var best = 1e9f
        for (i in 0..12) {
            val y = top + (bottom - top) * i / 12f
            var cost = abs(y - g.y) * .012f
            for (s in g.shots) {
                if (!s.active || !s.hostile) continue
                val t = if (s.vx < -10f) (s.x - g.x) / -s.vx else if (abs(s.x - g.x) < 30f) 0f else -1f
                if (t < 0f || t > 1.7f) continue
                val d = abs(s.y + s.vy * t - y)
                if (d < 36f) cost += (1.9f - t) * 9f * (1.2f - d / 36f)
            }
            for (e in g.enemies) {
                if (!e.active || e.kind == BOSS || e.kind == TURRET) continue
                val dx = e.x - g.x
                if (dx < -40f || dx > 300f) continue
                val dash = e.kind == DART && e.state >= 1
                val reach = e.radius + (if (dash) 34f else 44f)
                val d = abs(e.y - y)
                if (d < reach && (dash || dx < 170f))
                    cost += (if (e.kind == MINE) 16f else if (dash) 22f else 9f) * (1.3f - d / reach)
                else if (e.kind != MINE && d < 70f) cost -= .7f          // keep targets inside the cone
            }
            // Turrets can only be hit from a shallow angle: come down to them rather than fly over.
            for (e in g.enemies)
                if (e.active && e.kind == TURRET && e.x - g.x in 90f..460f && (e.y - y) / (e.x - g.x) < .55f) cost -= 1.6f
            for (p in g.pickups) {
                if (!p.active) continue
                val dx = p.x - g.x
                if (dx < -60f || dx > 420f) continue
                if (abs(p.y - y) < 60f) cost -= if (p.kind == 0) 1.1f else 2.5f
            }
            if (cost < best) { best = cost; lane = y }
        }
        // Rockets: always for a gunship, otherwise for a crowd or a heavy target.
        var crowd = 0; var heavy = false; var boss = false
        for (e in g.enemies) {
            if (!e.active || e.x > g.w || e.x < g.x) continue
            crowd++
            if (e.kind == BOSS) boss = true
            if ((e.kind == INTERCEPTOR || e.kind == TURRET) && e.hp > 30) heavy = true
        }
        if (g.rockets > 0 && hold == 0 && (boss || crowd >= 4 || heavy && crowd >= 2)) {
            input.rocket = true; trigger = 3; hold = 40; fired++
        }
    }
}

class WaveStat {
    var n = 0
    var seconds = 0f; var income = 0f; var banked = 0f; var unspent = 0f
    var owned = 0f; var fired = 0f; var full = 0f; var damage = 0f; var kills = 0f
    var stock = 0f; var service = 0f; var absorbed = 0f
}

class LabResult(val waves: Int) {
    val stat = Array(waves + 1) { WaveStat() }
    val reached = ArrayList<Int>()
    val maxedAt = ArrayList<Int>()
    val deaths = ArrayList<String>()
}

object Lab {
    const val FRAME = 1f / 60f

    private fun ownedLevels(g: Game) = g.level[0] + g.level[1] + g.level[2]

    /** Service first (patch the hull below 75%, fill the rack), then the cheapest upgrade, while salvage lasts. */
    private fun shop(g: Game, repair: Boolean): Int {
        val before = g.credits
        while (repair && g.hull < 75) { val p = g.price(UP_REPAIR); if (p !in 1..g.credits || !g.buy(UP_REPAIR)) break }
        val p = g.price(UP_REARM)
        if (p in 1..g.credits) g.buy(UP_REARM)
        val service = before - g.credits
        while (true) {
            var pick = -1
            for (i in 0..2) { val c = g.price(i); if (c in 1..g.credits && (pick < 0 || c < g.price(pick))) pick = i }
            if (pick < 0 || !g.buy(pick)) break
        }
        return service
    }

    /**
     * Flies [seeds] runs to [waves]. With [immortal] the hull is restored every frame, so the
     * whole economy is measured and damage is only counted; otherwise the run ends when the pilot dies.
     */
    fun run(difficulty: Int, waves: Int, seeds: IntArray, immortal: Boolean, maxLevels: Int, reaction: Int = 8): LabResult {
        val r = LabResult(waves)
        for (seed in seeds) {
            val g = Game().also { it.resize(864f, 360f); it.start(difficulty, seed) }
            val bot = Bot(g, reaction)
            var maxed = 0
            var banked = 0
            while (g.phase == PH_FLIGHT && g.wave <= waves) {
                val s = r.stat[g.wave]
                val before = g.credits; val firedBefore = bot.fired; val killsBefore = g.kills
                var frames = 0; var full = 0; var hurt = 0; var absorbed = 0f
                var guard = 0
                while (g.phase == PH_FLIGHT && guard++ < 60 * 400) {
                    bot.think()
                    val hull = g.hull; val shield = g.shield
                    g.advance(bot.input, FRAME)
                    if (g.hull < hull) hurt += hull - g.hull
                    if (g.shield < shield) absorbed += shield - g.shield
                    if (immortal && g.phase == PH_FLIGHT) g.hull = 100
                    frames++
                    if (g.rockets >= g.rocketMax) full++
                }
                if (g.phase != PH_HANGAR) break
                val income = g.credits - before
                banked += income
                s.n++; s.seconds += frames * FRAME; s.income += income; s.banked += banked
                s.fired += bot.fired - firedBefore; s.full += full.toFloat() / frames; s.damage += hurt
                s.kills += g.kills - killsBefore; s.stock += g.rockets; s.absorbed += absorbed + hurt
                s.service += shop(g, !immortal)
                s.owned += ownedLevels(g); s.unspent += g.credits
                if (maxed == 0 && ownedLevels(g) >= maxLevels) maxed = g.wave
                if (g.wave >= waves) break
                g.nextWave()
            }
            r.reached.add(if (g.phase == PH_OVER) g.wave else waves + 1)
            if (g.phase == PH_OVER) r.deaths.add("${g.wave} ${Game.WAVES[g.theme]}${if (g.bossAlive) " (gunship alive)" else ""} at ${g.waveTime.toInt()}s, levels ${g.level.joinToString("/")}")
            r.maxedAt.add(maxed)
        }
        return r
    }

    fun median(values: List<Int>) = values.sorted()[values.size / 2]

    fun table(title: String, results: List<LabResult>, maxLevels: Int, rows: IntArray): String {
        val sb = StringBuilder("### $title\n\n")
        sb.append("| Level | Wave | Seconds | Kills | Income | Banked total | Service | Upgrades | Unspent | Rockets fired | Tubes full | In stock | Hits absorbed | Hull damage |\n")
        sb.append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n")
        for ((d, r) in results.withIndex()) for (w in rows) {
            val s = r.stat[w]
            if (s.n == 0) continue
            val n = s.n.toFloat()
            sb.append(String.format(Locale.US, "| %s | %d | %.0f | %.0f | %.0f | %.0f | %.0f | %.1f / %d | %.0f | %.1f | %.0f%% | %.1f | %.0f | %.0f |\n",
                Game.LEVELS[d], w, s.seconds / n, s.kills / n, s.income / n, s.banked / n, s.service / n, s.owned / n, maxLevels,
                s.unspent / n, s.fired / n, 100f * s.full / n, s.stock / n, s.absorbed / n, s.damage / n))
        }
        return sb.append('\n').toString()
    }
}
