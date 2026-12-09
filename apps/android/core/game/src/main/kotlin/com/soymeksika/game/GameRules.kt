package com.soymeksika.game

/**
 * SoyMeksika round rules: a Kotlin port of packages/game-core/src/index.ts.
 *
 * The server scores rounds with the TypeScript version, so this file must stay
 * bit-for-bit identical in behaviour. ParityTest replays vectors produced by
 * the TypeScript code; if you change a rule, change both and regenerate them
 * with `pnpm --filter @soymeksika/game-core vectors`.
 *
 * Coordinates use a fixed logical field (FIELD_W x FIELD_H). The screen scales
 * its play area to that field and converts every touch before using it.
 */
object GameRules {
    const val ROUND_MS = 60_000.0
    const val FIELD_W = 1000.0
    const val FIELD_H = 1400.0

    /** Button diameter in logical units (about 150 dp on a 390 dp wide phone). */
    const val SIZE_START = 385.0

    /** Final button diameter in logical units (about 64 dp). */
    const val SIZE_END = 164.0

    const val STILL_UNTIL = 10_000.0
    const val JUMP_ON_TAP_UNTIL = 30_000.0
    const val SLOW_AUTO_UNTIL = 45_000.0

    /**
     * Taps this far outside the drawn circle still count as hits (logical units; about 8 dp on a
     * 390 dp-wide phone). Matters most when the button shrinks in the last 15 s.
     */
    const val HIT_TOLERANCE = 22.0

    const val AUTO_JUMP_SLOW_MS = 900.0
    const val AUTO_JUMP_FAST_MS = 550.0

    const val MAX_TAPS_PER_SECOND = 15
    const val GRACE_MS = 250.0
    const val MIN_TAPS_FOR_VARIANCE_CHECK = 30
    const val MIN_INTERVAL_STD_DEV_MS = 6.0

    internal const val MIN_JUMP_DISTANCE = 260.0

    fun phaseAt(t: Double): Phase = when {
        t < STILL_UNTIL -> Phase.STILL
        t < JUMP_ON_TAP_UNTIL -> Phase.JUMP_ON_TAP
        t < SLOW_AUTO_UNTIL -> Phase.SLOW_AUTO
        else -> Phase.FAST_AUTO
    }

    /** Button diameter at time t: constant, then shrinks linearly over the last phase. */
    fun sizeAt(t: Double): Double {
        if (t <= SLOW_AUTO_UNTIL) return SIZE_START
        val k = minOf(1.0, (t - SLOW_AUTO_UNTIL) / (ROUND_MS - SLOW_AUTO_UNTIL))
        return SIZE_START + (SIZE_END - SIZE_START) * k
    }

    /** Times (ms) at which the button jumps on its own, whether or not it was tapped. */
    fun autoJumpTimes(): List<Double> = buildList {
        var t = JUMP_ON_TAP_UNTIL + AUTO_JUMP_SLOW_MS
        while (t < SLOW_AUTO_UNTIL) {
            add(t)
            t += AUTO_JUMP_SLOW_MS
        }
        t = SLOW_AUTO_UNTIL + AUTO_JUMP_FAST_MS
        while (t < ROUND_MS) {
            add(t)
            t += AUTO_JUMP_FAST_MS
        }
    }

    /** FNV-1a over UTF-16 code units, like JavaScript's charCodeAt. Returns the 32 bits as an Int. */
    fun hashSeed(seed: String): Int {
        var h = 0x811c9dc5.toInt()
        for (ch in seed) {
            h = h xor ch.code
            h *= 0x01000193
        }
        return h
    }

    /** mulberry32: returns floats in [0, 1), the same sequence as the TypeScript createRng. */
    fun createRng(seed: String): () -> Double {
        var a = hashSeed(seed)
        return {
            a += 0x6d2b79f5
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
            ((t xor (t ushr 14)).toLong() and 0xffffffffL).toDouble() / 4294967296.0
        }
    }

    /**
     * Recompute a round's score from its seed and raw taps, and flag anything that
     * looks automated. Mirrors replayRound on the server; the phone uses it to show
     * the same result the server will store.
     */
    fun replayRound(seed: String, taps: List<Tap>): ReplayResult {
        val flags = LinkedHashSet<ReplayFlag>()
        val sim = RoundSim(seed)

        var prevT = Double.NEGATIVE_INFINITY
        for (tap in taps) {
            if (tap.t < prevT) flags += ReplayFlag.TAPS_OUT_OF_ORDER
            if (tap.t < 0 || tap.t > ROUND_MS + GRACE_MS) flags += ReplayFlag.TAP_OUT_OF_TIME
            if (tap.x < 0 || tap.x > FIELD_W || tap.y < 0 || tap.y > FIELD_H) flags += ReplayFlag.TAP_OUT_OF_FIELD
            prevT = maxOf(prevT, tap.t)
        }

        if (ReplayFlag.TAPS_OUT_OF_ORDER !in flags) {
            for (tap in taps) sim.tap(minOf(tap.t, ROUND_MS), tap.x, tap.y)
        }

        val times = taps.map { it.t }
        val peak = peakPerSecond(times)
        if (peak > MAX_TAPS_PER_SECOND) flags += ReplayFlag.TOO_FAST
        if (looksRobotic(times)) flags += ReplayFlag.ROBOTIC_TIMING

        return ReplayResult(
            score = if (flags.isEmpty()) sim.score else 0,
            hits = sim.hits,
            misses = sim.misses,
            flags = flags.toList(),
            peakTapsPerSecond = peak,
        )
    }

    private fun peakPerSecond(times: List<Double>): Int {
        val sorted = times.sorted()
        var best = 0
        var start = 0
        for (end in sorted.indices) {
            while (sorted[end] - sorted[start] >= 1000) start++
            best = maxOf(best, end - start + 1)
        }
        return best
    }

    private fun looksRobotic(times: List<Double>): Boolean {
        if (times.size < MIN_TAPS_FOR_VARIANCE_CHECK) return false
        val gaps = (1 until times.size).map { times[it] - times[it - 1] }
        val mean = gaps.fold(0.0) { s, g -> s + g } / gaps.size
        val variance = gaps.fold(0.0) { s, g -> s + (g - mean) * (g - mean) } / gaps.size
        return kotlin.math.sqrt(variance) < MIN_INTERVAL_STD_DEV_MS
    }
}

enum class Phase { STILL, JUMP_ON_TAP, SLOW_AUTO, FAST_AUTO }

data class Point(val x: Double, val y: Double)

data class Tap(val t: Double, val x: Double, val y: Double)

/** Wire names match the TypeScript ReplayFlag strings. */
enum class ReplayFlag(val wire: String) {
    TAPS_OUT_OF_ORDER("taps_out_of_order"),
    TAP_OUT_OF_TIME("tap_out_of_time"),
    TAP_OUT_OF_FIELD("tap_out_of_field"),
    TOO_FAST("too_fast"),
    ROBOTIC_TIMING("robotic_timing"),
}

data class ReplayResult(
    val score: Int,
    val hits: Int,
    val misses: Int,
    val flags: List<ReplayFlag>,
    val peakTapsPerSecond: Int,
)

/**
 * One round's button state. The game screen drives it with [advance] on every
 * frame and [tap] on every touch; the server feeds the same class the recorded
 * taps, so both see the same positions in the same order.
 */
class RoundSim(seed: String) {
    private val rng = GameRules.createRng(seed)
    private val autoJumps = GameRules.autoJumpTimes()
    private var nextAuto = 0
    private var lastT = 0.0

    var position = Point(GameRules.FIELD_W / 2, GameRules.FIELD_H / 2)
        private set
    /** Round score: +1 per hit, −1 per miss, never below 0. */
    var score = 0
        private set
    var hits = 0
        private set
    var misses = 0
        private set

    /** Latest time (ms) the simulation has reached. A tap earlier than this would be rejected. */
    val time: Double get() = lastT

    /** Apply every scheduled auto-jump up to time [t]. */
    fun advance(t: Double) {
        val now = minOf(t, GameRules.ROUND_MS)
        while (nextAuto < autoJumps.size && autoJumps[nextAuto] <= now) {
            jump()
            nextAuto++
        }
        lastT = maxOf(lastT, now)
    }

    /** Register a touch. Returns true when it hit the button (+1); a miss costs 1 point (floor 0). */
    fun tap(t: Double, x: Double, y: Double): Boolean {
        if (t < lastT || t > GameRules.ROUND_MS) return false
        advance(t)
        val r = GameRules.sizeAt(t) / 2 + GameRules.HIT_TOLERANCE
        val dx = x - position.x
        val dy = y - position.y
        if (dx * dx + dy * dy > r * r) {
            misses++
            score = maxOf(0, score - 1)
            return false
        }
        hits++
        score++
        if (GameRules.phaseAt(t) != Phase.STILL) jump()
        return true
    }

    private fun jump() {
        // Keep the button fully on screen at its largest size, and make it land
        // noticeably away from where it was. A fixed number of tries keeps this deterministic.
        val r = GameRules.SIZE_START / 2
        var next = position
        for (i in 0 until 8) {
            val candidate = Point(
                x = r + rng() * (GameRules.FIELD_W - 2 * r),
                y = r + rng() * (GameRules.FIELD_H - 2 * r),
            )
            next = candidate
            val dx = candidate.x - position.x
            val dy = candidate.y - position.y
            if (dx * dx + dy * dy >= GameRules.MIN_JUMP_DISTANCE * GameRules.MIN_JUMP_DISTANCE) break
        }
        position = next
    }
}
