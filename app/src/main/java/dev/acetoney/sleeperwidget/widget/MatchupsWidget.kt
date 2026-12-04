package dev.acetoney.sleeperwidget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.GridCells
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.LazyVerticalGrid
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import dev.acetoney.sleeperwidget.R
import dev.acetoney.sleeperwidget.data.LeagueSnap
import dev.acetoney.sleeperwidget.data.Snapshot
import dev.acetoney.sleeperwidget.data.Store
import dev.acetoney.sleeperwidget.data.displayName

/** Every league's score and win chance, one line each. */
class MatchupsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val firstSnap = Store.snapshot(context)
        val firstNicks = Store.nicknames(context)
        provideContent {
            val snap by Store.snapshotFlow(context).collectAsState(firstSnap)
            val nicks by Store.nicknamesFlow(context).collectAsState(firstNicks)
            Content(snap, nicks)
        }
    }

    @Composable
    private fun Content(snap: Snapshot?, nicks: Map<String, String>) {
        val ctx = LocalContext.current
        val wide = LocalSize.current.width >= 480.dp
        Column(
            modifier = GlanceModifier.fillMaxSize().background(Palette.bg).cornerRadius(24.dp)
                .padding(horizontal = if (wide) 20.dp else 16.dp, vertical = if (wide) 16.dp else 10.dp),
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (snap != null && snap.week > 0) "Week ${snap.week}" else "Sleeper",
                    style = style(Palette.text, if (wide) 18.sp else 13.sp, bold = true),
                    modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(SleeperLinks.intent(ctx, null))),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = GlanceModifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp)
                        .clickable(actionRunCallback<RefreshAction>()),
                ) {
                    val stale = snap?.error != null && (snap.leagues.isNotEmpty())
                    Text(
                        text = (if (wide) "Updated " else "") + clockTime(ctx, snap?.updatedAt ?: 0L),
                        style = style(if (stale) Palette.bad else Palette.muted, if (wide) 13.sp else 11.sp),
                    )
                    Spacer(GlanceModifier.width(5.dp))
                    Image(
                        provider = ImageProvider(R.drawable.ic_refresh),
                        contentDescription = "Refresh scores",
                        modifier = GlanceModifier.size(if (wide) 16.dp else 14.dp),
                    )
                }
            }
            Spacer(GlanceModifier.height(if (wide) 10.dp else 4.dp))

            val leagues = snap?.leagues.orEmpty()
            when {
                leagues.isEmpty() -> Message(snap?.error ?: "Loading…")
                wide -> LazyVerticalGrid(gridCells = GridCells.Fixed(2), modifier = GlanceModifier.fillMaxSize()) {
                    items(leagues, itemId = { it.id.hashCode().toLong() }) { lg -> Card(lg, nicks) }
                }
                else -> LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    items(leagues, itemId = { it.id.hashCode().toLong() }) { lg -> Line(lg, nicks) }
                }
            }
        }
    }

    @Composable
    private fun Line(lg: LeagueSnap, nicks: Map<String, String>) {
        val ctx = LocalContext.current
        Column(modifier = GlanceModifier.fillMaxWidth()) {
            Box(modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(Palette.line)) {}
            Row(
                modifier = GlanceModifier.fillMaxWidth().height(34.dp)
                    .clickable(actionStartActivity(SleeperLinks.intent(ctx, lg.id))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = lg.displayName(nicks),
                    style = style(Palette.text, 15.sp, bold = true),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Text(winLabel(lg, short = true), style = style(winColor(lg.winPct), 13.sp, bold = true, align = TextAlign.End), modifier = GlanceModifier.width(46.dp))
                Text(pts(lg.myPoints), style = style(Palette.text, 15.sp, bold = true, align = TextAlign.End), modifier = GlanceModifier.width(54.dp))
                Text(lg.oppPoints?.let(::pts) ?: "–", style = style(Palette.muted, 15.sp, align = TextAlign.End), modifier = GlanceModifier.width(54.dp))
            }
        }
    }

    @Composable
    private fun Card(lg: LeagueSnap, nicks: Map<String, String>) {
        val ctx = LocalContext.current
        Box(modifier = GlanceModifier.fillMaxWidth().padding(5.dp)) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().background(Palette.surface).cornerRadius(16.dp).padding(14.dp)
                    .clickable(actionStartActivity(SleeperLinks.intent(ctx, lg.id))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(lg.displayName(nicks), style = style(Palette.text, 17.sp, bold = true), maxLines = 1)
                    Spacer(GlanceModifier.height(4.dp))
                    Text(winLabel(lg, short = false), style = style(winColor(lg.winPct), 14.sp, bold = true))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(pts(lg.myPoints), style = style(Palette.text, 26.sp, bold = true))
                    Text(lg.oppPoints?.let(::pts) ?: "–", style = style(Palette.muted, 17.sp))
                }
            }
        }
    }

    @Composable
    private fun Message(text: String) {
        Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text, style = style(Palette.muted, 13.sp, align = TextAlign.Center))
        }
    }

    private fun winLabel(lg: LeagueSnap, short: Boolean): String = when {
        lg.oppPoints == null -> "Bye"
        lg.winPct == null -> "–"
        short -> "${lg.winPct}%"
        else -> "${lg.winPct}% to win"
    }
}
