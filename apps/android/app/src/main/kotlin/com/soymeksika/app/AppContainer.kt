package com.soymeksika.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.soymeksika.app.analytics.FirebaseTracker
import com.soymeksika.app.analytics.NoopTracker
import com.soymeksika.app.analytics.Tracker
import com.soymeksika.app.audio.SoundFx
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.GameFeelSettings
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.GameRepository
import com.soymeksika.app.data.RewardsRepository
import com.soymeksika.app.data.firebase.CurrentActivity
import com.soymeksika.app.data.firebase.FirebaseAuthRepository
import com.soymeksika.app.data.firebase.ApiGameRepository
import com.soymeksika.app.data.mock.MockBackend
import com.soymeksika.app.push.Push

/**
 * Manual dependency container. With app/google-services.json (BuildConfig.FIREBASE_ENABLED) the
 * app uses real Firebase phone sign-in, Analytics, Crashlytics and Cloud Messaging; game data is
 * still the mock until the backend exists. Screens and view models only see the interfaces.
 */
class AppContainer(context: Context, currentActivity: CurrentActivity) {
    private val backend = MockBackend()

    val tracker: Tracker = if (BuildConfig.FIREBASE_ENABLED) FirebaseTracker(context) else NoopTracker

    val auth: AuthRepository =
        if (BuildConfig.FIREBASE_ENABLED) {
            FirebaseAuthRepository(context, backend, currentActivity::get, tracker, Push::setEventsSubscribed)
        } else {
            backend
        }
    val events: EventRepository = backend
    val rewards: RewardsRepository = backend
    /** Perfil → Sonido y vibración. */
    val gameFeel = GameFeelSettings(context)

    /** Game sounds and music (generated on first use). */
    val sound: SoundFx by lazy { SoundFx(context) }

    val game: GameRepository = if (BuildConfig.FIREBASE_ENABLED) ApiGameRepository(backend, tracker) else backend
}

class SoyMeksikaApp : Application() {
    private val currentActivity = CurrentActivity()

    val container: AppContainer by lazy { AppContainer(this, currentActivity) }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.FIREBASE_ENABLED) Push.createChannels(this)
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) = currentActivity.set(activity)

                override fun onActivityPaused(activity: Activity) {
                    if (currentActivity.get() === activity) currentActivity.set(null)
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = currentActivity.set(activity)

                override fun onActivityStarted(activity: Activity) = Unit

                override fun onActivityStopped(activity: Activity) = Unit

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

                override fun onActivityDestroyed(activity: Activity) {
                    if (currentActivity.get() === activity) currentActivity.set(null)
                }
            },
        )
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as SoyMeksikaApp).container
