package com.soymeksika.app.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.ZoneId

/**
 * Official rounds a player may start without watching an ad: one free round per day (Mexico City
 * time), plus one for each rewarded ad watched to the end. Practice rounds never use credits.
 */
interface RoundCredits {
    /** Rounds left before an ad is needed (shown on the Home card). */
    val available: StateFlow<Int>

    /** Uses one credit; false when the player must watch an ad first. */
    fun take(): Boolean

    /** Gives a credit back (the round could not start). */
    fun refund()

    /** One more round, for a rewarded ad watched to the end. */
    fun grant()
}

/** Kept in memory only: the demo/mock build. */
class InMemoryRoundCredits(initial: Int = 1) : RoundCredits {
    private val credits = MutableStateFlow(initial)
    override val available: StateFlow<Int> = credits.asStateFlow()

    override fun take(): Boolean {
        if (credits.value <= 0) return false
        credits.value -= 1
        return true
    }

    override fun refund() {
        credits.value += 1
    }

    override fun grant() {
        credits.value += 1
    }
}

/**
 * Saved on the phone, so closing and reopening the app doesn't hand out new free rounds. Each new
 * day tops the balance up to at least one; rounds earned with ads and not yet used are kept.
 */
class StoredRoundCredits(context: Context, private val today: () -> LocalDate = { LocalDate.now(MEXICO_CITY) }) : RoundCredits {
    private val prefs = context.applicationContext.getSharedPreferences("round_credits", Context.MODE_PRIVATE)
    private val credits = MutableStateFlow(load())
    override val available: StateFlow<Int> = credits.asStateFlow()

    @Synchronized
    override fun take(): Boolean {
        val now = load()
        if (now <= 0) {
            credits.value = now
            return false
        }
        save(now - 1)
        return true
    }

    @Synchronized
    override fun refund() = save(load() + 1)

    @Synchronized
    override fun grant() = save(load() + 1)

    /** Today's balance, applying the daily free round the first time it's read on a new day. */
    private fun load(): Int {
        val day = today().toString()
        val stored = prefs.getInt(KEY_CREDITS, 1)
        if (prefs.getString(KEY_DAY, null) == day) return stored
        val topped = maxOf(stored, 1)
        prefs.edit {
            putString(KEY_DAY, day)
            putInt(KEY_CREDITS, topped)
        }
        return topped
    }

    private fun save(value: Int) {
        prefs.edit { putInt(KEY_CREDITS, value) }
        credits.value = value
    }

    /** Re-reads the balance, e.g. when the app comes back after midnight. */
    @Synchronized
    fun refresh() {
        credits.value = load()
    }

    private companion object {
        const val KEY_CREDITS = "credits"
        const val KEY_DAY = "day"
        val MEXICO_CITY: ZoneId = ZoneId.of("America/Mexico_City")
    }
}
