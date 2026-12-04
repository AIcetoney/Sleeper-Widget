package dev.acetoney.sleeperwidget.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.text.FontWeight
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.acetoney.sleeperwidget.data.GameState
import dev.acetoney.sleeperwidget.data.PlayerSnap
import dev.acetoney.sleeperwidget.data.Store
import dev.acetoney.sleeperwidget.work.RefreshWorker
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object Palette {
    val bg = Color(0xFF12161C)
    val surface = Color(0xFF1B212A)
    val text = Color(0xFFE8ECF1)
    val opp = Color(0xFFC3CAD4)
    val muted = Color(0xFF9AA4B2)
    val dim = Color(0xFF6B7480)
    val line = Color(0xFF262E39)
    val track = Color(0xFF333C48)
    val good = Color(0xFF4FD1C5)
    val bad = Color(0xFFF59E5B)
}

fun style(
    color: Color,
    size: TextUnit,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Start,
) = TextStyle(
    color = ColorProvider(color),
    fontSize = size,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    textAlign = align,
)

fun winColor(pct: Int?): Color = when {
    pct == null -> Palette.muted
    pct >= 50 -> Palette.good
    else -> Palette.bad
}

fun pts(v: Double): String = String.format(Locale.US, "%.1f", v)

fun playerPoints(p: PlayerSnap): String = when (p.state) {
    GameState.NOT_STARTED, GameState.EMPTY -> "–"
    GameState.BYE -> if (p.points == 0.0) "BYE" else pts(p.points)
    else -> pts(p.points)
}

fun clockTime(ctx: Context, millis: Long): String =
    if (millis == 0L) "–" else DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis))

/** Opens a league in the Sleeper app if it handles league links, else the app, else the website. */
object SleeperLinks {
    private const val PKG = "com.sleeperbot"

    fun intent(ctx: Context, leagueId: String?): Intent {
        val pm = ctx.packageManager
        val url = leagueId?.let { "https://sleeper.com/leagues/$it" } ?: "https://sleeper.com"
        if (leagueId != null) {
            val deep = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(PKG)
            if (deep.resolveActivity(pm) != null) return deep.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        pm.getLaunchIntentForPackage(PKG)?.let { return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RefreshWorker.refreshNow(context)
    }
}

class SwitchLeagueAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val delta = parameters[DELTA] ?: 1
        val count = Store.snapshot(context)?.leagues?.size ?: 0
        if (count == 0) return
        updateAppWidgetState(context, glanceId) { prefs ->
            val cur = prefs[INDEX] ?: 0
            prefs[INDEX] = ((cur + delta) % count + count) % count
        }
        TeamWidget().update(context, glanceId)
    }

    companion object {
        val DELTA = ActionParameters.Key<Int>("delta")
        val INDEX = intPreferencesKey("leagueIndex")
    }
}

class MatchupsReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = MatchupsWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
        RefreshWorker.refreshNow(context)
    }
}

class TeamReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TeamWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
        RefreshWorker.refreshNow(context)
    }
}
