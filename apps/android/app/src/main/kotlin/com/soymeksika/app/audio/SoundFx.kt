package com.soymeksika.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Game sounds and the music loop, synthesized in code (no audio files to license or ship).
 * They are rendered once to small WAV files in the cache and played with [SoundPool], which is
 * low-latency for short effects. Swap in recorded sounds later by loading real files instead.
 */
class SoundFx(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val ids = java.util.concurrent.ConcurrentHashMap<Sound, Int>()
    private val loaded = HashSet<Int>()
    private var musicStream = 0
    private var musicVolume = 0.7f
    private var ducked = false

    /** Music volume asked for before the loop had loaded; null when nothing is waiting. */
    @Volatile private var pendingMusic: Float? = null

    enum class Sound { POP, THUD, CHIME, TICK, BEEP, GO, WHISTLE, MUSIC }

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status != 0) return@setOnLoadCompleteListener
            synchronized(loaded) { loaded += sampleId }
            // The round started before the loop finished loading: start it now.
            val wanted = pendingMusic
            val music = ids[Sound.MUSIC]
            if (wanted != null && music != null && isLoaded(music)) {
                pendingMusic = null
                startMusic(wanted)
            }
        }
        val dir = File(context.cacheDir, "sfx").apply { mkdirs() }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // The loop first: it is the one a round waits for. Every later load re-checks it.
            (listOf(Sound.MUSIC) + Sound.entries.filter { it != Sound.MUSIC }).forEach { sound ->
                val file = File(dir, "${sound.name.lowercase()}-v2.wav")
                if (!file.exists()) writeWav(file, render(sound))
                ids[sound] = pool.load(file.path, 1)
            }
        }
    }

    /** Hit pop; the pitch climbs a semitone per hit in a streak, up to an octave. */
    fun hit(streak: Int) = play(Sound.POP, volume = 1f, rate = 2f.pow(min(streak, 12) / 12f))

    fun miss() = play(Sound.THUD, volume = 1f)

    fun milestone() = play(Sound.CHIME, volume = 1f)

    fun tick() = play(Sound.TICK, volume = 0.8f)

    fun countdown(go: Boolean) = play(if (go) Sound.GO else Sound.BEEP, volume = 1f)

    fun whistle() = play(Sound.WHISTLE, volume = 1f)

    fun startMusic(volume: Float) {
        stopMusic()
        musicVolume = volume
        ducked = false
        val id = ids[Sound.MUSIC]
        if (id == null || !isLoaded(id)) {
            pendingMusic = volume
            return
        }
        musicStream = pool.play(id, volume, volume, 0, -1, 1f)
    }

    /** Turbo phase: the loop plays faster. */
    fun setMusicFast(fast: Boolean) {
        if (musicStream != 0) pool.setRate(musicStream, if (fast) 1.25f else 1f)
    }

    /** Last 10 s: about a third quieter so the ticks come through. */
    fun duckMusic(duck: Boolean) {
        if (musicStream == 0 || duck == ducked) return
        ducked = duck
        val v = if (duck) musicVolume * 0.65f else musicVolume
        pool.setVolume(musicStream, v, v)
    }

    fun stopMusic() {
        pendingMusic = null
        if (musicStream != 0) pool.stop(musicStream)
        musicStream = 0
    }

    private fun play(sound: Sound, volume: Float, rate: Float = 1f) {
        val id = ids[sound] ?: return
        if (isLoaded(id)) pool.play(id, volume, volume, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    private fun isLoaded(id: Int) = synchronized(loaded) { id in loaded }

    // ------------------------------------------------------------------ synthesis

    private fun render(sound: Sound): ShortArray = when (sound) {
        Sound.POP -> tone(0.07, 523.0, 650.0, Wave.TRIANGLE)
        Sound.THUD -> tone(0.16, 180.0, 90.0, Wave.SINE, gain = 0.9)
        Sound.CHIME -> mix(tone(0.12, 1046.0, 1046.0, Wave.TRIANGLE), tone(0.16, 1568.0, 1568.0, Wave.TRIANGLE), offset = 0.09)
        Sound.TICK -> tone(0.03, 1200.0, 1200.0, Wave.SINE, gain = 0.6)
        Sound.BEEP -> tone(0.12, 660.0, 660.0, Wave.TRIANGLE, gain = 0.7)
        Sound.GO -> tone(0.22, 990.0, 990.0, Wave.TRIANGLE, gain = 0.8)
        Sound.WHISTLE -> mix(tone(0.5, 880.0, 1760.0, Wave.SAW, gain = 0.35), tone(0.25, 1320.0, 1320.0, Wave.TRIANGLE, gain = 0.6), offset = 0.12)
        Sound.MUSIC -> musicLoop()
    }

    private enum class Wave { SINE, TRIANGLE, SAW, SQUARE }

    /** One note with a fast attack and an exponential decay, sliding from [from] to [to] Hz. */
    private fun tone(seconds: Double, from: Double, to: Double, wave: Wave, gain: Double = 1.0): ShortArray {
        val n = (seconds * RATE).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val p = i / n.toDouble()
            val freq = from * (to / from).pow(p)
            phase += freq / RATE
            val attack = min(1.0, i / (0.005 * RATE))
            val env = attack * exp(-4.5 * p)
            out[i] = (osc(wave, phase) * env * gain * 0.9 * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun osc(wave: Wave, phase: Double): Double {
        val f = phase - phase.toLong()
        return when (wave) {
            Wave.SINE -> sin(2 * PI * f)
            Wave.TRIANGLE -> 1 - 4 * abs(f - 0.5)
            Wave.SAW -> 2 * f - 1
            Wave.SQUARE -> if (f < 0.5) 1.0 else -1.0
        }
    }

    private fun mix(a: ShortArray, b: ShortArray, offset: Double): ShortArray {
        val shift = (offset * RATE).toInt()
        val out = ShortArray(maxOf(a.size, shift + b.size))
        for (i in out.indices) {
            val v = (a.getOrElse(i) { 0 }.toInt() + b.getOrElse(i - shift) { 0 }.toInt())
            out[i] = v.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /** 16 steps of 150 ms: bass on the beat, a soft hat on the off-beats, a snare on 2 and 4. */
    private fun musicLoop(): ShortArray {
        val step = (0.15 * RATE).toInt()
        val out = IntArray(step * 16)
        val bass = doubleArrayOf(110.0, 110.0, 146.8, 130.8)
        fun add(at: Int, s: ShortArray) {
            for (i in s.indices) if (at + i < out.size) out[at + i] += s[i].toInt()
        }
        for (k in 0 until 16) {
            if (k % 4 == 0) add(k * step, tone(0.18, bass[k / 4], bass[k / 4], Wave.SINE, gain = 0.9))
            if (k % 2 == 1) add(k * step, tone(0.02, 6000.0, 6000.0, Wave.SQUARE, gain = 0.08))
            if (k % 8 == 4) add(k * step, tone(0.08, 220.0, 110.0, Wave.TRIANGLE, gain = 0.4))
        }
        // Normalize so the loop peaks at 90% of full scale.
        val peak = out.maxOf { abs(it) }.coerceAtLeast(1)
        val gain = 0.9 * Short.MAX_VALUE / peak
        return ShortArray(out.size) { (out[it] * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort() }
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        DataOutputStream(FileOutputStream(file).buffered()).use { out ->
            val dataBytes = pcm.size * 2
            out.writeBytes("RIFF"); out.writeIntLe(36 + dataBytes); out.writeBytes("WAVE")
            out.writeBytes("fmt "); out.writeIntLe(16); out.writeShortLe(1); out.writeShortLe(1)
            out.writeIntLe(RATE); out.writeIntLe(RATE * 2); out.writeShortLe(2); out.writeShortLe(16)
            out.writeBytes("data"); out.writeIntLe(dataBytes)
            pcm.forEach { out.writeShortLe(it.toInt()) }
        }
    }

    private fun DataOutputStream.writeIntLe(v: Int) {
        write(v and 0xff); write((v shr 8) and 0xff); write((v shr 16) and 0xff); write((v shr 24) and 0xff)
    }

    private fun DataOutputStream.writeShortLe(v: Int) {
        write(v and 0xff); write((v shr 8) and 0xff)
    }

    private companion object {
        const val RATE = 22_050
    }
}
