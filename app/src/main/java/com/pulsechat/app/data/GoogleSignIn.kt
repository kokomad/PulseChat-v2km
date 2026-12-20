package com.pulsechat.app.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlin.coroutines.cancellation.CancellationException

const val GOOGLE_NOT_CONFIGURED = "google_not_configured"

/** يطلب رمز Google ID من الجهاز. يجب تمرير سياق Activity. */
suspend fun requestGoogleIdToken(context: Context): Result<String> {
    // default_web_client_id يُولَّد تلقائياً من google-services.json عند تفعيل Google في Firebase
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId == 0) return Result.failure(IllegalStateException(GOOGLE_NOT_CONFIGURED))

    return try {
        val option = GetSignInWithGoogleOption.Builder(context.getString(resId)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val response = CredentialManager.create(context).getCredential(context, request)
        val cred = response.credential
        if (cred is CustomCredential &&
            cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            Result.success(GoogleIdTokenCredential.createFrom(cred.data).idToken)
        } else {
            Result.failure(IllegalStateException("نوع بيانات اعتماد غير مدعوم"))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
