package dev.acetoney.sleeperwidget.data

import android.util.JsonReader
import android.util.JsonToken
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Thin wrapper over Sleeper's read-only API.
 * api.sleeper.app/v1 is the documented API. api.sleeper.com (projections, schedule)
 * is undocumented, so every caller treats it as optional.
 */
object SleeperApi {
    private const val V1 = "https://api.sleeper.app/v1"
    private const val UNDOC = "https://api.sleeper.com"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    private fun open(url: String): okhttp3.Response {
        val res = client.newCall(Request.Builder().url(url).build()).execute()
        if (!res.isSuccessful) {
            res.close()
            throw IOException("HTTP ${res.code} for $url")
        }
        return res
    }

    fun get(url: String): JsonElement = open(url).use { res ->
        json.parseToJsonElement(res.body!!.string())
    }

    fun state(): JsonElement = get("$V1/state/nfl")
    fun user(username: String): JsonElement = get("$V1/user/$username")
    fun leagues(userId: String, season: String): JsonElement = get("$V1/user/$userId/leagues/nfl/$season")
    fun rosters(leagueId: String): JsonElement = get("$V1/league/$leagueId/rosters")
    fun matchups(leagueId: String, week: Int): JsonElement = get("$V1/league/$leagueId/matchups/$week")
    fun schedule(seasonType: String, season: String): JsonElement = get("$UNDOC/schedule/nfl/$seasonType/$season")

    /** Streams the ~5 MB player list and keeps only what the widget shows. */
    fun players(): Map<String, PlayerInfo> = open("$V1/players/nfl").use { res ->
        val out = HashMap<String, PlayerInfo>(16_000)
        JsonReader(InputStreamReader(res.body!!.byteStream(), Charsets.UTF_8)).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                val id = r.nextName()
                var first = ""; var last = ""; var pos = ""; var team = ""
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "first_name" -> first = r.str()
                        "last_name" -> last = r.str()
                        "position" -> pos = r.str()
                        "team" -> team = r.str()
                        else -> r.skipValue()
                    }
                }
                r.endObject()
                out[id] = PlayerInfo(first, last, pos, team)
            }
            r.endObject()
        }
        out
    }

    /** Streams one week of projections: player id to (ppr, half, standard). */
    fun projections(season: String, seasonType: String, week: Int): Map<String, Proj> {
        val positions = listOf("QB", "RB", "WR", "TE", "K", "DEF")
            .joinToString("") { "&position%5B%5D=$it" }
        val url = "$UNDOC/projections/nfl/$season/$week?season_type=$seasonType$positions"
        return open(url).use { res ->
            val out = HashMap<String, Proj>(2_000)
            JsonReader(InputStreamReader(res.body!!.byteStream(), Charsets.UTF_8)).use { r ->
                r.beginArray()
                while (r.hasNext()) {
                    var id = ""; var ppr = 0.0; var half = 0.0; var std = 0.0
                    r.beginObject()
                    while (r.hasNext()) {
                        when (r.nextName()) {
                            "player_id" -> id = r.str()
                            "stats" -> {
                                if (r.peek() == JsonToken.NULL) { r.nextNull(); continue }
                                r.beginObject()
                                while (r.hasNext()) {
                                    when (r.nextName()) {
                                        "pts_ppr" -> ppr = r.num()
                                        "pts_half_ppr" -> half = r.num()
                                        "pts_std" -> std = r.num()
                                        else -> r.skipValue()
                                    }
                                }
                                r.endObject()
                            }
                            else -> r.skipValue()
                        }
                    }
                    r.endObject()
                    if (id.isNotEmpty()) out[id] = Proj(ppr, half, std)
                }
                r.endArray()
            }
            out
        }
    }

    private fun JsonReader.str(): String = when (peek()) {
        JsonToken.NULL -> { nextNull(); "" }
        JsonToken.STRING, JsonToken.NUMBER -> nextString()
        else -> { skipValue(); "" }
    }

    private fun JsonReader.num(): Double = when (peek()) {
        JsonToken.NUMBER -> nextDouble()
        JsonToken.STRING -> nextString().toDoubleOrNull() ?: 0.0
        else -> { skipValue(); 0.0 }
    }
}

data class PlayerInfo(val first: String, val last: String, val position: String, val team: String)

data class Proj(val ppr: Double, val half: Double, val std: Double) {
    fun forReceptionValue(rec: Double): Double = when {
        rec >= 0.75 -> ppr
        rec >= 0.25 -> half
        else -> std
    }
}
