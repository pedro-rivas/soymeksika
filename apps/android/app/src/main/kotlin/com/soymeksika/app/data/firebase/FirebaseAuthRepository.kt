package com.soymeksika.app.data.firebase

import android.app.Activity
import android.content.Context
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.mock.MockBackend
import com.soymeksika.app.data.model.MxState
import com.soymeksika.app.data.model.Session
import com.soymeksika.app.data.model.VerifyResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Phone sign-in with Firebase Authentication (SMS code).
 *
 * Only the sign-in is real. The player's profile (nickname, state, notifications) still lives in
 * [MockBackend] and in [LocalProfileStore] until the Next.js API and Supabase exist; then
 * [isNicknameAvailable], [completeProfile] and [deleteAccount] call the API instead.
 */
class FirebaseAuthRepository(
    context: Context,
    private val backend: MockBackend,
    private val activity: () -> Activity?,
) : AuthRepository {

    private val auth = FirebaseAuth.getInstance().apply { setLanguageCode("es-419") }
    private val profiles = LocalProfileStore(context)
    private val scope = CoroutineScope(SupervisorJob())

    private val user = MutableStateFlow(auth.currentUser)

    /** Bumped when the local profile changes, so [session] recomputes. */
    private val profileVersion = MutableStateFlow(0)

    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var lastPhone = ""

    /** Wrong codes allowed per SMS, matching the screen's "Te quedan N intentos". */
    private var attemptsLeft = MAX_ATTEMPTS

    init {
        auth.addAuthStateListener { user.value = it.currentUser }
    }

    override val session: StateFlow<Session> = combine(user, profileVersion, backend.player) { u, _, _ ->
        sessionFor(u)
    }.stateIn(scope, SharingStarted.Eagerly, sessionFor(auth.currentUser))

    private fun sessionFor(u: FirebaseUser?): Session {
        if (u == null) return Session.SignedOut
        val saved = profiles.load(u.uid) ?: return Session.NeedsProfile(u.phoneNumber.orEmpty())
        // Keep the mock leaderboard in sync with the real account.
        backend.applyProfile(saved.nickname, saved.state, saved.notifications, maskPhone(u.phoneNumber))
        return Session.SignedIn(backend.currentPlayer())
    }

    override suspend fun sendCode(phone: String): Result<Unit> {
        if (phone.length != 10 || phone.any { !it.isDigit() }) {
            return Result.failure(IllegalArgumentException("El número debe tener 10 dígitos."))
        }
        val host = activity() ?: return Result.failure(IllegalStateException("Abre la app para recibir el código."))
        val e164 = "+52$phone"
        val resend = resendToken.takeIf { phone == lastPhone }
        lastPhone = phone

        return suspendCancellableCoroutine { cont ->
            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                    verificationId = id
                    resendToken = token
                    attemptsLeft = MAX_ATTEMPTS
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }

                // Instant verification or SMS auto-retrieval: sign in without typing the code.
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    auth.signInWithCredential(credential)
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }

                override fun onVerificationFailed(e: FirebaseException) {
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
            VerifyResult.Ok
        } catch (_: FirebaseAuthInvalidCredentialsException) {
            attemptsLeft--
            if (attemptsLeft <= 0) VerifyResult.TooManyAttempts else VerifyResult.WrongCode(attemptsLeft)
        } catch (_: FirebaseTooManyRequestsException) {
            attemptsLeft = 0
            VerifyResult.TooManyAttempts
        }
    }

    // TODO(backend): GET /api/profile/nickname?value=… against Supabase.
    override suspend fun isNicknameAvailable(nickname: String): Boolean = backend.isNicknameAvailable(nickname)

    // TODO(backend): POST /api/profile with the Firebase ID token; the server writes the Supabase row.
    override suspend fun completeProfile(nickname: String, state: MxState?, notifications: Boolean): Result<Unit> {
        val u = auth.currentUser ?: return Result.failure(IllegalStateException("Tu sesión expiró. Vuelve a entrar."))
        if (!backend.isNicknameAvailable(nickname)) return Result.failure(IllegalStateException("Ese apodo ya está ocupado."))
        profiles.save(u.uid, LocalProfileStore.Profile(nickname, state?.label, notifications))
        profileVersion.value++
        return Result.success(Unit)
    }

    override suspend fun setNotifications(enabled: Boolean) {
        val u = auth.currentUser ?: return
        val saved = profiles.load(u.uid) ?: return
        profiles.save(u.uid, saved.copy(notifications = enabled))
        profileVersion.value++
    }

    override suspend fun signOut() {
        auth.signOut()
    }

    /**
     * Deletes the Firebase account and the local profile.
     * TODO(backend): DELETE /api/account, which removes the Supabase rows and the Firebase user
     * with the Admin SDK (that also avoids Firebase's "recent sign-in required" error).
     */
    override suspend fun deleteAccount() {
        val u = auth.currentUser ?: return
        profiles.clear(u.uid)
        runCatching { u.delete().await() }
        auth.signOut()
    }

    private fun messageFor(e: FirebaseException): String = when (e) {
        is FirebaseAuthInvalidCredentialsException -> "Revisa tu número: no parece un celular válido."
        is FirebaseTooManyRequestsException -> "Demasiados intentos desde este teléfono. Intenta más tarde."
        else -> "No pudimos enviar el SMS. Revisa tu conexión e intenta de nuevo."
    }

    private fun maskPhone(e164: String?): String {
        val last4 = e164?.takeLast(4).orEmpty()
        return String.format(Locale.ROOT, "+52 •• •••• %s", last4)
    }

    private companion object {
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
