package com.soymeksika.app.ui.rewards

import com.soymeksika.app.data.model.Badge
import com.soymeksika.app.data.model.BadgeKind
import com.soymeksika.app.data.model.Champion
import com.soymeksika.app.data.model.EventStatus
import com.soymeksika.app.data.model.FinalResults
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.Leaderboard
import com.soymeksika.app.data.model.MyEventStats
import com.soymeksika.app.data.model.Standing
import java.time.Duration
import java.time.Instant

/** Sample data for the @Previews in this package (same numbers as the mockups). */
internal object RewardPreviewData {
    private val now: Instant = Instant.parse("2026-12-09T18:00:00Z")

    val liveEvent = GameEvent(
        id = "reto-navideno",
        name = "Reto Navideño",
        rewardsSummary = "Corona para el #1 · trofeos top 3 · insignia top 10",
        startsAt = now.minus(Duration.ofDays(5)),
        endsAt = now.plus(Duration.ofDays(2)),
        status = EventStatus.LIVE,
        players = 1284,
    )

    val pastEvents = listOf(
        liveEvent.copy(
            id = "copa-de-muertos",
            name = "Copa de Muertos",
            endsAt = now.minus(Duration.ofDays(33)),
            status = EventStatus.FINAL,
            players = 977,
        ),
        liveEvent.copy(
            id = "copa-patria",
            name = "Copa Patria",
            endsAt = now.minus(Duration.ofDays(83)),
            status = EventStatus.FINAL,
            players = 812,
        ),
    )

    val standings = listOf(
        "dedos_de_oro" to 142, "la_guera_mx" to 138, "chilango_tap" to 131, "norteño_rapido" to 127,
        "tapatia_99" to 124, "el_mero_mero" to 121, "taquero_veloz" to 118, "oaxaca_flash" to 116,
        "yucateco_flash" to 107, "dedito_loco" to 105, "tacos_al_tap" to 104, "rayo_regio" to 104,
    ).mapIndexed { i, (name, score) -> Standing(i + 1, name, score, isMe = name == "taquero_veloz") }

    val leaderboard = Leaderboard(
        event = liveEvent,
        top = standings,
        me = standings[6],
        myStats = MyEventStats(best = 118, rank = 7, roundsPlayed = 23, pointsToTop10 = 0, pointsToNextRank = 3),
    )

    val leaderboardOutside = leaderboard.copy(
        me = Standing(42, "taquero_veloz", 87, isMe = true),
        myStats = MyEventStats(best = 87, rank = 42, roundsPlayed = 22, pointsToTop10 = 19, pointsToNextRank = 1),
    )

    val finalResults = FinalResults(
        event = liveEvent.copy(status = EventStatus.REVIEW),
        podium = standings.take(3),
        me = standings[6],
        myRounds = 23,
        earnedBadgeId = "top10-reto-navideno",
        officialResultsDate = "24 dic",
    )

    val badges = listOf(
        Badge("top10-reto-navideno", "Top 10", "Reto Navideño", "10", BadgeKind.TOP10, earned = true, isNew = true, eventId = "reto-navideno"),
        Badge("bronze-copa-patria", "Bronce", "Copa Patria", "3", BadgeKind.BRONZE, earned = true, eventId = "copa-patria"),
        Badge("participant", "Participante", "4 eventos", "x4", BadgeKind.PARTICIPANT, earned = true),
        Badge("crown", "Corona", "Gana un evento", "1", BadgeKind.CROWN, earned = false),
        Badge("silver", "Plata", "Queda 2º", "2", BadgeKind.SILVER, earned = false),
        Badge("150", "150+", "Llega a 150 pts", "150", BadgeKind.MILESTONE, earned = false),
    )

    val champions = listOf(
        Champion("dedos_de_oro", "Reto Navideño", "dic 2026", 142),
        Champion("la_guera_mx", "Copa de Muertos", "nov 2026", 139),
        Champion("norteño_rapido", "Copa Patria", "sep 2026", 133),
    )
}
