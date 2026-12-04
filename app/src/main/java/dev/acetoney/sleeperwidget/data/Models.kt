package dev.acetoney.sleeperwidget.data

import kotlinx.serialization.Serializable

/** Everything the widgets need, saved after each refresh. */
@Serializable
data class Snapshot(
    val season: String = "",
    val week: Int = 0,
    val updatedAt: Long = 0L,
    val leagues: List<LeagueSnap> = emptyList(),
    val error: String? = null,
)

@Serializable
data class LeagueSnap(
    val id: String,
    val name: String,
    val myPoints: Double,
    /** Null when there is no opponent this week (bye or eliminated). */
    val oppPoints: Double? = null,
    /** 0 to 100, null when it can't be worked out. */
    val winPct: Int? = null,
    val slots: List<String> = emptyList(),
    val mine: List<PlayerSnap> = emptyList(),
    val theirs: List<PlayerSnap> = emptyList(),
)

@Serializable
data class PlayerSnap(
    val fullName: String,
    val shortName: String,
    val points: Double,
    val state: GameState,
)

@Serializable
enum class GameState { NOT_STARTED, LIVE, FINAL, BYE, EMPTY }
