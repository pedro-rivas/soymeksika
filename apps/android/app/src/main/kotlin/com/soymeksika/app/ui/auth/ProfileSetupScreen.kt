package com.soymeksika.app.ui.auth

import com.soymeksika.app.ui.components.rememberNotificationPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soymeksika.app.R
import com.soymeksika.app.appContainer
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.model.MxState
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

private const val NICK_MIN = 3
private const val NICK_MAX = 20
private const val CHECK_DEBOUNCE_MS = 400L
/** Same as firestore.rules: Latin letters, lower-case ñ and accented vowels, digits, underscore. */
private val NickChars = Regex("[A-Za-z0-9_ñáéíóúü]*")

/** Names nobody may take (firestore.rules refuses them too). */
private val ReservedNicknames = setOf(
    "admin", "administrador", "administracion", "administración", "soymeksika", "soy_meksika",
    "moderador", "moderacion", "moderación", "mod", "soporte", "support", "oficial", "staff",
    "sistema", "system", "root", "jugador", "jugador_eliminado", "eliminado",
)

enum class NicknameStatus { Empty, TooShort, InvalidChars, Checking, Available, Taken, CheckFailed }

data class ProfileSetupUiState(
    val nickname: String = "",
    val nicknameStatus: NicknameStatus = NicknameStatus.Empty,
    val state: MxState? = null,
    val isAdult: Boolean = false,
    val acceptedRules: Boolean = false,
    val notifications: Boolean = false,
    val submitting: Boolean = false,
    /** Repository message, or "" for the generic error. */
    val error: String? = null,
) {
    val canSubmit: Boolean
        get() = nicknameStatus == NicknameStatus.Available && isAdult && acceptedRules && !submitting
}

class ProfileSetupViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(ProfileSetupUiState())
    val state: StateFlow<ProfileSetupUiState> = _state.asStateFlow()

    private var check: Job? = null

    fun onNicknameChange(input: String) {
        val nickname = input.trim().take(NICK_MAX)
        if (nickname == _state.value.nickname) return
        val localStatus = when {
            nickname.isEmpty() -> NicknameStatus.Empty
            !NickChars.matches(nickname) -> NicknameStatus.InvalidChars
            nickname.length < NICK_MIN -> NicknameStatus.TooShort
            nickname.lowercase(Locale.ROOT) in ReservedNicknames -> NicknameStatus.Taken
            else -> NicknameStatus.Checking
        }
        _state.update { it.copy(nickname = nickname, nicknameStatus = localStatus, error = null) }
        check?.cancel()
        if (localStatus != NicknameStatus.Checking) return
        // Debounced: only the last value typed is checked against the server.
        check = viewModelScope.launch {
            delay(CHECK_DEBOUNCE_MS)
            val status = runCatching { auth.isNicknameAvailable(nickname) }
                .fold(onSuccess = { if (it) NicknameStatus.Available else NicknameStatus.Taken }, onFailure = { NicknameStatus.CheckFailed })
            _state.update { if (it.nickname == nickname) it.copy(nicknameStatus = status) else it }
        }
    }

    fun onStateChange(state: MxState?) = _state.update { it.copy(state = state) }

    fun onAdultChange(checked: Boolean) = _state.update { it.copy(isAdult = checked) }

    fun onAcceptRulesChange(checked: Boolean) = _state.update { it.copy(acceptedRules = checked) }

    fun onNotificationsChange(checked: Boolean) = _state.update { it.copy(notifications = checked) }

    fun submit() {
        val current = _state.value
        if (!current.canSubmit) return
        _state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            // On success the session becomes SignedIn and navigation leaves this screen.
            auth.completeProfile(current.nickname, current.state, current.notifications)
                .onFailure { e -> _state.update { it.copy(submitting = false, error = e.message.orEmpty()) } }
        }
    }
}

@Composable
internal fun ProfileSetupRouteContent(onOpenRules: () -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { ProfileSetupViewModel(container.auth) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val requestNotifications = rememberNotificationPermission()
    ProfileSetupScreen(
        state = state,
        onNicknameChange = viewModel::onNicknameChange,
        onStateChange = viewModel::onStateChange,
        onAdultChange = viewModel::onAdultChange,
        onAcceptRulesChange = viewModel::onAcceptRulesChange,
        onNotificationsChange = { checked ->
            if (checked) requestNotifications(viewModel::onNotificationsChange) else viewModel.onNotificationsChange(false)
        },
        onOpenRules = onOpenRules,
        onSubmit = viewModel::submit,
    )
}

/** 1d · Nickname, state and consents. */
@Composable
fun ProfileSetupScreen(
    state: ProfileSetupUiState,
    onNicknameChange: (String) -> Unit,
    onStateChange: (MxState?) -> Unit,
    onAdultChange: (Boolean) -> Unit,
    onAcceptRulesChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onOpenRules: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.auth_setup_eyebrow).uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
                    color = colors.rosaLight,
                )
                AuthHeadline(stringResource(R.string.auth_setup_title))
            }
            NicknameField(state, onNicknameChange)
            StatePicker(state.state, onStateChange)
            ConsentCard(state, onAdultChange, onAcceptRulesChange, onNotificationsChange, onOpenRules)
        }
        state.error?.let { ErrorLine(it.ifEmpty { stringResource(R.string.error_generic) }) }
        SoyButton(
            stringResource(R.string.auth_setup_start),
            onClick = onSubmit,
            enabled = state.canSubmit,
            loading = state.submitting,
        )
    }
}

@Composable
private fun NicknameField(state: ProfileSetupUiState, onNicknameChange: (String) -> Unit) {
    val colors = LocalSoyColors.current
    val label = stringResource(R.string.auth_setup_nick_label)
    val status = state.nicknameStatus
    val isError = status == NicknameStatus.Taken || status == NicknameStatus.InvalidChars
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label)
        OutlinedTextField(
            value = state.nickname,
            onValueChange = onNicknameChange,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = label
                    contentType = ContentType.NewUsername
                },
            readOnly = state.submitting,
            textStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
            isError = isError,
            trailingIcon = if (status == NicknameStatus.Checking) {
                { CircularProgressIndicator(Modifier.size(20.dp), color = colors.muted, strokeWidth = 2.dp) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next,
            ),
            singleLine = true,
            shape = FieldShape,
            colors = soyFieldColors(accent = if (status == NicknameStatus.Available) colors.green else null),
        )
        val (message, color) = when (status) {
            NicknameStatus.Empty -> stringResource(R.string.auth_setup_nick_rules) to colors.muted
            NicknameStatus.TooShort -> stringResource(R.string.auth_setup_nick_too_short) to colors.textSoft
            NicknameStatus.InvalidChars -> stringResource(R.string.auth_setup_nick_bad_chars) to colors.danger
            NicknameStatus.Checking -> stringResource(R.string.auth_setup_nick_checking) to colors.muted
            NicknameStatus.Available -> stringResource(R.string.auth_setup_nick_available) to colors.green
            NicknameStatus.Taken -> stringResource(R.string.auth_setup_nick_taken) to colors.danger
            NicknameStatus.CheckFailed -> stringResource(R.string.auth_setup_nick_check_failed) to colors.danger
        }
        Text(
            message,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatePicker(selected: MxState?, onStateChange: (MxState?) -> Unit) {
    val colors = LocalSoyColors.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.auth_setup_state_label)
    val none = stringResource(R.string.auth_setup_state_none)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label)
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
            OutlinedTextField(
                value = selected?.label.orEmpty(),
                onValueChange = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .semantics { contentDescription = label },
                readOnly = true,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                placeholder = { Text(stringResource(R.string.auth_setup_state_placeholder), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = FieldShape,
                colors = soyFieldColors(),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = colors.surfaceHigh,
            ) {
                DropdownMenuItem(
                    text = { Text(none, color = colors.textSoft) },
                    onClick = {
                        onStateChange(null)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
                MxState.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label, color = if (option == selected) colors.gold else colors.text) },
                        onClick = {
                            onStateChange(option)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }
        Text(stringResource(R.string.auth_setup_state_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun ConsentCard(
    state: ProfileSetupUiState,
    onAdultChange: (Boolean) -> Unit,
    onAcceptRulesChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onOpenRules: () -> Unit,
) {
    val colors = LocalSoyColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, FieldShape)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        ConsentRow(checked = state.isAdult, onCheckedChange = onAdultChange) {
            ConsentText(stringResource(R.string.auth_setup_age))
        }
        // The links inside this sentence need their own taps, so only the box toggles.
        val rules = stringResource(R.string.auth_link_rules)
        val privacy = stringResource(R.string.auth_link_privacy)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = state.acceptedRules, onCheckedChange = onAcceptRulesChange, colors = soyCheckboxColors())
            Text(
                rememberLinkedText(
                    full = stringResource(R.string.auth_setup_accept, rules, privacy),
                    links = listOf(InlineLink.Action(rules, onOpenRules), InlineLink.Url(privacy, SoyLinks.PRIVACY)),
                ),
                modifier = Modifier.padding(end = 12.dp, top = 12.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = colors.text,
            )
        }
        ConsentRow(checked = state.notifications, onCheckedChange = onNotificationsChange) {
            ConsentText(stringResource(R.string.auth_setup_notify))
        }
    }
}

@Composable
private fun ConsentRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp), colors = soyCheckboxColors())
        content()
    }
}

@Composable
private fun ConsentText(text: String) {
    Text(
        text,
        modifier = Modifier.padding(end = 12.dp, top = 12.dp, bottom = 12.dp),
        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
        color = LocalSoyColors.current.text,
    )
}

@Composable
private fun soyCheckboxColors() = LocalSoyColors.current.let { colors ->
    CheckboxDefaults.colors(checkedColor = colors.rosa, uncheckedColor = colors.muted, checkmarkColor = Color.White)
}

private val previewFilled = ProfileSetupUiState(
    nickname = "taquero_veloz",
    nicknameStatus = NicknameStatus.Available,
    state = MxState.JAL,
    isAdult = true,
    acceptedRules = true,
)

@Composable
private fun SetupPreview(state: ProfileSetupUiState) {
    SoyPreview { ProfileSetupScreen(state, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SetupReadyPreview() = SetupPreview(previewFilled)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SetupEmptyPreview() = SetupPreview(ProfileSetupUiState())

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SetupCheckingPreview() = SetupPreview(ProfileSetupUiState(nickname = "taquero", nicknameStatus = NicknameStatus.Checking))

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SetupTakenPreview() = SetupPreview(previewFilled.copy(nickname = "dedos_de_oro", nicknameStatus = NicknameStatus.Taken))

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SetupInvalidPreview() = SetupPreview(ProfileSetupUiState(nickname = "taco loco", nicknameStatus = NicknameStatus.InvalidChars))

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SetupSubmittingPreview() = SetupPreview(previewFilled.copy(submitting = true))
