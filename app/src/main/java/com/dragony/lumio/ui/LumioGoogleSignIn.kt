package com.dragony.lumio.ui

import android.app.Activity
import android.os.CancellationSignal
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.dragony.lumio.R
import com.dragony.lumio.core.account.LumioAccount
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.util.Locale

/**
 * "Sign in with Google" through Credential Manager. Gives back a Google ID token, which
 * [LumioAccount.loginWithGoogleIdToken] exchanges for an ORBİT / Lumio session.
 */
object LumioGoogleSignIn {

    sealed class Outcome {
        class Token(val idToken: String, val displayName: String?) : Outcome()
        object Cancelled : Outcome()
        class Failed(@StringRes val message: Int) : Outcome()
    }

    private const val TAG = "LumioGoogle"

    /** Shows Google's account sheet; [callback] runs on the main thread. */
    fun request(activity: Activity, callback: (Outcome) -> Unit): CancellationSignal {
        val signal = CancellationSignal()
        try {
            val option = GetSignInWithGoogleOption.Builder(LumioAccount.GOOGLE_WEB_CLIENT_ID).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            CredentialManager.create(activity).getCredentialAsync(
                activity,
                request,
                signal,
                ContextCompat.getMainExecutor(activity),
                object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                    override fun onResult(result: GetCredentialResponse) {
                        callback(fromCredential(result.credential))
                    }

                    override fun onError(e: GetCredentialException) {
                        callback(fromError(e))
                    }
                },
            )
        } catch (e: Exception) {
            Log.w(TAG, "Credential Manager could not start", e)
            callback(Outcome.Failed(R.string.lumio_account_err_google_failed))
        }
        return signal
    }

    private fun fromCredential(credential: Credential): Outcome {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return try {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                Outcome.Token(google.idToken, google.displayName)
            } catch (e: GoogleIdTokenParsingException) {
                Log.w(TAG, "Bad Google ID token", e)
                Outcome.Failed(R.string.lumio_account_err_google_failed)
            }
        }
        Log.w(TAG, "Unexpected credential type: ${credential.type}")
        return Outcome.Failed(R.string.lumio_account_err_google_failed)
    }

    private fun fromError(e: GetCredentialException): Outcome {
        if (e is GetCredentialCancellationException) return Outcome.Cancelled
        Log.w(TAG, "Google sign-in failed: ${e.type}", e)
        val text = listOf(e.type, e.errorMessage?.toString(), e.message, e.cause?.message)
            .joinToString(" ")
            .lowercase(Locale.ROOT)
        val notConfigured = listOf(
            "28444",
            "developer console",
            "developer_error",
            "api_console",
            "not set up correctly",
        ).any { it in text }
        return when {
            notConfigured -> Outcome.Failed(R.string.lumio_account_err_google_config)
            e is NoCredentialException -> Outcome.Failed(R.string.lumio_account_err_google_none)
            else -> Outcome.Failed(R.string.lumio_account_err_google_failed)
        }
    }
}
