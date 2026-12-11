package com.soymeksika.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.Session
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
import com.soymeksika.app.ui.profile.SoundSettingsRoute
import com.soymeksika.app.ui.rewards.BadgeUnlockedRoute
import com.soymeksika.app.ui.rewards.EventEndedRoute
import com.soymeksika.app.ui.rewards.EventHistoryRoute
import com.soymeksika.app.ui.rewards.LeaderboardRoute
import com.soymeksika.app.ui.rewards.PlayerScoresRoute
import com.soymeksika.app.ui.rewards.TrophyCaseRoute
import com.soymeksika.app.ui.theme.LocalSoyColors

@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val auth = LocalContext.current.appContainer.auth
    val session by auth.session.collectAsStateWithLifecycle()
    // Start where the saved session says, so a signed-in player never sees Welcome flash by.
    val backStack = rememberRouteBackStack(initialRoute(session))
    val navigator = remember(backStack) { Navigator(backStack) }

    // Sign-in state decides which flow is on screen (Navigation 3 conditional navigation recipe).
    LaunchedEffect(session) { navigator.onSessionChanged(session) }

    // One screen_view per destination (Analytics) and the current screen on crash reports.
    val tracker = LocalContext.current.appContainer.tracker
    val screenName = navigator.current?.let { it::class.simpleName }
    // Also re-sent on resume, so events after Google's or Android's own screens keep the right screen.
    LifecycleResumeEffect(screenName) {
        if (screenName != null) tracker.screen(screenName)
        onPauseOrDispose { }
    }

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
                        showPast = key.showPast,
                        onOpenEventResults = { eventId -> navigator.navigate(Route.EventEnded(eventId)) },
                        onOpenPlayer = { eventId, playerId -> navigator.navigate(Route.PlayerScores(eventId, playerId)) },
                    )
                }
                entry<Route.Profile> {
                    ProfileRoute(
                        onOpenTrophies = { navigator.navigate(Route.TrophyCase) },
                        onOpenEventHistory = { navigator.navigate(Route.EventHistory) },
                        onOpenRules = { navigator.navigate(Route.Rules) },
                        onOpenSoundSettings = { navigator.navigate(Route.SoundSettings) },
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
                        // Pushed, so Back returns to the results instead of Home.
                        onOpenLeaderboard = { navigator.navigate(Route.Ranking(key.eventId)) },
                    )
                }
                entry<Route.BadgeUnlocked> { key ->
                    BadgeUnlockedRoute(
                        badgeId = key.badgeId,
                        onClose = navigator::goBack,
                        onOpenTrophies = { navigator.navigate(Route.TrophyCase) },
                    )
                }
                entry<Route.PlayerScores> { key ->
                    PlayerScoresRoute(eventId = key.eventId, playerId = key.playerId, onBack = navigator::goBack)
                }
                entry<Route.EventHistory> {
                    EventHistoryRoute(
                        onBack = navigator::goBack,
                        onOpen = { played ->
                            // A live event opens its live ranking; a finished one, its results.
                            if (played.event.status == EventStatus.LIVE) {
                                navigator.navigate(Route.Ranking(played.event.id))
                            } else {
                                navigator.navigate(Route.EventEnded(played.event.id))
                            }
                        },
                    )
                }
                entry<Route.TrophyCase> {
                    TrophyCaseRoute(onBack = navigator::goBack)
                }
                entry<Route.SoundSettings> {
                    SoundSettingsRoute(onBack = navigator::goBack)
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

private fun initialRoute(session: Session): Route = when (session) {
    Session.SignedOut -> Route.Welcome
    is Session.NeedsProfile -> Route.ProfileSetup
    is Session.SignedIn -> Route.Home
}

private data class Tab(val route: Route, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Route.Home, R.string.tab_home, NavIcons.Home),
    Tab(Route.Ranking(), R.string.tab_ranking, NavIcons.Ranking),
    Tab(Route.Profile, R.string.tab_profile, NavIcons.Profile),
)

/** Bottom bar as in the design: outline icons, pink label for the current tab, no pill. */
@Composable
private fun BottomBar(current: Route?, onSelect: (Route) -> Unit) {
    val colors = LocalSoyColors.current
    Column(Modifier.fillMaxWidth().background(colors.chrome).navigationBarsPadding()) {
        HorizontalDivider(color = colors.surfaceHigh)
        Row(Modifier.fillMaxWidth().height(76.dp).selectableGroup()) {
            tabs.forEach { tab ->
                val selected = when (tab.route) {
                    is Route.Ranking -> current is Route.Ranking
                    else -> current == tab.route
                }
                val tint = if (selected) colors.rosaLight else colors.muted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = selected, role = Role.Tab, onClick = { if (!selected) onSelect(tab.route) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    Text(
                        stringResource(tab.label),
                        color = tint,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}
