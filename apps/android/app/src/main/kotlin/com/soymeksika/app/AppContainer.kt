package com.soymeksika.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.soymeksika.app.ads.AdMobGameRepository
import com.soymeksika.app.ads.RewardedAds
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
import com.soymeksika.app.data.firebase.FirestoreEvents
import com.soymeksika.app.data.firebase.FirestoreProfiles
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.soymeksika.app.data.firebase.ApiGameRepository
import com.soymeksika.app.data.mock.MockBackend
import com.soymeksika.app.push.Push
import com.soymeksika.app.push.PushTokens

/**
 * Manual dependency container. With app/google-services.json (BuildConfig.FIREBASE_ENABLED) the
 * app uses real Firebase phone sign-in, Analytics, Crashlytics and Cloud Messaging; game data is
 * scored by the Vercel API and events/rankings are read from Firestore. Screens and view models only see the interfaces.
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
    /** Events and rankings: live from Firestore with Firebase, else the mock. */
    val events: EventRepository = if (BuildConfig.FIREBASE_ENABLED) FirestoreEvents(backend.freeRounds) else backend
    val rewards: RewardsRepository = backend
    /** Perfil → Sonido y vibración. */
    val gameFeel = GameFeelSettings(context)

    /** Game sounds and music (generated on first use). */
    val sound: SoundFx by lazy { SoundFx(context) }

    /** AdMob rewarded ads (Google's test ads in debug builds). */
    val ads = RewardedAds(context, currentActivity, BuildConfig.ADMOB_REWARDED_ID)

    val game: GameRepository = AdMobGameRepository(
        inner = if (BuildConfig.FIREBASE_ENABLED) ApiGameRepository(backend, tracker) else backend,
        ads = ads,
        grantRound = backend::grantAdCredit,
    )
}

class SoyMeksikaApp : Application() {
    private val currentActivity = CurrentActivity()

    val container: AppContainer by lazy { AppContainer(this, currentActivity) }

    override fun onCreate() {
        super.onCreate()
        // Debug builds made with -Psoymeksika.emulatorHost: use the local Firebase emulators.
        // Must run before anything touches Auth or Firestore.
        if (BuildConfig.FIREBASE_ENABLED && BuildConfig.EMULATOR_HOST.isNotEmpty()) {
            FirebaseAuth.getInstance().useEmulator(BuildConfig.EMULATOR_HOST, 9099)
            FirebaseFirestore.getInstance(FirestoreProfiles.DATABASE).useEmulator(BuildConfig.EMULATOR_HOST, 8080)
        }
        if (BuildConfig.FIREBASE_ENABLED) {
            Push.createChannels(this)
            // Debug builds only: print this phone's FCM token so a developer can send it a test push.
            if (BuildConfig.DEBUG) PushTokens.logToken()
        }
        // Render and load the game sounds now, so they are ready before the first round.
        container.sound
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
