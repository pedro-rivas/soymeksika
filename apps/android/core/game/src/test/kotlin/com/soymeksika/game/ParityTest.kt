package com.soymeksika.game

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Replays packages/game-core/fixtures/vectors.json (written by the TypeScript rules
 * the server uses) and demands exactly the same numbers from the Kotlin port.
 */
class ParityTest {
    private val vectors: JsonObject by lazy {
        val path = System.getProperty("soymeksika.vectors")
            ?: error("soymeksika.vectors system property is not set (see core/game/build.gradle.kts)")
        Json.parseToJsonElement(File(path).readText()).jsonObject
    }

    private fun JsonObject.arr(key: String): JsonArray = getValue(key).jsonArray

    private fun JsonObject.str(key: String): String = getValue(key).jsonPrimitive.content

    private fun JsonObject.num(key: String): Double = getValue(key).jsonPrimitive.double

    @Test
    fun autoJumpScheduleMatches() {
        val expected = vectors.arr("autoJumpTimes").map { it.jsonPrimitive.double }
        assertEquals(expected, GameRules.autoJumpTimes())
    }

    @Test
    fun seedHashAndRandomSequenceMatch() {
        for (entry in vectors.arr("rng").map { it.jsonObject }) {
            val seed = entry.str("seed")
            assertEquals("hash of '$seed'", entry.getValue("hash").jsonPrimitive.long, GameRules.hashSeed(seed).toUInt().toLong())
            val next = GameRules.createRng(seed)
            entry.arr("values").forEachIndexed { i, v ->
                assertEquals("rng '$seed' #$i", v.jsonPrimitive.double, next(), 0.0)
            }
        }
    }

    @Test
    fun buttonPositionsMatch() {
        for (entry in vectors.arr("positions").map { it.jsonObject }) {
            val seed = entry.str("seed")
            val sim = RoundSim(seed)
            for (sample in entry.arr("samples").map { it.jsonObject }) {
                val t = sample.num("t")
                sim.advance(t)
                assertEquals("x '$seed' at $t", sample.num("x"), sim.position.x, 0.0)
                assertEquals("y '$seed' at $t", sample.num("y"), sim.position.y, 0.0)
            }
        }
    }

    @Test
    fun replayedScoresAndFlagsMatch() {
        val cases = vectors.arr("replays").map { it.jsonObject }
        assertTrue("expected replay vectors", cases.isNotEmpty())
        for (case in cases) {
            val name = case.str("name")
            val taps = case.arr("taps").map {
                val o = it.jsonObject
                Tap(o.num("t"), o.num("x"), o.num("y"))
            }
            val expected = case.getValue("expected").jsonObject
            val actual = GameRules.replayRound(case.str("seed"), taps)

            assertEquals("$name score", expected.getValue("score").jsonPrimitive.int, actual.score)
            assertEquals("$name hits", expected.getValue("hits").jsonPrimitive.int, actual.hits)
            assertEquals("$name misses", expected.getValue("misses").jsonPrimitive.int, actual.misses)
            assertEquals(
                "$name peak taps/s",
                expected.getValue("peakTapsPerSecond").jsonPrimitive.int,
                actual.peakTapsPerSecond,
            )
            assertEquals(
                "$name flags",
                expected.arr("flags").map { it.jsonPrimitive.content },
                actual.flags.map { it.wire },
            )
        }
    }
}
