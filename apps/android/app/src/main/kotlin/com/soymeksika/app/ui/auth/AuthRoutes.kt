package com.soymeksika.app.ui.auth

import androidx.compose.runtime.Composable
import com.soymeksika.app.ui.components.PlaceholderScreen

// Stubs: replaced by the onboarding screens (1a–1d).

@Composable
fun WelcomeRoute(onContinue: () -> Unit, onOpenRules: () -> Unit) =
    PlaceholderScreen("1a · Welcome", "Entrar" to onContinue)

@Composable
fun PhoneRoute(onBack: () -> Unit, onCodeSent: (phone: String) -> Unit) =
    PlaceholderScreen("1b · Phone", "Enviar código" to { onCodeSent("5512345678") })

@Composable
fun OtpRoute(phone: String, onBack: () -> Unit) = PlaceholderScreen("1c · OTP $phone", "Back" to onBack)

@Composable
fun ProfileSetupRoute(onOpenRules: () -> Unit) = PlaceholderScreen("1d · Profile setup")
