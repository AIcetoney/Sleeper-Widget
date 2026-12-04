package dev.acetoney.sleeperwidget

import android.app.Application
import dev.acetoney.sleeperwidget.work.RefreshWorker

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        RefreshWorker.schedule(this)
    }
}
