package com.awazparwaz.app.auth
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
/** Ready for Firebase Auth. Fill FirebaseConfig from your own Firebase project; guest/local mode works without it. */
object FirebaseConfig {
    const val API_KEY = "AIzaSyAgSbDL4Ih5Zx4kuz3HToTGQOIDU76eQdE"
    const val APPLICATION_ID = "1:72553782577:android:6762eddb775bd1e9afa410"
    const val PROJECT_ID = "awaz-parwaz"
    const val STORAGE_BUCKET = "awaz-parwaz.firebasestorage.app"
    val isConfigured get() = !API_KEY.startsWith("REPLACE_")
}
class FirebaseAuthManager(private val context: Context) {
    private fun auth(): FirebaseAuth? {
        if (!FirebaseConfig.isConfigured) return null
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                .setApiKey(FirebaseConfig.API_KEY).setApplicationId(FirebaseConfig.APPLICATION_ID)
                .setProjectId(FirebaseConfig.PROJECT_ID).setStorageBucket(FirebaseConfig.STORAGE_BUCKET).build())
        }
        return FirebaseAuth.getInstance()
    }
    fun guest(onResult: (Boolean, String) -> Unit) {
        val a = auth() ?: return onResult(false, "Firebase not configured yet. Guest local mode is active.")
        a.signInAnonymously().addOnCompleteListener { onResult(it.isSuccessful, if (it.isSuccessful) "Firebase guest signed in" else it.exception?.message ?: "Guest sign in failed") }
    }
    fun signUp(email: String, password: String, onResult: (Boolean, String) -> Unit) {
        val a = auth() ?: return onResult(false, "Firebase not configured yet.")
        if (!email.contains("@") || password.length < 6) return onResult(false, "Enter a valid email and a password of at least 6 characters.")
        a.createUserWithEmailAndPassword(email.trim(), password).addOnCompleteListener { onResult(it.isSuccessful, if (it.isSuccessful) "Account created" else it.exception?.message ?: "Sign up failed") }
    }
    fun signIn(email: String, password: String, onResult: (Boolean, String) -> Unit) {
        val a = auth() ?: return onResult(false, "Firebase not configured yet.")
        if (!email.contains("@") || password.isEmpty()) return onResult(false, "Enter your email and password.")
        a.signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener { onResult(it.isSuccessful, if (it.isSuccessful) "Signed in" else it.exception?.message ?: "Sign in failed") }
    }
    fun currentEmail(): String? = try { auth()?.currentUser?.email } catch (_: Exception) { null }
    fun signOut() { try { auth()?.signOut() } catch (_: Exception) {} }
    fun deleteAccount(onResult: (Boolean, String) -> Unit) {
        val user = try { auth()?.currentUser } catch (_: Exception) { null }
        if (user == null) onResult(false, "No Firebase user signed in") else user.delete().addOnCompleteListener { onResult(it.isSuccessful, if (it.isSuccessful) "Account deleted" else it.exception?.message ?: "Delete failed") }
    }
}
