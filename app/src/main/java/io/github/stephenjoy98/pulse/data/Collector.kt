package io.github.stephenjoy98.pulse.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stephenjoy98.pulse.Connection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Moves the reader's totals into [Counts]: while a page is open, and every 15 minutes (the shortest Android allows) in
 * the background. What the reader hasn't handed over when the phone restarts is lost, so at most those 15 minutes.
 */
class Collector(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Shevery hands over the connection a moment after the app's process starts.
        if (Prefs.counting.value) Connection.awaitReady(15_000)
        collect(applicationContext)
        withContext(Dispatchers.IO) { runCatching { Usage.store(applicationContext) } }
        return Result.success()
    }

    companion object {
        private val mutex = Mutex()

        /** Fetches and stores everything the reader has. */
        suspend fun collect(context: Context) = mutex.withLock {
            withContext(Dispatchers.IO) {
                val counts = Counts.get(context)
                while (true) {
                    val batch = Connection.take() ?: break
                    counts.add(batch)
                    if (!Connection.taken(batch.id)) break
                }
            }
        }

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "collect", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<Collector>(15, TimeUnit.MINUTES).build(),
            )
        }
    }
}
