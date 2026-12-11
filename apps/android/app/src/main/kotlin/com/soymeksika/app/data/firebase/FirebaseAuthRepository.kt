package com.soymeksika.app.data.firebase

import com.soymeksika.app.push.PushTokens
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.soymeksika.app.BuildConfig
import com.soymeksika.app.analytics.Events
import com.soymeksika.app.analytics.Tracker
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.mock.MockBackend
import com.soymeksika.app.data.model.GoogleSignInResult
import com.soymeksika.app.data.model.MxState
import com.soymeksika.app.data.model.Session
import com.soymeksika.app.data.model.VerifyResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Firebase Authentication: Sign in with Google (Credential Manager) is the main way in; phone
 * sign-in (SMS code) is kept for later (BuildConfig.PHONE_SIGN_IN).
 *
 * The player's profile (nickname, state, notifications) lives in Firestore ([FirestoreProfiles]);
 * [LocalProfileStore] keeps a copy on the phone so the app opens on the right screen instantly.
 * Game data (events, rankings) is still the mock in [MockBackend].
 */
class FirebaseAuthRepository(
    context: Context,
    private val backend: MockBackend,
    private val activity: () -> Activity?,
    private val tracker: Tracker,
    /** Subscribes or unsubscribes the device from event push notifications. */
    private val setEventsPush: (Boolean) -> Unit,
) : AuthRepository {

    private val auth = FirebaseAuth.getInstance().apply { setLanguageCode("es-419") }
    private val credentials = CredentialManager.create(context)
    private val profiles = LocalProfileStore(context)
    private val remote = FirestoreProfiles()
    private val api = ApiClient()
    private val scope = CoroutineScope(SupervisorJob())

    private val user = MutableStateFlow(auth.currentUser)

    /** Bumped when the local profile changes, so [session] recomputes. */
    private val profileVersion = MutableStateFlow(0)

    /** True between Firebase sign-in and the Firestore profile lookup, so setup doesn't flash. */
    private val resolvingProfile = MutableStateFlow(false)

    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var lastPhone = ""

    /** Wrong codes allowed per SMS, matching the screen's "Te quedan N intentos". */
    private var attemptsLeft = MAX_ATTEMPTS

    init {
        auth.addAuthStateListener {
            user.value = it.currentUser
            tracker.setUser(it.currentUser?.uid)
        }
    }

    override val session: StateFlow<Session> = combine(user, profileVersion, backend.player, resolvingProfile) { u, _, _, resolving ->
        sessionFor(u, resolving)
    }.stateIn(scope, SharingStarted.Eagerly, sessionFor(auth.currentUser, resolving = false))

    init {
        // Save this phone's push token whenever a player is fully signed in (also on app start).
        scope.launch {
            session.map { if (it is Session.SignedIn) auth.currentUser?.uid else null }
                .distinctUntilChanged()
                .collect { uid -> if (uid != null) PushTokens.save(uid) }
        }
    }

    private fun sessionFor(u: FirebaseUser?, resolving: Boolean): Session {
        if (u == null) return Session.SignedOut
        val saved = profiles.load(u.uid)
            ?: return if (resolving) Session.SignedOut else Session.NeedsProfile(u.email ?: u.phoneNumber.orEmpty())
        // Keep the mock leaderboard in sync with the real account.
        backend.applyProfile(saved.nickname, saved.state, saved.notifications, accountLabel(u))
        return Session.SignedIn(backend.currentPlayer())
    }

    override suspend fun signInWithGoogle(): GoogleSignInResult {
        // Emulator builds: the Auth emulator has no Google, so sign in a throwaway test user.
        if (BuildConfig.EMULATOR_HOST.isNotEmpty()) {
            resolvingProfile.value = true
            try {
                auth.signInAnonymously().await()
                onSignedIn()
            } finally {
                resolvingProfile.value = false
            }
            return GoogleSignInResult.Ok
        }
        val host = activity() ?: return GoogleSignInResult.Failed("Abre la app para continuar.")
        tracker.event(Events.AUTH_GOOGLE_START)
        // The button flow: shows every Google account on the device, including ones that need re-auth.
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val result = try {
            val response = credentials.getCredential(host, GetCredentialRequest.Builder().addCredentialOption(option).build())
            val credential = response.credential
            if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GoogleSignInResult.Failed("No pudimos usar esa cuenta. Intenta con otra.")
            } else {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                resolvingProfile.value = true
                try {
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                    onSignedIn()
                } finally {
                    resolvingProfile.value = false
                }
                GoogleSignInResult.Ok
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInResult.NoAccount
        } catch (e: GetCredentialException) {
            tracker.recordError(e)
            GoogleSignInResult.Failed("No pudimos abrir tu cuenta de Google. Intenta de nuevo.")
        } catch (e: FirebaseNetworkException) {
            GoogleSignInResult.Failed("Sin conexión. Revisa tu internet e intenta de nuevo.")
        } catch (e: FirebaseException) {
            tracker.recordError(e)
            GoogleSignInResult.Failed("No pudimos iniciar sesión en este momento. Intenta de nuevo en unos minutos.")
        }
        tracker.event(Events.AUTH_GOOGLE_RESULT, "result" to (result::class.simpleName ?: "unknown"))
        return result
    }

    override suspend fun sendCode(phone: String): Result<Unit> {
        if (phone.length != 10 || phone.any { !it.isDigit() }) {
            return Result.failure(IllegalArgumentException("El número debe tener 10 dígitos."))
        }
        val host = activity() ?: return Result.failure(IllegalStateException("Abre la app para recibir el código."))
        tracker.event(Events.AUTH_PHONE_SUBMITTED, "resend" to (phone == lastPhone))
        val e164 = "+52$phone"
        val resend = resendToken.takeIf { phone == lastPhone }
        lastPhone = phone

        return suspendCancellableCoroutine { cont ->
            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                    verificationId = id
                    resendToken = token
                    attemptsLeft = MAX_ATTEMPTS
                    tracker.event(Events.AUTH_CODE_SENT)
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }

                // Instant verification or SMS auto-retrieval: sign in without typing the code.
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    tracker.event(Events.AUTH_AUTO_VERIFIED)
                    auth.signInWithCredential(credential).addOnSuccessListener { scope.launch { onSignedIn() } }
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }

                override fun onVerificationFailed(e: FirebaseException) {
                    tracker.event(Events.AUTH_CODE_FAILED, "reason" to e.javaClass.simpleName)
                    if (e !is FirebaseAuthInvalidCredentialsException && e !is FirebaseTooManyRequestsException && e !is FirebaseNetworkException) {
                        tracker.recordError(e)
                    }
                    if (cont.isActive) cont.resume(Result.failure(IllegalStateException(messageFor(e), e)))
                }
            }
            val options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(host)
                .setCallbacks(callbacks)
                .apply { if (resend != null) setForceResendingToken(resend) }
                .build()
            PhoneAuthProvider.verifyPhoneNumber(options)
        }
    }

    override suspend fun verifyCode(code: String): VerifyResult {
        // Auto-retrieval may already have signed the player in.
        if (auth.currentUser != null) return VerifyResult.Ok
        // No code pending (expired or never sent): the screen asks for a new SMS.
        val id = verificationId ?: return VerifyResult.TooManyAttempts
        if (attemptsLeft <= 0) return VerifyResult.TooManyAttempts
        return try {
            auth.signInWithCredential(PhoneAuthProvider.getCredential(id, code)).await()
            verificationId = null
            onSignedIn()
            VerifyResult.Ok
        } catch (_: FirebaseAuthInvalidCredentialsException) {
            attemptsLeft--
            tracker.event(Events.AUTH_CODE_WRONG, "attempts_left" to attemptsLeft)
            if (attemptsLeft <= 0) VerifyResult.TooManyAttempts else VerifyResult.WrongCode(attemptsLeft)
        } catch (_: FirebaseTooManyRequestsException) {
            attemptsLeft = 0
            VerifyResult.TooManyAttempts
        }
    }

    override suspend fun isNicknameAvailable(nickname: String): Boolean = remote.isNicknameAvailable(nickname)

    override suspend fun completeProfile(nickname: String, state: MxState?, notifications: Boolean): Result<Unit> {
        val u = auth.currentUser ?: return Result.failure(IllegalStateException("Tu sesión expiró. Vuelve a entrar."))
        val profile = LocalProfileStore.Profile(nickname, state?.label, notifications)
        try {
            remote.create(u.uid, profile)
        } catch (e: FirestoreProfiles.NicknameTakenException) {
            return Result.failure(e)
        } catch (e: Exception) {
            tracker.recordError(e)
            return Result.failure(IllegalStateException("No pudimos guardar tu perfil. Revisa tu conexión e intenta de nuevo."))
        }
        profiles.save(u.uid, profile)
        setEventsPush(notifications)
        tracker.event(Events.SIGN_UP, "method" to method(u), "has_state" to (state != null), "notifications" to notifications)
        profileVersion.value++
        return Result.success(Unit)
    }

    override suspend fun setNotifications(enabled: Boolean) {
        val u = auth.currentUser ?: return
        val saved = profiles.load(u.uid) ?: return
        // Firestore keeps the write and sends it when it can (offline too); the switch doesn't wait.
        scope.launch { runCatching { remote.setNotifications(u.uid, enabled) }.onFailure(tracker::recordError) }
        profiles.save(u.uid, saved.copy(notifications = enabled))
        setEventsPush(enabled)
        tracker.event(Events.NOTIFICATIONS_CHANGED, "enabled" to enabled)
        profileVersion.value++
    }

    /**
     * Right after sign-in: pull the profile from Firestore into the local copy, so a returning
     * player (even on a new phone) goes straight to Home. A returning player counts as a login;
     * a new one becomes a sign-up when they finish profile setup.
     */
    private suspend fun onSignedIn() {
        val u = auth.currentUser ?: return
        val saved = try {
            remote.load(u.uid)
        } catch (e: Exception) {
            tracker.recordError(e)
            null
        } ?: profiles.load(u.uid)
        if (saved != null) {
            profiles.save(u.uid, saved)
            tracker.event(Events.LOGIN, "method" to method(u))
        }
        profileVersion.value++
    }

    override suspend fun signOut() {
        setEventsPush(false)
        // Offline the token delete waits for the server; don't keep the player waiting for it.
        auth.currentUser?.uid?.let { withTimeoutOrNull(WRITE_WAIT_MS) { PushTokens.remove(it) } }
        auth.signOut()
        // Forget the chosen Google account so the picker shows again next time.
        runCatching { credentials.clearCredentialState(ClearCredentialStateRequest()) }
    }

    private fun method(u: FirebaseUser): String =
        if (u.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }) "google" else "phone"

    /**
     * "Eliminar cuenta": the server (DELETE /api/account) deletes the Firebase account, the
     * profile, nickname, push tokens and sign-ups, and anonymises the rankings. Only once it
     * succeeds is the phone cleaned and signed out; on failure the player stays signed in and
     * sees why ([AccountDeletionException]).
     */
    override suspend fun deleteAccount() {
        val u = auth.currentUser ?: return
        try {
            api.request("DELETE", "/api/account")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e !is IOException || (e is ApiClient.ApiException && e.status >= 500)) tracker.recordError(e)
            throw AccountDeletionException(
                if (e is ApiClient.ApiException) {
                    "No pudimos eliminar tu cuenta en este momento. Intenta de nuevo en unos minutos."
                } else {
                    "Sin conexión. Revisa tu internet e intenta de nuevo."
                },
            )
        }
        tracker.event(Events.ACCOUNT_DELETED)
        profiles.clear(u.uid)
        setEventsPush(false)
        auth.signOut()
        runCatching { credentials.clearCredentialState(ClearCredentialStateRequest()) }
    }

    private fun messageFor(e: FirebaseException): String = when (e) {
        is FirebaseAuthInvalidCredentialsException -> "Revisa tu número: no parece un celular válido."
        is FirebaseTooManyRequestsException -> "Demasiados intentos desde este teléfono. Intenta más tarde."
        is FirebaseNetworkException -> "Sin conexión. Revisa tu internet e intenta de nuevo."
        // Project setup problems (e.g. CONFIGURATION_NOT_FOUND) land here and go to Crashlytics.
        else -> "No pudimos enviar el SMS en este momento. Intenta de nuevo en unos minutos."
    }

    /** What the profile shows: a masked email ("t•••@gmail.com") or a masked phone. */
    private fun accountLabel(u: FirebaseUser): String {
        u.email?.takeIf { '@' in it }?.let { email ->
            val (name, domain) = email.split('@', limit = 2)
            return "${name.take(1)}•••@$domain"
        }
        val last4 = u.phoneNumber?.takeLast(4).orEmpty()
        return String.format(Locale.ROOT, "+52 •• •••• %s", last4)
    }

    private companion object {
        /** How long to wait for the server to confirm a small write before moving on. */
        const val WRITE_WAIT_MS = 3_000L

        const val MAX_ATTEMPTS = 3
    }
}

/** Tracks the foreground activity; Firebase needs one for its reCAPTCHA fallback. */
class CurrentActivity {
    private var ref: WeakReference<Activity>? = null

    fun set(activity: Activity?) {
        ref = activity?.let(::WeakReference)
    }

    fun get(): Activity? = ref?.get()
}

/** Account deletion failed; [message] is shown to the player (Spanish). */
class AccountDeletionException(message: String) : Exception(message)
