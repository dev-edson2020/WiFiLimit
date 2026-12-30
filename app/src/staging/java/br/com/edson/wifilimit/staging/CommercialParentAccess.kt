package br.com.edson.wifilimit.staging

import android.content.Context
import android.os.Build
import android.os.CancellationSignal
import br.com.edson.wifilimit.family.CommercialFamilySession
import br.com.edson.wifilimit.family.FamilyRole
import br.com.edson.wifilimit.security.ParentPinStore
import br.com.edson.wifilimit.security.PinResult
import br.com.edson.wifilimit.security.PinPolicy

/** Foreground-only parent gate. No PIN is sent to the server. Reuse the existing
 * salted verifier/throttle. Call lock() when the protected area leaves foreground.
 * Biometric cancellation/unavailability always returns to the PIN path. */
internal class CommercialParentAccess(context:Context) {
    private val pins=ParentPinStore(context)
    @Volatile private var unlocked=false
    private var biometricSignal:CancellationSignal?=null
    fun hasPin()=pins.configured()
    fun setup(pin:String,confirmation:String):Boolean {
        if(pin!=confirmation || hasPin())return false
        unlocked=pins.save(pin)!=null
        return unlocked
    }
    fun verify(pin:String):PinResult {
        val result=pins.verify(pin)
        unlocked=result is PinResult.Success
        return result
    }
    fun authorized(session:CommercialFamilySession)=session.valid() &&
        (session.role==FamilyRole.DEVICE || unlocked)
    fun changePin(session: CommercialFamilySession, current: String, next: String, repeat: String,
                  stillCurrent: () -> Boolean): PinResult {
        fun allowed() = session.role == FamilyRole.PARENT && authorized(session) && stillCurrent()
        if (!allowed() || !PinPolicy.validFormat(current) || !PinPolicy.acceptableNew(next) ||
            next != repeat || next == current) return PinResult.Unavailable
        // Verify without changing the foreground gate on a failed attempt.
        val verified = pins.verify(current)
        if (verified !is PinResult.Success) return verified
        if (!allowed()) return PinResult.Unavailable
        val record = pins.save(next, verified.recordId) ?: return PinResult.Unavailable
        return PinResult.Success(record)
    }
    fun lock() {
        biometricSignal?.cancel();biometricSignal=null;unlocked=false
    }
    fun biometric(activity:android.app.Activity,onResult:(Boolean)->Unit) {
        lock()
        if(Build.VERSION.SDK_INT<28 || !hasPin()) {onResult(false);return}
        val signal=CancellationSignal()
        biometricSignal=signal
        val prompt=android.hardware.biometrics.BiometricPrompt.Builder(activity)
            .setTitle("Acesso do responsável")
            .setNegativeButton("Usar PIN",activity.mainExecutor){_,_->lock();onResult(false)}
        if(Build.VERSION.SDK_INT>=30)
            prompt.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
        runCatching {
            prompt.build().authenticate(signal,activity.mainExecutor,
                object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult) {
                        if(biometricSignal!==signal || signal.isCanceled || activity.isFinishing || activity.isDestroyed)return
                        biometricSignal=null;unlocked=true;onResult(true)
                    }
                    override fun onAuthenticationError(errorCode:Int,errString:CharSequence) {
                        if(biometricSignal===signal) {biometricSignal=null;unlocked=false;onResult(false)}
                    }
                })
        }.onFailure {lock();onResult(false)}
    }
}
