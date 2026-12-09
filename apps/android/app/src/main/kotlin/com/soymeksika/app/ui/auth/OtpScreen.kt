package com.soymeksika.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.soymeksika.app.data.model.VerifyResult
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.components.SoyTextButton
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val CODE_LENGTH = 6
private const val RESEND_SECONDS = 30
private const val LOCK_MILLIS = 10 * 60 * 1000L

sealed interface OtpError {
    data class WrongCode(val attemptsLeft: Int) : OtpError

    /** Locked out for 10 minutes. */
    data object TooManyAttempts : OtpError

    /** Resend failed: repository message, or "" for the generic error. */
    data class Message(val text: String) : OtpError
}

data class OtpUiState(
    /** 10 digits, without +52. */
    val phone: String,
    val code: String = "",
    val verifying: Boolean = false,
    val error: OtpError? = null,
    val resendInSeconds: Int = RESEND_SECONDS,
    val resending: Boolean = false,
) {
    val locked: Boolean get() = error == OtpError.TooManyAttempts
    val canVerify: Boolean get() = code.length == CODE_LENGTH && !verifying && !locked
}

class OtpViewModel(private val auth: AuthRepository, phone: String) : ViewModel() {
    private val _state = MutableStateFlow(OtpUiState(phone = phone))
    val state: StateFlow<OtpUiState> = _state.asStateFlow()

    private var countdown: Job? = null
    private var lock: Job? = null

    init {
        startCountdown()
    }

    fun onCodeChange(input: String) {
        val current = _state.value
        if (current.verifying || current.locked) return
        val code = input.filter(Char::isDigit).take(CODE_LENGTH)
        if (code == current.code) return
        _state.update { it.copy(code = code, error = null) }
        // Typing (or SMS autofill) of the last digit verifies right away.
        if (code.length == CODE_LENGTH) verify()
    }

    fun verify() {
        val current = _state.value
        if (!current.canVerify) return
        _state.update { it.copy(verifying = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.verifyCode(current.code)) {
                // The session moves to NeedsProfile and navigation leaves this screen; keep the spinner.
                VerifyResult.Ok -> Unit
                is VerifyResult.WrongCode -> _state.update { it.copy(verifying = false, error = OtpError.WrongCode(result.attemptsLeft)) }
                VerifyResult.TooManyAttempts -> {
                    _state.update { it.copy(verifying = false, code = "", error = OtpError.TooManyAttempts) }
                    startLock()
                }
            }
        }
    }

    fun resend() {
        val current = _state.value
        if (current.resendInSeconds > 0 || current.resending || current.locked) return
        _state.update { it.copy(resending = true, error = null) }
        viewModelScope.launch {
            auth.sendCode(current.phone)
                .onSuccess {
                    _state.update { it.copy(resending = false, code = "") }
                    startCountdown()
                }
                .onFailure { e -> _state.update { it.copy(resending = false, error = OtpError.Message(e.message.orEmpty())) } }
        }
    }

    private fun startCountdown() {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            for (seconds in RESEND_SECONDS downTo 0) {
                _state.update { it.copy(resendInSeconds = seconds) }
                if (seconds > 0) delay(1_000)
            }
        }
    }

    private fun startLock() {
        lock?.cancel()
        lock = viewModelScope.launch {
            delay(LOCK_MILLIS)
            _state.update { if (it.locked) it.copy(error = null) else it }
        }
    }
}

@Composable
internal fun OtpRouteContent(phone: String, onBack: () -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { OtpViewModel(container.auth, phone) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    OtpScreen(
        state = state,
        onBack = onBack,
        onCodeChange = viewModel::onCodeChange,
        onVerify = viewModel::verify,
        onResend = viewModel::resend,
    )
}

/** 1c · SMS code. */
@Composable
fun OtpScreen(
    state: OtpUiState,
    onBack: () -> Unit,
    onCodeChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = true,
) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            BackHeader(onBack = onBack)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AuthHeadline(stringResource(R.string.auth_otp_title))
                val phone = formatMxPhone(state.phone)
                FlowRow(verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(
                        rememberLinkedText(full = stringResource(R.string.auth_otp_sent_to, phone), links = emptyList(), boldParts = listOf(phone)),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        color = colors.textSoft,
                    )
                    SoyTextButton(stringResource(R.string.auth_otp_change), onClick = onBack)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CodeBoxes(
                    code = state.code,
                    isError = state.error is OtpError.WrongCode,
                    enabled = !state.locked,
                    readOnly = state.verifying,
                    autoFocus = autoFocus,
                    onCodeChange = onCodeChange,
                    onDone = onVerify,
                )
                when (val error = state.error) {
                    is OtpError.WrongCode -> ErrorLine(pluralStringResource(R.plurals.auth_otp_wrong_code, error.attemptsLeft, error.attemptsLeft))
                    OtpError.TooManyAttempts -> ErrorLine(stringResource(R.string.auth_otp_too_many))
                    is OtpError.Message -> ErrorLine(error.text.ifEmpty { stringResource(R.string.error_generic) })
                    null -> Unit
                }
            }
            if (!state.locked) ResendCard(state, onResend)
        }
        SoyButton(
            stringResource(R.string.auth_otp_verify),
            onClick = onVerify,
            enabled = state.canVerify,
            loading = state.verifying,
        )
    }
}

/** Six boxes over one hidden text field, so paste and SMS autofill fill them all at once. */
@Composable
private fun CodeBoxes(
    code: String,
    isError: Boolean,
    enabled: Boolean,
    readOnly: Boolean,
    autoFocus: Boolean,
    onCodeChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalSoyColors.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    if (autoFocus) {
        LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
    }
    val description = stringResource(R.string.auth_otp_code_cd)
    val boxShape = RoundedCornerShape(12.dp)
    val errorFill = colors.danger.copy(alpha = 0.12f)
    BasicTextField(
        value = code,
        onValueChange = onCodeChange,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                contentDescription = description
                contentType = ContentType.SmsOtpCode
            },
        enabled = enabled,
        readOnly = readOnly,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(CODE_LENGTH) { index ->
                    val active = focused && enabled && !readOnly && index == code.length
                    val (borderColor, borderWidth) = when {
                        isError -> colors.danger to 2.dp
                        active -> colors.rosa to 2.dp
                        else -> colors.locked to 1.5.dp
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 60.dp)
                            .background(if (isError) errorFill else colors.surface, boxShape)
                            .border(borderWidth, borderColor, boxShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            code.getOrNull(index)?.toString().orEmpty(),
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
                            color = colors.text,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun ResendCard(state: OtpUiState, onResend: () -> Unit) {
    val colors = LocalSoyColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, FieldShape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(R.string.auth_otp_not_received), style = MaterialTheme.typography.bodyMedium, color = colors.textSoft)
        val seconds = state.resendInSeconds
        when {
            state.resending -> ResendStatus(stringResource(R.string.auth_otp_resending))
            seconds > 0 -> ResendStatus(stringResource(R.string.auth_otp_resend_in, seconds / 60, seconds % 60))
            else -> SoyTextButton(stringResource(R.string.auth_otp_resend), onClick = onResend)
        }
    }
}

@Composable
private fun ResendStatus(text: String) {
    Text(
        text,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .padding(vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
        color = LocalSoyColors.current.muted,
    )
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun OtpEmptyPreview() {
    SoyPreview { OtpScreen(OtpUiState(phone = "5512345678", resendInSeconds = 24), {}, {}, {}, {}, autoFocus = false) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun OtpWrongCodePreview() {
    SoyPreview {
        OtpScreen(
            OtpUiState(phone = "5512345678", code = "481903", error = OtpError.WrongCode(2), resendInSeconds = 24),
            {}, {}, {}, {},
            autoFocus = false,
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun OtpVerifyingPreview() {
    SoyPreview { OtpScreen(OtpUiState(phone = "5512345678", code = "123456", verifying = true, resendInSeconds = 12), {}, {}, {}, {}, autoFocus = false) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun OtpResendPreview() {
    SoyPreview { OtpScreen(OtpUiState(phone = "5512345678", resendInSeconds = 0), {}, {}, {}, {}, autoFocus = false) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun OtpLockedPreview() {
    SoyPreview { OtpScreen(OtpUiState(phone = "5512345678", error = OtpError.TooManyAttempts), {}, {}, {}, {}, autoFocus = false) }
}
