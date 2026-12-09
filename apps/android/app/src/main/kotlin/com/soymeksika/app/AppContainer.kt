package com.soymeksika.app

import android.app.Application
import android.content.Context
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.GameRepository
import com.soymeksika.app.data.RewardsRepository
import com.soymeksika.app.data.mock.MockBackend

/**
 * Manual dependency container. Swap the mock for real implementations (Clerk + the
 * Next.js API) here; screens and view models only see the interfaces.
 */
class AppContainer {
    private val backend = MockBackend()

    val auth: AuthRepository = backend
    val events: EventRepository = backend
    val rewards: RewardsRepository = backend
    val game: GameRepository = backend
}

class SoyMeksikaApp : Application() {
    val container: AppContainer by lazy { AppContainer() }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as SoyMeksikaApp).container
