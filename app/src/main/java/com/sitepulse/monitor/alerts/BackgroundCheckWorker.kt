package com.sitepulse.monitor.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sitepulse.monitor.data.AppStorage
import com.sitepulse.monitor.data.PlatformType
import com.sitepulse.monitor.net.AnalyticsClient
import java.util.concurrent.TimeUnit

class BackgroundCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val storage = AppStorage(applicationContext)
        val sites = storage.loadSites().filter { it.enabled && it.platform != PlatformType.DEMO }
        if (sites.isEmpty()) return Result.success()

        var rules = storage.loadRules()
        val channels = storage.loadChannels()
        val records = storage.loadRecords().toMutableList()

        for (site in sites) {
            val snap = AnalyticsClient.fetchSnapshot(site)
            val outcome = AlertNotifier.evaluateRules(
                context = applicationContext,
                site = site,
                snapshot = snap,
                previousOnline = null,
                rules = rules,
                channels = channels
            )
            rules = outcome.updatedRules
            if (outcome.newRecords.isNotEmpty()) {
                records.addAll(0, outcome.newRecords)
            }
        }
        storage.saveRules(rules)
        storage.saveRecords(records)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "sitepulse_bg_check"

        fun setEnabled(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<BackgroundCheckWorker>(15, TimeUnit.MINUTES)
                    .build()
                wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
            } else {
                wm.cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
