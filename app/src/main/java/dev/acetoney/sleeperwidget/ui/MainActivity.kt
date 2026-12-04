package dev.acetoney.sleeperwidget.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.acetoney.sleeperwidget.data.Store
import androidx.glance.appwidget.updateAll
import dev.acetoney.sleeperwidget.widget.MatchupsWidget
import dev.acetoney.sleeperwidget.widget.TeamWidget
import dev.acetoney.sleeperwidget.widget.clockTime
import dev.acetoney.sleeperwidget.work.RefreshWorker
import kotlinx.coroutines.launch

/** Settings: Sleeper username and optional short names for leagues. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF4FD1C5),
                    background = Color(0xFF12161C),
                    surface = Color(0xFF12161C),
                ),
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Settings()
                }
            }
        }
    }
}

@Composable
private fun Settings() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedName by Store.usernameFlow(ctx).collectAsState(initial = null)
    val snap by Store.snapshotFlow(ctx).collectAsState(initial = null)
    val savedNicks by Store.nicknamesFlow(ctx).collectAsState(initial = emptyMap())

    var name by remember { mutableStateOf("") }
    var loadedName by remember { mutableStateOf(false) }
    LaunchedEffect(savedName) {
        if (!loadedName && savedName != null) { name = savedName!!; loadedName = true }
    }
    val nickEdits = remember { mutableStateMapOf<String, String>() }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Sleeper Widget", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            "Add the Matchups and My Team widgets from your home screen's widget list. " +
                "Scores refresh every 15 minutes during games; tap the time on a widget to refresh right away.",
            color = Color(0xFF9AA4B2), fontSize = 14.sp,
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Sleeper username") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                scope.launch {
                    Store.setUsername(ctx, name)
                    RefreshWorker.schedule(ctx)
                    RefreshWorker.refreshNow(ctx)
                }
            }) { Text("Save") }
            OutlinedButton(onClick = { RefreshWorker.refreshNow(ctx) }) { Text("Refresh now") }
        }

        val s = snap
        if (s != null) {
            val status = buildString {
                if (s.week > 0) append("Week ${s.week} · ")
                append("Updated ${clockTime(ctx, s.updatedAt)}")
            }
            Text(status, color = Color(0xFF9AA4B2), fontSize = 13.sp)
            s.error?.let { Text(it, color = Color(0xFFF59E5B), fontSize = 13.sp) }
        }

        val leagues = s?.leagues.orEmpty()
        if (leagues.isNotEmpty()) {
            HorizontalDivider()
            Text("League nicknames", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Optional. A short name keeps long league names from being cut off.", color = Color(0xFF9AA4B2), fontSize = 13.sp)
            leagues.forEach { lg ->
                OutlinedTextField(
                    value = nickEdits[lg.id] ?: savedNicks[lg.id].orEmpty(),
                    onValueChange = { nickEdits[lg.id] = it },
                    label = { Text(lg.name) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Button(onClick = {
                scope.launch {
                    val merged = savedNicks.toMutableMap().apply { putAll(nickEdits) }
                    Store.setNicknames(ctx, merged)
                    MatchupsWidget().updateAll(ctx)
                    TeamWidget().updateAll(ctx)
                }
            }) { Text("Save nicknames") }
        }
        Spacer(Modifier.height(24.dp))
    }
}
