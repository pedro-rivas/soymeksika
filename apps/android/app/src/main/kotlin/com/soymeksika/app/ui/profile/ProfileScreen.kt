package com.soymeksika.app.ui.profile

import com.soymeksika.app.ui.components.rememberNotificationPermission
import com.soymeksika.app.ui.components.formatCount
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soymeksika.app.BuildConfig
import com.soymeksika.app.R
import com.soymeksika.app.appContainer
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.firebase.AccountDeletionException
import com.soymeksika.app.data.mock.DemoSettings
import com.soymeksika.app.data.model.Player
import com.soymeksika.app.data.model.Session
import com.soymeksika.app.ui.auth.SoyLinks
import com.soymeksika.app.ui.components.LoadingBox
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.StatTile
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ProfileDialog { SignOut, DeleteAccount }

data class DemoState(
    val home: DemoSettings.HomeScenario,
    val ad: DemoSettings.AdScenario,
    val round: DemoSettings.RoundScenario,
)

data class ProfileUiState(
    /** Null while the session is not signed in (for example right after signing out). */
    val player: Player?,
    val dialog: ProfileDialog? = null,
    /** Sign-out or deletion in progress. */
    val working: Boolean = false,
    /** Why the last confirmed action failed (e.g. no connection while deleting the account). */
    val error: String? = null,
    val demo: DemoState,
)

class ProfileViewModel(private val auth: AuthRepository) : ViewModel() {
    private val dialog = MutableStateFlow<ProfileDialog?>(null)
    private val working = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)

    private val demo = combine(DemoSettings.home, DemoSettings.ad, DemoSettings.round, ::DemoState)

    val state: StateFlow<ProfileUiState> = combine(auth.session, dialog, working, error, demo) { session, dialog, working, error, demo ->
        ProfileUiState(player = (session as? Session.SignedIn)?.player, dialog = dialog, working = working, error = error, demo = demo)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ProfileUiState(
            player = (auth.session.value as? Session.SignedIn)?.player,
            demo = DemoState(DemoSettings.home.value, DemoSettings.ad.value, DemoSettings.round.value),
        ),
    )

    fun setNotifications(enabled: Boolean) {
        viewModelScope.launch { auth.setNotifications(enabled) }
    }

    fun showDialog(which: ProfileDialog) {
        error.value = null
        dialog.value = which
    }

    fun dismissDialog() {
        if (!working.value) {
            dialog.value = null
            error.value = null
        }
    }

    /** Runs the confirmed action. The session then flips to SignedOut and navigation leaves. */
    fun confirmDialog() {
        val which = dialog.value ?: return
        if (working.value) return
        working.value = true
        error.value = null
        viewModelScope.launch {
            try {
                when (which) {
                    ProfileDialog.SignOut -> auth.signOut()
                    ProfileDialog.DeleteAccount -> auth.deleteAccount()
                }
                dialog.value = null
            } catch (e: AccountDeletionException) {
                // Still signed in: the dialog stays open and says what went wrong.
                error.value = e.message
            } finally {
                working.value = false
            }
        }
    }

    fun setDemoHome(value: DemoSettings.HomeScenario) {
        DemoSettings.home.value = value
    }

    fun setDemoAd(value: DemoSettings.AdScenario) {
        DemoSettings.ad.value = value
    }

    fun setDemoRound(value: DemoSettings.RoundScenario) {
        DemoSettings.round.value = value
    }
}

@Composable
internal fun ProfileRouteContent(
    onOpenTrophies: () -> Unit,
    onOpenEventHistory: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenSoundSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val container = context.appContainer
    val viewModel = viewModel { ProfileViewModel(container.auth) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val noAppMessage = stringResource(R.string.profile_no_app)
    val requestNotifications = rememberNotificationPermission()

    ProfileScreen(
        state = state,
        showDemo = BuildConfig.DEBUG,
        actions = ProfileActions(
            onOpenTrophies = onOpenTrophies,
            onOpenEventHistory = onOpenEventHistory,
            onOpenHallOfFame = onOpenTrophies,
            onOpenRules = onOpenRules,
            onOpenSoundSettings = onOpenSoundSettings,
            onOpenUrl = { url ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, noAppMessage, Toast.LENGTH_SHORT).show()
                }
            },
            onNotificationsChange = { enabled ->
                if (enabled) requestNotifications(viewModel::setNotifications) else viewModel.setNotifications(false)
            },
            onShowDialog = viewModel::showDialog,
            onDismissDialog = viewModel::dismissDialog,
            onConfirmDialog = viewModel::confirmDialog,
            onDemoHome = viewModel::setDemoHome,
            onDemoAd = viewModel::setDemoAd,
            onDemoRound = viewModel::setDemoRound,
        ),
    )
}

/** Everything the profile screen can ask for. */
class ProfileActions(
    val onOpenTrophies: () -> Unit = {},
    val onOpenEventHistory: () -> Unit = {},
    val onOpenHallOfFame: () -> Unit = {},
    val onOpenRules: () -> Unit = {},
    val onOpenSoundSettings: () -> Unit = {},
    val onOpenUrl: (String) -> Unit = {},
    val onNotificationsChange: (Boolean) -> Unit = {},
    val onShowDialog: (ProfileDialog) -> Unit = {},
    val onDismissDialog: () -> Unit = {},
    val onConfirmDialog: () -> Unit = {},
    val onDemoHome: (DemoSettings.HomeScenario) -> Unit = {},
    val onDemoAd: (DemoSettings.AdScenario) -> Unit = {},
    val onDemoRound: (DemoSettings.RoundScenario) -> Unit = {},
)

/** 5a · Profile tab. */
@Composable
fun ProfileScreen(state: ProfileUiState, showDemo: Boolean, actions: ProfileActions, modifier: Modifier = Modifier) {
    val player = state.player
    if (player == null) {
        LoadingBox(modifier)
        return
    }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ProfileHeader(player)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(stringResource(R.string.profile_stat_record), formatCount(player.record), Modifier.weight(1f))
            StatTile(stringResource(R.string.profile_stat_events), "${player.eventsPlayed}", Modifier.weight(1f))
            StatTile(stringResource(R.string.profile_stat_trophies), "${player.trophies}", Modifier.weight(1f))
        }

        RowGroup {
            NavRow(
                title = stringResource(R.string.profile_my_trophies),
                trailing = if (player.newBadges > 0) pluralStringResource(R.plurals.profile_new_badges, player.newBadges, player.newBadges) else null,
                trailingColor = LocalSoyColors.current.gold,
                onClick = actions.onOpenTrophies,
            )
            RowDivider()
            NavRow(stringResource(R.string.profile_history), trailing = "${player.eventsPlayed}", onClick = actions.onOpenEventHistory)
            RowDivider()
            NavRow(stringResource(R.string.profile_hall_of_fame), trailing = stringResource(R.string.profile_hall_of_fame_value), onClick = actions.onOpenHallOfFame)
            RowDivider()
            SwitchRow(stringResource(R.string.profile_notifications), checked = player.notificationsOn, onCheckedChange = actions.onNotificationsChange)
            RowDivider()
            NavRow(stringResource(R.string.profile_sound), onClick = actions.onOpenSoundSettings)
        }

        RowGroup {
            NavRow(stringResource(R.string.profile_rules), onClick = actions.onOpenRules, minHeight = 50)
            RowDivider()
            NavRow(stringResource(R.string.profile_privacy), onClick = { actions.onOpenUrl(SoyLinks.PRIVACY) }, minHeight = 50)
            RowDivider()
            NavRow(stringResource(R.string.profile_help), onClick = { actions.onOpenUrl(SoyLinks.HELP) }, minHeight = 50)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val colors = LocalSoyColors.current
            AccountButton(stringResource(R.string.profile_sign_out), colors.text) { actions.onShowDialog(ProfileDialog.SignOut) }
            AccountButton(stringResource(R.string.profile_delete), colors.danger) { actions.onShowDialog(ProfileDialog.DeleteAccount) }
        }

        if (showDemo) {
            Spacer(Modifier.height(8.dp))
            DemoModeSection(state.demo, actions)
        }
    }

    when (state.dialog) {
        ProfileDialog.SignOut -> ConfirmDialog(
            title = stringResource(R.string.profile_sign_out_title),
            body = stringResource(R.string.profile_sign_out_body),
            confirm = stringResource(R.string.profile_sign_out_confirm),
            destructive = false,
            working = state.working,
            onConfirm = actions.onConfirmDialog,
            onDismiss = actions.onDismissDialog,
        )
        ProfileDialog.DeleteAccount -> ConfirmDialog(
            title = stringResource(R.string.profile_delete_title),
            body = stringResource(R.string.profile_delete_body),
            confirm = stringResource(R.string.profile_delete_confirm),
            destructive = true,
            working = state.working,
            error = state.error,
            onConfirm = actions.onConfirmDialog,
            onDismiss = actions.onDismissDialog,
        )
        null -> Unit
    }
}

@Composable
private fun ProfileHeader(player: Player) {
    val colors = LocalSoyColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .size(60.dp)
                .background(colors.rosa, CircleShape)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            Text(initialsOf(player.nickname), style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp), color = Color.White)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                player.nickname,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(player.accountLabel, player.state).joinToString(" · ")
            Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = colors.muted)
        }
    }
}

/** "taquero_veloz" → "TV", "dedos" → "DE". */
internal fun initialsOf(nickname: String): String {
    val parts = nickname.split('_', '-', ' ', '.').filter { it.isNotEmpty() }
    val initials = when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}"
        parts.size == 1 -> parts[0].take(2)
        else -> "?"
    }
    return initials.uppercase()
}

@Composable
private fun RowGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(LocalSoyColors.current.surface, RoundedCornerShape(16.dp)),
        content = content,
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(thickness = 1.dp, color = LocalSoyColors.current.surfaceHigh)
}

@Composable
private fun NavRow(
    title: String,
    onClick: () -> Unit,
    trailing: String? = null,
    trailingColor: Color = LocalSoyColors.current.muted,
    minHeight: Int = 54,
) {
    val colors = LocalSoyColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = colors.text)
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = trailingColor)
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalSoyColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = colors.text)
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.rosa,
                checkedBorderColor = colors.rosa,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.surfaceHigh,
                uncheckedBorderColor = colors.locked,
            ),
        )
    }
}

@Composable
private fun AccountButton(text: String, color: Color, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = color)
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    destructive: Boolean,
    working: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    error: String? = null,
) {
    val colors = LocalSoyColors.current
    val confirmColor = if (destructive) colors.danger else colors.rosaLight
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (destructive) {
            { Icon(Icons.Filled.Warning, contentDescription = null, tint = colors.danger) }
        } else {
            null
        },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(body, style = MaterialTheme.typography.bodyMedium)
                if (error != null) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.danger,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !working, modifier = Modifier.heightIn(min = 48.dp)) {
                if (working) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = confirmColor, strokeWidth = 2.dp)
                } else {
                    Text(confirm, color = confirmColor, style = MaterialTheme.typography.titleSmall)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !working, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.profile_cancel), color = colors.textSoft, style = MaterialTheme.typography.titleSmall)
            }
        },
        containerColor = colors.surface,
        titleContentColor = colors.text,
        textContentColor = colors.textSoft,
    )
}

private val previewPlayer = Player(
    id = "me",
    nickname = "taquero_veloz",
    accountLabel = "+52 •• •••• 5678",
    state = "Jalisco",
    record = 118,
    eventsPlayed = 4,
    trophies = 3,
    newBadges = 1,
    notificationsOn = true,
)

private val previewDemo = DemoState(DemoSettings.HomeScenario.LIVE, DemoSettings.AdScenario.REWARDED, DemoSettings.RoundScenario.ACCEPTED)

@Preview(widthDp = 390, heightDp = 768)
@Composable
private fun ProfilePreview() {
    SoyPreview { ProfileScreen(ProfileUiState(previewPlayer, demo = previewDemo), showDemo = false, actions = ProfileActions()) }
}

@Preview(widthDp = 390, heightDp = 1300)
@Composable
private fun ProfileDemoPreview() {
    SoyPreview {
        ProfileScreen(
            ProfileUiState(previewPlayer.copy(newBadges = 0, state = null, notificationsOn = false), demo = previewDemo),
            showDemo = true,
            actions = ProfileActions(),
        )
    }
}

@Preview(widthDp = 390, heightDp = 768)
@Composable
private fun ProfileSignOutPreview() {
    SoyPreview { ProfileScreen(ProfileUiState(previewPlayer, ProfileDialog.SignOut, demo = previewDemo), showDemo = false, actions = ProfileActions()) }
}

@Preview(widthDp = 390, heightDp = 768)
@Composable
private fun ProfileDeletePreview() {
    SoyPreview { ProfileScreen(ProfileUiState(previewPlayer, ProfileDialog.DeleteAccount, demo = previewDemo), showDemo = false, actions = ProfileActions()) }
}
