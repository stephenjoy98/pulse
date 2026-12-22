package io.github.stephenjoy98.pulse.cloud

import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import io.github.stephenjoy98.pulse.data.AppNames
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.DayCounts
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.DeviceKind
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * The backup in Firestore, which only its owner can read or write (firestore.rules):
 *
 * - `users/{uid}/devices/{device}`: one per device: its name, kind, model, screen and totals
 * - `users/{uid}/devices/{device}/days/{day}-{part}`: a day of UTC of that device as [DayCounts] writes it, in parts if
 *   it's too large for one document; `u` is the server's time of writing, by which other devices find what's new
 *
 * Every device writes only its own counts and reads the others'; nothing is merged, so each can be shown apart.
 */
object Backup {
    private const val FORMAT = 1
    /** A document can hold 1 MiB. */
    private const val PART_BYTES = 900_000
    private const val SPARE_PARTS = 2
    /** How much goes into one write, which can be 10 MiB. */
    private const val WRITE_BYTES = 4_000_000
    private const val PAGE = 60L
    private const val TIMEOUT_MS = 60_000L

    private val mutex = Mutex()

    private fun uid() = (FirebaseGate.auth.currentUser ?: error("Not signed in")).uid
    internal fun devices(): CollectionReference = FirebaseGate.store.collection("users").document(uid()).collection("devices")

    /** Uploads what changed on this phone, and downloads what changed on the others. */
    suspend fun backUp(context: Context) = run { uploadThenDownload(context) }

    /**
     * [backUp] for the background. On a phone new to the account that may have been backed up before Pulse was
     * reinstalled, it only downloads: a backup now would start a second device beside the old one, and the Backup page
     * first has to ask which it is.
     */
    suspend fun backUpByItself(context: Context) = run {
        if (isNewHere && ownBackups().any { it.id != Devices.self().id }) downloadOthers(context) else uploadThenDownload(context)
    }

    /** Whether this phone has yet to be backed up to, or restored from, the account that's signed in. */
    val isNewHere: Boolean get() = FirebaseGate.auth.currentUser?.let { it.uid != Prefs.backupAccount } ?: false

    private suspend fun uploadThenDownload(context: Context) {
        val self = Devices.self()
        val counts = Counts.get(context)
        // Another account has none of this phone's counts yet.
        if (isNewHere) {
            counts.markAllChanged()
            Prefs.backupAccount = uid()
        }
        upload(context, self, counts)
        Prefs.setLastBackup(System.currentTimeMillis())
        downloadOthers(context)
    }

    /** Only downloads what changed on the other devices. */
    suspend fun refresh(context: Context) = run { downloadOthers(context) }

    /** One at a time, off the main thread, with errors in words. */
    private suspend fun <T> run(block: suspend () -> T): T = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                block()
            } catch (e: TimeoutCancellationException) {
                throw IllegalStateException("No answer. Are you online?")
            } catch (e: FirebaseFirestoreException) {
                throw IllegalStateException(
                    when (e.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "The Firebase project doesn't allow it yet. Its rules (firestore.rules) have to be published."
                        FirebaseFirestoreException.Code.UNAVAILABLE -> "Couldn't reach the backup. Are you online?"
                        FirebaseFirestoreException.Code.NOT_FOUND -> "The Firebase project has no Firestore database yet."
                        else -> e.message ?: e.code.name
                    },
                    e,
                )
            }
        }
    }

    /** Writes the changed days of [counts] as [device]'s. Used by [backUp], and by the emulator test to make up devices. */
    internal suspend fun upload(context: Context, device: Device, counts: Counts) {
        val ref = devices().document(device.id)
        // Gone from the backup (deleted on another device): everything again, or it would come back with holes.
        if (!withTimeout(TIMEOUT_MS) { ref.get(Source.SERVER).await() }.exists()) counts.markAllChanged()
        val waiting = ArrayDeque(counts.changedDays())
        while (waiting.isNotEmpty()) {
            val batch = FirebaseGate.store.batch()
            val written = ArrayList<Triple<Long, Long, Int>>()
            var bytes = 0
            // Few enough days for the limits on one write, whatever their size.
            while (waiting.isNotEmpty() && bytes < WRITE_BYTES && written.size < 50) {
                val (day, stamp) = waiting.removeFirst()
                val data = counts.day(day, Prefs.backupLetters.value, Prefs.backupTimes.value)
                val blob = data.withNames(names(context, data.apps)).toBytes()
                val parts = blob.asList().chunked(PART_BYTES)
                parts.forEachIndexed { i, part ->
                    batch.set(ref.collection("days").document("$day-$i"), mapOf(
                        "day" to day, "part" to i, "parts" to parts.size, "u" to FieldValue.serverTimestamp(), "d" to Blob.fromBytes(part.toByteArray()),
                    ))
                }
                // It may have had more parts before, which would stay behind; how many isn't always known.
                val had = counts.uploadedBytes(day)?.let { ((it + PART_BYTES - 1) / PART_BYTES).toInt() } ?: (parts.size + SPARE_PARTS)
                for (i in parts.size until had) batch.delete(ref.collection("days").document("$day-$i"))
                bytes += blob.size
                written += Triple(day, stamp, blob.size)
            }
            withTimeout(TIMEOUT_MS) { batch.commit().await() }
            for ((day, stamp, size) in written) counts.setUploaded(day, stamp, size)
        }
        withTimeout(TIMEOUT_MS) {
            ref.set(mapOf(
                "v" to FORMAT, "os" to "android", "name" to device.name, "kind" to device.kind.name.lowercase(), "model" to device.model,
                "ratio" to device.screenRatio.toDouble(), "upTo" to device.upTo, "touches" to counts.touches(0, Long.MAX_VALUE).all,
                "since" to (counts.since ?: 0L), "bytes" to counts.uploadedBytes, "hidden" to device.hidden, "u" to FieldValue.serverTimestamp(),
            )).await()
        }
    }

    private fun names(context: Context, apps: Set<String>): Map<String, String> =
        apps.associateWith { AppNames.of(context, it).name }.filter { it.key != it.value }

    private suspend fun list(): List<Device> = withTimeout(TIMEOUT_MS) { devices().get(Source.SERVER).await() }.documents
        // Written by a newer Pulse in a way this one doesn't know.
        .filter { (it.getLong("v") ?: 0) <= FORMAT }
        .map { d ->
            Device(
                d.id, d.getString("name").orEmpty().ifBlank { "Unnamed" }, DeviceKind.of(d.getString("kind")), d.getString("model").orEmpty(),
                (d.getDouble("ratio") ?: 0.0).toFloat().takeIf { it > 0 } ?: 0.46f, d.getLong("upTo") ?: 0, (d.getLong("touches") ?: 0).toInt(),
                d.getLong("since") ?: 0, d.getLong("bytes") ?: 0, d.getBoolean("hidden") ?: false,
            )
        }

    private suspend fun downloadOthers(context: Context) {
        val others = list().filter { it.id != Devices.self().id && !it.hidden }
        for (device in others) {
            val counts = Counts.other(context, device.id)
            val seen = Devices.seen(device.id)?.split(':')?.let { (s, n) -> Timestamp(s.toLong(), n.toInt()) }
            val last = eachDay(devices().document(device.id), seen) { day, bytes -> counts.setDay(day, DayCounts.fromBytes(bytes)) }
            if (last != null) Devices.setSeen(device.id, "${last.seconds}:${last.nanoseconds}")
        }
        Devices.setOthers(context, others)
    }

    /** Hands over the days of [device] written after [after], and returns when the last of them was written. */
    internal suspend fun eachDay(device: DocumentReference, after: Timestamp?, use: (day: Long, bytes: ByteArray) -> Unit): Timestamp? {
        var query: Query = device.collection("days").orderBy("u")
        if (after != null) query = query.whereGreaterThan("u", after)
        var from: DocumentSnapshot? = null
        // Parts of a day are written together, so they have the same time.
        val parts = HashMap<Pair<Long, Timestamp>, Array<ByteArray?>>()
        while (true) {
            val page = withTimeout(TIMEOUT_MS) { (from?.let { query.startAfter(it) } ?: query).limit(PAGE).get(Source.SERVER).await() }.documents
            for (d in page) {
                val day = d.getLong("day") ?: continue
                val key = day to (d.getTimestamp("u") ?: continue)
                val all = parts.getOrPut(key) { arrayOfNulls((d.getLong("parts") ?: 1).toInt()) }
                val i = (d.getLong("part") ?: 0).toInt()
                if (i in all.indices) all[i] = d.getBlob("d")?.toBytes()
                if (all.all { it != null }) {
                    use(day, all.fold(ByteArray(0)) { sum, part -> sum + part!! })
                    parts.remove(key)
                }
            }
            from = page.lastOrNull() ?: from
            if (page.size < PAGE) return from?.getTimestamp("u")
        }
    }

    /** What this phone can go on from: its own backup, or that of the same model from before Pulse was reinstalled. */
    suspend fun restorable(): List<Device> = run { ownBackups() }

    private suspend fun ownBackups(): List<Device> {
        val self = Devices.self()
        return list().filter { it.touches > 0 && (it.id == self.id || it.model == self.model) }.sortedByDescending { it.upTo }
    }

    /** Brings [device]'s counts back to this phone, which goes on as that device. */
    suspend fun restore(context: Context, device: Device) = run {
        val old = Devices.self().id
        // All of it before touching anything, still compressed: a lost connection mustn't leave half of it added.
        val days = HashMap<Long, ByteArray>()
        eachDay(devices().document(device.id), null) { day, bytes -> days[day] = bytes }
        var letters = false
        var times = false
        Counts.get(context).restore(days.values.asSequence().map(DayCounts::fromBytes).onEach { if (it.letters.isNotEmpty()) letters = true; if (it.stretches.isNotEmpty() || it.appTimes.isNotEmpty() || it.battery.isNotEmpty()) times = true }, add = device.id != old)
        // They chose to have these in the backup; without this the switches would say they aren't in it.
        if (letters) Prefs.setBackupLetters(true)
        if (times) Prefs.setBackupTimes(true)
        if (device.id != old) {
            Devices.become(device)
            // What this phone backed up under the id it no longer has is part of the counts now.
            delete(old)
            Counts.forget(context, device.id)
        }
        Prefs.backupAccount = uid()
        upload(context, Devices.self(), Counts.get(context))
        Prefs.setLastBackup(System.currentTimeMillis())
        downloadOthers(context)
    }

    private suspend fun delete(device: String) {
        val ref = devices().document(device)
        while (true) {
            val page = withTimeout(TIMEOUT_MS) { ref.collection("days").limit(PAGE).get(Source.SERVER).await() }.documents
            if (page.isEmpty()) break
            val batch = FirebaseGate.store.batch()
            page.forEach { batch.delete(it.reference) }
            withTimeout(TIMEOUT_MS) { batch.commit().await() }
        }
        // Last, so a deletion that breaks off can be done again.
        withTimeout(TIMEOUT_MS) { ref.delete().await() }
    }

    /** Tells the other devices about a new name, or whether to show this one. Nothing to tell before the first backup. */
    suspend fun describe() = run {
        val self = Devices.self()
        val ref = devices().document(self.id)
        if (withTimeout(TIMEOUT_MS) { ref.get(Source.SERVER).await() }.exists()) {
            withTimeout(TIMEOUT_MS) { ref.update("name", self.name, "hidden", self.hidden).await() }
        }
    }

    /** Takes another device out of the backup, and off this phone. */
    suspend fun remove(context: Context, device: String) = run {
        delete(device)
        Devices.setOthers(context, Devices.others.value.filter { it.id != device })
    }

    /** Deletes everything, of all devices, and stops backing up by itself: it would all come back. */
    suspend fun deleteAll(context: Context) = run {
        Prefs.setAutoBackup(false)
        for (d in withTimeout(TIMEOUT_MS) { devices().get(Source.SERVER).await() }.documents) delete(d.id)
        Counts.get(context).markAllChanged()
        Prefs.setLastBackup(0)
        Devices.setOthers(context, emptyList())
    }
}
