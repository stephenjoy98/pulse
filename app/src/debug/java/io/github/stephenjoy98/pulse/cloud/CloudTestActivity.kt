package io.github.stephenjoy98.pulse.cloud

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.GoogleAuthProvider
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.DayCounts
import io.github.stephenjoy98.pulse.data.Demo
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.DeviceKind
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.HeatKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * For the emulator test, with [TestFirebase]: `--es do signin` signs in as a made-up person, `devices` puts two other
 * devices in that account's backup, `totals` says what's on this phone. Answers in the log as "CloudTest".
 */
class CloudTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val what = intent.getStringExtra("do")
        lifecycleScope.launch {
            val answer = runCatching { withContext(Dispatchers.IO) { run(what) } }.getOrElse { "FAILED $it" }
            Log.i("CloudTest", "$what: $answer")
            finish()
        }
    }

    private suspend fun run(what: String?): String = when (what) {
        "signin" -> {
            check(FirebaseGate.testApp != null) { "not the test's Firebase" }
            // The Auth emulator takes the token's contents instead of a real token.
            val token = """{"sub": "tester", "email": "tester@example.com", "email_verified": true, "name": "Test Person"}"""
            FirebaseGate.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            "ok"
        }
        "devices" -> {
            val now = System.currentTimeMillis()
            add(Device("made-up-1", "Galaxy S22 Ultra", DeviceKind.PHONE, "SM-S908W", 1440 / 3088f, now - 40 * 60_000), 11, 0.4)
            add(Device("made-up-2", "Pixel Tablet", DeviceKind.TABLET, "Pixel Tablet", 1600 / 2560f, now - 3 * 86_400_000L), 13, 0.2)
            "ok"
        }
        "uploaded" -> {
            var n = 0
            Backup.eachDay(Backup.devices().document(Devices.self().id), null) { _, bytes -> n += DayCounts.fromBytes(bytes).letters.values.sum() }
            "$n"
        }
        "letters" -> "${Counts.get(this).letters(0, Long.MAX_VALUE).values.sum()}"
        else -> {
            val counts = Counts.get(this)
            val heat = counts.heat(0, Long.MAX_VALUE, null, false, HeatKind.ALL).sum()
            "touches ${counts.touches(0, Long.MAX_VALUE).all} heat $heat others ${Devices.others.value.size}"
        }
    }

    private suspend fun add(device: Device, seed: Int, part: Double) {
        val counts = Counts.other(this, device.id)
        Demo.fill(counts, seed, part)
        Backup.upload(this, device, counts)
        Counts.forget(this, device.id)
    }
}
