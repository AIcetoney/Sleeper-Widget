package dev.acetoney.sleeperwidget.data

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Our own estimate of win chance (Sleeper's in-app number isn't in its API).
 * Expected final = points so far + projected points still to come.
 * Each player still to play adds uncertainty; the gap between the two
 * expected totals, measured against that uncertainty, gives the probability.
 */
object WinProb {

    data class Side(val current: Double, val remaining: List<Double>)

    /** Points a starter is still expected to add. */
    fun remaining(projection: Double, scored: Double, state: GameState): Double = when (state) {
        GameState.NOT_STARTED -> max(projection, 0.0)
        // We don't know the game clock, so assume a live game is about half done.
        GameState.LIVE -> max(projection - scored, 0.0) * 0.5
        else -> 0.0
    }

    fun percent(me: Side, opp: Side): Int {
        val expMe = me.current + me.remaining.sum()
        val expOpp = opp.current + opp.remaining.sum()
        val variance = (me.remaining + opp.remaining).sumOf { val sd = spread(it); sd * sd }
        val p = if (variance < 1e-9) {
            when {
                expMe > expOpp -> 1.0
                expMe < expOpp -> 0.0
                else -> 0.5
            }
        } else {
            normalCdf((expMe - expOpp) / sqrt(variance))
        }
        return (p * 100).roundToInt().coerceIn(0, 100)
    }

    /** Standard deviation for a player's remaining points (wider for bigger projections). */
    private fun spread(remaining: Double): Double = if (remaining <= 0.0) 0.0 else 0.45 * remaining + 1.5

    private fun normalCdf(z: Double): Double = 0.5 * (1 + erf(z / sqrt(2.0)))

    /** Abramowitz and Stegun 7.1.26, accurate to about 1e-7. */
    private fun erf(x: Double): Double {
        val t = 1.0 / (1.0 + 0.3275911 * abs(x))
        val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
        return if (x >= 0) y else -y
    }
}
