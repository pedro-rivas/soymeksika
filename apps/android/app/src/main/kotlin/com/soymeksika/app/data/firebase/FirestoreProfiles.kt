package com.soymeksika.app.data.firebase

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import java.util.Locale

/**
 * Player profiles in Firestore (database "soymeksika", see /firestore.rules).
 *
 * - users/{uid}: nickname, state, notifications, consent; only the owner can read or write it,
 *   and only those fields (record, strikes and bans are server-only).
 * - nicknames/{nicknameLower}: { uid }, written in the same transaction as the profile so
 *   nicknames stay unique. Both are deleted together.
 */
class FirestoreProfiles(private val db: FirebaseFirestore = FirebaseFirestore.getInstance(DATABASE)) {

    class NicknameTakenException : Exception("Ese apodo ya está ocupado.")

    /** The saved profile, or null when the player hasn't finished setup yet. */
    suspend fun load(uid: String): LocalProfileStore.Profile? {
        val doc = db.collection(USERS).document(uid).get().await()
        if (!doc.exists()) return null
        return LocalProfileStore.Profile(
            nickname = doc.getString("nickname") ?: return null,
            state = doc.getString("state"),
            notifications = doc.getBoolean("notifications") ?: false,
        )
    }

    suspend fun isNicknameAvailable(nickname: String): Boolean =
        !db.collection(NICKNAMES).document(lower(nickname)).get().await().exists()

    /** Creates the profile and reserves the nickname atomically. */
    suspend fun create(uid: String, profile: LocalProfileStore.Profile) {
        val nicknameLower = lower(profile.nickname)
        val nicknameRef = db.collection(NICKNAMES).document(nicknameLower)
        val userRef = db.collection(USERS).document(uid)
        try {
            db.runTransaction { tx ->
                if (tx.get(nicknameRef).exists()) throw NicknameTakenException()
                tx.set(nicknameRef, mapOf("uid" to uid))
                tx.set(
                    userRef,
                    mapOf(
                        "nickname" to profile.nickname,
                        "nicknameLower" to nicknameLower,
                        "state" to profile.state,
                        "notifications" to profile.notifications,
                        "ageConfirmed" to true,
                        "rulesAcceptedVersion" to RULES_VERSION,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
        } catch (e: FirebaseFirestoreException) {
            // The transaction wraps our own exception; surface it as is.
            throw (e.cause as? NicknameTakenException) ?: e
        }
    }

    suspend fun setNotifications(uid: String, enabled: Boolean) {
        db.collection(USERS).document(uid)
            .update(mapOf("notifications" to enabled, "updatedAt" to FieldValue.serverTimestamp()))
            .await()
    }

    /** Deletes the profile and releases the nickname in one batch (the rules require both). */
    suspend fun delete(uid: String, nickname: String) {
        db.batch()
            .delete(db.collection(USERS).document(uid))
            .delete(db.collection(NICKNAMES).document(lower(nickname)))
            .commit()
            .await()
    }

    private fun lower(nickname: String) = nickname.lowercase(Locale.ROOT)

    companion object {
        const val DATABASE = "soymeksika"
        private const val USERS = "users"
        private const val NICKNAMES = "nicknames"

        /** Bump when the game rules change and players must accept them again. */
        const val RULES_VERSION = 1
    }
}
