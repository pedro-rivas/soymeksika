package com.soymeksika.app.data.firebase

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.soymeksika.app.data.RewardsRepository
import com.soymeksika.app.data.model.Badge
import com.soymeksika.app.data.model.BadgeKind
import com.soymeksika.app.data.model.Champion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Profile numbers, all worked out from the event leaderboards. */
data class ProfileStats(val record: Int, val eventsPlayed: Int, val trophies: Int, val newBadges: Int)

/**
 * Badges, the hall of fame and the profile numbers, derived from Firestore (no extra documents):
 * every event's leaderboard already says where each player finished.
 *
 * - Your badges: a tier badge (corona / plata / bronce / top 10) for each finished event ("final")
 *   where you placed in the top 10, "Participante" once you've played any event, and the goals
 *   still open (win one, finish 2nd, reach 150 in a round). Badges from the latest finished event
 *   are marked new until the player opens their trophy case (remembered on this phone, per account).
 * - Hall of fame: the #1 of every finished event, newest first.
 * - Profile: best round (record), events played, trophies (top 3 in finished events), new badges.
 *
 * Recomputed whenever the events collection changes (an event finishes, a new one is added).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreRewards(
    context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(FirestoreProfiles.DATABASE),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : RewardsRepository {

    private val events get() = db.collection("events")

    /** Per account: the latest finished event whose badges the player has already seen. */
    private val seen = context.getSharedPreferences("rewards", Context.MODE_PRIVATE)
    private val seenChanges = MutableStateFlow(0)

    @Volatile private var latestFinished: String? = null

    private fun seenEventId(): String? = auth.currentUser?.uid?.let { seen.getString("seen-$it", null) }

    override fun markBadgesSeen() {
        val uid = auth.currentUser?.uid ?: return
        val latest = latestFinished ?: return
        if (seen.getString("seen-$uid", null) == latest) return
        seen.edit { putString("seen-$uid", latest) }
        seenChanges.update { it + 1 }
    }

    /** The player's results in every event; recomputed when the events collection changes. */
    private fun history(): Flow<List<Played>> = events.snapshots().mapLatest { snap -> myHistory(snap.documents) }

    /** One played event: where you finished and with what. */
    private data class Played(val eventId: String, val eventName: String, val endsAt: Instant, val final: Boolean, val rank: Int, val total: Int, val best: Int)

    private suspend fun myHistory(eventDocs: List<DocumentSnapshot>): List<Played> = coroutineScope {
        val uid = auth.currentUser?.uid ?: return@coroutineScope emptyList()
        eventDocs.map { e ->
            async {
                val entry = e.reference.collection("leaderboard").document(uid).get().await()
                if (!entry.exists()) return@async null
                val total = entry.getLong("total")?.toInt() ?: 0
                val reachedAt = entry.getTimestamp("reachedAt") ?: com.google.firebase.Timestamp.now()
                val board = e.reference.collection("leaderboard")
                val higher = board.whereGreaterThan("total", total).count().get(AggregateSource.SERVER).await().count
                val earlierTies = board.whereEqualTo("total", total).whereLessThan("reachedAt", reachedAt).count().get(AggregateSource.SERVER).await().count
                Played(
                    eventId = e.id,
                    eventName = e.getString("name") ?: e.id,
                    endsAt = e.getTimestamp("endsAt")?.let { Instant.ofEpochSecond(it.seconds) } ?: Instant.EPOCH,
                    final = e.getString("status") == "final",
                    rank = (1 + higher + earlierTies).toInt(),
                    total = total,
                    best = entry.getLong("best")?.toInt() ?: 0,
                )
            }
        }.awaitAll().filterNotNull()
    }

    private fun badgesFrom(history: List<Played>): List<Badge> {
        val finished = history.filter { it.final }.sortedByDescending { it.endsAt }
        val latest = finished.firstOrNull()?.eventId
        latestFinished = latest
        val unseen = latest != null && latest != seenEventId()
        val earned = finished.mapNotNull { p ->
            val (prefix, name, mark, kind) = tierOf(p.rank) ?: return@mapNotNull null
            Badge("$prefix-${p.eventId}", name, p.eventName, mark, kind, earned = true, isNew = unseen && p.eventId == latest, eventId = p.eventId)
        }
        val played = history.size
        val record = history.maxOfOrNull { it.best } ?: 0
        return buildList {
            addAll(earned)
            if (played > 0) add(Badge("participant", "Participante", if (played == 1) "1 evento" else "$played eventos", "x$played", BadgeKind.PARTICIPANT, earned = true))
            if (earned.none { it.kind == BadgeKind.CROWN }) add(Badge("crown", "Corona", "Gana un evento", "1", BadgeKind.CROWN, earned = false))
            if (earned.none { it.kind == BadgeKind.SILVER }) add(Badge("silver", "Plata", "Queda 2º", "2", BadgeKind.SILVER, earned = false))
            add(Badge("150", "150+", if (record >= MILESTONE) "Llegaste a $MILESTONE pts" else "Llega a $MILESTONE pts", "150", BadgeKind.MILESTONE, earned = record >= MILESTONE))
        }
    }

    private data class Tier(val prefix: String, val name: String, val mark: String, val kind: BadgeKind)

    private fun tierOf(rank: Int): Tier? = when (rank) {
        1 -> Tier("crown", "Corona", "1", BadgeKind.CROWN)
        2 -> Tier("silver", "Plata", "2", BadgeKind.SILVER)
        3 -> Tier("bronze", "Bronce", "3", BadgeKind.BRONZE)
        in 4..10 -> Tier("top10", "Top 10", "10", BadgeKind.TOP10)
        else -> null
    }

    override fun badges(): Flow<List<Badge>> = combine(history(), seenChanges) { history, _ -> badgesFrom(history) }

    override suspend fun badge(badgeId: String): Badge =
        badges().first().firstOrNull { it.id == badgeId } ?: throw IllegalStateException("Badge $badgeId not found")

    override suspend fun hallOfFame(): List<Champion> = coroutineScope {
        val finished = events.whereEqualTo("status", "final").get().await().documents
            .sortedByDescending { it.getTimestamp("endsAt")?.seconds ?: 0 }
        finished.map { e ->
            async {
                val top = e.reference.collection("leaderboard")
                    .orderBy("total", Query.Direction.DESCENDING)
                    .orderBy("reachedAt", Query.Direction.ASCENDING)
                    .limit(1).get().await().documents.firstOrNull() ?: return@async null
                Champion(
                    nickname = top.getString("nickname") ?: "jugador",
                    eventName = e.getString("name") ?: e.id,
                    monthLabel = e.getTimestamp("endsAt")?.let { MONTH.format(Instant.ofEpochSecond(it.seconds)).trimEnd('.') } ?: "",
                    score = top.getLong("total")?.toInt() ?: 0,
                )
            }
        }.awaitAll().filterNotNull()
    }

    /** Profile numbers for the signed-in player; updates when events change. */
    fun profileStats(): Flow<ProfileStats> = combine(history(), seenChanges) { history, _ ->
        val badges = badgesFrom(history)
        ProfileStats(
            record = history.maxOfOrNull { it.best } ?: 0,
            eventsPlayed = history.size,
            trophies = history.count { it.final && it.rank <= 3 },
            newBadges = badges.count { it.isNew },
        )
    }

    private companion object {
        const val MILESTONE = 150
        val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.forLanguageTag("es-MX")).withZone(ZoneId.of("America/Mexico_City"))
    }
}
