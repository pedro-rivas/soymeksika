package com.soymeksika.game

import com.soymeksika.game.GameRules.FIELD_H
import com.soymeksika.game.GameRules.FIELD_W
import com.soymeksika.game.GameRules.ROUND_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRulesTest {
    @Test
    fun phasesFollowThePlan() {
        assertEquals(Phase.STILL, GameRules.phaseAt(0.0))
        assertEquals(Phase.STILL, GameRules.phaseAt(9_999.0))
        assertEquals(Phase.JUMP_ON_TAP, GameRules.phaseAt(10_000.0))
        assertEquals(Phase.SLOW_AUTO, GameRules.phaseAt(30_000.0))
        assertEquals(Phase.FAST_AUTO, GameRules.phaseAt(45_000.0))
    }

    @Test
    fun buttonShrinksOnlyInTheLastPhase() {
        assertEquals(GameRules.SIZE_START, GameRules.sizeAt(0.0), 0.0)
        assertEquals(GameRules.SIZE_START, GameRules.sizeAt(45_000.0), 0.0)
        val mid = GameRules.sizeAt(52_500.0)
        assertTrue(mid < GameRules.SIZE_START && mid > GameRules.SIZE_END)
        assertEquals(GameRules.SIZE_END, GameRules.sizeAt(ROUND_MS), 0.0)
    }

    @Test
    fun sameSeedSamePositions() {
        val a = RoundSim("seed-abc").apply { advance(ROUND_MS) }
        val b = RoundSim("seed-abc").apply { advance(ROUND_MS) }
        val c = RoundSim("seed-xyz").apply { advance(ROUND_MS) }
        assertEquals(a.position, b.position)
        assertNotEquals(a.position, c.position)
    }

    @Test
    fun buttonNeverLeavesTheField() {
        val sim = RoundSim("bounds")
        var t = 0.0
        while (t <= ROUND_MS) {
            sim.advance(t)
            val r = GameRules.sizeAt(t) / 2
            assertTrue(sim.position.x in r..(FIELD_W - r))
            assertTrue(sim.position.y in r..(FIELD_H - r))
            t += 50
        }
    }

    @Test
    fun aMissCostsAPointAndTheScoreNeverDropsBelowZero() {
        val result = GameRules.replayRound(
            "miss",
            listOf(
                Tap(400.0, 5.0, 5.0), // miss at 0: stays 0
                Tap(700.0, FIELD_W / 2, FIELD_H / 2), // 1
                Tap(1000.0, FIELD_W / 2, FIELD_H / 2), // 2
                Tap(1300.0, 5.0, 5.0), // 1
            ),
        )
        assertEquals(1, result.score)
        assertEquals(2, result.hits)
        assertEquals(2, result.misses)
    }

    @Test
    fun tapsJustOutsideTheCircleStillCount() {
        val r = GameRules.SIZE_START / 2
        val near = GameRules.replayRound("tol", listOf(Tap(500.0, FIELD_W / 2 + r + GameRules.HIT_TOLERANCE - 1, FIELD_H / 2)))
        val far = GameRules.replayRound("tol", listOf(Tap(500.0, FIELD_W / 2 + r + GameRules.HIT_TOLERANCE + 1, FIELD_H / 2)))
        assertEquals(1, near.hits)
        assertEquals(1, far.misses)
    }

    @Test
    fun tooManyTapsPerSecondScoresZero() {
        val taps = List(20) { Tap(1000.0 + it * 45, FIELD_W / 2, FIELD_H / 2) }
        val result = GameRules.replayRound("fast", taps)
        assertTrue(ReplayFlag.TOO_FAST in result.flags)
        assertEquals(0, result.score)
    }

    @Test
    fun tapOlderThanTheLastFrameIsRejectedSoTheClientMustClampIt() {
        // The game screen clamps a touch's time to sim.time before scoring and recording it,
        // otherwise a touch that raced a frame would vanish (neither hit nor miss).
        val sim = RoundSim("clamp")
        sim.advance(5_000.0)
        assertEquals(5_000.0, sim.time, 0.0)
        assertEquals(false, sim.tap(4_990.0, FIELD_W / 2, FIELD_H / 2))
        assertEquals(0, sim.score + sim.misses)
        val t = maxOf(4_990.0, sim.time)
        assertEquals(true, sim.tap(t, FIELD_W / 2, FIELD_H / 2))
    }
}
