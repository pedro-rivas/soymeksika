package com.soymeksika.app.data.mock

import com.soymeksika.app.data.AuthRepository
import com.soymeksika.app.data.EventRepository
import com.soymeksika.app.data.GameRepository
import com.soymeksika.app.data.InMemoryRoundCredits
import com.soymeksika.app.data.RoundCredits
import com.soymeksika.app.data.NoPlaysLeftException
import com.soymeksika.app.data.RewardsRepository
import com.soymeksika.app.data.model.AdResult
import com.soymeksika.app.data.model.Badge
import com.soymeksika.app.data.model.BadgeKind
import com.soymeksika.app.data.model.Champion
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.FinalResults
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.GoogleSignInResult
import com.soymeksika.app.data.model.HomeState
import com.soymeksika.app.data.model.Leaderboard
import com.soymeksika.app.data.model.MxState
import com.soymeksika.app.data.model.MyEventStats
import com.soymeksika.app.data.model.PlayedEvent
import com.soymeksika.app.data.model.Player
import com.soymeksika.app.data.model.PlayerRound
import com.soymeksika.app.data.model.PlayerScores
import com.soymeksika.app.data.model.RewardTier
import com.soymeksika.app.data.model.RoundOutcome
import com.soymeksika.app.data.model.RoundTicket
import com.soymeksika.app.data.model.Session
import com.soymeksika.app.data.model.Standing
import com.soymeksika.app.data.model.UpcomingEvent
import com.soymeksika.app.data.model.VerifyResult
import com.soymeksika.game.GameRules
import com.soymeksika.game.Tap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * In-memory stand-in for Firebase sign-in and the Next.js API. One instance backs all four repositories
 * so a round you play really moves you up the mock leaderboard.
 */
class MockBackend(
    /** Official-round credits; saved on the phone in real builds. */
    private val roundCredits: RoundCredits = InMemoryRoundCredits(),
    /** Demo profile numbers (record, events, trophies). Off for real accounts, which get theirs from Firestore. */
    demoProfile: Boolean = true,
) : AuthRepository, EventRepository, GameRepository, RewardsRepository {

    private val now: Instant = Instant.now()

    val liveEvent = GameEvent(
        id = "reto-navideno",
        name = "Reto Navideño",
        rewardsSummary = "Corona para el #1 · trofeos top 3 · insignia top 10",
        startsAt = now.minus(Duration.ofDays(5)),
        endsAt = now.plus(Duration.ofDays(2).plusHours(4).plusMinutes(13)),
        status = EventStatus.LIVE,
        players = 1284,
    )

    private val upcomingEvent = GameEvent(
        id = "copa-de-reyes",
        name = "Copa de Reyes",
        rewardsSummary = "Trofeos para el top 3 · insignia top 10",
        startsAt = now.plus(Duration.ofDays(3).plusHours(11).plusMinutes(42).plusSeconds(8)),
        endsAt = now.plus(Duration.ofDays(10)),
        status = EventStatus.UPCOMING,
        players = 0,
    )

    private val laterEvent = upcomingEvent.copy(
        id = "copa-del-amor",
        name = "Copa del Amor",
        startsAt = now.plus(Duration.ofDays(40)),
        endsAt = now.plus(Duration.ofDays(47)),
    )

    private val pastEvents = listOf(
        liveEvent.copy(
            id = "copa-de-muertos",
            name = "Copa de Muertos",
            startsAt = now.minus(Duration.ofDays(40)),
            endsAt = now.minus(Duration.ofDays(33)),
            status = EventStatus.FINAL,
            players = 977,
        ),
        liveEvent.copy(
            id = "copa-patria",
            name = "Copa Patria",
            startsAt = now.minus(Duration.ofDays(90)),
            endsAt = now.minus(Duration.ofDays(83)),
            status = EventStatus.FINAL,
            players = 812,
        ),
    )

    /** Everyone except the player, best score first. 41 of them are above 87 (rank #42). */
    private val others: List<Pair<String, Int>> = buildList {
        val named = listOf(
            "dedos_de_oro" to 142, "la_guera_mx" to 138, "chilango_tap" to 131, "norteño_rapido" to 127,
            "tapatia_99" to 124, "reina_del_tap" to 121, "pulgar_veloz" to 115, "el_compa_tap" to 110,
            "yucateco_flash" to 107, "dedito_loco" to 105,
        )
        addAll(named)
        val handles = listOf(
            "tacos_al_tap", "rayo_regio", "mole_power", "la_jefa_tap", "toquecito", "chido_one", "pinche_rapido",
            "gordita_tap", "nopal_ninja", "elote_express", "michi_tap", "cumbia_fingers", "lucha_libre_x",
            "sopes_y_taps", "jarocho_99", "poblano_pro", "tamal_turbo", "guacamaya", "charro_tap", "aguas_frescas",
            "picosito", "chamoy_king", "bajio_boy", "sierra_tap", "maizena", "neza_flash", "cancun_toques",
            "oaxaca_ox", "zacatecas_z", "tijuana_tj", "colima_cool",
        )
        handles.forEachIndexed { i, name -> add(name to (104 - i / 2)) }
        for (i in 1..20) add("jugador_${300 + i * 7}" to (86 - i))
    }.map { (name, points) -> name to points * TOTAL_FACTOR }

    private val takenNicknames = others.map { it.first.lowercase() }.toSet() + setOf("admin", "soymeksika")

    // ---------------------------------------------------------------- auth

    private val _session = MutableStateFlow<Session>(Session.SignedOut)
    override val session: StateFlow<Session> = _session.asStateFlow()

    private var pendingPhone = ""
    private var attemptsLeft = 3

    /** Phones locked after three wrong codes, until the given time. */
    private val lockedUntil = mutableMapOf<String, Instant>()

    private val me = MutableStateFlow(
        Player(
            id = "me",
            nickname = "taquero_veloz",
            accountLabel = "+52 •• •••• 5678",
            state = MxState.JAL.label,
            record = if (demoProfile) 87 else 0,
            eventsPlayed = if (demoProfile) 4 else 0,
            trophies = if (demoProfile) 3 else 0,
            newBadges = if (demoProfile) 1 else 0,
            notificationsOn = true,
        ),
    )
    private var myRounds = 22

    /** Event total for the live event: every accepted round adds to it. Ranking uses this. */
    private val myTotal = MutableStateFlow(87 * TOTAL_FACTOR)

    /** The player's profile and stats, for an auth repository that only owns sign-in. */
    val player: StateFlow<Player> = me.asStateFlow()

    fun currentPlayer(): Player = me.value

    /** Profile numbers worked out from Firestore (Firebase builds). */
    fun applyStats(record: Int, eventsPlayed: Int, trophies: Int, newBadges: Int) {
        me.update { it.copy(record = record, eventsPlayed = eventsPlayed, trophies = trophies, newBadges = newBadges) }
    }

    /** Puts a real account's profile on the mock player (used with Firebase sign-in). */
    fun applyProfile(nickname: String, state: String?, notifications: Boolean, accountLabel: String) {
        me.update { it.copy(nickname = nickname, state = state, notificationsOn = notifications, accountLabel = accountLabel) }
    }

    /** Official rounds left before an ad is needed (shown on the home card). */
    val freeRounds: StateFlow<Int> = roundCredits.available

    /** Uses one official-round credit; false when the player must watch an ad first. */
    fun takeCredit(): Boolean = roundCredits.take()

    /** Gives a credit back (the round could not start). */
    fun refundCredit() = roundCredits.refund()

    /** One more official round, for watching a rewarded ad to the end. */
    fun grantAdCredit() = roundCredits.grant()
    private var strikes = 0

    override suspend fun signInWithGoogle(): GoogleSignInResult {
        latency()
        me.update { it.copy(accountLabel = "t•••@gmail.com") }
        _session.value = Session.NeedsProfile("taquero@gmail.com")
        return GoogleSignInResult.Ok
    }

    override suspend fun sendCode(phone: String): Result<Unit> {
        latency()
        if (phone.length != 10 || phone.any { !it.isDigit() }) {
            return Result.failure(IllegalArgumentException("El número debe tener 10 dígitos."))
        }
        if (phone != pendingPhone || lockedUntil[phone]?.isAfter(Instant.now()) != true) {
            attemptsLeft = 3
        }
        pendingPhone = phone
        return Result.success(Unit)
    }

    override suspend fun verifyCode(code: String): VerifyResult {
        latency()
        if (attemptsLeft <= 0) return VerifyResult.TooManyAttempts
        if (code == "000000") {
            attemptsLeft--
            if (attemptsLeft <= 0) {
                lockedUntil[pendingPhone] = Instant.now().plus(Duration.ofMinutes(10))
                return VerifyResult.TooManyAttempts
            }
            return VerifyResult.WrongCode(attemptsLeft)
        }
        val masked = "+52 •• •••• " + pendingPhone.takeLast(4).ifEmpty { "5678" }
        me.update { it.copy(accountLabel = masked) }
        _session.value = Session.NeedsProfile(pendingPhone)
        return VerifyResult.Ok
    }

    override suspend fun isNicknameAvailable(nickname: String): Boolean {
        delay(250)
        return nickname.lowercase() !in takenNicknames
    }

    override suspend fun completeProfile(nickname: String, state: MxState?, notifications: Boolean): Result<Unit> {
        latency()
        if (!isNicknameAvailable(nickname)) return Result.failure(IllegalStateException("Ese apodo ya está ocupado."))
        me.update { it.copy(nickname = nickname, state = state?.label, notificationsOn = notifications) }
        _session.value = Session.SignedIn(me.value)
        return Result.success(Unit)
    }

    override suspend fun setNotifications(enabled: Boolean) {
        me.update { it.copy(notificationsOn = enabled) }
        publishPlayer()
    }

    override suspend fun signOut() {
        latency()
        _session.value = Session.SignedOut
    }

    override suspend fun deleteAccount() {
        latency()
        _session.value = Session.SignedOut
    }

    private fun publishPlayer() {
        if (_session.value is Session.SignedIn) _session.value = Session.SignedIn(me.value)
    }

    // ---------------------------------------------------------------- events

    /** Finished events have fixed results; the player was #3 in Copa Patria and #15 in Copa de Muertos. */
    private fun pastStandings(eventId: String): List<Standing> {
        val (winner, myRank) = when (eventId) {
            "copa-patria" -> ("norteño_rapido" to 133 * TOTAL_FACTOR) to 3
            else -> ("la_guera_mx" to 139 * TOTAL_FACTOR) to 8
        }
        // Everyone else scored lower than the champion in that event.
        val field = listOf(winner) + others.filter { it.first != winner.first }.map { (n, s) -> n to s - (others.first().second - winner.second) - 2 }
        val withMe = field.toMutableList().apply {
            val myScore = (field[myRank - 2].second + field[myRank - 1].second) / 2
            add(myRank - 1, me.value.nickname to myScore)
        }
        return withMe.mapIndexed { i, (name, score) ->
            Standing(rank = i + 1, nickname = name, score = score, isMe = name == me.value.nickname, playerId = playerIdOf(name))
        }
    }

    private fun eventById(eventId: String): GameEvent =
        (listOf(liveEvent, upcomingEvent, laterEvent) + pastEvents).firstOrNull { it.id == eventId } ?: liveEvent

    private fun standings(): List<Standing> {
        val all = (others + (me.value.nickname to myTotal.value)).sortedByDescending { it.second }
        return all.mapIndexed { i, (name, score) ->
            Standing(rank = i + 1, nickname = name, score = score, isMe = name == me.value.nickname, playerId = playerIdOf(name))
        }
    }

    private fun playerIdOf(nickname: String) = if (nickname == me.value.nickname) "me" else nickname

    /** Your own accepted rounds in the live event, newest first; grows as you play. */
    private val myHistory: MutableList<PlayerRound> by lazy {
        fakeRounds("me", total = myTotal.value, count = myRounds, best = me.value.record).toMutableList()
    }

    override suspend fun playerScores(eventId: String, playerId: String): PlayerScores {
        latency()
        val event = eventById(eventId)
        val live = event.id == liveEvent.id
        val board = if (live) standings() else pastStandings(event.id)
        val standing = board.firstOrNull { it.playerId == playerId } ?: board.first()
        val rounds = if (standing.isMe && live) {
            myHistory.toList()
        } else {
            val count = 3 + (standing.nickname.hashCode() and 0x7fffffff) % 6
            fakeRounds(standing.playerId + event.id, total = standing.score, count = count, best = null, endsAt = minOf(event.endsAt, Instant.now()))
        }
        return PlayerScores(
            eventId = event.id,
            eventName = event.name,
            playerId = standing.playerId,
            nickname = standing.nickname,
            rank = standing.rank,
            players = event.players,
            total = rounds.sumOf { it.score },
            best = rounds.maxOfOrNull { it.score } ?: 0,
            isMe = standing.isMe,
            rounds = rounds,
        )
    }

    /** Believable round history that adds up to [total] (and includes [best] when given). */
    private fun fakeRounds(key: String, total: Int, count: Int, best: Int?, endsAt: Instant = Instant.now()): List<PlayerRound> {
        val random = java.util.Random(key.hashCode().toLong())
        val n = count.coerceAtLeast(1)
        val scores = IntArray(n)
        var left = total
        val first = (best ?: (total / n * 1.3).toInt()).coerceIn(0, total)
        scores[0] = first
        left -= first
        for (i in 1 until n) {
            val fair = if (n - i > 0) left / (n - i) else left
            val value = if (i == n - 1) left else (fair * (0.6 + random.nextDouble() * 0.8)).toInt().coerceIn(0, minOf(left, first))
            scores[i] = value
            left -= value
        }
        scores.shuffle(random)
        var time = endsAt.minusSeconds(60L * (5 + random.nextInt(90)))
        return scores.mapIndexed { i, score ->
            PlayerRound(roundId = "$key-$i", score = score, finishedAt = time).also {
                time = time.minusSeconds(60L * (20 + random.nextInt(600)))
            }
        }
    }

    private fun IntArray.shuffle(random: java.util.Random) {
        for (i in size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = this[i]
            this[i] = this[j]
            this[j] = tmp
        }
    }

    private fun myStats(): MyEventStats {
        val all = standings()
        val mine = all.first { it.isMe }
        val tenth = all.filterNot { it.isMe }.getOrNull(9)?.score ?: 0
        val above = all.getOrNull(mine.rank - 2)
        return MyEventStats(
            best = me.value.record,
            rank = mine.rank,
            roundsPlayed = myRounds,
            pointsToTop10 = if (mine.rank <= 10) 0 else tenth - mine.score + 1,
            pointsToNextRank = above?.let { it.score - mine.score + 1 },
            total = mine.score,
        )
    }

    /** Upcoming events the player joined. */
    private val joinedEvents = MutableStateFlow(emptySet<String>())

    private fun upcomingList(joined: Set<String>): List<UpcomingEvent> =
        listOf(upcomingEvent, laterEvent).map { e ->
            val mine = e.id in joined
            UpcomingEvent(e, joined = mine, joinedCount = (if (e.id == upcomingEvent.id) 312 else 48) + if (mine) 1 else 0)
        }

    override fun home(): Flow<HomeState> = combine(DemoSettings.home, me, roundCredits.available, joinedEvents) { scenario, _, freeRounds, joined ->
        val upcoming = upcomingList(joined)
        when (scenario) {
            DemoSettings.HomeScenario.LIVE -> HomeState.Live(
                event = liveEvent,
                myStats = myStats(),
                top3 = standings().take(3),
                freeRoundsLeft = freeRounds,
                upcoming = upcoming,
            )
            DemoSettings.HomeScenario.UPCOMING -> HomeState.Upcoming(
                next = upcoming.first(),
                later = upcoming.drop(1),
                lastEvent = liveEvent.copy(status = EventStatus.FINAL),
                lastEventRank = myStats().rank,
            )
            DemoSettings.HomeScenario.EMPTY -> HomeState.Empty
        }
    }.onStart { latency() }

    override suspend fun event(eventId: String): GameEvent {
        latency()
        return eventById(eventId)
    }

    override fun leaderboard(eventId: String): Flow<Leaderboard> = me.map {
        val event = eventById(eventId)
        val live = event.id == liveEvent.id
        val all = if (live) standings() else pastStandings(event.id)
        val mine = all.firstOrNull { s -> s.isMe }
        Leaderboard(
            event = event,
            top = all.take(50),
            me = mine,
            myStats = if (live) {
                myStats()
            } else {
                mine?.let {
                    val tenth = all.filterNot { s -> s.isMe }.getOrNull(9)?.score ?: 0
                    MyEventStats(
                        best = it.score,
                        rank = it.rank,
                        roundsPlayed = 18,
                        pointsToTop10 = if (it.rank <= 10) 0 else tenth - it.score + 1,
                        pointsToNextRank = all.getOrNull(it.rank - 2)?.let { above -> above.score - it.score + 1 },
                    )
                }
            },
        )
    }.onStart { latency() }

    override suspend fun setJoined(eventId: String, joined: Boolean) {
        latency()
        joinedEvents.update { if (joined) it + eventId else it - eventId }
    }

    override suspend fun pastEvents(): List<GameEvent> {
        latency()
        return pastEvents
    }

    override suspend fun myEvents(): List<PlayedEvent> {
        latency()
        val live = standings().first { it.isMe }
        return listOf(PlayedEvent(liveEvent, live.rank, live.score, myRounds)) +
            pastEvents.map { e ->
                val mine = pastStandings(e.id).first { it.isMe }
                PlayedEvent(e, mine.rank, mine.score, rounds = 9)
            }
    }

    override suspend fun finalResults(eventId: String): FinalResults {
        latency()
        val event = eventById(eventId)
        val live = event.id == liveEvent.id
        val all = if (live) standings() else pastStandings(event.id)
        val mine = all.first { it.isMe }
        return FinalResults(
            event = if (live) event.copy(status = EventStatus.REVIEW) else event,
            podium = all.take(3),
            me = mine,
            myRounds = myRounds,
            earnedBadgeId = when (mine.tier) {
                RewardTier.PARTICIPANT -> "participant"
                else -> "${mine.tier.name.lowercase()}-${event.id}"
            },
            officialResultsDate = if (live) "24 dic" else "publicados",
        )
    }

    // ---------------------------------------------------------------- rewards

    private val badges = MutableStateFlow(
        listOf(
            Badge("top10-copa-de-muertos", "Top 10", "Copa de Muertos", "10", BadgeKind.TOP10, earned = true, isNew = true, eventId = "copa-de-muertos"),
            Badge("bronze-copa-patria", "Bronce", "Copa Patria", "3", BadgeKind.BRONZE, earned = true, eventId = "copa-patria"),
            Badge("participant", "Participante", "4 eventos", "x4", BadgeKind.PARTICIPANT, earned = true),
            Badge("crown", "Corona", "Gana un evento", "1", BadgeKind.CROWN, earned = false),
            Badge("silver", "Plata", "Queda 2º", "2", BadgeKind.SILVER, earned = false),
            Badge("150", "150+", "Llega a 150 pts", "150", BadgeKind.MILESTONE, earned = false),
        ),
    )

    override fun badges(): Flow<List<Badge>> = badges.onStart { latency() }

    override suspend fun badge(badgeId: String): Badge {
        latency()
        badges.value.firstOrNull { it.id == badgeId }?.let { return it }
        // Event badges are "<tier>-<eventId>"; build the ones the static list doesn't hold.
        val tier = badgeId.substringBefore('-')
        val event = eventById(badgeId.substringAfter('-'))
        val (name, mark, kind) = when (tier) {
            "crown" -> Triple("Corona", "1", BadgeKind.CROWN)
            "silver" -> Triple("Plata", "2", BadgeKind.SILVER)
            "bronze" -> Triple("Bronce", "3", BadgeKind.BRONZE)
            "top10" -> Triple("Top 10", "10", BadgeKind.TOP10)
            else -> return badges.value.first { it.kind == BadgeKind.PARTICIPANT }
        }
        return Badge(badgeId, name, event.name, mark, kind, earned = true, isNew = true, eventId = event.id)
    }

    override fun markBadgesSeen() {
        badges.update { list -> list.map { it.copy(isNew = false) } }
        me.update { it.copy(newBadges = 0) }
    }

    override suspend fun hallOfFame(): List<Champion> {
        latency()
        return listOf(
            Champion("la_guera_mx", "Copa de Muertos", "nov 2026", 139 * TOTAL_FACTOR),
            Champion("norteño_rapido", "Copa Patria", "sep 2026", 133 * TOTAL_FACTOR),
            Champion("chilango_tap", "Copa de Verano", "jul 2026", 128 * TOTAL_FACTOR),
        )
    }

    // ---------------------------------------------------------------- game

    override suspend fun startRound(eventId: String?): Result<RoundTicket> {
        latency()
        if (eventId != null) {
            if (!roundCredits.take()) return Result.failure(NoPlaysLeftException())
        }
        return Result.success(
            RoundTicket(
                roundId = UUID.randomUUID().toString(),
                seed = UUID.randomUUID().toString(),
                eventId = eventId,
                eventName = if (eventId != null) liveEvent.name else null,
                practice = eventId == null,
                personalBest = me.value.record,
            ),
        )
    }

    override suspend fun finishRound(ticket: RoundTicket, taps: List<Tap>): RoundOutcome {
        latency()
        // Exactly what the server does: replay the taps from the seed, never trust the phone's score.
        val replay = GameRules.replayRound(ticket.seed, taps)
        if (ticket.practice) return RoundOutcome.Practice(replay.score)

        when (DemoSettings.round.value) {
            DemoSettings.RoundScenario.REJECTED -> return reject(maxOf(replay.hits, 214))
            DemoSettings.RoundScenario.OFFLINE -> return RoundOutcome.PendingUpload(replay.score)
            DemoSettings.RoundScenario.ACCEPTED -> Unit
        }
        if (replay.flags.isNotEmpty()) return reject(replay.hits)

        val before = myStats()
        val previousBest = me.value.record
        myRounds++
        // Like the server: the round's points add to the event total; the best round is kept too.
        myHistory.add(0, PlayerRound(ticket.roundId, replay.score, Instant.now()))
        myTotal.update { it + replay.score }
        me.update { it.copy(record = maxOf(it.record, replay.score)) }
        publishPlayer()
        val after = myStats()
        return RoundOutcome.Accepted(
            score = replay.score,
            previousBest = previousBest,
            rank = after.rank,
            rankChange = before.rank - after.rank,
            pointsToNextRank = after.pointsToNextRank,
            verifying = true,
            total = after.total,
        )
    }

    private fun reject(score: Int): RoundOutcome.Rejected {
        strikes = minOf(strikes + 1, 3)
        return RoundOutcome.Rejected(score = score, strike = strikes, maxStrikes = 3)
    }

    override suspend fun showRewardedAd(onShowing: () -> Unit): AdResult {
        delay(DemoSettings.AD_MS)
        return when (DemoSettings.ad.value) {
            DemoSettings.AdScenario.REWARDED -> {
                roundCredits.grant()
                AdResult.Rewarded
            }
            DemoSettings.AdScenario.NO_FILL -> AdResult.NoFill
            DemoSettings.AdScenario.CLOSED_EARLY -> AdResult.ClosedEarly
        }
    }

    private suspend fun latency() = delay(DemoSettings.latencyMs)

    private companion object {
        /** Mock totals: about five rounds' worth of points per player. */
        const val TOTAL_FACTOR = 5
    }
}
