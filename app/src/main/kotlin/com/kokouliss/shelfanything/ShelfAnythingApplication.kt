package com.kokouliss.shelfanything

import android.app.Application
import com.kokouliss.shelfanything.core.data.log.AppLog
import com.kokouliss.shelfanything.feature.auth.restoreNightMode
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ShelfAnythingApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // First, so that everything after it, a crash included, is in the log file.
        AppLog.init(this)
        // Before any screen exists, so the first one already has the chosen light or dark look.
        restoreNightMode(this)
    }
}
