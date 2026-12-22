package com.example.notaservis.data.remote

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.notaservis.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class GoogleAccountInfo(
    val uid: String,
    val email: String?,
    val displayName: String?
)

private fun FirebaseUser.toAccountInfo(): GoogleAccountInfo = GoogleAccountInfo(
    uid = uid,
    email = email,
    displayName = displayName
)

tailrec fun Context?.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class CloudAuthManager(appContext: Context) {
    private val context = appContext.applicationContext
    private val auth: FirebaseAuth = Firebase.auth
    private val credentialManager: CredentialManager = CredentialManager.create(context)

    private val _currentUser = MutableStateFlow(auth.currentUser?.toAccountInfo())
    val currentUser: StateFlow<GoogleAccountInfo?> = _currentUser.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        _currentUser.value = firebaseAuth.currentUser?.toAccountInfo()
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    suspend fun attemptAutoSignIn(activityContext: Context) {
        if (auth.currentUser != null) {
            _currentUser.value = auth.currentUser?.toAccountInfo()
            return
        }
        val activity = activityContext.findActivity() ?: return
        val webClientId = context.getString(R.string.default_web_client_id)
        if (webClientId.isBlank()) return

        try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(
                context = activity,
                request = request
            )
            exchangeCredential(result.credential)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: NoCredentialException) {
            // Normal when no authorized Google account is cached yet.
        } catch (e: Exception) {
            Log.w(TAG, "Silent Google auto sign-in skipped: ${e.message}")
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): Result<GoogleAccountInfo> {
        val activity = activityContext.findActivity()
            ?: return Result.failure(IllegalStateException("Aktivitas tidak tersedia untuk login Google."))

        val webClientId = context.getString(R.string.default_web_client_id)
        if (webClientId.isBlank()) {
            return Result.failure(IllegalStateException("Konfigurasi Web Client ID belum ditemukan."))
        }

        return try {
            val option = GetSignInWithGoogleOption.Builder(serverClientId = webClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()

            val result = credentialManager.getCredential(
                context = activity,
                request = request
            )

            val account = exchangeCredential(result.credential)
                ?: return Result.failure(IllegalStateException("Token Google tidak valid."))

            Result.success(account)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Login Google dibatalkan."))
        } catch (e: Exception) {
            Log.e(TAG, "Google sign-in failed", e)
            Result.failure(IllegalStateException(e.message ?: "Gagal masuk dengan akun Google."))
        }
    }

    private suspend fun exchangeCredential(credential: androidx.credentials.Credential): GoogleAccountInfo? {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            val authResult = auth.signInWithCredential(firebaseCredential).await()
            val account = authResult.user?.toAccountInfo()
            _currentUser.value = account
            return account
        }
        return null
    }

    suspend fun signOut(): Result<Unit> = withContext(NonCancellable) {
        runCatching {
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
            auth.signOut()
            _currentUser.value = null
        }
    }

    companion object {
        private const val TAG = "CloudAuthManager"
    }
}
