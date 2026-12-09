package com.soymeksika.app.ui.auth

import com.soymeksika.app.appContainer
import com.soymeksika.app.R
import com.soymeksika.app.BuildConfig
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable

// Entry points called from navigation/AppNavigation.kt. Each screen lives in its own file.

/** 1a · Welcome. */
@Composable
fun WelcomeRoute(onContinue: () -> Unit, onOpenRules: () -> Unit) {
    val container = LocalContext.current.appContainer
    val viewModel = viewModel { WelcomeViewModel(container.auth) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val noAccount = stringResource(R.string.auth_google_no_account)
    WelcomeScreen(
        state = state,
        onGoogle = { viewModel.signInWithGoogle(noAccount) },
        onOpenRules = onOpenRules,
        onPhone = onContinue.takeIf { BuildConfig.PHONE_SIGN_IN },
    )
}

/** 1b · Phone number. [onCodeSent] gets the 10 digits, without +52. */
@Composable
fun PhoneRoute(onBack: () -> Unit, onCodeSent: (phone: String) -> Unit) =
    PhoneRouteContent(onBack = onBack, onCodeSent = onCodeSent)

/** 1c · SMS code. On success the session moves to NeedsProfile and navigation takes over. */
@Composable
fun OtpRoute(phone: String, onBack: () -> Unit) = OtpRouteContent(phone = phone, onBack = onBack)

/** 1d · Profile setup. On success the session becomes SignedIn and navigation takes over. */
@Composable
fun ProfileSetupRoute(onOpenRules: () -> Unit) = ProfileSetupRouteContent(onOpenRules = onOpenRules)
