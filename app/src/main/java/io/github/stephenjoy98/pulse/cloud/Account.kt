package io.github.stephenjoy98.pulse.cloud

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import io.github.stephenjoy98.pulse.data.Devices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Google sign-in through Firebase Auth, for the backup and the person's other devices. */
object Account {
    private val _user = MutableStateFlow<FirebaseUser?>(null)
    val user: StateFlow<FirebaseUser?> = _user

    private var initialized = false

    fun init(context: Context) {
        if (initialized || !FirebaseGate.isConfigured(context)) return
        initialized = true
        // The counts are on the phone already; keep Firestore's cache in memory so they aren't stored twice.
        if (FirebaseGate.testApp == null) FirebaseGate.store.firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
            .build()
        _user.value = FirebaseGate.auth.currentUser
        FirebaseGate.auth.addAuthStateListener { _user.value = it.currentUser }
    }

    suspend fun signIn(activity: Activity) {
        val clientId = FirebaseGate.webClientId(activity)
            ?: error("Firebase isn't set up in this build (missing web client id)")
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
            .build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
        check(credential is CustomCredential) { "Unexpected credential type" }
        val google = GoogleIdTokenCredential.createFrom(credential.data)
        FirebaseGate.auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
    }

    /** This phone's counts stay; what was downloaded of other devices goes. */
    suspend fun signOut(context: Context) {
        FirebaseGate.auth.signOut()
        withContext(Dispatchers.IO) {
            Devices.setOthers(context, emptyList())
            pictureFile(context).delete()
        }
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }

    private fun pictureFile(context: Context) = File(context.cacheDir, "account.jpg")

    /** The account's picture, from the phone once it has been downloaded; null without one. */
    suspend fun picture(context: Context, user: FirebaseUser): Bitmap? = withContext(Dispatchers.IO) {
        val url = user.photoUrl?.toString() ?: return@withContext null
        val file = pictureFile(context)
        runCatching {
            if (!file.exists()) {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                try {
                    file.writeBytes(conn.inputStream.use { it.readBytes() })
                } finally {
                    conn.disconnect()
                }
            }
            BitmapFactory.decodeFile(file.path)
        }.getOrNull()
    }
}
