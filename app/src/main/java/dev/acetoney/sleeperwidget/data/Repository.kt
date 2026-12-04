package dev.acetoney.sleeperwidget.data

import android.content.Context
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/** Pulls everything from Sleeper and turns it into a [Snapshot]. */
object Repository {

    private const val PLAYERS_MAX_AGE = 7L * 24 * 60 * 60 * 1000   // once a week
    private const val PROJ_MAX_AGE = 3L * 60 * 60 * 1000            // every 3 hours

    suspend fun refresh(ctx: Context): Snapshot {
        val username = Store.username(ctx)
        if (username.isBlank()) {
            return Snapshot(error = "Open the app and enter your Sleeper username").also { Store.setSnapshot(ctx, it) }
        }
        val snap = try {
            build(ctx, username)
        } catch (e: Exception) {
            // Keep showing the last good scores, just flag the failure.
            val last = Store.snapshot(ctx)
            (last ?: Snapshot()).copy(error = "Couldn't refresh: ${e.message ?: e.javaClass.simpleName}")
        }
        Store.setSnapshot(ctx, snap)
        return snap
    }

    private fun build(ctx: Context, username: String): Snapshot {
        val state = SleeperApi.state().jsonObject
        val season = state.str("season") ?: error("No season in NFL state")
        val seasonType = state.str("season_type") ?: "regular"
        val week = state.int("display_week") ?: state.int("week") ?: 1
        if (seasonType != "regular" && seasonType != "post") {
            return Snapshot(season = season, week = week, updatedAt = now(), error = "No games right now")
        }

        val userId = SleeperApi.user(username).obj()?.str("user_id")
            ?: error("Sleeper user \"$username\" not found")

        val leagues = SleeperApi.leagues(userId, season).arr()
            .mapNotNull { it.obj() }
            .filter { it.str("status") == "in_season" || it.str("status") == "post_season" }

        val teamState = gameStates(ctx, seasonType, season, week)
        val players = cachedPlayers(ctx)
        val proj = cachedProjections(ctx, season, seasonType, week)
        val rosterIds = RosterIdCache(ctx)

        val out = leagues.map { lg ->
            val leagueId = lg.str("league_id")!!
            val myRoster = rosterIds.get(leagueId) ?: findMyRoster(leagueId, userId)?.also { rosterIds.put(leagueId, it) }
            buildLeague(lg, leagueId, myRoster, week, players, proj, teamState)
        }
        rosterIds.save()
        return Snapshot(season = season, week = week, updatedAt = now(), leagues = out)
    }

    private fun buildLeague(
        lg: JsonObject,
        leagueId: String,
        myRoster: Int?,
        week: Int,
        players: Map<String, PlayerInfo>,
        proj: Map<String, Proj>,
        teamState: Map<String, GameState>,
    ): LeagueSnap {
        val name = lg.str("name") ?: "League"
        val rec = lg["scoring_settings"]?.obj()?.dbl("rec") ?: 0.0
        val slots = (lg["roster_positions"]?.arr() ?: emptyList())
            .mapNotNull { it.prim() }
            .filter { it !in setOf("BN", "IR", "TAXI", "RES") }
            .map(::slotLabel)

        if (myRoster == null) return LeagueSnap(id = leagueId, name = name, myPoints = 0.0, slots = slots)

        val matchups = SleeperApi.matchups(leagueId, week).arr().mapNotNull { it.obj() }
        val mine = matchups.firstOrNull { it.int("roster_id") == myRoster }
            ?: return LeagueSnap(id = leagueId, name = name, myPoints = 0.0, slots = slots)
        val matchupId = mine.int("matchup_id")
        val opp = if (matchupId == null) null
        else matchups.firstOrNull { it.int("matchup_id") == matchupId && it.int("roster_id") != myRoster }

        fun side(entry: JsonObject): Pair<List<PlayerSnap>, WinProb.Side> {
            val ids = entry["starters"]?.arr()?.map { it.prim() ?: "0" } ?: emptyList()
            val pts = entry["starters_points"]?.arr()?.map { it.prim()?.toDoubleOrNull() ?: 0.0 } ?: emptyList()
            val rem = ArrayList<Double>()
            val snaps = ids.mapIndexed { i, id ->
                val scored = pts.getOrElse(i) { 0.0 }
                if (id == "0") return@mapIndexed PlayerSnap("Empty", "Empty", 0.0, GameState.EMPTY)
                val info = players[id]
                val team = if (info?.position == "DEF" || info == null && id.length <= 3) id else info?.team.orEmpty()
                val st = if (team.isEmpty()) GameState.BYE else teamState[team] ?: GameState.BYE
                val p = proj[id]?.forReceptionValue(rec) ?: 0.0
                rem += WinProb.remaining(p, scored, st)
                PlayerSnap(fullName(id, info), shortName(id, info), scored, st)
            }
            val current = entry.dbl("points") ?: pts.sum()
            return snaps to WinProb.Side(current, rem)
        }

        val (mySnaps, mySide) = side(mine)
        val (oppSnaps, oppSide) = opp?.let { side(it) } ?: (emptyList<PlayerSnap>() to null)
        return LeagueSnap(
            id = leagueId,
            name = name,
            myPoints = mySide.current,
            oppPoints = oppSide?.current,
            winPct = oppSide?.let { WinProb.percent(mySide, it) },
            slots = slots,
            mine = mySnaps,
            theirs = oppSnaps,
        )
    }

    private fun findMyRoster(leagueId: String, userId: String): Int? =
        SleeperApi.rosters(leagueId).arr().mapNotNull { it.obj() }.firstOrNull { r ->
            r.str("owner_id") == userId ||
                (r["co_owners"]?.arr()?.any { it.prim() == userId } ?: false)
        }?.int("roster_id")

    /** Team abbreviation to game state for this week, from the schedule. */
    private fun gameStates(ctx: Context, seasonType: String, season: String, week: Int): Map<String, GameState> {
        val games = runCatching { SleeperApi.schedule(seasonType, season).arr().mapNotNull { it.obj() } }
            .getOrElse { return emptyMap() }
        GameWindows.saveGameDates(ctx, games.mapNotNull { it.str("date") })
        val out = HashMap<String, GameState>()
        games.filter { it.int("week") == week }.forEach { g ->
            val st = when (g.str("status")) {
                "complete" -> GameState.FINAL
                "pre_game", null -> GameState.NOT_STARTED
                else -> GameState.LIVE
            }
            g.str("home")?.let { out[it] = st }
            g.str("away")?.let { out[it] = st }
        }
        return out
    }

    private fun cachedPlayers(ctx: Context): Map<String, PlayerInfo> {
        val file = File(ctx.filesDir, "players.tsv")
        if (file.exists() && now() - file.lastModified() < PLAYERS_MAX_AGE) {
            readPlayers(file)?.let { return it }
        }
        return runCatching {
            SleeperApi.players().also { map ->
                file.bufferedWriter().use { w ->
                    map.forEach { (id, p) -> w.write("$id\t${p.first}\t${p.last}\t${p.position}\t${p.team}\n") }
                }
            }
        }.getOrElse { readPlayers(file) ?: emptyMap() }
    }

    private fun readPlayers(file: File): Map<String, PlayerInfo>? = runCatching {
        if (!file.exists()) return null
        val out = HashMap<String, PlayerInfo>(16_000)
        file.forEachLine { line ->
            val f = line.split('\t')
            if (f.size >= 5) out[f[0]] = PlayerInfo(f[1], f[2], f[3], f[4])
        }
        out
    }.getOrNull()

    private fun cachedProjections(ctx: Context, season: String, seasonType: String, week: Int): Map<String, Proj> {
        val file = File(ctx.filesDir, "proj_${season}_${seasonType}_$week.tsv")
        if (file.exists() && now() - file.lastModified() < PROJ_MAX_AGE) {
            readProj(file)?.let { return it }
        }
        return runCatching {
            SleeperApi.projections(season, seasonType, week).also { map ->
                ctx.filesDir.listFiles { f -> f.name.startsWith("proj_") }?.forEach { it.delete() }
                file.bufferedWriter().use { w ->
                    map.forEach { (id, p) -> w.write("$id\t${p.ppr}\t${p.half}\t${p.std}\n") }
                }
            }
        }.getOrElse { readProj(file) ?: emptyMap() }
    }

    private fun readProj(file: File): Map<String, Proj>? = runCatching {
        if (!file.exists()) return null
        val out = HashMap<String, Proj>(2_000)
        file.forEachLine { line ->
            val f = line.split('\t')
            if (f.size >= 4) out[f[0]] = Proj(f[1].toDouble(), f[2].toDouble(), f[3].toDouble())
        }
        out
    }.getOrNull()

    private fun fullName(id: String, p: PlayerInfo?): String = when {
        p == null -> id
        p.position == "DEF" -> p.last.ifEmpty { id }
        else -> "${p.first} ${p.last}".trim().ifEmpty { id }
    }

    private fun shortName(id: String, p: PlayerInfo?): String = when {
        p == null -> id
        p.position == "DEF" -> p.last.ifEmpty { id }
        p.first.isEmpty() -> p.last
        p.first.contains('.') -> "${p.first} ${p.last}"   // e.g. "D.J. Moore" stays as is
        else -> "${p.first.first()}. ${p.last}"
    }

    private fun slotLabel(pos: String): String = when (pos) {
        "FLEX" -> "FLX"
        "SUPER_FLEX" -> "SF"
        "REC_FLEX" -> "W/T"
        "WRRB_FLEX" -> "W/R"
        "IDP_FLEX" -> "IDP"
        else -> pos
    }

    private fun now() = System.currentTimeMillis()

    // Small JSON helpers
    private fun JsonElement.obj(): JsonObject? = this as? JsonObject
    private fun JsonElement.arr(): List<JsonElement> = (this as? JsonArray) ?: emptyList()
    private fun JsonElement.prim(): String? = if (this is JsonNull) null else runCatching { jsonPrimitive.contentOrNull }.getOrNull()
    private fun JsonObject.str(key: String): String? = this[key]?.prim()
    private fun JsonObject.int(key: String): Int? = this[key]?.let { if (it is JsonNull) null else runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
    private fun JsonObject.dbl(key: String): Double? = this[key]?.let { if (it is JsonNull) null else runCatching { it.jsonPrimitive.doubleOrNull }.getOrNull() }

    /** Remembers which roster is ours in each league, so rosters aren't refetched every 15 minutes. */
    private class RosterIdCache(ctx: Context) {
        private val file = File(ctx.filesDir, "roster_ids.tsv")
        private val map = HashMap<String, Int>().apply {
            if (file.exists()) file.forEachLine { l ->
                val f = l.split('\t'); if (f.size == 2) f[1].toIntOrNull()?.let { put(f[0], it) }
            }
        }
        fun get(id: String) = map[id]
        fun put(id: String, v: Int) { map[id] = v }
        fun save() = file.writeText(map.entries.joinToString("") { "${it.key}\t${it.value}\n" })
    }
}
