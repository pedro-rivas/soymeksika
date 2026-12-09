package com.soymeksika.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.runtime.serialization.NavKeySerializer
import com.soymeksika.app.data.model.Session

/**
 * The only place that changes the back stack. Screens get plain callbacks; the wiring in
 * AppNavigation turns them into calls here.
 */
class Navigator(val backStack: NavBackStack<Route>) {
    val current: Route? get() = backStack.lastOrNull()

    fun navigate(route: Route) {
        if (backStack.lastOrNull() == route) return
        backStack.add(route)
    }

    fun goBack() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }

    /** Bottom bar: Home is the root; the other tabs sit on top of it so Back returns Home. */
    fun selectTab(tab: Route) {
        require(tab.isTopLevel)
        backStack.clear()
        backStack.add(Route.Home)
        if (tab != Route.Home) backStack.add(tab)
    }

    /** Replace whatever is on screen with [route]. */
    fun resetTo(route: Route) {
        backStack.clear()
        backStack.add(route)
    }

    /** Conditional navigation: keep the back stack consistent with the sign-in state. */
    fun onSessionChanged(session: Session) {
        val top = current
        when (session) {
            Session.SignedOut -> if (top == null || !top.isAuth || top == Route.ProfileSetup) resetTo(Route.Welcome)
            is Session.NeedsProfile -> if (top != Route.ProfileSetup) resetTo(Route.ProfileSetup)
            is Session.SignedIn -> if (top == null || top.isAuth) resetTo(Route.Home)
        }
    }
}

/** Back stack that survives configuration changes and process death. */
@Composable
fun rememberRouteBackStack(vararg initial: Route): NavBackStack<Route> = rememberSerializable(
    serializer = NavBackStackSerializer(elementSerializer = NavKeySerializer()),
) {
    NavBackStack(*initial)
}
