package com.soymeksika.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.soymeksika.app.R
import com.soymeksika.app.appContainer
import com.soymeksika.app.ui.auth.OtpRoute
import com.soymeksika.app.ui.auth.PhoneRoute
import com.soymeksika.app.ui.auth.ProfileSetupRoute
import com.soymeksika.app.ui.auth.WelcomeRoute
import com.soymeksika.app.ui.events.EventDetailRoute
import com.soymeksika.app.ui.events.HomeRoute
import com.soymeksika.app.ui.game.GameRoute
import com.soymeksika.app.ui.profile.ProfileRoute
import com.soymeksika.app.ui.profile.RulesRoute
import com.soymeksika.app.ui.rewards.BadgeUnlockedRoute
import com.soymeksika.app.ui.rewards.EventEndedRoute
import com.soymeksika.app.ui.rewards.LeaderboardRoute
import com.soymeksika.app.ui.rewards.TrophyCaseRoute
import com.soymeksika.app.ui.theme.LocalSoyColors

@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val auth = LocalContext.current.appContainer.auth
    val session by auth.session.collectAsStateWithLifecycle()
    val backStack = rememberRouteBackStack(Route.Welcome)
    val navigator = remember(backStack) { Navigator(backStack) }

    // Sign-in state decides which flow is on screen (Navigation 3 conditional navigation recipe).
    LaunchedEffect(session) { navigator.onSessionChanged(session) }

    val showBottomBar = navigator.current?.isTopLevel == true
    val colors = LocalSoyColors.current

    Column(
        modifier
            .fillMaxSize()
            .background(colors.ground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        NavDisplay(
            backStack = backStack,
            onBack = { navigator.goBack() },
            modifier = Modifier
                .weight(1f)
                .then(
                    // Screens without the bar still keep clear of the gesture bar and the keyboard.
                    if (showBottomBar) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                ),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                // Sign-in
                entry<Route.Welcome> {
                    WelcomeRoute(
                        onContinue = { navigator.navigate(Route.PhoneEntry) },
                        onOpenRules = { navigator.navigate(Route.Rules) },
                    )
                }
                entry<Route.PhoneEntry> {
                    PhoneRoute(
                        onBack = navigator::goBack,
                        onCodeSent = { phone -> navigator.navigate(Route.OtpEntry(phone)) },
                    )
                }
                entry<Route.OtpEntry> { key ->
                    // On success the session moves to NeedsProfile and onSessionChanged takes over.
                    OtpRoute(phone = key.phone, onBack = navigator::goBack)
                }
                entry<Route.ProfileSetup> {
                    ProfileSetupRoute(onOpenRules = { navigator.navigate(Route.Rules) })
                }

                // Tabs
                entry<Route.Home> {
                    HomeRoute(
                        onPlay = { eventId -> navigator.navigate(Route.Game(eventId)) },
                        onPractice = { navigator.navigate(Route.Game(null)) },
                        onOpenEvent = { eventId -> navigator.navigate(Route.EventDetail(eventId)) },
                        onOpenLeaderboard = { eventId -> navigator.selectTab(Route.Ranking(eventId)) },
                        onOpenEventResults = { eventId -> navigator.navigate(Route.EventEnded(eventId)) },
                    )
                }
                entry<Route.Ranking> { key ->
                    LeaderboardRoute(
                        eventId = key.eventId,
                        onOpenEventResults = { eventId -> navigator.navigate(Route.EventEnded(eventId)) },
                    )
                }
                entry<Route.Profile> {
                    ProfileRoute(
                        onOpenTrophies = { navigator.navigate(Route.TrophyCase) },
                        onOpenEventHistory = { navigator.selectTab(Route.Ranking()) },
                        onOpenRules = { navigator.navigate(Route.Rules) },
                    )
                }

                // Events and game
                entry<Route.EventDetail> { key ->
                    EventDetailRoute(
                        eventId = key.eventId,
                        onBack = navigator::goBack,
                        onPlay = { navigator.navigate(Route.Game(key.eventId)) },
                        onOpenRules = { navigator.navigate(Route.Rules) },
                    )
                }
                entry<Route.Game> { key ->
                    GameRoute(
                        eventId = key.eventId,
                        onExit = navigator::goBack,
                        onOpenLeaderboard = { eventId -> navigator.selectTab(Route.Ranking(eventId)) },
                    )
                }

                // Results and rewards
                entry<Route.EventEnded> { key ->
                    EventEndedRoute(
                        eventId = key.eventId,
                        onBack = navigator::goBack,
                        onOpenBadge = { badgeId -> navigator.navigate(Route.BadgeUnlocked(badgeId)) },
                        onOpenLeaderboard = { navigator.selectTab(Route.Ranking(key.eventId)) },
                    )
                }
                entry<Route.BadgeUnlocked> { key ->
                    BadgeUnlockedRoute(
                        badgeId = key.badgeId,
                        onClose = navigator::goBack,
                        onOpenTrophies = { navigator.navigate(Route.TrophyCase) },
                    )
                }
                entry<Route.TrophyCase> {
                    TrophyCaseRoute(onBack = navigator::goBack)
                }
                entry<Route.Rules> {
                    RulesRoute(onBack = navigator::goBack)
                }
            },
        )

        if (showBottomBar) {
            BottomBar(current = navigator.current, onSelect = navigator::selectTab)
        }
    }
}

private data class Tab(val route: Route, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Route.Home, R.string.tab_home, Icons.Filled.Home),
    Tab(Route.Ranking(), R.string.tab_ranking, Icons.Filled.Star),
    Tab(Route.Profile, R.string.tab_profile, Icons.Filled.Person),
)

@Composable
private fun BottomBar(current: Route?, onSelect: (Route) -> Unit) {
    val colors = LocalSoyColors.current
    NavigationBar(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding(),
        containerColor = colors.surface,
        windowInsets = WindowInsets(0),
    ) {
        tabs.forEach { tab ->
            val selected = when (tab.route) {
                is Route.Ranking -> current is Route.Ranking
                else -> current == tab.route
            }
            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onSelect(tab.route) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(stringResource(tab.label)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.gold,
                    selectedTextColor = colors.gold,
                    indicatorColor = colors.surfaceHigh,
                    unselectedIconColor = colors.muted,
                    unselectedTextColor = colors.muted,
                ),
            )
        }
    }
}
