/* SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GameTest {
    private fun game(seed: Int = 77, level: Int = 0) = Game().also { it.resize(864f, 360f); it.start(level, seed) }

    private fun fly(g: Game, seconds: Float, frame: Float, input: Input = Input()) {
        var t = 0f
        while (t < seconds) { g.advance(input, frame); t += frame }
    }

    private fun hangar(seed: Int = 77): Game {
        val g = game(seed)
        // The safety window is renewed so the test reaches the hangar whatever the wave throws.
        var guard = 0
        while (g.phase == PH_FLIGHT && guard++ < 6000) { g.safe = 1f; g.advance(Input(), 1f / 60f) }
        assertEquals(PH_HANGAR, g.phase)
        return g
    }

    @Test fun theSimulationRunsAtTheSameSpeedAtAnyFrameRate() {
        val a = game(); val b = game(); val c = game()
        fly(a, 8f, 1f / 120f); fly(b, 8f, 1f / 60f); fly(c, 8f, 1f / 30f)
        assertTrue(abs(a.steps - b.steps) <= 3)
        assertTrue(abs(a.steps - c.steps) <= 3)
        assertEquals(a.distance, c.distance, 4f)
    }

    @Test fun equalStepsGiveIdenticalRuns() {
        val a = game(); val b = game()
        val input = Input().also { it.lift = -.4f; it.move = .6f }
        repeat(600) { a.advance(input, STEP) }
        repeat(300) { b.advance(input, STEP * 2f) }
        assertTrue(abs(a.steps - b.steps) <= 2)
        if (a.steps == b.steps) { assertEquals(a.x, b.x, 0f); assertEquals(a.y, b.y, 0f); assertEquals(a.score, b.score) }
    }

    @Test fun aStalledFrameDoesNotFastForwardTheGame() {
        val g = game()
        g.advance(Input(), 5f)
        assertTrue(g.steps <= 13)
    }

    @Test fun aWaveEndsInTheHangarAndPaysItsBonus() {
        val g = hangar()
        assertEquals(1, g.wave)
        assertTrue(g.flawless)
        assertEquals(60 + 10 + 40, g.waveBonus)
        assertTrue(g.credits >= g.waveBonus)
    }

    @Test fun hullDamageForfeitsOnlyTheFlawlessBonus() {
        val g = game()
        g.safe = 0f; g.shield = 0f
        g.damage(10)
        assertEquals(90, g.hull)
        assertTrue(g.waveHurt)
        var guard = 0
        while (g.phase == PH_FLIGHT && guard++ < 6000) { g.safe = 1f; g.advance(Input(), 1f / 60f) }
        assertFalse(g.flawless)
        assertEquals(70, g.waveBonus)
    }

    @Test fun theShieldAbsorbsBeforeTheHull() {
        val g = game()
        g.safe = 0f
        g.damage(30)
        assertEquals(100, g.hull); assertEquals(70f, g.shield, .01f)
        assertFalse(g.waveHurt)
    }

    @Test fun upgradesCostSalvageAndApply() {
        val g = hangar()
        g.credits = 90
        assertTrue(g.buy(UP_ROCKETS))
        assertEquals(0, g.credits); assertEquals(4, g.rocketMax); assertEquals(170, g.price(UP_ROCKETS))
        assertFalse(g.buy(UP_CANNON))
        assertEquals(0, g.price(UP_REPAIR))
    }

    @Test fun waveThemesKeepTheOpeningAndTheBossCadence() {
        assertEquals(W_PATROL, Game.waveKind(1)); assertEquals(W_PATROL, Game.waveKind(2))
        for (w in 3..60 step 3) assertEquals(W_GUNSHIP, Game.waveKind(w))
        assertEquals(W_SWARM, Game.waveKind(4)); assertEquals(W_MINEFIELD, Game.waveKind(5))
        assertEquals(W_DARTS, Game.waveKind(8)); assertEquals(W_ARMOR, Game.waveKind(10))
        for (w in 1..200) assertTrue(Game.waveKind(w) in W_PATROL..W_GUNSHIP)
    }

    @Test fun aCheckpointRestoresTheRun() {
        val g = hangar()
        g.credits = 400
        g.buy(UP_SHIELD); g.buy(UP_CANNON)
        val save = g.checkpoint()
        val r = Game().also { it.resize(560f, 507f) }
        assertTrue(r.restore(save))
        assertEquals(PH_HANGAR, r.phase)
        assertEquals(g.wave, r.wave); assertEquals(g.score, r.score); assertEquals(g.credits, r.credits)
        assertEquals(g.kills, r.kills); assertEquals(g.hull, r.hull); assertEquals(g.difficulty, r.difficulty)
        assertEquals(1, r.level[UP_SHIELD]); assertEquals(1, r.level[UP_CANNON]); assertEquals(130f, r.shieldMax, 0f)
        assertEquals(save, r.checkpoint())
        r.nextWave()
        assertEquals(PH_FLIGHT, r.phase); assertEquals(2, r.wave)
        fly(r, 2f, 1f / 60f)
        assertTrue(r.steps > 200)
    }

    @Test fun damagedOrForeignSavesAreRefusedAndChangeNothing() {
        val save = hangar().checkpoint()
        val g = game(5)
        fly(g, 1f, 1f / 60f)
        val score = g.score; val steps = g.steps
        val bad = listOf(null, "", "garbage", "|", save.dropLast(1), save.replaceFirst(",1,", ",2,"),
            save.replace("|", "||"), "1," + save.substringAfter(","), save.substringBefore("|") + "|x",
            "2,9,1,0,0,0,100,0,0,0,1,5,0,0,0|0", "9".repeat(400))
        for (s in bad) assertFalse("accepted: $s", g.restore(s))
        assertEquals(PH_FLIGHT, g.phase); assertEquals(score, g.score); assertEquals(steps, g.steps)
    }

    @Test fun savesWithOutOfRangeFieldsAreRefused() {
        val g = hangar()
        g.hull = 0
        assertFalse(Game().restore(g.checkpoint()))
        g.hull = 50; g.level[UP_CANNON] = 7
        assertFalse(Game().restore(g.checkpoint()))
    }

    @Test fun differentSeedsFlyDifferentWaves() {
        val a = game(1); val b = game(2)
        fly(a, 12f, 1f / 60f); fly(b, 12f, 1f / 60f)
        assertNotEquals(a.checkpoint(), b.checkpoint())
    }
}
