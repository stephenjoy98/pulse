package io.github.stephenjoy98.pulse.cloud

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import io.github.stephenjoy98.pulse.update.Updater
import java.io.File

/**
 * Makes a debug build use the Firebase emulators on the computer that runs the Android emulator, when the file
 * `files/test-firebase` exists. A provider, because those are made before the Application, which already signs in.
 */
class TestFirebase : ContentProvider() {
    override fun onCreate(): Boolean {
        val context = context ?: return false
        // And a GitHub made up by tools/fake_releases.py, so a real release never gets in the way of the test. A system
        // property, since the test clears Pulse's own files along the way.
        val releases = runCatching { Runtime.getRuntime().exec(arrayOf("getprop", "debug.pulse.releases")).inputStream.bufferedReader().use { it.readText().trim() } }
        releases.getOrNull()?.ifEmpty { null }?.let { Updater.releases = it }
        if (!File(context.filesDir, "test-firebase").exists()) return true
        FirebaseGate.testApp = FirebaseApp.initializeApp(
            context, FirebaseOptions.Builder().setProjectId("demo-pulse").setApplicationId("1:1:android:1").setApiKey("made-up").build(), "test",
        )
        FirebaseGate.auth.useEmulator(HOST, 9099)
        FirebaseGate.store.firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setHost("$HOST:8080").setSslEnabled(false).setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
        return true
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    private companion object {
        /** The computer, as the Android emulator sees it. */
        const val HOST = "10.0.2.2"
    }
}
