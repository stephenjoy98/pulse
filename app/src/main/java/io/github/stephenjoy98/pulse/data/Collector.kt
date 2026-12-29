package io.github.stephenjoy98.pulse.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.basic.Basic
import io.github.stephenjoy98.pulse.touch.Batch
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
        if (Prefs.counting.value && !Connection.awaitReady(15_000)) Connection.check()
        collect(applicationContext)
        withContext(Dispatchers.IO) { runCatching { Usage.store(applicationContext) } }
        return Result.success()
    }

    companion object {
        private val mutex = Mutex()

        /** Fetches and stores everything the reader has. */
        suspend fun collect(context: Context) = mutex.withLock { fetch(context) }

        private suspend fun fetch(context: Context) {
            withContext(Dispatchers.IO) {
                val counts = Counts.get(context)
                Basic.take().filterKeys { it.app !in Prefs.notCounted.value }.let { if (it.isNotEmpty()) counts.add(it) }
                while (true) {
                    val batch = Connection.take() ?: break
                    val leftOut = Prefs.notCounted.value
                    counts.add(Batch(batch.id, batch.buckets.filterKeys { it.app !in leftOut }, batch.letters, batch.charger, batch.battery))
                    if (!Connection.taken(batch.id)) break
                }
            }
        }

        /** Leaves [app] out from now on, or counts it again. What the reader still holds is from before, so it goes by the old choice. */
        suspend fun leaveOut(context: Context, app: String, out: Boolean) = mutex.withLock {
            fetch(context)
            withContext(Dispatchers.IO) { runCatching { Usage.store(context) } }
            Prefs.setNotCounted(app, out)
            // Letters come without their app, so the reader itself has to leave them out.
            Connection.sendLetterChoice()
        }

        /** Deletes with [what] from everything counted until now, also what the reader still holds. */
        suspend fun delete(context: Context, what: Counts.(now: Long) -> Unit) = mutex.withLock {
            fetch(context)
            withContext(Dispatchers.IO) {
                runCatching { Usage.store(context) }
                Counts.get(context).what(System.currentTimeMillis())
            }
        }

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "collect", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<Collector>(15, TimeUnit.MINUTES).build(),
            )
        }
    }
}
