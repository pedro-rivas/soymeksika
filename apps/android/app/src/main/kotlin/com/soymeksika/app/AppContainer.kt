package com.soymeksika.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.GameRepository
import com.soymeksika.app.data.RewardsRepository
import com.soymeksika.app.data.firebase.CurrentActivity
import com.soymeksika.app.data.firebase.FirebaseAuthRepository
import com.soymeksika.app.data.mock.MockBackend

/**
 * Manual dependency container. Sign-in is real Firebase phone auth when the app was built with
 * app/google-services.json (BuildConfig.FIREBASE_AUTH); everything else is still the mock until
 * the Next.js API exists. Screens and view models only see the interfaces.
 */
class AppContainer(context: Context, currentActivity: CurrentActivity) {
    private val backend = MockBackend()

    val auth: AuthRepository =
        if (BuildConfig.FIREBASE_AUTH) FirebaseAuthRepository(context, backend, currentActivity::get) else backend
    val events: EventRepository = backend
    val rewards: RewardsRepository = backend
    val game: GameRepository = backend
}

class SoyMeksikaApp : Application() {
    private val currentActivity = CurrentActivity()

    val container: AppContainer by lazy { AppContainer(this, currentActivity) }

    override fun onCreate() {
        super.onCreate()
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
