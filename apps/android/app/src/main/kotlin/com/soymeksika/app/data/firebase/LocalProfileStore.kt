package com.soymeksika.app.data.firebase

import android.content.Context
import androidx.core.content.edit

/**
 * Stand-in for the Supabase `profiles` row until the API exists: keeps the nickname, state and
 * notification choice per Firebase user on this device, so signing back in skips profile setup.
 */
class LocalProfileStore(context: Context) {
    data class Profile(val nickname: String, val state: String?, val notifications: Boolean)

    private val prefs = context.getSharedPreferences("profiles", Context.MODE_PRIVATE)

    fun load(uid: String): Profile? {
        val nickname = prefs.getString("$uid.nickname", null) ?: return null
        return Profile(
            nickname = nickname,
            state = prefs.getString("$uid.state", null),
            notifications = prefs.getBoolean("$uid.notifications", false),
        )
    }

    fun save(uid: String, profile: Profile) = prefs.edit {
        putString("$uid.nickname", profile.nickname)
        putString("$uid.state", profile.state)
        putBoolean("$uid.notifications", profile.notifications)
    }

    fun clear(uid: String) = prefs.edit {
        remove("$uid.nickname")
        remove("$uid.state")
        remove("$uid.notifications")
    }
}
