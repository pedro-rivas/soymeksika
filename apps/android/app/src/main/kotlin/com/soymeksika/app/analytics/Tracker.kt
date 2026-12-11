package com.soymeksika.app.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Product analytics and crash context in one place, so screens and view models never touch
 * Firebase directly. Never pass phone numbers or other personal data as parameters.
 */
interface Tracker {
    /** A screen became visible. [name] is the route name, e.g. "Home" or "Game". */
    fun screen(name: String)

    fun event(name: String, vararg params: Pair<String, Any>)

    /** Firebase uid after sign-in, null after sign-out. Links crashes and events to the account. */
    fun setUser(uid: String?)

    /** A handled error worth seeing in Crashlytics. */
    fun recordError(error: Throwable)
}

/** Event names. Funnel events let the console show where sign-in loses people. */
object Events {
    const val AUTH_GOOGLE_START = "auth_google_start"
    const val AUTH_GOOGLE_RESULT = "auth_google_result"
    const val AUTH_PHONE_SUBMITTED = "auth_phone_submitted"
    const val AUTH_CODE_SENT = "auth_code_sent"
    const val AUTH_CODE_FAILED = "auth_code_failed"
    const val AUTH_CODE_WRONG = "auth_code_wrong"
    const val AUTH_AUTO_VERIFIED = "auth_auto_verified"
    const val SIGN_UP = FirebaseAnalytics.Event.SIGN_UP
    const val LOGIN = FirebaseAnalytics.Event.LOGIN
    const val ROUND_START = "round_start"
    const val ROUND_END = "round_end"
    const val AD_RESULT = "ad_result"
    const val NOTIFICATIONS_CHANGED = "notifications_changed"
    const val ACCOUNT_DELETED = "account_deleted"
}

class FirebaseTracker(context: Context) : Tracker {
    private val analytics = FirebaseAnalytics.getInstance(context)
    private val crashlytics = FirebaseCrashlytics.getInstance()

    override fun screen(name: String) {
        analytics.logEvent(
            FirebaseAnalytics.Event.SCREEN_VIEW,
            Bundle().apply {
                putString(FirebaseAnalytics.Param.SCREEN_NAME, name)
                putString(FirebaseAnalytics.Param.SCREEN_CLASS, name)
            },
        )
        crashlytics.setCustomKey("screen", name)
    }

    override fun event(name: String, vararg params: Pair<String, Any>) {
        analytics.logEvent(name, bundleOf(params))
        crashlytics.log(name)
    }

    override fun setUser(uid: String?) {
        analytics.setUserId(uid)
        crashlytics.setUserId(uid.orEmpty())
    }

    override fun recordError(error: Throwable) = crashlytics.recordException(error)

    private fun bundleOf(params: Array<out Pair<String, Any>>) = Bundle().apply {
        params.forEach { (key, value) ->
            when (value) {
                is Int -> putLong(key, value.toLong())
                is Long -> putLong(key, value)
                is Double -> putDouble(key, value)
                is Boolean -> putString(key, value.toString())
                else -> putString(key, value.toString())
            }
        }
    }
}

/** Used when the app is built without Firebase config (mock demo builds). */
object NoopTracker : Tracker {
    override fun screen(name: String) = Unit

    override fun event(name: String, vararg params: Pair<String, Any>) = Unit

    override fun setUser(uid: String?) = Unit

    override fun recordError(error: Throwable) = Unit
}
