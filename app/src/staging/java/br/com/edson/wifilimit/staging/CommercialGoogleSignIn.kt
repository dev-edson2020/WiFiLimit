package br.com.edson.wifilimit.staging

import android.app.Activity
import android.content.MutableContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.ClearCredentialStateRequest
import br.com.edson.wifilimit.family.CommercialAuthClient
import br.com.edson.wifilimit.family.CommercialFamilySession
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Not wired to lab identities. Requires a separately configured real commercial API
 * and registered Google OAuth client. ID tokens are never treated as app sessions. */
internal class CommercialGoogleSignIn(private val api:CommercialAuthClient,private val webClientId:String) {
    init { require(Regex("[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com").matches(webClientId)) }
    private suspend fun googleAssertion(activity:Activity,nonce:String):String {
        val request=GetCredentialRequest.Builder().addCredentialOption(
            GetSignInWithGoogleOption.Builder(webClientId).setNonce(nonce).build()
        ).build()
        val result=CredentialManager.create(activity.applicationContext).getCredential(
            context=MutableContextWrapper(activity),request=request)
        val custom=result.credential as? CustomCredential ?: error("Unsupported credential")
        require(custom.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        val credential=GoogleIdTokenCredential.createFrom(custom.data)
        return credential.idToken
    }
    suspend fun signIn(activity:Activity,consent:Boolean):CommercialFamilySession {
        require(consent)
        val nonce=withContext(Dispatchers.IO){api.challenge()}
        val assertion=googleAssertion(activity,nonce)
        return withContext(Dispatchers.IO){api.google(assertion,consent)}
    }
    /** Keep the signed assertion in memory only. Never log or persist it. */
    class DeletionAssertion(val nonce:String,val idToken:String){
        override fun toString()="DeletionAssertion(redacted)"
    }
    suspend fun reauthenticateForDeletion(activity:Activity,session:CommercialFamilySession):DeletionAssertion {
        val nonce=withContext(Dispatchers.IO){api.deletionChallenge(session)}
        val assertion=googleAssertion(activity,nonce)
        return DeletionAssertion(nonce,assertion)
    }
    suspend fun clearProvider(activity:Activity) {
        CredentialManager.create(activity.applicationContext).clearCredentialState(ClearCredentialStateRequest())
    }
}
