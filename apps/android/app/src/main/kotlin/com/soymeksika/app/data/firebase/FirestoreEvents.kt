package com.soymeksika.app.data.firebase

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.FinalResults
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.HomeState
import com.soymeksika.app.data.model.Leaderboard
import com.soymeksika.app.data.model.MyEventStats
import com.soymeksika.app.data.model.PlayedEvent
import com.soymeksika.app.data.model.PlayerRound
import com.soymeksika.app.data.model.PlayerScores
import com.soymeksika.app.data.model.RewardTier
import com.soymeksika.app.data.model.Standing
import com.soymeksika.app.data.model.UpcomingEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.tasks.await
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Events and rankings read straight from Firestore (database "soymeksika"). The server writes
 * everything here (see /firestore.rules and apps/web/src/lib/rounds/rounds.ts); the app only reads.
 *
 * Refresh model:
 * - The ranking's top 50, the home card's top 3, your own row and the events list are live
 *   snapshot listeners: they update by themselves while a screen is collecting them, and the
 *   listener is removed when collection stops.
 * - Your rank, "para top 10" and "para pasar al siguiente" come from count/limit queries, run
 *   again whenever your own leaderboard entry changes (that is, after each of your rounds).
 * - A player's round history and final results are one-off reads, fetched when the screen opens.
 *
 * Ranking order matches the server: total (highest first), then reachedAt (earliest first).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreEvents(
    context: Context,
    private val freeRounds: StateFlow<Int>,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(FirestoreProfiles.DATABASE),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : EventRepository {

    private val events get() = db.collection("events")

    /**
     * The last rank and counts the server gave (count() only runs there), kept on the phone so
     * Home still shows real numbers offline, even right after a restart.
     */
    private val lastKnown = context.applicationContext.getSharedPreferences("last_known_counts", Context.MODE_PRIVATE)

    /** Runs a server-only count; on failure returns what it returned last time, else [fallback]. */
    private suspend fun remembered(key: String, fallback: suspend () -> Int, count: suspend () -> Int): Int = try {
        count().also { lastKnown.edit { putInt(key, it) } }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        if (lastKnown.contains(key)) lastKnown.getInt(key, 0) else fallback()
    }

    private fun board(eventId: String): CollectionReference = events.document(eventId).collection("leaderboard")

    private fun ranked(eventId: String, limit: Long): Query = board(eventId)
        .orderBy("total", Query.Direction.DESCENDING)
        .orderBy("reachedAt", Query.Direction.ASCENDING)
        .limit(limit)

    private fun uid(): String = auth.currentUser?.uid ?: throw IllegalStateException("Not signed in")

    // ---------------------------------------------------------------- home

    /**
     * Re-evaluated when any event document changes and again at the next start or end time, so an
     * event turns live (or goes to review) on screen at that moment without a document change.
     */
    override fun home(): Flow<HomeState> = events.snapshots().flatMapLatest { snap ->
        val times = snap.documents.flatMap { listOfNotNull(it.instant("startsAt"), it.instant("endsAt")) }
        atEachBoundary(times).flatMapLatest { homeFor(snap.documents) }
    }

    private fun homeFor(docs: List<DocumentSnapshot>): Flow<HomeState> {
        val all = docs.mapNotNull { it.toEvent(players = 0) }
        // Several events can be live at once: the one ending soonest gets the big card, the rest
        // are listed under "También en vivo".
        val lives = all.filter { it.status == EventStatus.LIVE }.sortedBy { it.endsAt }
        val live = lives.firstOrNull()
        val upcoming = all.filter { it.status == EventStatus.UPCOMING }.sortedBy { it.startsAt }
        return when {
            live != null -> {
                val others = lives.drop(1)
                // Shown at once; the player counts follow.
                val alsoLive = flow {
                    emit(others)
                    if (others.isNotEmpty()) emit(others.map { it.copy(players = playerCount(it.id)) })
                }
                combine(liveHome(live), upcomingList(upcoming), alsoLive) { home, later, also ->
                    home.copy(upcoming = later, alsoLive = also)
                }
            }
            upcoming.isNotEmpty() -> {
                val lastResult = flow {
                    val last = all.filter { it.status == EventStatus.FINAL || it.status == EventStatus.REVIEW }.maxByOrNull { it.endsAt }
                    val lastRank = last?.let { e -> board(e.id).document(uid()).get().await().takeIf { it.exists() }?.let { stats(e.id, it).rank } }
                    emit(last to lastRank)
                }
                combine(upcomingList(upcoming), lastResult) { list, (last, lastRank) ->
                    HomeState.Upcoming(next = list.first(), later = list.drop(1), lastEvent = last, lastEventRank = lastRank)
                }
            }
            else -> flowOf(HomeState.Empty)
        }
    }

    // ---------------------------------------------------------------- joining upcoming events

    private fun joined(eventId: String): CollectionReference = events.document(eventId).collection("joined")

    /**
     * Each upcoming event with whether the player joined it and how many did. Follows the player's
     * own joined/{uid} doc, including the local write, so the button flips at once; the count is a
     * count() query, redone once the write reaches the server.
     */
    private fun upcomingList(upcoming: List<GameEvent>): Flow<List<UpcomingEvent>> {
        if (upcoming.isEmpty()) return flowOf(emptyList())
        val me = uid()
        return combine(
            upcoming.map { e ->
                joined(e.id).document(me).watch()
                    .mapLatest { doc -> UpcomingEvent(e, joined = doc.exists(), joinedCount = joinedCount(e.id)) }
                    // Can't read the join (offline, rules not deployed): still show the event.
                    .catch { emit(UpcomingEvent(e)) }
            },
        ) { it.toList() }
    }

    /**
     * Like snapshots(MetadataChanges.INCLUDE), but a failed listen ends the flow with the error.
     * snapshots() cancels the flow instead, and inside combine() a cancelled input just never
     * emits, which would leave Home loading forever.
     */
    private fun DocumentReference.watch(): Flow<DocumentSnapshot> = callbackFlow {
        val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) close(error) else if (snap != null) trySend(snap)
        }
        awaitClose { registration.remove() }
    }

    private suspend fun joinedCount(eventId: String): Int =
        remembered("joined:$eventId", fallback = { 0 }) { joined(eventId).count().get(AggregateSource.SERVER).await().count.toInt() }

    override suspend fun setJoined(eventId: String, joined: Boolean) {
        val doc = joined(eventId).document(uid())
        if (joined) {
            doc.set(mapOf("uid" to uid(), "joinedAt" to FieldValue.serverTimestamp())).await()
        } else {
            doc.delete().await()
        }
    }

    /** Emits now, then once just after each of [times] that is still ahead. */
    private fun atEachBoundary(times: List<Instant>): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            val now = Instant.now()
            val next = times.filter { it.isAfter(now) }.minOrNull() ?: break
            delay(Duration.between(now, next).toMillis() + BOUNDARY_SLACK_MS)
        }
        awaitCancellation()
    }

    private fun liveHome(event: GameEvent): Flow<HomeState.Live> {
        // The player count is a count() query, redone whenever the board moves (someone joins or scores).
        return combine(top(event.id, 3), myStats(event.id), freeRounds) { top3, mine, free -> Triple(top3, mine, free) }
            .mapLatest { (top3, mine, free) ->
                HomeState.Live(event = event.copy(players = playerCount(event.id)), myStats = mine.second, top3 = top3, freeRoundsLeft = free)
            }
    }

    // ---------------------------------------------------------------- ranking

    override fun leaderboard(eventId: String): Flow<Leaderboard> {
        val event = events.document(eventId).snapshots()
            .flatMapLatest { doc ->
                // Also at its start and end time, so the header flips to "En vivo" / review on time.
                atEachBoundary(listOfNotNull(doc.instant("startsAt"), doc.instant("endsAt")))
                    .map { doc.toEvent(players = 0) ?: throw IllegalStateException("Event $eventId not found") }
            }
            .distinctUntilChanged()
        return combine(event, top(eventId, TOP_SIZE), myStats(eventId)) { e, top, mine -> Triple(e, top, mine) }.mapLatest { (e, top, mine) ->
            val (me, stats) = mine
            Leaderboard(
                // Recounted whenever the board moves, so "N jugadores" includes newcomers.
                event = e.copy(players = playerCount(eventId)),
                top = top,
                me = me,
                // Before your first round in a live event you still get "your" card (rank, 0 pts);
                // in a finished one only if you played.
                myStats = if (me != null || e.status == EventStatus.LIVE) stats else null,
            )
        }
    }

    /** Live top [limit], in the server's ranking order. */
    private fun top(eventId: String, limit: Long): Flow<List<Standing>> {
        val me = auth.currentUser?.uid
        return ranked(eventId, limit).snapshots().map { snap ->
            snap.documents.mapIndexed { i, doc ->
                Standing(
                    rank = i + 1,
                    nickname = doc.getString("nickname") ?: "jugador",
                    score = doc.getLong("total")?.toInt() ?: 0,
                    isMe = doc.id == me,
                    playerId = doc.id,
                )
            }
        }
    }

    /**
     * Your row and numbers; recomputed when your own entry changes (your rounds) and when the
     * top 10 changes (so "para top 10" and your rank follow the players around you).
     */
    private fun myStats(eventId: String): Flow<Pair<Standing?, MyEventStats>> =
        // MetadataChanges.INCLUDE: also when the same data switches from the phone's cache to the
        // server (back online), so a rank computed offline is redone with the server's count.
        combine(
            board(eventId).document(uid()).snapshots(MetadataChanges.INCLUDE),
            ranked(eventId, 10).snapshots(MetadataChanges.INCLUDE),
        ) { entry, top10 -> Triple(entry, top10.documents, entry.metadata.isFromCache || top10.metadata.isFromCache) }
            .distinctUntilChanged()
            .mapLatest { (entry, top10, _) ->
                val exists = entry.exists()
                val stats = stats(eventId, entry.takeIf { exists }, top10)
                val standing = if (exists) {
                    Standing(rank = stats.rank, nickname = entry.getString("nickname") ?: "jugador", score = stats.total, isMe = true, playerId = entry.id)
                } else {
                    null
                }
                standing to stats
            }

    private suspend fun stats(eventId: String, entry: DocumentSnapshot?, top10Docs: List<DocumentSnapshot>? = null): MyEventStats = coroutineScope {
        val total = entry?.getLong("total")?.toInt() ?: 0
        val reachedAt = entry?.getTimestamp("reachedAt") ?: Timestamp.now()
        val rank = async { rankOf(eventId, total, reachedAt) }
        val next = async { pointsToNextRank(eventId, total, reachedAt) }
        val top10 = async { top10Docs ?: ranked(eventId, 10).get().await().documents }
        val r = rank.await()
        val tenth = top10.await().getOrNull(9)?.getLong("total")?.toInt()
        MyEventStats(
            best = entry?.getLong("best")?.toInt() ?: 0,
            rank = r,
            roundsPlayed = entry?.getLong("rounds")?.toInt() ?: 0,
            pointsToTop10 = if (r <= 10 || tenth == null) 0 else tenth - total + 1,
            pointsToNextRank = next.await(),
            total = total,
        )
    }

    /**
     * 1 + players with a higher total + players with the same total who reached it earlier.
     * count() only runs on the server, so offline (or when it fails) this falls back to the last
     * rank the server gave for this same score, else to an estimate from the boards cached on the phone.
     */
    private suspend fun rankOf(eventId: String, total: Int, reachedAt: Timestamp): Int =
        remembered("rank:$eventId:$total:${reachedAt.seconds}.${reachedAt.nanoseconds}", fallback = { cachedRank(eventId, total, reachedAt) }) {
            coroutineScope {
                val higher = async { board(eventId).whereGreaterThan("total", total).count().get(AggregateSource.SERVER).await().count }
                val earlierTies = async {
                    board(eventId).whereEqualTo("total", total).whereLessThan("reachedAt", reachedAt).count().get(AggregateSource.SERVER).await().count
                }
                (1 + higher.await() + earlierTies.await()).toInt()
            }
        }

    private suspend fun cachedRank(eventId: String, total: Int, reachedAt: Timestamp): Int {
        val higher = board(eventId).whereGreaterThan("total", total).get(Source.CACHE).await().size()
        val earlierTies = board(eventId).whereEqualTo("total", total).whereLessThan("reachedAt", reachedAt).get(Source.CACHE).await().size()
        return 1 + higher + earlierTies
    }

    /** Points to pass the player right above; 1 when they only reached the same total earlier. */
    private suspend fun pointsToNextRank(eventId: String, total: Int, reachedAt: Timestamp): Int? {
        val earlierTie = board(eventId).whereEqualTo("total", total).whereLessThan("reachedAt", reachedAt).limit(1).get().await()
        if (!earlierTie.isEmpty) return 1
        val above = board(eventId).whereGreaterThan("total", total).orderBy("total", Query.Direction.ASCENDING).limit(1).get().await()
        val next = above.documents.firstOrNull()?.getLong("total")?.toInt() ?: return null
        return next - total + 1
    }

    private suspend fun playerCount(eventId: String): Int =
        remembered("players:$eventId", fallback = { 0 }) { board(eventId).count().get(AggregateSource.SERVER).await().count.toInt() }

    // ---------------------------------------------------------------- one-off reads

    override suspend fun event(eventId: String): GameEvent {
        val doc = events.document(eventId).get().await()
        return doc.toEvent(players = playerCount(eventId)) ?: throw IllegalStateException("Event $eventId not found")
    }

    /** Finished events, newest first: official ("final") and still in anti-cheat review. */
    override suspend fun pastEvents(): List<GameEvent> =
        events.get().await().documents
            .mapNotNull { it.toEvent(players = 0) }
            .filter { it.status == EventStatus.FINAL || it.status == EventStatus.REVIEW }
            .sortedByDescending { it.endsAt }
            .map { it.copy(players = playerCount(it.id)) }

    override suspend fun myEvents(): List<PlayedEvent> = coroutineScope {
        val me = uid()
        events.get().await().documents
            .mapNotNull { it.toEvent(players = 0) }
            .filter { it.status != EventStatus.UPCOMING }
            .map { e ->
                async {
                    val entry = board(e.id).document(me).get().await()
                    if (!entry.exists()) return@async null
                    val total = entry.getLong("total")?.toInt() ?: 0
                    val rank = async { rankOf(e.id, total, entry.getTimestamp("reachedAt") ?: Timestamp.now()) }
                    val players = async { playerCount(e.id) }
                    PlayedEvent(e.copy(players = players.await()), rank.await(), total, entry.getLong("rounds")?.toInt() ?: 0)
                }
            }
            .awaitAll()
            .filterNotNull()
            .sortedByDescending { it.event.endsAt }
    }

    override suspend fun playerScores(eventId: String, playerId: String): PlayerScores = coroutineScope {
        val event = async { event(eventId) }
        val entry = board(eventId).document(playerId).get().await()
        val rounds = board(eventId).document(playerId).collection("rounds")
            .orderBy("finishedAt", Query.Direction.DESCENDING)
            .limit(ROUND_HISTORY)
            .get().await().documents
            .map { PlayerRound(roundId = it.id, score = it.getLong("score")?.toInt() ?: 0, finishedAt = it.instant("finishedAt") ?: Instant.EPOCH) }
        val total = entry.getLong("total")?.toInt() ?: 0
        val e = event.await()
        PlayerScores(
            eventId = e.id,
            eventName = e.name,
            playerId = playerId,
            nickname = entry.getString("nickname") ?: "jugador",
            rank = rankOf(eventId, total, entry.getTimestamp("reachedAt") ?: Timestamp.now()),
            players = e.players,
            total = total,
            best = entry.getLong("best")?.toInt() ?: 0,
            isMe = playerId == auth.currentUser?.uid,
            rounds = rounds,
        )
    }

    override suspend fun finalResults(eventId: String): FinalResults = coroutineScope {
        val event = async { event(eventId) }
        val podium = ranked(eventId, 3).get().await().documents.mapIndexed { i, doc ->
            Standing(i + 1, doc.getString("nickname") ?: "jugador", doc.getLong("total")?.toInt() ?: 0, isMe = doc.id == auth.currentUser?.uid, playerId = doc.id)
        }
        val entry = board(eventId).document(uid()).get().await().takeIf { it.exists() }
        val me = entry?.let {
            Standing(stats(eventId, it).rank, it.getString("nickname") ?: "jugador", it.getLong("total")?.toInt() ?: 0, isMe = true, playerId = it.id)
        }
        val e = event.await()
        FinalResults(
            event = e,
            podium = podium,
            me = me,
            myRounds = entry?.getLong("rounds")?.toInt() ?: 0,
            // Badges are handed out once results are official (see FirestoreRewards), not during review.
            earnedBadgeId = me?.takeIf { e.status == EventStatus.FINAL }?.let {
                when (it.tier) {
                    RewardTier.PARTICIPANT -> "participant"
                    else -> "${it.tier.name.lowercase()}-${e.id}"
                }
            },
            // Results are official a few days after the event, once anti-cheat review is done.
            officialResultsDate = if (e.status == EventStatus.FINAL) "publicados" else dayLabel(e.endsAt.plusSeconds(REVIEW_DAYS * 86_400)),
        )
    }

    // ---------------------------------------------------------------- mapping

    /** Null when required fields are missing. "live" outside its dates counts as upcoming / in review. */
    private fun DocumentSnapshot.toEvent(players: Int): GameEvent? {
        if (!exists()) return null
        val startsAt = instant("startsAt") ?: return null
        val endsAt = instant("endsAt") ?: return null
        val now = Instant.now()
        val status = when (getString("status")) {
            "live" -> when {
                now < startsAt -> EventStatus.UPCOMING
                now >= endsAt -> EventStatus.REVIEW
                else -> EventStatus.LIVE
            }
            "upcoming" -> EventStatus.UPCOMING
            "review" -> EventStatus.REVIEW
            "final" -> EventStatus.FINAL
            else -> return null
        }
        return GameEvent(
            id = id,
            name = getString("name") ?: id,
            rewardsSummary = getString("rewardsSummary").orEmpty(),
            startsAt = startsAt,
            endsAt = endsAt,
            status = status,
            players = players,
        )
    }

    private fun DocumentSnapshot.instant(field: String): Instant? = getTimestamp(field)?.let { Instant.ofEpochSecond(it.seconds, it.nanoseconds.toLong()) }

    private fun dayLabel(at: Instant): String =
        DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-MX")).withZone(ZoneId.of("America/Mexico_City")).format(at).trimEnd('.')

    private companion object {
        const val TOP_SIZE = 50L
        const val ROUND_HISTORY = 100L
        const val REVIEW_DAYS = 3L

        /** Re-check a moment after a start/end time so the clock is clearly past it. */
        const val BOUNDARY_SLACK_MS = 1_000L
    }
}
