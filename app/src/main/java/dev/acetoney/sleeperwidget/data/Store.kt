package dev.acetoney.sleeperwidget.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Small settings and the latest snapshot, kept in DataStore. */
object Store {
    private val USERNAME = stringPreferencesKey("username")
    private val NICKNAMES = stringPreferencesKey("nicknames")
    private val SNAPSHOT = stringPreferencesKey("snapshot")

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun usernameFlow(ctx: Context): Flow<String> =
        ctx.dataStore.data.map { it[USERNAME].orEmpty() }

    suspend fun username(ctx: Context): String = usernameFlow(ctx).first()

    suspend fun setUsername(ctx: Context, name: String) {
        ctx.dataStore.edit { it[USERNAME] = name.trim() }
    }

    fun nicknamesFlow(ctx: Context): Flow<Map<String, String>> =
        ctx.dataStore.data.map { decodeNicknames(it) }

    suspend fun nicknames(ctx: Context): Map<String, String> = nicknamesFlow(ctx).first()

    suspend fun setNicknames(ctx: Context, map: Map<String, String>) {
        val clean = map.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
        ctx.dataStore.edit { it[NICKNAMES] = json.encodeToString(clean) }
    }

    fun snapshotFlow(ctx: Context): Flow<Snapshot?> =
        ctx.dataStore.data.map { prefs ->
            prefs[SNAPSHOT]?.let { runCatching { json.decodeFromString<Snapshot>(it) }.getOrNull() }
        }

    suspend fun snapshot(ctx: Context): Snapshot? = snapshotFlow(ctx).first()

    suspend fun setSnapshot(ctx: Context, snap: Snapshot) {
        ctx.dataStore.edit { it[SNAPSHOT] = json.encodeToString(snap) }
    }

    private fun decodeNicknames(prefs: Preferences): Map<String, String> =
        prefs[NICKNAMES]?.let { runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull() }
            ?: emptyMap()
}

/** League name to show: the nickname if one is set. */
fun LeagueSnap.displayName(nicknames: Map<String, String>): String = nicknames[id] ?: name
