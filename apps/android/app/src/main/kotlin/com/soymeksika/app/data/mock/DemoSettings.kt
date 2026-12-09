package com.soymeksika.app.data.mock

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Switches that let anyone review every screen state with mock data. They are changed from
 * the "Modo demo" section of the profile screen (debug builds only).
 *
 * Sign-in shortcuts: any 10-digit number works; the SMS code 000000 is always wrong
 * (three wrong codes lock you out), any other 6 digits are right.
 */
object DemoSettings {
    enum class HomeScenario(val label: String) { LIVE("Evento en vivo"), UPCOMING("Próximo evento"), EMPTY("Sin eventos") }

    enum class AdScenario(val label: String) {
        REWARDED("Anuncio OK"),
        NO_FILL("Sin anuncio"),
        CLOSED_EARLY("Cerrado antes"),
        DAILY_LIMIT("Límite diario"),
    }

    enum class RoundScenario(val label: String) { ACCEPTED("Partida válida"), REJECTED("Antitrampas"), OFFLINE("Sin conexión") }

    val home = MutableStateFlow(HomeScenario.LIVE)
    val ad = MutableStateFlow(AdScenario.REWARDED)
    val round = MutableStateFlow(RoundScenario.ACCEPTED)

    /** How long the pretend rewarded ad runs. */
    const val AD_MS = 5_000L

    /** Pretend network latency so loading states are visible. */
    var latencyMs: Long = 450
}
