/* M3 Endurance: economy, rockets, wave length, difficulty and save migration.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnduranceTest {
    private fun game(level: Int = 0, seed: Int = 77) = Game().also { it.resize(864f, 360f); it.start(level, seed) }

    /** Flies the current wave to the hangar without taking damage and returns the seconds flown. */
    private fun clear(g: Game, input: Input = Input(), each: (Game) -> Unit = {}): Float {
        var frames = 0
        while (g.phase == PH_FLIGHT && frames < 60 * 300) { g.safe = 1f; g.advance(input, 1f / 60f); each(g); frames++ }
        assertEquals(PH_HANGAR, g.phase)
        return frames / 60f
    }

    /** A game standing in the hangar after [wave], on [level]. */
    private fun hangarAfter(wave: Int, level: Int = 0): Game {
        val g = game(level)
        clear(g)
        g.wave = wave
        return g
    }

    // ------------------------------------------------------------ wave length

    @Test fun wavesGrowFromTwentySixSecondsTowardSeventy() {
        for (w in 1..3) assertEquals(26f, Game.waveSeconds(w), 0f)
        assertEquals(30f, Game.waveSeconds(5), 1.5f)
        assertEquals(38f, Game.waveSeconds(10), 1.5f)
        assertEquals(45f, Game.waveSeconds(15), 1.5f)
        assertEquals(52f, Game.waveSeconds(20), 1.5f)
        assertEquals(60f, Game.waveSeconds(25), .01f)
        for (w in 1..998) assertTrue("wave $w", Game.waveSeconds(w + 1) >= Game.waveSeconds(w))
        assertTrue(Game.waveSeconds(999) <= 70f)
        assertTrue(Game.waveSeconds(60) > 68f)
    }

    @Test fun aLaterWaveIsFlownForItsFullLength() {
        val g = hangarAfter(9)
        g.nextWave()
        assertEquals(10, g.wave)
        var half = 0f
        val seconds = clear(g) { if (half == 0f && it.waveTime >= it.waveLength / 2f) half = it.waveFraction }
        assertEquals(Game.waveSeconds(10), seconds, .6f)
        assertEquals(.5f, half, .02f)
    }

    @Test fun theGunshipArrivesJustBeforeTheMiddleOfItsWave() {
        for (wave in intArrayOf(3, 18)) {
            val g = hangarAfter(wave - 1)
            g.nextWave()
            var arrived = 0f
            var frames = 0
            while (arrived == 0f && frames++ < 60 * 80) { g.safe = 1f; g.advance(Input(), 1f / 60f); if (g.bossAlive) arrived = g.waveTime }
            assertEquals(Game.waveSeconds(wave) * Game.BOSS_ARRIVAL, arrived, .2f)
        }
    }

    @Test fun longWavesAreFlownInActsWithASecondFront() {
        assertEquals(2, Game.acts(1)); assertEquals(2, Game.acts(5)); assertEquals(3, Game.acts(10))
        assertEquals(4, Game.acts(20)); assertEquals(5, Game.acts(25)); assertEquals(5, Game.acts(400))
        for (w in 1..120) {
            val first = Game.waveKind(w); val second = Game.secondKind(w)
            assertTrue(second in W_PATROL..W_GUNSHIP)
            if (w < 7 || first == W_GUNSHIP) assertEquals("wave $w", first, second) else assertNotEquals("wave $w", first, second)
            assertEquals(first, Game.actKind(w, 0)); assertEquals(second, Game.actKind(w, 1)); assertEquals(first, Game.actKind(w, 2))
        }
        // The second front is announced in flight, and every act opens with a salvage string.
        val g = hangarAfter(9)
        g.nextWave()
        var announced = false; var acts = 0; var last = -1
        clear(g) { if (it.actBanner > 0f) announced = true; if (it.act != last) { last = it.act; acts++ } }
        assertTrue(announced)
        assertEquals(Game.acts(10), acts)
    }

    // ---------------------------------------------------------------- economy

    @Test fun everyUpgradeLevelCostsMoreThanTheLast() {
        assertEquals(Game.MAX_LEVEL, Game.PRICES.size)
        for (i in 1 until Game.PRICES.size) assertTrue(Game.PRICES[i] - Game.PRICES[i - 1] > (if (i > 1) Game.PRICES[i - 1] - Game.PRICES[i - 2] else 0))
        val g = hangarAfter(1)
        g.credits = 100000
        for (item in 0..2) {
            for (n in 0 until Game.MAX_LEVEL) { assertEquals(Game.PRICES[n], g.price(item)); assertTrue(g.buy(item)) }
            assertEquals(0, g.price(item)); assertFalse(g.buy(item))
        }
        assertEquals(100000 - 3 * Game.PRICES.sum(), g.credits)
        assertEquals(220f, g.shieldMax, 0f); assertEquals(6, g.rocketMax)
    }

    @Test fun upgradesGiveDiminishingReturns() {
        fun dps(n: Int) = Game.CANNON_DAMAGE[n] / Game.CANNON_INTERVAL[n]
        for (n in 1..Game.MAX_LEVEL) {
            assertTrue(dps(n) > dps(n - 1))
            assertTrue(Game.SHIELD_CAP[n] > Game.SHIELD_CAP[n - 1]); assertTrue(Game.WARHEAD[n] > Game.WARHEAD[n - 1])
            assertTrue(Game.TUBES[n] >= Game.TUBES[n - 1])
        }
        // The fully upgraded main gun is under three times the stock one; in 0.2.0 it was more than four.
        assertTrue(dps(Game.MAX_LEVEL) / dps(0) < 3f)
        assertTrue(Game.SHIELD_CAP[6] - Game.SHIELD_CAP[5] < Game.SHIELD_CAP[1] - Game.SHIELD_CAP[0])
    }

    @Test fun harderLevelsPayLess() {
        for (w in intArrayOf(1, 10, 25, 60)) for (d in 1..2) {
            assertTrue(Game.waveBonus(w, d, false) < Game.waveBonus(w, d - 1, false))
            assertTrue(Game.bossBounty(w, d) < Game.bossBounty(w, d - 1))
        }
        assertEquals(36, Game.waveBonus(1, 0, false)); assertEquals(54, Game.waveBonus(1, 0, true))
        assertEquals(Game.waveBonus(25, 0, true), Game.waveBonus(90, 0, true))
        for (d in 1..2) {
            assertTrue(Game.SALVAGE[d] < Game.SALVAGE[d - 1]); assertTrue(Game.YIELD[d] < Game.YIELD[d - 1])
            assertTrue(Game.STRING[d] < Game.STRING[d - 1]); assertTrue(Game.CACHE[d] > Game.CACHE[d - 1])
            assertTrue(Game.REPAIR[d] > Game.REPAIR[d - 1]); assertTrue(Game.REARM[d] > Game.REARM[d - 1])
        }
    }

    @Test fun repairIsBoughtInStepsAndPricedByDifficulty() {
        for (d in 0..2) {
            val g = hangarAfter(4, d)
            assertEquals(0, g.price(UP_REPAIR)); assertFalse(g.buy(UP_REPAIR))
            g.hull = 40; g.credits = 1000
            assertEquals(Game.REPAIR[d], g.price(UP_REPAIR))
            assertTrue(g.buy(UP_REPAIR)); assertEquals(65, g.hull)
            assertTrue(g.buy(UP_REPAIR)); assertEquals(90, g.hull)
            // The last step is smaller and costs in proportion.
            assertEquals((10 * Game.REPAIR[d] + 24) / 25, g.price(UP_REPAIR))
            assertTrue(g.buy(UP_REPAIR)); assertEquals(100, g.hull)
            assertEquals(1000 - 2 * Game.REPAIR[d] - (10 * Game.REPAIR[d] + 24) / 25, g.credits)
            g.hull = 10; g.credits = Game.REPAIR[d] - 1
            assertFalse(g.buy(UP_REPAIR)); assertEquals(10, g.hull)
        }
    }

    @Test fun theScriptedPilotCannotBuyEverythingEarly() {
        val seeds = intArrayOf(5, 99)
        val income = IntArray(3)
        for (d in 0..2) {
            val r = Lab.run(d, 8, seeds, true, 3 * Game.MAX_LEVEL)
            assertTrue("level $d bought everything", r.maxedAt.all { it == 0 })
            // By wave 5 of 0.2.0 all twelve levels were owned; now it is about a third of eighteen.
            assertTrue(r.stat[5].owned / r.stat[5].n <= 8f)
            assertTrue(r.stat[5].owned / r.stat[5].n >= 2f)
            income[d] = (r.stat[8].banked / r.stat[8].n).toInt()
            // Rockets are a stock: the rack is seldom full.
            assertTrue(r.stat[8].full / r.stat[8].n < .5f)
        }
        assertTrue(income[0] > income[1] && income[1] > income[2])
    }

    // ---------------------------------------------------------------- rockets

    @Test fun oneRocketPerPressAndAnEmptyRackRefuses() {
        val g = game()
        val events = ArrayList<Int>()
        g.events = GameEvents { e, _ -> if (e == EV_LAUNCH || e == EV_DENY) events.add(e) }
        val input = Input().also { it.rocket = true }
        repeat(180) { g.safe = 1f; g.advance(input, 1f / 60f) }
        assertEquals(2, g.rockets); assertEquals(1, g.fired)
        for (i in 0 until 6) {
            input.rocket = false; repeat(30) { g.safe = 1f; g.advance(input, 1f / 60f) }
            input.rocket = true; repeat(4) { g.safe = 1f; g.advance(input, 1f / 60f) }
        }
        assertEquals(0, g.rockets); assertEquals(3, g.fired)
        assertEquals(3, events.count { it == EV_LAUNCH }); assertEquals(4, events.count { it == EV_DENY })
    }

    @Test fun theRackIsNotRefilledBetweenWaves() {
        val g = game(2)
        g.rockets = 0
        clear(g)
        val carried = g.rockets
        assertTrue(carried <= 2)
        g.nextWave()
        assertEquals(carried, g.rockets)
    }

    @Test fun inFlightReloadIsSlowAndSlowerOnHarderLevels() {
        val built = IntArray(3)
        for (d in 0..2) {
            val g = game(d)
            g.rockets = 0
            for (p in g.pickups) p.active = false
            repeat(60 * 24) { g.safe = 1f; for (p in g.pickups) if (p.kind == 2) p.active = false; g.advance(Input(), 1f / 60f) }
            built[d] = g.rockets
            assertTrue(g.rockets <= g.rocketMax)
        }
        assertEquals(2, built[0]); assertEquals(1, built[1]); assertEquals(1, built[2])
        assertTrue(Game.RELOAD[2] > Game.RELOAD[1] && Game.RELOAD[1] > Game.RELOAD[0])
        assertTrue(Game.RELOAD[0] > 3.1f * 2)          // 0.2.0 rebuilt a rocket every 3.1 s or faster
    }

    @Test fun rearmingBuysWhatSalvageAllowsAndNeverOverfills() {
        val g = hangarAfter(4, 1)
        g.rockets = 0
        g.credits = Game.REARM[1] * 2 + 5
        assertEquals(2, g.rearmCount); assertEquals(Game.REARM[1] * 2, g.price(UP_REARM))
        assertTrue(g.buy(UP_REARM)); assertEquals(2, g.rockets); assertEquals(5, g.credits)
        assertEquals(Game.REARM[1], g.price(UP_REARM)); assertFalse(g.buy(UP_REARM)); assertEquals(2, g.rockets)
        g.credits = 10000
        assertTrue(g.buy(UP_REARM)); assertEquals(g.rocketMax, g.rockets)
        assertEquals(0, g.price(UP_REARM)); assertFalse(g.buy(UP_REARM))
        // A new tube arrives loaded; the others are not refilled for free.
        g.rockets = 1
        assertTrue(g.buy(UP_ROCKETS)); assertEquals(4, g.rocketMax); assertEquals(2, g.rockets)
        assertTrue(g.buy(UP_ROCKETS)); assertEquals(4, g.rocketMax); assertEquals(2, g.rockets)
    }

    // ------------------------------------------------------------- difficulty

    @Test fun pressureRisesWithWaveAndWithLevel() {
        for (w in 1..80) for (d in 0..2) {
            assertTrue(Game.pace(w + 1, d) <= Game.pace(w, d))
            assertTrue(Game.armour(w + 1, d) >= Game.armour(w, d))
            if (d > 0) assertTrue(Game.pace(w, d) < Game.pace(w, d - 1))
        }
        for (d in 0..2) { assertEquals(1f, Game.armour(1, d), 0f); assertTrue(Game.armour(999, d) <= 2.2f); assertTrue(Game.pace(999, d) >= .3f) }
        for (d in 1..2) {
            assertTrue(Game.BURST_WAVE[d] < Game.BURST_WAVE[d - 1]); assertTrue(Game.FAN_WAVE[d] < Game.FAN_WAVE[d - 1])
            assertTrue(Game.DRIFT_WAVE[d] < Game.DRIFT_WAVE[d - 1]); assertTrue(Game.RECHARGE[d] > Game.RECHARGE[d - 1])
        }
    }

    @Test fun newEnemyHabitsAreAnnouncedOnTheWaveTheyAppear() {
        for (d in 0..2) {
            var notes = 0
            for (w in 1..60) if (Game.intel(w, d) != null) notes++
            assertEquals(3, notes)
            assertTrue(Game.intel(Game.BURST_WAVE[d], d)!!.contains("INTERCEPTORS"))
            assertTrue(Game.intel(Game.FAN_WAVE[d], d)!!.contains("TURRETS"))
            assertTrue(Game.intel(Game.DRIFT_WAVE[d], d)!!.contains("MINES"))
            assertNull(Game.intel(1, d)); assertNull(Game.intel(2, d))
        }
    }

    @Test fun theGroundNeverFieldsMoreTurretsThanTheLimit() {
        val g = hangarAfter(9, 2)
        g.nextWave()
        assertEquals(W_ARMOR, g.kind)
        var most = 0
        clear(g) { most = maxOf(most, it.enemies.count { e -> e.active && e.kind == TURRET }) }
        assertTrue(most in 2..Game.TURRETS[2])
    }

    // ------------------------------------------------------------------ saves

    /** Written by the 0.2.0 code itself: Ace, wave 1 cleared, shield II, cannon I, rockets II. */
    private val m2 = "2,1,1,28350,290,26,100,2,1,2,8,1723895650,1,110,26|41312686"

    @Test fun aSaveFromTheLastVersionIsKeptAndMigrated() {
        val g = Game().also { it.resize(864f, 360f) }
        assertTrue(g.restore(m2))
        assertEquals(PH_HANGAR, g.phase)
        assertEquals(1, g.difficulty); assertEquals(1, g.wave); assertEquals(28350, g.score); assertEquals(290, g.credits)
        assertEquals(26, g.kills); assertEquals(100, g.hull); assertEquals(8, g.bestCombo)
        assertEquals(2, g.level[UP_SHIELD]); assertEquals(1, g.level[UP_CANNON]); assertEquals(2, g.level[UP_ROCKETS])
        assertTrue(g.flawless); assertEquals(110, g.waveBonus)
        // Levels keep their number and take the new tables; the rack, not recorded then, starts full.
        assertEquals(Game.SHIELD_CAP[2].toFloat(), g.shieldMax, 0f)
        assertEquals(Game.TUBES[2], g.rocketMax); assertEquals(g.rocketMax, g.rockets)
        val again = g.checkpoint()
        assertTrue(again.startsWith("${Game.SAVE_VERSION},1,1,28350,290,"))
        assertEquals(16, again.substringBefore('|').split(',').size)
        g.nextWave()
        assertEquals(2, g.wave); assertEquals(PH_FLIGHT, g.phase)
    }

    @Test fun aFullyUpgradedOldSaveIsStillValid() {
        val g = Game()
        assertTrue(g.restore("2,1,7,123456,3000,250,80,4,4,3,8,12345,1,170,40|1878379855"))
        assertEquals(3000, g.credits); assertEquals(80, g.hull); assertEquals(4, g.level[UP_CANNON])
        assertEquals(Game.PRICES[4], g.price(UP_CANNON))      // two more levels are now on offer
        // An old save cannot claim levels its version never had.
        assertFalse(Game().restore("2,1,7,123456,3000,250,80,5,4,3,8,12345,1,170,40|" + sum(2, 1, 7, 123456, 3000, 250, 80, 5, 4, 3, 8, 12345, 1, 170, 40)))
    }

    private fun sum(vararg fields: Int): Int { var s = 0x52543032; for (v in fields) s = s * 31 + v; return s }

    @Test fun theRocketRackIsPartOfTheCheckpoint() {
        val g = hangarAfter(6)
        g.credits = 2000
        repeat(3) { g.buy(UP_ROCKETS) }
        g.rockets = 2
        val save = g.checkpoint()
        val r = Game()
        assertTrue(r.restore(save))
        assertEquals(5, r.rocketMax); assertEquals(2, r.rockets); assertEquals(save, r.checkpoint())
        r.nextWave()
        assertEquals(2, r.rockets)
        // More rockets than tubes is not a save this game could have written.
        g.rockets = 9
        assertFalse(Game().restore(g.checkpoint()))
    }

    // ------------------------------------------------------------------ menus

    @Test fun aCostlyMenuActionNeedsASecondTapInTime() {
        val c = Confirm(3f)
        assertTrue(c.tap(atStake = false)); assertFalse(c.armed)       // nothing to lose: at once
        assertFalse(c.tap()); assertTrue(c.armed)
        c.tick(1f)
        assertTrue(c.tap()); assertFalse(c.armed)
        assertFalse(c.tap()); c.tick(3.1f); assertFalse(c.armed)       // the offer lapses
        assertFalse(c.tap()); c.cancel(); assertFalse(c.armed)
        assertFalse(c.tap())
    }
}
