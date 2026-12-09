package com.soymeksika.app.ui.auth

import androidx.compose.runtime.Composable

// Entry points called from navigation/AppNavigation.kt. Each screen lives in its own file.

/** 1a · Welcome. */
@Composable
fun WelcomeRoute(onContinue: () -> Unit, onOpenRules: () -> Unit) =
    WelcomeScreen(onContinue = onContinue, onOpenRules = onOpenRules)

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
