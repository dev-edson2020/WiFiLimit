package br.com.edson.wifilimit.staging

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import br.com.edson.wifilimit.family.CommercialFamilySession
import br.com.edson.wifilimit.family.FamilyRole
import br.com.edson.wifilimit.family.LegacyCommercialSession
import org.json.JSONObject
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Opaque commercial sessions only. Never store the Google assertion or the lab token.
 * Keystore encryption is independent of the local PIN; parent controls must also
 * pass the foreground ParentPinStore/biometric gate before this session is used. */
internal class CommercialSessionVault(context:Context,origin:URI):LegacyCommercialSession {
    private val prefs=context.applicationContext.getSharedPreferences("family_commercial_session_v1",Context.MODE_PRIVATE)
    private val aad=("wifilimit-commercial-v1:"+origin.toString()).toByteArray(StandardCharsets.UTF_8)
    private val alias="wifilimit.commercial.session.v1"
    init { require(origin.scheme=="https" && !origin.host.isNullOrEmpty() && origin.rawUserInfo==null && origin.rawQuery==null && origin.rawFragment==null) }
    private fun key(create:Boolean):SecretKey? {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        if(ks.containsAlias(alias))return ks.getKey(alias,null) as? SecretKey
        if(!create)return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
    fun save(session:CommercialFamilySession):Boolean=runCatching {
        require(session.valid())
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,requireNotNull(key(true)))
        cipher.updateAAD(aad)
        val plain=JSONObject().put("role",session.role.name).put("token",session.tokenForServer())
            .put("expires",session.expiresAt.toString()).put("pending",session.pendingParentApproval)
            .toString().toByteArray(Charsets.UTF_8)
        try {
            val sealed=cipher.doFinal(plain)
            prefs.edit().putString("sealed",Base64.encodeToString(cipher.iv,Base64.NO_WRAP)+"."+
                Base64.encodeToString(sealed,Base64.NO_WRAP)).commit()
        } finally {plain.fill(0)}
    }.getOrDefault(false)
    fun read():CommercialFamilySession?=runCatching {readStored()?.takeIf{it.valid()}}.getOrNull()
    override fun hasStoredValue():Boolean=prefs.contains("sealed")
    override fun readStored():CommercialFamilySession? {
        val value=prefs.getString("sealed",null)?:return null
        val parts=value.split('.',limit=2)
        require(parts.size==2)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,requireNotNull(key(false)),GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)))
        cipher.updateAAD(aad)
        val plain=cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP))
        try {
            val json=JSONObject(String(plain,Charsets.UTF_8))
            return CommercialFamilySession(FamilyRole.valueOf(json.getString("role")),json.getString("token"),
                Instant.parse(json.getString("expires")),json.getBoolean("pending"))
        } finally {plain.fill(0)}
    }
    fun clear():Boolean {
        val removed=prefs.edit().clear().commit()
        runCatching {KeyStore.getInstance("AndroidKeyStore").apply {load(null)}.deleteEntry(alias)}
        return removed
    }
    override fun clearStored():Boolean=clear()
}
