package io.github.stephenjoy98.pulse.cloud

import android.annotation.SuppressLint
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/** Firebase features only work when the app was built with a google-services.json. */
object FirebaseGate {
    /** Set by the emulator test, which runs against its own local Firebase; null for the one the app was built with. */
    var testApp: FirebaseApp? = null

    private val app: FirebaseApp get() = testApp ?: FirebaseApp.getInstance()
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance(app)
    val store: FirebaseFirestore get() = FirebaseFirestore.getInstance(app)

    fun isConfigured(context: Context): Boolean = testApp != null || FirebaseApp.getApps(context).isNotEmpty()

    /** The OAuth web client id the google-services plugin generates; needed for Google sign-in. */
    @SuppressLint("DiscouragedApi") // The resource only exists when Firebase is configured.
    fun webClientId(context: Context): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id)
    }
}
