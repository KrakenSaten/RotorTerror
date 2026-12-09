/* RotorTerror simulation: fixed-step arcade flight, no UI, I/O or hardware.
 * Android edition of the original RotorTerror (see NOTICE); same rules, deeper systems.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

const val DRONE = 0
const val INTERCEPTOR = 1
const val MINE = 2
const val TURRET = 3
const val DART = 4
const val BOSS = 5

const val PH_TITLE = 0
const val PH_FLIGHT = 1
const val PH_HANGAR = 2
const val PH_OVER = 3

const val UP_SHIELD = 0
const val UP_CANNON = 1
const val UP_ROCKETS = 2
const val UP_REPAIR = 3
const val UP_REARM = 4

const val EV_GUN = 0
const val EV_LAUNCH = 1
const val EV_BOOM = 2
const val EV_BIGBOOM = 3
const val EV_SALVAGE = 4
const val EV_DEFLECT = 5
const val EV_HULL = 6
const val EV_POWER = 7
const val EV_WAVE_CLEAR = 8
const val EV_BOSS_WARN = 9
const val EV_BUY = 10
const val EV_DENY = 11
const val EV_DEATH = 12
const val EV_DART = 13
const val EV_UI = 14
const val EV_HIT = 15
const val EV_COUNT = 16

const val P_SPARK = 0
const val P_FIRE = 1
const val P_SMOKE = 2
const val P_RING = 3
const val P_GLINT = 4
const val P_DEBRIS = 5
const val P_FLASH = 6

const val W_PATROL = 0
const val W_SWARM = 1
const val W_MINEFIELD = 2
const val W_DARTS = 3
const val W_ARMOR = 4
const val W_GUNSHIP = 5

const val STEP = 1f / 120f
const val GROUND = 22f

fun interface GameEvents {
    fun on(event: Int, pan: Float)
}

class Input {
    var lift = 0f      // +1 descends, -1 climbs
    var move = 0f      // +1 advances
    var rocket = false
}

class Enemy {
    var active = false
    var kind = 0
    var x = 0f; var y = 0f; var originY = 0f; var vx = 0f; var vy = 0f
    var radius = 0f; var aim = PI.toFloat()
    var hp = 0; var maxHp = 0
    var age = 0f; var fire = 0f; var hit = 0f; var pattern = 0f; var timer = 0f
    var serial = 0; var state = 0
}

class Shot {
    var active = false; var hostile = false; var rocket = false
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
    var damage = 0; var age = 0f
}

class Pickup {
    var active = false
    var x = 0f; var y = 0f; var vy = 0f
    var kind = 0; var age = 0f
}

class Particle {
    var life = 0f; var maxLife = 1f
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
    var type = 0; var color = 0; var size = 1f; var spin = 0f
}

class Popup {
    var life = 0f
    var x = 0f; var y = 0f
    var value = 0; var gold = false
}

class Game {
    val enemies = Array(48) { Enemy() }
    val shots = Array(256) { Shot() }
    val pickups = Array(64) { Pickup() }
    val particles = Array(640) { Particle() }
    val popups = Array(12) { Popup() }
    val level = IntArray(3)

    var events: GameEvents? = null
    var phase = PH_TITLE
    var paused = false
    var reducedMotion = false
    var difficulty = 0
    var wave = 1
    var score = 0; var credits = 0; var kills = 0; var steps = 0
    var w = 640f; var h = 360f
    var hull = 100; var shieldMax = 100f; var shield = 100f
    var rockets = 3; var rocketMax = 3
    var x = 128f; var y = 180f; var vx = 0f; var vy = 0f; var angle = 0f; var lean = 0f
    var distance = 0f; var elapsed = 0f; var waveTime = 0f
    var combo = 1; var comboTime = 0f; var bestCombo = 1
    var hurt = 0f; var safe = 0f; var hit = 0f; var banner = 0f; var bossBanner = 0f
    var shake = 0f; var shakeMag = 0f; var slowmo = 0f; var flash = 0f; var muzzle = 0f
    var bossAlive = false; var bossHp = 0f
    var overTime = 0f
    var lockX = 0f; var lockY = 0f; var locked = false
    var waveKills = 0; var waveHurt = false
    var flawless = false; var waveBonus = 0
    /** Long waves are flown in acts: a breath and a salvage string, a build-up, a surge. */
    var act = 0; var actBanner = 0f
    var fired = 0

    private var rng = 0x524f544f
    private var serial = 0
    private var acc = 0f
    private var gun = 0f; private var rocketCool = 0f; private var reload = 0f
    private var spawn = 0f; private var pickupTimer = 0f
    private var bossSpawned = false
    private var triggerHeld = false
    private var nextParticle = 0; private var nextPopup = 0
    private var wreckSmoke = 0f

    val sector get() = (max(wave, 1) - 1) / 3 % 3
    val loop get() = (max(wave, 1) - 1) / 9
    /** Every second pass through the sectors flies them at a different time of day. */
    val variant get() = loop % 2
    val kind get() = waveKind(wave)
    /** The theme being flown right now; later waves open a second front mid-wave. */
    val theme get() = actKind(wave, act)
    val waveLength get() = waveSeconds(wave)
    val reloadFraction get() = if (rockets >= rocketMax) 1f else reload / reloadSeconds()
    val waveFraction get() = min(1f, waveTime / waveLength)

    private fun random(): Int {
        var n = rng
        n = n xor (n shl 13); n = n xor (n ushr 17); n = n xor (n shl 5)
        rng = n
        return n and 0x7fffffff
    }

    private fun rand(low: Float, high: Float) = low + (random() and 65535) * ((high - low) / 65535f)
    private fun emit(event: Int, atX: Float) = events?.on(event, (atX / w * 2f - 1f).coerceIn(-1f, 1f))

    fun reset(seed: Int) {
        for (e in enemies) e.active = false
        for (s in shots) s.active = false
        for (p in pickups) p.active = false
        for (p in particles) p.life = 0f
        for (p in popups) p.life = 0f
        level.fill(0)
        rng = if (seed != 0) seed else 0x524f544f
        phase = PH_TITLE; paused = false; wave = 1
        score = 0; credits = 0; kills = 0; steps = 0
        hull = 100; shieldMax = 100f; shield = 100f; rockets = TUBES[0]; rocketMax = TUBES[0]
        x = 128f; y = h * .5f; vx = 0f; vy = 0f; angle = 0f; lean = 0f
        distance = 0f; elapsed = 0f; waveTime = 0f
        combo = 1; comboTime = 0f; bestCombo = 1
        hurt = 0f; safe = 0f; hit = 0f; banner = 0f; bossBanner = 0f
        shake = 0f; slowmo = 0f; flash = 0f; muzzle = 0f; overTime = 0f
        bossAlive = false; bossSpawned = false; locked = false
        waveKills = 0; waveHurt = false; flawless = false; waveBonus = 0
        act = 0; actBanner = 0f; fired = 0; triggerHeld = false
        acc = 0f; gun = 0f; rocketCool = 0f; reload = 0f
    }

    fun start(level: Int, seed: Int) {
        reset(seed)
        phase = PH_FLIGHT
        difficulty = level.coerceIn(0, 2)
        spawn = 1.1f; pickupTimer = .9f; banner = 2.4f; safe = 1f
    }

    fun resize(width: Float, height: Float) {
        if (abs(width - w) < .5f && abs(height - h) < .5f) return
        val sy = (height - 100f) / (h - 100f)
        y = 50f + (y - 50f) * sy
        for (e in enemies) {
            e.y = if (e.kind == TURRET) height - GROUND - 20f else 50f + (e.y - 50f) * sy
            e.originY = 50f + (e.originY - 50f) * sy
            if (e.active && e.x > width + 140f) e.x = width + 60f
        }
        for (s in shots) s.y = 50f + (s.y - 50f) * sy
        for (p in pickups) p.y = 50f + (p.y - 50f) * sy
        for (p in particles) p.life = 0f
        x = x.coerceIn(60f, width * .55f)
        w = width; h = height
    }

    private fun particle(type: Int, px: Float, py: Float, pvx: Float, pvy: Float, color: Int, life: Float, size: Float) {
        val p = particles[nextParticle]
        nextParticle = (nextParticle + 1) % particles.size
        p.type = type; p.x = px; p.y = py; p.vx = pvx; p.vy = pvy
        p.color = color; p.life = life; p.maxLife = life; p.size = size; p.spin = rand(-6f, 6f)
    }

    private fun popup(px: Float, py: Float, value: Int, gold: Boolean) {
        val p = popups[nextPopup]
        nextPopup = (nextPopup + 1) % popups.size
        p.x = px; p.y = py; p.value = value; p.gold = gold; p.life = .9f
    }

    private fun explosion(ex: Float, ey: Float, large: Boolean) {
        val scale = if (reducedMotion) .35f else 1f
        val sparks = ((if (large) 46 else 18) * scale).toInt()
        for (i in 0 until sparks) {
            val a = rand(-PI.toFloat(), PI.toFloat())
            val speed = rand(40f, if (large) 330f else 210f)
            particle(P_SPARK, ex, ey, cos(a) * speed - 25f, sin(a) * speed, i % 3, rand(.25f, if (large) 1f else .6f), rand(1f, 2.6f))
        }
        val puffs = ((if (large) 16 else 6) * scale).toInt() + 2
        for (i in 0 until puffs) {
            val a = rand(-PI.toFloat(), PI.toFloat())
            val speed = rand(8f, if (large) 95f else 50f)
            particle(P_FIRE, ex + cos(a) * 6f, ey + sin(a) * 6f, cos(a) * speed - 30f, sin(a) * speed,
                0, rand(.3f, if (large) .95f else .55f), rand(5f, if (large) 17f else 10f))
        }
        val smoke = ((if (large) 10 else 3) * scale).toInt()
        for (i in 0 until smoke)
            particle(P_SMOKE, ex + rand(-10f, 10f), ey + rand(-10f, 10f), rand(-70f, -20f), rand(-35f, 5f),
                0, rand(.7f, 1.5f), rand(7f, if (large) 20f else 12f))
        val debris = ((if (large) 9 else 4) * scale).toInt()
        for (i in 0 until debris)
            particle(P_DEBRIS, ex, ey, rand(-150f, 110f), rand(-190f, 40f), i % 2, rand(.6f, 1.2f), rand(2f, 4.5f))
        particle(P_RING, ex, ey, 0f, 0f, 0, if (large) .55f else .32f, if (large) 120f else 52f)
        particle(P_FLASH, ex, ey, 0f, 0f, 0, if (large) .34f else .2f, if (large) 150f else 70f)
        particle(P_GLINT, ex, ey, 0f, 0f, 0, if (large) .3f else .18f, if (large) 22f else 11f)
        if (large && !reducedMotion) particle(P_RING, ex, ey, 0f, 0f, 1, .8f, 190f)
        if (!reducedMotion) {
            shake = max(shake, if (large) .42f else .14f)
            shakeMag = max(shakeMag, if (large) 7f else 2.6f)
        }
        flash = max(flash, if (large) 1f else .35f)
        emit(if (large) EV_BIGBOOM else EV_BOOM, ex)
    }

    fun damage(amount: Int) {
        if (phase != PH_FLIGHT || safe > 0f || amount <= 0) return
        val blocked = min(shield, amount.toFloat())
        shield -= blocked
        val through = ceil(amount - blocked).toInt()
        hull -= through
        if (through > 0) waveHurt = true
        hurt = RECHARGE[difficulty]; safe = .3f; hit = .3f
        combo = 1; comboTime = 0f
        if (!reducedMotion) { shake = max(shake, .18f); shakeMag = max(shakeMag, if (through > 0) 5f else 3f) }
        emit(if (through > 0) EV_HULL else EV_DEFLECT, x)
        for (i in 0 until 10) {
            val a = rand(-PI.toFloat(), PI.toFloat())
            particle(P_SPARK, x + cos(a) * 30f, y + sin(a) * 22f, cos(a) * 120f, sin(a) * 120f, if (through > 0) 1 else 3, .3f, 1.6f)
        }
        if (hull <= 0) {
            hull = 0
            explosion(x, y, true)
            for (i in 0 until 3) explosion(x + rand(-26f, 26f), y + rand(-16f, 16f), false)
            phase = PH_OVER
            overTime = 0f; slowmo = 1.1f
            emit(EV_DEATH, x)
        }
    }

    private fun addPickup(px: Float, py: Float, kind: Int) {
        for (p in pickups) if (!p.active) {
            p.active = true; p.x = px; p.y = py.coerceIn(50f, h - GROUND - 30f); p.kind = kind; p.age = 0f
            p.vy = rand(-40f, 10f)
            return
        }
    }

    private fun kill(e: Enemy) {
        e.active = false
        val boss = e.kind == BOSS
        explosion(e.x, e.y, boss || e.kind == INTERCEPTOR)
        if (boss) {
            for (i in 0 until 6) explosion(e.x + rand(-55f, 55f), e.y + rand(-22f, 22f), i % 2 == 0)
            slowmo = .9f
            for (s in shots) if (s.active && s.hostile) {
                s.active = false
                particle(P_GLINT, s.x, s.y, 0f, -20f, 3, .4f, 3f)
            }
        }
        kills++; waveKills++
        if (comboTime > 0f && combo < 8) combo++
        if (combo > bestCombo) bestCombo = combo
        comboTime = 2.8f
        val base = when (e.kind) { BOSS -> 1000; INTERCEPTOR -> 120; TURRET -> 100; DART -> 90; else -> 60 }
        val value = base * combo * (difficulty + 1)
        score += value
        popup(e.x, e.y - e.radius, value, false)
        if (boss) {
            // A gunship is the payday of its sector, and it grows with the gunships already downed.
            credits += bossBounty(wave, difficulty)
            for (i in 0 until 7) addPickup(e.x + rand(-45f, 45f), e.y + rand(-30f, 30f), 0)
            addPickup(e.x - 20f, e.y - 24f, 1)
            addPickup(e.x + 20f, e.y + 24f, 2)
        } else {
            // Wreckage is not always worth towing: heavier targets leave more behind.
            if (random() % 100 < DROP[e.kind] * YIELD[difficulty] / 100) addPickup(e.x, e.y, 0)
            if (random() % CACHE[difficulty] == 0) addPickup(e.x + 18f, e.y - 12f, 1 + random() % 2)
        }
    }

    private fun shoot(sx: Float, sy: Float, a: Float, hostile: Boolean, rocket: Boolean, damage: Int, speedScale: Float = 1f) {
        for (s in shots) if (!s.active) {
            val speed = (if (hostile) 150f + 28f * difficulty else if (rocket) 300f else 640f) * speedScale
            s.active = true; s.x = sx; s.y = sy; s.vx = cos(a) * speed; s.vy = sin(a) * speed
            s.damage = damage; s.age = 0f; s.hostile = hostile; s.rocket = rocket
            return
        }
    }

    private fun spawnEnemy(kind: Int, ex: Float, ey: Float): Enemy? {
        for (e in enemies) if (!e.active) {
            e.active = true; e.kind = kind; e.x = ex; e.y = ey; e.originY = ey
            e.serial = serial++; e.age = 0f; e.hit = 0f; e.state = 0; e.timer = 0f; e.vy = 0f
            e.aim = PI.toFloat(); e.pattern = 3.2f
            val tier = min(wave, TIER_CAP[difficulty])
            e.vx = -(64f + 13f * difficulty + tier * 3.4f)
            if (kind == TURRET) e.vx = -scrollSpeed()
            if (kind == MINE) e.vx *= .8f
            e.hp = when (kind) {
                BOSS -> 460 + 70 * wave
                INTERCEPTOR -> 42 + 2 * wave
                TURRET -> 65 + wave
                DART -> 16 + wave
                MINE -> 22
                else -> 18 + loop * 6
            }
            // Armour thickens a little every wave, faster on the harder levels; gunships keep their own curve.
            // Turrets start as the toughest target and can only be hit from low down, so they gain half as much.
            if (kind != BOSS) e.hp = (e.hp * (1f + (armour(wave, difficulty) - 1f) * if (kind == TURRET) .5f else 1f)).toInt()
            e.maxHp = e.hp
            e.radius = when (kind) { BOSS -> 56f; INTERCEPTOR -> 23f; TURRET -> 18f; DART -> 13f; else -> 14f }
            e.fire = if (kind == BOSS) .8f else 1.6f - difficulty * .25f + (random() % 1000) / 1000f
            return e
        }
        return null
    }

    private fun near(ax: Float, ay: Float, bx: Float, by: Float, r: Float): Boolean {
        val dx = ax - bx; val dy = ay - by
        return dx * dx + dy * dy < r * r
    }

    private fun scrollSpeed() = 82f + difficulty * 15f
    private fun reloadSeconds() = RELOAD[difficulty] * (1f - level[UP_ROCKETS] * .04f)
    private fun veteran(table: IntArray) = wave >= table[difficulty]

    private fun hurtEnemy(e: Enemy, amount: Int) {
        e.hp -= amount
        e.hit = .09f
        if (e.hp <= 0) kill(e)
    }

    private fun advanceShots() {
        for (s in shots) {
            if (!s.active) continue
            val ox = s.x; val oy = s.y
            if (s.rocket && !s.hostile) {
                var target: Enemy? = null
                var best = 1e9f
                for (e in enemies) {
                    if (!e.active || e.x <= s.x - 20f || e.x > w + 20f) continue
                    val d = (e.x - s.x) * (e.x - s.x) + (e.y - s.y) * (e.y - s.y)
                    if (d < best) { best = d; target = e }
                }
                if (target != null) {
                    val a = atan2(target.y - s.y, target.x - s.x)
                    val k = 1f - exp(-5.2f * STEP)
                    s.vx += (cos(a) * 400f - s.vx) * k
                    s.vy += (sin(a) * 400f - s.vy) * k
                }
                if (steps % (if (reducedMotion) 8 else 3) == 0) {
                    particle(P_SMOKE, s.x - 6f, s.y, rand(-50f, -20f), rand(-10f, 10f), 1, .5f, 3.5f)
                    particle(P_SPARK, s.x - 6f, s.y, rand(-130f, -70f), rand(-25f, 25f), 1, .16f, 1.5f)
                }
            }
            s.x += s.vx * STEP; s.y += s.vy * STEP; s.age += STEP
            if (s.x < -30f || s.x > w + 40f || s.y < -10f || s.age > 5f) { s.active = false; continue }
            if (s.y > h - GROUND) {
                s.active = false
                particle(P_SPARK, s.x, h - GROUND, rand(-60f, 0f), rand(-90f, -30f), if (s.hostile) 1 else 2, .2f, 1.4f)
                continue
            }
            if (s.hostile) {
                if (near(s.x, s.y, x, y, 15f)) { s.active = false; damage(s.damage) }
                continue
            }
            // Swept segment collision keeps fast cannon rounds from tunnelling.
            for (e in enemies) {
                if (!e.active) continue
                val dx = s.x - ox; val dy = s.y - oy; val den = dx * dx + dy * dy
                val t = if (den > 0f) (((e.x - ox) * dx + (e.y - oy) * dy) / den).coerceIn(0f, 1f) else 0f
                if (!near(ox + t * dx, oy + t * dy, e.x, e.y, e.radius + if (s.rocket) 4f else 1f)) continue
                s.active = false
                val hx = ox + t * dx; val hy = oy + t * dy
                for (i in 0 until 3) particle(P_SPARK, hx, hy, rand(-170f, -20f), rand(-110f, 110f), 2, .18f, 1.4f)
                particle(P_GLINT, hx, hy, 0f, 0f, 0, .1f, 5f)
                if (s.rocket) {
                    explosion(hx, hy, false)
                    for (other in enemies)
                        if (other !== e && other.active && near(e.x, e.y, other.x, other.y, BLAST[level[UP_ROCKETS]] + other.radius))
                            hurtEnemy(other, s.damage / 2)
                } else if (steps % 2 == 0) emit(EV_HIT, hx)
                hurtEnemy(e, s.damage)
                break
            }
        }
    }

    private fun aimAssist(input: Input) {
        // The nose tracks the best target inside the forward cone; without one it
        // follows the stick, so the cannon always goes where the player expects.
        var best = 1e9f
        var target = input.lift * .3f
        locked = false
        for (e in enemies) {
            if (!e.active || e.age < .25f) continue
            val dx = e.x - (x + 29f); val dy = e.y - (y + 6f)
            if (dx < 30f || e.x > w + 10f) continue
            val lead = dx / 640f
            val a = atan2(dy + e.vy * lead, dx + e.vx * lead)
            if (abs(a) > .62f) continue
            val cost = dx + abs(a) * 260f - (if (e.kind == BOSS) 60f else 0f)
            if (cost < best) { best = cost; target = a; lockX = e.x; lockY = e.y; locked = true }
        }
        angle += (target - angle) * (1f - exp(-11f * STEP))
    }

    private fun tick(input: Input) {
        steps++
        elapsed += STEP; waveTime += STEP
        distance += scrollSpeed() * STEP
        if (hurt > 0f) hurt -= STEP
        if (safe > 0f) safe -= STEP
        if (hit > 0f) hit -= STEP
        if (banner > 0f) banner -= STEP
        if (bossBanner > 0f) bossBanner -= STEP
        if (actBanner > 0f) actBanner -= STEP
        if (muzzle > 0f) muzzle -= STEP
        if (comboTime > 0f) { comboTime -= STEP; if (comboTime <= 0f) combo = 1 }
        if (hurt <= 0f) shield = min(shieldMax, shield + (5f + level[UP_SHIELD] * 1.5f) * STEP)

        val lift = input.lift.coerceIn(-1f, 1f)
        val move = input.move.coerceIn(-1f, 1f)
        vy += (lift * 250f - vy) * (1f - exp(-13f * STEP))
        vx += (move * 215f - vx) * (1f - exp(-11f * STEP))
        y += vy * STEP; x += vx * STEP
        val top = 44f; val bottom = h - GROUND - 34f; val right = w * .58f
        if (y < top) { y = top; if (vy < 0f) vy = 0f }
        if (y > bottom) { y = bottom; if (vy > 0f) vy = 0f }
        if (x < 60f) { x = 60f; if (vx < 0f) vx = 0f }
        if (x > right) { x = right; if (vx > 0f) vx = 0f }
        lean += ((vx / 215f) * .17f + (vy / 250f) * .10f - lean) * (1f - exp(-9f * STEP))
        aimAssist(input)

        gun -= STEP
        if (gun <= 0f) {
            gun = CANNON_INTERVAL[level[UP_CANNON]]
            val mx = x + cos(angle) * 34f - sin(angle) * 9f
            val my = y + sin(angle) * 34f + cos(angle) * 9f
            shoot(mx, my, angle + rand(-.012f, .012f), false, false, CANNON_DAMAGE[level[UP_CANNON]])
            if (level[UP_CANNON] >= 2) shoot(mx - 4f, my - 7f, angle - .05f, false, false, SIDE_DAMAGE)
            if (level[UP_CANNON] >= 4) shoot(mx - 4f, my + 5f, angle + .05f, false, false, SIDE_DAMAGE)
            muzzle = .045f
            emit(EV_GUN, x)
        }
        rocketCool -= STEP
        // One rocket per press: a held trigger must not empty the tubes.
        if (input.rocket && !triggerHeld && rocketCool <= 0f) {
            if (rockets > 0) {
                shoot(x + 12f, y + 13f, angle + .12f, false, true, WARHEAD[level[UP_ROCKETS]])
                rockets--; fired++; rocketCool = .42f
                emit(EV_LAUNCH, x)
            } else { rocketCool = .25f; emit(EV_DENY, x) }
        }
        triggerHeld = input.rocket
        if (rockets < rocketMax) {
            reload += STEP
            if (reload >= reloadSeconds()) { rockets++; reload = 0f }
        } else reload = 0f
        if (hull < 35 && steps % 9 == 0)
            particle(P_SMOKE, x - 14f, y - 10f, rand(-90f, -50f), rand(-30f, -5f), 0, .8f, rand(4f, 8f))
        if (hull < 20 && steps % 14 == 0)
            particle(P_SPARK, x - 10f, y - 6f, rand(-120f, -30f), rand(-80f, 40f), 1, .3f, 1.5f)

        spawnWave()
        bossAlive = false
        for (e in enemies) if (e.active) advanceEnemy(e)
        advanceShots()
        if (phase != PH_FLIGHT) return
        advancePickups()
        advanceEffects(STEP)

        if (waveTime >= waveLength && !bossAlive) {
            phase = PH_HANGAR
            // A wave flown without hull damage pays half as much again; it never costs anything.
            flawless = !waveHurt
            waveBonus = waveBonus(wave, difficulty, flawless)
            credits += waveBonus
            score += 500 * wave * (difficulty + 1)
            shield = min(shieldMax, shield + 25f)
            // Salvage left adrift is towed in for half its worth: flying for it pays.
            for (p in pickups) if (p.active) { p.active = false; if (p.kind == 0) credits += SALVAGE[difficulty] / 2 }
            for (s in shots) s.active = false
            emit(EV_WAVE_CLEAR, w * .5f)
        }
    }

    private fun spawnWave() {
        spawn -= STEP
        val length = waveLength
        val count = acts(wave)
        val span = length / count
        val now = min(count - 1, (waveTime / span).toInt())
        if (now != act) {
            // A new act: a short breath, a string of salvage, and perhaps a second front.
            if (actKind(wave, now) != actKind(wave, act)) actBanner = 2.2f
            act = now
            spawn = max(spawn, LULL[difficulty])
            pickupTimer = .3f
        }
        val bossWave = wave % 3 == 0
        val quiet = bossWave && bossSpawned
        if (spawn <= 0f && waveTime < length - 3f) {
            val r = random() % 100
            val theme = this.theme
            val mix = MIXES[theme]
            var kind = when {
                r < mix[0] -> DRONE
                r < mix[1] -> INTERCEPTOR
                r < mix[2] -> MINE
                r < mix[3] -> TURRET
                else -> DART
            }
            if (wave == 1 && (waveTime < 5f || kind == DART)) kind = DRONE
            if (wave == 2 && kind == DART && waveTime < 8f) kind = INTERCEPTOR
            if (quiet && (kind == TURRET || kind == INTERCEPTOR)) kind = DRONE
            // The ground never fields more guns than a pilot can read at once.
            if (kind == TURRET && enemies.count { it.active && it.kind == TURRET } >= TURRETS[difficulty]) kind = INTERCEPTOR
            val air = h - GROUND - 75f
            val ey = if (kind == TURRET) h - GROUND - 20f else rand(64f, air)
            spawnEnemy(kind, w + 36f, ey)
            if (kind == DRONE && waveTime > 4f && random() % (if (theme == W_SWARM) 2 else 3) == 0) {
                // Chevron flights reward a well placed rocket.
                spawnEnemy(DRONE, w + 86f, (ey - 36f).coerceIn(60f, air))
                spawnEnemy(DRONE, w + 86f, (ey + 36f).coerceIn(60f, air))
                if (wave > 4) spawnEnemy(DRONE, w + 136f, ey)
            }
            if (kind == MINE && wave > 2 && (theme == W_MINEFIELD || random() % 2 == 0))
                spawnEnemy(MINE, w + 96f, (ey + rand(-90f, 90f)).coerceIn(60f, air))
            // Each act builds from a loose opening to a surge; the last act of a wave surges hardest.
            val p = ((waveTime - act * span) / span).coerceIn(0f, 1f)
            val surge = 1.22f - (if (act == count - 1 && !bossWave) .5f else .42f) * p
            spawn = pace(wave, difficulty) * surge * if (quiet) 2.2f else 1f
        }
        if (bossWave && !bossSpawned && waveTime >= length * BOSS_ARRIVAL) {
            spawnEnemy(BOSS, w + 110f, h * .43f)
            bossSpawned = true
            bossBanner = 2.8f
            emit(EV_BOSS_WARN, w)
        }
        pickupTimer -= STEP
        if (pickupTimer <= 0f && waveTime < length - 1.5f) {
            val py = rand(80f, h - GROUND - 70f)
            for (i in 0 until STRING[difficulty]) addPickup(w + 25f + i * 24f, py + sin(i * .75f) * 24f, 0)
            pickupTimer = 1e9f
        }
    }

    private fun advanceEnemy(e: Enemy) {
        e.age += STEP
        if (e.hit > 0f) e.hit -= STEP
        val toPlayer = atan2(y - e.y, x - e.x)
        when (e.kind) {
            BOSS -> {
                bossAlive = true
                bossHp = e.hp.toFloat() / e.maxHp
                e.x += ((w - 118f) - e.x) * (1f - exp(-.9f * STEP))
                val ny = h * .43f + sin(e.age * 1.4f) * (h - GROUND - 150f) * .34f
                e.vy = (ny - e.y) / STEP
                e.y = ny
                e.pattern -= STEP
                if (e.pattern <= 0f && e.x < w - 60f) {
                    // Radial fan with a gap aimed near the player; flying through it is the answer.
                    val count = min(17, 9 + sector * 2 + loop * 2)
                    val gap = (random() % (count - 2)) + 1
                    for (i in 0 until count) {
                        if (i == gap) continue
                        val a = toPlayer + (i - (count - 1) * .5f) * (1.5f / count)
                        shoot(e.x - 30f, e.y, a, true, false, 14 + difficulty * 4, .72f)
                    }
                    e.pattern = if (bossHp < .5f) 2.7f else 3.8f
                    emit(EV_DART, e.x)
                }
                if (bossHp < .5f) {
                    e.timer -= STEP
                    if (e.timer <= 0f) {
                        spawnEnemy(MINE, e.x - 40f, e.y + 26f)?.let { it.age = .4f }
                        e.timer = 4.2f - difficulty * .5f
                    }
                    if (steps % 10 == 0)
                        particle(P_SMOKE, e.x + rand(-40f, 30f), e.y - 12f, rand(-40f, 10f), rand(-50f, -20f), 0, 1f, rand(6f, 11f))
                }
            }
            DART -> {
                when (e.state) {
                    0 -> {
                        e.x += e.vx * 2.2f * STEP
                        if (e.x < w - 48f) { e.state = 1; e.timer = .95f - difficulty * .12f; emit(EV_DART, e.x) }
                    }
                    1 -> {
                        e.timer -= STEP
                        if (e.timer > .3f) e.y += (y - e.y) * (1f - exp(-4.5f * STEP))
                        e.x += (w - 40f - e.x) * (1f - exp(-3f * STEP))
                        if (e.timer <= 0f) e.state = 2
                    }
                    else -> {
                        e.x -= (560f + difficulty * 60f) * STEP
                        if (steps % 2 == 0) particle(P_SPARK, e.x + 16f, e.y, rand(40f, 120f), rand(-18f, 18f), 1, .18f, 1.8f)
                    }
                }
            }
            else -> {
                e.x += e.vx * STEP
                if (e.kind == DRONE || e.kind == INTERCEPTOR) {
                    val ny = e.originY + sin(e.age * 2.5f + e.serial) * 18f
                    e.vy = (ny - e.y) / STEP
                    e.y = ny
                }
                if (e.kind == INTERCEPTOR && e.x < w - 40f) {
                    // Interceptors shadow the player's altitude instead of flying a rail.
                    e.originY += ((y - e.originY).coerceIn(-1f, 1f)) * 26f * STEP
                    // Veterans follow every shot with a second one.
                    if (e.timer > 0f) {
                        e.timer -= STEP
                        if (e.timer <= 0f && e.x > x + 40f) shoot(e.x - 20f, e.y, toPlayer, true, false, 12 + difficulty * 5)
                    }
                }
                // Late minefields are magnetic: they drift slowly toward the gunship's altitude.
                if (e.kind == MINE && e.x < w - 30f && veteran(DRIFT_WAVE))
                    e.y += ((y - e.y).coerceIn(-1f, 1f)) * 22f * STEP
                if (e.kind == TURRET) {
                    val a = if (e.x > x) toPlayer.let { if (it > 0f) PI.toFloat() else it } else -PI.toFloat() / 2f
                    var d = a - e.aim
                    while (d > PI) d -= 2f * PI.toFloat()
                    while (d < -PI) d += 2f * PI.toFloat()
                    e.aim += d * (1f - exp(-5f * STEP))
                }
            }
        }
        if (e.x < -110f) { e.active = false; return }
        if (e.kind != MINE && e.kind != DART) {
            e.fire -= STEP
            if (e.fire <= 0f && e.x < w - 20f && e.x > x + 40f && e.age > .75f) {
                val a = if (e.kind == TURRET) e.aim else toPlayer
                val mx = if (e.kind == TURRET) e.x + cos(a) * 24f else e.x - 20f
                val my = if (e.kind == TURRET) e.y - 6f + sin(a) * 24f else e.y
                shoot(mx, my, a, true, false, 12 + difficulty * 5)
                if (e.kind == INTERCEPTOR && veteran(BURST_WAVE)) e.timer = .22f
                if (e.kind == TURRET && veteran(FAN_WAVE)) {
                    shoot(mx, my, a - .2f, true, false, 12 + difficulty * 5)
                    shoot(mx, my, a + .2f, true, false, 12 + difficulty * 5)
                }
                if (e.kind == BOSS) {
                    shoot(mx, my, a - .22f, true, false, 18)
                    shoot(mx, my, a + .22f, true, false, 18)
                }
                particle(P_GLINT, mx, my, 0f, 0f, 1, .12f, 7f)
                e.fire = if (e.kind == BOSS) .78f - difficulty * .06f else (if (e.kind == TURRET) 3f else 2.5f) - difficulty * .4f
            }
        }
        if (e.age > .65f && near(x, y, e.x, e.y, e.radius + 15f)) {
            damage(if (e.kind == MINE) 36 else if (e.kind == DART) 30 else 25)
            if (e.kind != BOSS && e.active) { e.hp = 0; kill(e) }
        }
    }

    private fun advancePickups() {
        val k = 1f - exp(-9f * STEP)
        for (p in pickups) {
            if (!p.active) continue
            p.x -= scrollSpeed() * .85f * STEP
            p.y += p.vy * STEP
            p.vy *= 1f - 2f * STEP
            p.age += STEP
            if (p.x < -20f || p.age > 16f) { p.active = false; continue }
            val range = 96f + level[UP_SHIELD] * 8f
            if (near(p.x, p.y, x, y, range)) { p.x += (x - p.x) * k; p.y += (y - p.y) * k }
            if (near(p.x, p.y, x, y, 26f)) {
                p.active = false
                when (p.kind) {
                    0 -> { credits += SALVAGE[difficulty]; score += 25 * (difficulty + 1); popup(p.x, p.y - 10f, SALVAGE[difficulty], true) }
                    1 -> shield = min(shieldMax, shield + 32f)
                    else -> rockets = min(rocketMax, rockets + 1)   // one rocket, not a full rack
                }
                emit(if (p.kind == 0) EV_SALVAGE else EV_POWER, p.x)
                for (j in 0 until 6)
                    particle(P_GLINT, p.x, p.y, rand(-60f, 60f), rand(-70f, 30f), if (p.kind == 0) 2 else if (p.kind == 1) 3 else 4, .35f, 2.2f)
            }
        }
    }

    private fun advanceEffects(dt: Float) {
        for (p in particles) {
            if (p.life <= 0f) continue
            p.life -= dt
            p.x += p.vx * dt; p.y += p.vy * dt
            when (p.type) {
                P_SMOKE -> { p.vx *= 1f - 1.2f * dt; p.vy -= 14f * dt }
                P_DEBRIS -> {
                    p.vy += 330f * dt
                    if (p.y > h - GROUND) {
                        p.y = h - GROUND
                        if (sector != 1 && p.vy > 60f) {
                            // Wreckage that reaches the water is gone in a splash.
                            p.life = 0f
                            for (i in 0 until 3) particle(P_SPARK, p.x, p.y, rand(-45f, 45f), rand(-150f, -70f), 5, .3f, 1.5f)
                        } else { p.vy *= -.35f; p.vx *= .5f }
                    }
                }
                P_FIRE -> { p.vx *= 1f - 2.5f * dt; p.vy *= 1f - 2.5f * dt }
                else -> { p.vx *= 1f - .9f * dt; p.vy += 40f * dt }
            }
        }
        for (p in popups) if (p.life > 0f) { p.life -= dt; p.y -= 26f * dt }
        if (shake > 0f) shake -= dt else shakeMag = 0f
        if (flash > 0f) flash -= dt * 3.2f
    }

    /** Advances real time; the simulation consumes it in fixed steps. */
    fun advance(input: Input, seconds: Float) {
        val dt = min(seconds, .1f)
        if (slowmo > 0f) slowmo -= dt
        val scaled = dt * if (slowmo > 0f) .32f else 1f
        if (phase == PH_FLIGHT && !paused) {
            acc += scaled
            while (acc >= STEP && phase == PH_FLIGHT) { acc -= STEP; tick(input) }
        } else if (phase == PH_OVER) {
            overTime += dt
            distance += scrollSpeed() * scaled * max(0f, 1f - overTime * .5f)
            advanceEffects(scaled)
            wreckSmoke -= dt
            if (overTime < 1.4f && wreckSmoke <= 0f) {
                wreckSmoke = .05f
                particle(P_SMOKE, x + rand(-12f, 12f), y, rand(-60f, -20f), rand(-40f, -10f), 0, 1f, rand(6f, 12f))
            }
            y = min(h - GROUND - 6f, y + overTime * 90f * scaled)
        } else if (phase == PH_HANGAR || phase == PH_TITLE) {
            distance += 40f * dt
            advanceEffects(dt)
        }
    }

    /** Hull points one repair restores, and rockets one rearm loads with the salvage in hand. */
    val repairPoints get() = min(REPAIR_STEP, 100 - hull)
    val rearmCount get() = min(rocketMax - rockets, max(1, credits / REARM[difficulty]))

    /** What a tap on [item] costs now; 0 when there is nothing to buy. */
    fun price(item: Int): Int = when (item) {
        UP_REPAIR -> (repairPoints * REPAIR[difficulty] + REPAIR_STEP - 1) / REPAIR_STEP
        UP_REARM -> rearmCount * REARM[difficulty]
        in 0..2 -> if (level[item] >= MAX_LEVEL) 0 else PRICES[level[item]]
        else -> 0
    }

    fun buy(item: Int): Boolean {
        if (phase != PH_HANGAR) return false
        val cost = price(item)
        if (cost == 0 || credits < cost) { emit(EV_DENY, w * .5f); return false }
        when (item) {
            UP_REPAIR -> hull += repairPoints
            UP_REARM -> rockets += rearmCount
            else -> {
                level[item]++
                if (item == UP_SHIELD) { shieldMax = SHIELD_CAP[level[item]].toFloat(); shield = shieldMax }
                if (item == UP_ROCKETS && TUBES[level[item]] > rocketMax) {
                    // A new tube arrives loaded; the rest of the rack is not refilled for free.
                    rocketMax = TUBES[level[item]]; rockets++
                }
            }
        }
        credits -= cost
        emit(EV_BUY, w * .5f)
        return true
    }

    fun nextWave() {
        if (phase != PH_HANGAR) return
        phase = PH_FLIGHT
        if (wave < 999) wave++
        waveTime = 0f; spawn = .65f; pickupTimer = 1.5f
        bossSpawned = false; bossAlive = false
        waveKills = 0; waveHurt = false
        act = 0; actBanner = 0f; triggerHeld = true
        banner = 2.4f; safe = 1.2f; acc = 0f
        rocketCool = 0f              // rockets carry over: the rack is only refilled in the hangar
        for (e in enemies) e.active = false
        for (p in pickups) p.active = false
    }

    /**
     * A checkpoint of the run between waves. Only state that matters in the
     * hangar is kept; the next wave is generated afresh from the saved seed.
     */
    fun checkpoint(): String {
        val fields = intArrayOf(SAVE_VERSION, difficulty, wave, score, credits, kills, hull,
            level[0], level[1], level[2], bestCombo, rng, if (flawless) 1 else 0, waveBonus, waveKills, rockets)
        return fields.joinToString(",") + "|" + checksum(fields)
    }

    /**
     * Restores a checkpoint into the hangar. Returns false, changing nothing, if it is not a valid save.
     * Saves written by 0.2.0 (format 2) are accepted: levels, salvage and score are kept as they
     * are, and the rocket rack, which that format did not record, starts full.
     */
    fun restore(save: String?): Boolean {
        if (save == null) return false
        val parts = save.split('|')
        if (parts.size != 2) return false
        val f = try { parts[0].split(',').map { it.toInt() }.toIntArray() } catch (e: NumberFormatException) { return false }
        if (f.isEmpty() || parts[1] != checksum(f).toString()) return false
        val legacy = f[0] == 2 && f.size == 15
        if (!legacy && !(f[0] == SAVE_VERSION && f.size == 16)) return false
        val top = if (legacy) 4 else MAX_LEVEL
        if (f[1] !in 0..2 || f[2] !in 1..999 || f[3] < 0 || f[4] < 0 || f[5] < 0 || f[6] !in 1..100) return false
        if (f[7] !in 0..top || f[8] !in 0..top || f[9] !in 0..top || f[10] !in 1..8) return false
        if (!legacy && f[15] !in 0..TUBES[f[9]]) return false
        reset(f[11])
        difficulty = f[1]; wave = f[2]; score = f[3]; credits = f[4]; kills = f[5]; hull = f[6]
        level[0] = f[7]; level[1] = f[8]; level[2] = f[9]; bestCombo = f[10]
        flawless = f[12] == 1; waveBonus = f[13]; waveKills = f[14]
        shieldMax = SHIELD_CAP[level[UP_SHIELD]].toFloat(); shield = shieldMax
        rocketMax = TUBES[level[UP_ROCKETS]]; rockets = if (legacy) rocketMax else f[15]
        y = h * .5f
        phase = PH_HANGAR
        return true
    }

    private fun checksum(fields: IntArray): Int {
        var sum = 0x52543032
        for (v in fields) sum = sum * 31 + v
        return sum
    }

    companion object {
        const val SAVE_VERSION = 3
        const val MAX_LEVEL = 6
        const val REPAIR_STEP = 25
        const val SIDE_DAMAGE = 5
        const val BOSS_ARRIVAL = .48f

        // ---- Upgrades: six levels each, every step dearer and a little smaller than the last.
        val PRICES = intArrayOf(120, 210, 340, 520, 740, 1000)
        val SHIELD_CAP = intArrayOf(100, 125, 150, 170, 190, 205, 220)
        val CANNON_DAMAGE = intArrayOf(9, 11, 12, 14, 15, 17, 18)
        val CANNON_INTERVAL = floatArrayOf(.115f, .108f, .101f, .095f, .090f, .086f, .082f)
        val TUBES = intArrayOf(3, 4, 4, 5, 5, 6, 6)
        val WARHEAD = intArrayOf(85, 105, 120, 135, 150, 160, 170)
        val BLAST = floatArrayOf(70f, 70f, 82f, 82f, 94f, 94f, 106f)

        // ---- Per difficulty: Pilot, Ace, Terror.
        /** Worth of one piece of salvage. */
        val SALVAGE = intArrayOf(8, 7, 6)
        /** Share of wrecks that leave salvage, as a percentage of [DROP]. */
        val YIELD = intArrayOf(100, 75, 55)
        /** One kill in this many leaves a shield cell or a single rocket. */
        val CACHE = intArrayOf(10, 14, 20)
        /** Pieces in the salvage string that opens each act. */
        val STRING = intArrayOf(5, 4, 3)
        /** Seconds for the fabricator to build one rocket in flight. */
        val RELOAD = floatArrayOf(9f, 14f, 22f)
        /** Growth of enemy armour per wave. */
        val ARMOUR = floatArrayOf(.02f, .03f, .03f)
        /** Salvage per rocket in the hangar, and per [REPAIR_STEP] hull points. */
        val REARM = intArrayOf(12, 16, 20)
        val REPAIR = intArrayOf(30, 40, 50)
        /** Seconds without a hit before the shield recharges. */
        val RECHARGE = floatArrayOf(2.5f, 2.9f, 3.3f)
        /** Seconds of calm between acts. */
        val LULL = floatArrayOf(2f, 1.6f, 1.2f)
        /** Turrets on the ground at one time. */
        val TURRETS = intArrayOf(3, 4, 5)
        /** Enemy speed stops growing at this wave. */
        val TIER_CAP = intArrayOf(20, 25, 30)
        /** First wave on which interceptors fire twice, turrets fire fans and mines drift. */
        val BURST_WAVE = intArrayOf(14, 9, 6)
        val FAN_WAVE = intArrayOf(31, 25, 19)
        val DRIFT_WAVE = intArrayOf(23, 16, 11)

        /** Chance in percent that a wreck leaves salvage, by enemy kind. */
        private val DROP = intArrayOf(34, 100, 25, 100, 50, 0)

        /** 26 s for the first three waves, a minute by wave 25, then easing toward 70 s. */
        fun waveSeconds(wave: Int): Float = when {
            wave <= 3 -> 26f
            wave <= 25 -> 26f + (wave - 3) * (34f / 22f)
            else -> 60f + 10f * (1f - exp(-(wave - 25) / 10f))
        }

        /** A wave has one act for roughly every 13 seconds. */
        fun acts(wave: Int) = max(2, (waveSeconds(wave) / 13f + .5f).toInt())

        /** Seconds between spawns before the surge within an act is applied. */
        fun pace(wave: Int, difficulty: Int): Float = when (difficulty) {
            0 -> max(.66f, 1.3f - .034f * wave)
            1 -> max(.38f, 1f - .033f * wave)
            else -> max(.32f, .80f - .026f * wave)
        }

        fun armour(wave: Int, difficulty: Int) = 1f + ARMOUR[difficulty] * (min(wave, 40) - 1)

        fun waveBonus(wave: Int, difficulty: Int, flawless: Boolean): Int {
            val base = (30 + 6 * min(wave, 25)) * SALVAGE[difficulty] / 8
            return if (flawless) base + base / 2 else base
        }

        fun bossBounty(wave: Int, difficulty: Int) = (80 + 20 * min(wave / 3, 10)) * SALVAGE[difficulty] / 8

        /** A line for the hangar on the wave where the enemy first shows a new habit. */
        fun intel(wave: Int, difficulty: Int): String? = when (wave) {
            BURST_WAVE[difficulty] -> "INTERCEPTORS NOW FIRE TWICE"
            FAN_WAVE[difficulty] -> "TURRETS NOW FIRE IN FANS OF THREE"
            DRIFT_WAVE[difficulty] -> "MINES ARE NOW MAGNETIC AND DRIFT TOWARD YOU"
            else -> null
        }

        /** Cumulative spawn thresholds per wave theme: drone, interceptor, mine, turret; the rest are darts. */
        private val MIXES = arrayOf(
            intArrayOf(40, 62, 76, 88), intArrayOf(62, 76, 84, 92), intArrayOf(26, 40, 80, 90),
            intArrayOf(30, 46, 56, 66), intArrayOf(28, 52, 60, 92), intArrayOf(40, 62, 76, 88))
        val WAVES = arrayOf("PATROL", "DRONE SWARM", "MINEFIELD", "DART RAID", "ARMOR COLUMN", "HEAVY GUNSHIP")
        val WAVE_NOTES = arrayOf(
            "A mixed patrol.",
            "Drones in tight flights. One rocket can break a formation.",
            "Mines drift in pairs. Do not ram them; shoot a path.",
            "Darts lock a lane, then dash. Leave the lane when it lights.",
            "Turrets line the ground and aim. Stay high or hit them first.",
            "A heavy gunship arrives mid-wave. Fly through the gaps in its fire.")

        private val ROTATION = intArrayOf(W_SWARM, W_MINEFIELD, W_PATROL, W_DARTS, W_ARMOR, W_PATROL)

        /** The first two waves and every boss wave are fixed; the rest rotate through the themes. */
        fun waveKind(wave: Int): Int {
            if (wave % 3 == 0) return W_GUNSHIP
            val n = wave - wave / 3
            if (n < 3) return W_PATROL
            return ROTATION[(n - 3) % 6]
        }

        /** From wave 7 every other act of a wave is flown against a second theme. */
        fun secondKind(wave: Int): Int {
            val first = waveKind(wave)
            if (first == W_GUNSHIP || wave < 7) return first
            return ROTATION[(wave - wave / 3 - 1) % 6]
        }

        fun actKind(wave: Int, act: Int) = if (act % 2 == 1) secondKind(wave) else waveKind(wave)

        val SECTORS = arrayOf("EMBER COAST", "VIOLET RIDGE", "ION CITY")
        val LEVELS = arrayOf("PILOT", "ACE", "TERROR")
        val LEVEL_NOTES = arrayOf(
            "Forgiving. Salvage and rockets come easily.",
            "Leaner salvage, costlier service. Double score.",
            "Scarce salvage, rare rockets. Triple score.")
    }
}
