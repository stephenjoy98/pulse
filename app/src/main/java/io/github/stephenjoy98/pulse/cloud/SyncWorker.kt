package io.github.stephenjoy98.pulse.cloud

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stephenjoy98.pulse.data.Collector
import io.github.stephenjoy98.pulse.data.Prefs
import java.util.concurrent.TimeUnit

/**
 * Backs up as often as chosen (every day at first) and when Pulse is opened, if that's on. The other devices' counts are downloaded either way,
 * since someone signed in wants to see them.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!FirebaseGate.isConfigured(context) || FirebaseGate.auth.currentUser == null) return Result.success()
        return try {
            if (Prefs.autoBackup.value) {
                Collector.collect(context)
                Backup.backUpByItself(context)
            } else {
                Backup.refresh(context)
            }
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val AGAIN_AFTER_MS = 5 * 60_000L
        private var lastOpened = 0L

        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(if (Prefs.backupWifiOnly.value) NetworkType.UNMETERED else NetworkType.CONNECTED).build()

        /** Call again after a change of the frequency or the Wi-Fi setting. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "backup", ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<SyncWorker>(Prefs.backupEveryHours.value.toLong(), TimeUnit.HOURS).setConstraints(constraints()).build(),
            )
        }

        /** Something was deleted, which the backup should soon follow. */
        fun onDeleted(context: Context) {
            if (Account.user.value == null || !Prefs.autoBackup.value) return
            WorkManager.getInstance(context).enqueueUniqueWork(
                "backup-now", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints()).build(),
            )
        }

        /** Pulse was opened: not again within minutes, for someone going back and forth between apps. */
        fun onOpen(context: Context) {
            // Signed out there's nothing to do, and signing in must not have to wait.
            if (Account.user.value == null) return
            val now = System.currentTimeMillis()
            if (now - lastOpened < AGAIN_AFTER_MS) return
            lastOpened = now
            WorkManager.getInstance(context).enqueueUniqueWork(
                "backup-now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints()).build(),
            )
        }
    }
}
