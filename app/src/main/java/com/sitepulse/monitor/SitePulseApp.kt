package com.sitepulse.monitor

import android.app.Application
import com.sitepulse.monitor.alerts.AlertNotifier
import com.sitepulse.monitor.alerts.BackgroundCheckWorker
import com.sitepulse.monitor.data.AppStorage

class SitePulseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AlertNotifier.ensureNotificationChannel(this)
        val settings = AppStorage(this).loadSettings()
        if (settings.backgroundCheckEnabled) {
            BackgroundCheckWorker.setEnabled(this, true)
        }
    }
}
