package dev.acetoney.sleeperwidget.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Invisible hop used by widget taps: works out at tap time how to open Sleeper
 * (league link in the app, else the app itself, else the website) and closes.
 */
class OpenSleeperActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val leagueId = intent.getStringExtra(EXTRA_LEAGUE)?.takeIf { it.isNotBlank() }
        val url = leagueId?.let { "https://sleeper.com/leagues/$it" } ?: "https://sleeper.com"
        // Sleeper's league web links bounce out to the browser, so open the app itself.
        // An explicit MAIN/LAUNCHER intent works even without package-visibility queries.
        val attempts = buildList {
            add(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(PKG))
            packageManager.getLaunchIntentForPackage(PKG)?.let { add(it) }
            add(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
        for (i in attempts) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                break
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        finish()
    }

    companion object {
        const val EXTRA_LEAGUE = "leagueId"
        private const val PKG = "com.sleeperbot"
    }
}
