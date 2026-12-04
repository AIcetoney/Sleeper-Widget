package dev.acetoney.sleeperwidget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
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
import dev.acetoney.sleeperwidget.data.GameState
import dev.acetoney.sleeperwidget.data.LeagueSnap
import dev.acetoney.sleeperwidget.data.PlayerSnap
import dev.acetoney.sleeperwidget.data.Snapshot
import dev.acetoney.sleeperwidget.data.Store
import dev.acetoney.sleeperwidget.data.displayName

/** One league: your starters against your opponent's, slot by slot. */
class TeamWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val firstSnap = Store.snapshot(context)
        val firstNicks = Store.nicknames(context)
        provideContent {
            val snap by Store.snapshotFlow(context).collectAsState(firstSnap)
            val nicks by Store.nicknamesFlow(context).collectAsState(firstNicks)
            val index = currentState<Preferences>()[SwitchLeagueAction.INDEX] ?: 0
            Content(snap, nicks, index)
        }
    }

    private data class Line(val slot: String, val mine: PlayerSnap?, val theirs: PlayerSnap?)

    @Composable
    private fun Content(snap: Snapshot?, nicks: Map<String, String>, index: Int) {
        val ctx = LocalContext.current
        val size = LocalSize.current
        val wide = size.width >= 480.dp
        val hPad = if (wide) 22.dp else 14.dp
        val leagues = snap?.leagues.orEmpty()

        Column(
            modifier = GlanceModifier.fillMaxSize().background(Palette.bg).cornerRadius(24.dp)
                .padding(start = hPad, end = hPad, top = if (wide) 14.dp else 6.dp, bottom = if (wide) 14.dp else 8.dp),
        ) {
            if (leagues.isEmpty()) {
                Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(snap?.error ?: "Loading…", style = style(Palette.muted, 13.sp, align = TextAlign.Center))
                }
                return@Column
            }
            val lg = leagues[((index % leagues.size) + leagues.size) % leagues.size]
            val open = actionStartActivity(SleeperLinks.intent(ctx, lg.id))

            Header(lg, nicks, wide, multiple = leagues.size > 1)
            Spacer(GlanceModifier.height(if (wide) 10.dp else 3.dp))
            WinBar(lg.winPct, size.width - hPad * 2, if (wide) 6.dp else 3.dp)
            Spacer(GlanceModifier.height(if (wide) 8.dp else 4.dp))

            val lines = lg.slots.indices.map { i -> Line(lg.slots[i], lg.mine.getOrNull(i), lg.theirs.getOrNull(i)) }
                .ifEmpty { lg.mine.mapIndexed { i, p -> Line("", p, lg.theirs.getOrNull(i)) } }
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(lines) { line -> PlayerRow(line, wide, open) }
            }
        }
    }

    @Composable
    private fun Header(lg: LeagueSnap, nicks: Map<String, String>, wide: Boolean, multiple: Boolean) {
        val ctx = LocalContext.current
        val big = if (wide) 22.sp else 16.sp
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (multiple) Arrow(R.drawable.ic_chevron_left, "Previous league", -1, wide)
            Text(
                text = lg.displayName(nicks),
                style = style(Palette.text, if (wide) 18.sp else 14.sp, bold = true),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight().padding(horizontal = 4.dp)
                    .clickable(actionStartActivity(SleeperLinks.intent(ctx, lg.id))),
            )
            Text(pts(lg.myPoints), style = style(Palette.text, big, bold = true))
            Spacer(GlanceModifier.width(8.dp))
            Text(lg.oppPoints?.let(::pts) ?: "Bye", style = style(Palette.muted, big))
            Text(
                text = when {
                    lg.oppPoints == null -> ""
                    lg.winPct == null -> "–"
                    else -> "${lg.winPct}%"
                },
                style = style(winColor(lg.winPct), if (wide) 15.sp else 13.sp, bold = true, align = TextAlign.End),
                modifier = GlanceModifier.width(if (wide) 52.dp else 42.dp),
            )
            Box(
                modifier = GlanceModifier.size(if (wide) 40.dp else 30.dp)
                    .clickable(actionRunCallback<RefreshAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    ImageProvider(R.drawable.ic_refresh),
                    contentDescription = "Refresh scores",
                    modifier = GlanceModifier.size(if (wide) 18.dp else 14.dp),
                )
            }
            if (multiple) Arrow(R.drawable.ic_chevron_right, "Next league", 1, wide)
        }
    }

    @Composable
    private fun Arrow(icon: Int, label: String, delta: Int, wide: Boolean) {
        Box(
            modifier = GlanceModifier.size(if (wide) 44.dp else 36.dp)
                .clickable(actionRunCallback<SwitchLeagueAction>(actionParametersOf(SwitchLeagueAction.DELTA to delta))),
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(icon), contentDescription = label, modifier = GlanceModifier.size(if (wide) 20.dp else 16.dp))
        }
    }

    @Composable
    private fun WinBar(pct: Int?, width: Dp, height: Dp) {
        val filled = width * ((pct ?: 0).coerceIn(0, 100) / 100f)
        Row(modifier = GlanceModifier.fillMaxWidth().height(height).background(Palette.track).cornerRadius(height / 2)) {
            if (pct != null && pct > 0) {
                Box(modifier = GlanceModifier.width(filled).height(height).background(winColor(pct))) {}
            }
        }
    }

    @Composable
    private fun PlayerRow(line: Line, wide: Boolean, open: androidx.glance.action.Action) {
        val font = if (wide) 17.sp else 14.sp
        val ptsW = if (wide) 58.dp else 46.dp
        Row(
            modifier = GlanceModifier.fillMaxWidth().height(if (wide) 34.dp else 26.dp).clickable(open),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = line.mine?.let { if (wide) it.fullName else it.shortName }.orEmpty(),
                style = style(Palette.text, font),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Points(line.mine, font, ptsW, dotFirst = true)
            Text(
                text = line.slot,
                style = style(Palette.dim, if (wide) 11.sp else 10.sp, bold = true, align = TextAlign.Center),
                modifier = GlanceModifier.width(if (wide) 46.dp else 34.dp),
            )
            Points(line.theirs, font, ptsW, dotFirst = false)
            Text(
                text = line.theirs?.let { if (wide) it.fullName else it.shortName }.orEmpty(),
                style = style(Palette.opp, font, align = TextAlign.End),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
    }

    @Composable
    private fun Points(p: PlayerSnap?, font: androidx.compose.ui.unit.TextUnit, width: Dp, dotFirst: Boolean) {
        val live = p?.state == GameState.LIVE
        val quiet = p == null || p.state == GameState.NOT_STARTED || p.state == GameState.EMPTY || p.state == GameState.BYE
        Row(
            modifier = GlanceModifier.width(width),
            horizontalAlignment = if (dotFirst) Alignment.End else Alignment.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (live && dotFirst) Text("● ", style = style(Palette.good, 8.sp))
            Text(p?.let(::playerPoints).orEmpty(), style = style(if (quiet) Palette.dim else Palette.text, font, bold = true))
            if (live && !dotFirst) Text(" ●", style = style(Palette.good, 8.sp))
        }
    }
}
