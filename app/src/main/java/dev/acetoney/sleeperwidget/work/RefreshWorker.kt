package dev.acetoney.sleeperwidget.work

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.acetoney.sleeperwidget.data.GameWindows
import dev.acetoney.sleeperwidget.data.Repository
import dev.acetoney.sleeperwidget.data.Store
import dev.acetoney.sleeperwidget.widget.MatchupsWidget
import dev.acetoney.sleeperwidget.widget.TeamWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Runs every 15 minutes, but only touches the network during game windows
 * (or once every 12 hours outside them, to pick up lineup and week changes).
 */
class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val force = inputData.getBoolean(KEY_FORCE, false)
        if (!force) {
            val last = Store.snapshot(applicationContext)?.updatedAt ?: 0L
            val stale = System.currentTimeMillis() - last > 12 * 60 * 60 * 1000L
            if (!GameWindows.isActive(applicationContext) && !stale) return Result.success()
        }
        withContext(Dispatchers.IO) { Repository.refresh(applicationContext) }
        MatchupsWidget().updateAll(applicationContext)
        TeamWidget().updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val KEY_FORCE = "force"
        private const val PERIODIC = "sleeper-refresh"
        private const val NOW = "sleeper-refresh-now"

        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES)
                .setConstraints(network)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun refreshNow(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setConstraints(network)
                .setInputData(workDataOf(KEY_FORCE to true))
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, req)
        }
    }
}
