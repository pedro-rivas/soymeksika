package com.soymeksika.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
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
import com.soymeksika.app.ui.components.BackHeader
import com.soymeksika.app.ui.components.SoyButton
import com.soymeksika.app.ui.components.SoyPreview
import com.soymeksika.app.ui.theme.LocalSoyColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PhoneUiState(
    /** Up to 10 digits, without +52. */
    val digits: String = "",
    val sending: Boolean = false,
    /** Message from the repository, or "" for the generic error. Null when there is no error. */
    val error: String? = null,
    /** Set once the code was sent; the route navigates and then clears it. */
    val codeSentTo: String? = null,
) {
    val isValid: Boolean get() = digits.length == PHONE_LENGTH
}

private const val PHONE_LENGTH = 10

class PhoneViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(PhoneUiState())
    val state: StateFlow<PhoneUiState> = _state.asStateFlow()

    fun onDigitsChange(input: String) {
        var digits = input.filter(Char::isDigit)
        // Pasted or autofilled with the country code: "+52 55 1234 5678".
        if (digits.length == PHONE_LENGTH + 2 && digits.startsWith("52")) digits = digits.drop(2)
        _state.update { it.copy(digits = digits.take(PHONE_LENGTH), error = null) }
    }

    fun send() {
        val current = _state.value
        if (!current.isValid || current.sending) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            auth.sendCode(current.digits)
                .onSuccess { _state.update { it.copy(sending = false, codeSentTo = current.digits) } }
                .onFailure { e -> _state.update { it.copy(sending = false, error = e.message.orEmpty()) } }
        }
    }

    fun onCodeSentHandled() = _state.update { it.copy(codeSentTo = null) }
}

@Composable
internal fun PhoneRouteContent(onBack: () -> Unit, onCodeSent: (phone: String) -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { PhoneViewModel(container.auth) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    val sentTo = state.codeSentTo
    LaunchedEffect(sentTo) {
        if (sentTo != null) {
            onCodeSent(sentTo)
            viewModel.onCodeSentHandled()
        }
    }

    PhoneScreen(
        state = state,
        onBack = onBack,
        onDigitsChange = viewModel::onDigitsChange,
        onSend = viewModel::send,
    )
}

/** 1b · Phone number. */
@Composable
fun PhoneScreen(
    state: PhoneUiState,
    onBack: () -> Unit,
    onDigitsChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSoyColors.current
    Column(
        modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Scrolls when the keyboard leaves little room; the button below stays pinned above it.
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            BackHeader(onBack = onBack)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AuthHeadline(stringResource(R.string.auth_phone_title))
                Text(stringResource(R.string.auth_phone_body), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), color = colors.textSoft)
            }
            PhoneField(state = state, onDigitsChange = onDigitsChange, onSend = onSend)
        }
        InfoNote(Icons.Filled.Lock, stringResource(R.string.auth_phone_privacy_note))
        SoyButton(
            stringResource(R.string.auth_phone_send),
            onClick = onSend,
            enabled = state.isValid,
            loading = state.sending,
        )
    }
}

@Composable
private fun PhoneField(state: PhoneUiState, onDigitsChange: (String) -> Unit, onSend: () -> Unit) {
    val colors = LocalSoyColors.current
    val label = stringResource(R.string.auth_phone_label)
    val countryDescription = stringResource(R.string.auth_phone_country_cd)
    val error = state.error
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Only Mexican numbers for now, so the prefix is fixed rather than a picker.
            Box(
                Modifier
                    .height(56.dp)
                    .background(colors.surface, FieldShape)
                    .border(1.5.dp, colors.locked, FieldShape)
                    .padding(horizontal = 14.dp)
                    .semantics(mergeDescendants = true) { contentDescription = countryDescription },
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.auth_phone_country), style = MaterialTheme.typography.titleMedium, color = colors.text)
            }
            OutlinedTextField(
                value = state.digits,
                onValueChange = onDigitsChange,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = label
                        contentType = ContentType.PhoneNumberNational
                    },
                readOnly = state.sending,
                textStyle = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, letterSpacing = 0.7.sp),
                placeholder = { Text(stringResource(R.string.auth_phone_placeholder), style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp)) },
                isError = error != null,
                visualTransformation = MxPhoneVisualTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                singleLine = true,
                shape = FieldShape,
                colors = soyFieldColors(),
            )
        }
        if (error != null) {
            ErrorLine(error.ifEmpty { stringResource(R.string.error_generic) })
        }
    }
}

/** Red line with a warning icon, announced when it appears. */
@Composable
internal fun ErrorLine(text: String, modifier: Modifier = Modifier) {
    val colors = LocalSoyColors.current
    Row(
        modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = colors.danger, modifier = Modifier.fillMaxWidth())
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PhoneFilledPreview() {
    SoyPreview { PhoneScreen(PhoneUiState(digits = "5512345678"), onBack = {}, onDigitsChange = {}, onSend = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PhoneEmptyPreview() {
    SoyPreview { PhoneScreen(PhoneUiState(), onBack = {}, onDigitsChange = {}, onSend = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PhoneSendingPreview() {
    SoyPreview { PhoneScreen(PhoneUiState(digits = "5512345678", sending = true), onBack = {}, onDigitsChange = {}, onSend = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PhoneErrorPreview() {
    SoyPreview {
        PhoneScreen(PhoneUiState(digits = "5512345678", error = "El número debe tener 10 dígitos."), onBack = {}, onDigitsChange = {}, onSend = {})
    }
}
