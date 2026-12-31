package br.com.edson.wifilimit.family

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** QA-ready, origin-scoped Android Keystore journal. Not yet wired to any
 * live session. All methods that access storage/crypto belong on an IO thread.
 * Family runs in the single app process; the isolated router process does
 * not use this journal. A production multi-process design would need IPC.
 */
internal class EncryptedRenewalJournal(context:Context, origin:URI):ManagedRenewalJournal {
    private val address=origin.also {
        require(it.scheme=="https" && !it.host.isNullOrBlank() && it.rawUserInfo==null &&
            it.rawQuery==null && it.rawFragment==null && it.rawPath in listOf("","/"))
    }.toASCIIString()
    private val scope=MessageDigest.getInstance("SHA-256").digest(address.toByteArray(Charsets.UTF_8))
        .joinToString(""){"%02x".format(it.toInt() and 255)}
    private val prefs=context.applicationContext.getSharedPreferences("family_renewal_journal_v1_$scope",Context.MODE_PRIVATE)
    private val alias="wifilimit.family.renewal.v1.$scope"
    private val aad=("wifilimit-renewal-v1:"+address).toByteArray(Charsets.UTF_8)

    private fun keystore()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    private fun key(create:Boolean):SecretKey? {
        val ks=keystore()
        if(ks.containsAlias(alias))return ks.getKey(alias,null) as? SecretKey
        if(!create)return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }

    private fun decode(raw:String):RenewalRecord {
        require(raw.length<=8192)
        val parts=raw.split('.',limit=2)
        require(parts.size==2)
        val iv=Base64.decode(parts[0],Base64.NO_WRAP)
        require(iv.size==12)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,requireNotNull(key(false)),GCMParameterSpec(128,iv))
        cipher.updateAAD(aad)
        val plain=cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP))
        try{
            val j=JSONObject(String(plain,Charsets.UTF_8))
            require(j.getInt("schema")==1 && j.has("pending"))
            val session=CommercialFamilySession(FamilyRole.valueOf(j.getString("role")),j.getString("token"),
                Instant.parse(j.getString("expires")),j.getBoolean("approvalPending"))
            val pending=if(j.isNull("pending"))null else PendingRenewal(j.getString("pending"))
            require(pending?.tokenForServer()!=session.tokenForServer())
            // An expired old token must remain readable if rotation was pending.
            val deletion=if(j.isNull("deletion"))null else j.getJSONObject("deletion").let{
                require(it.length()==2&&it.opt("confirmed") is Boolean)
                PendingDeletion(it.getString("nonce"),it.getBoolean("confirmed"))
            }
            return RenewalRecord(UUID.fromString(j.getString("version")),session,pending,j.optBoolean("logoutPending",false),deletion)
        }finally{plain.fill(0)}
    }

    private fun write(record:RenewalRecord):Boolean {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,requireNotNull(key(true)))
        cipher.updateAAD(aad)
        val plain=JSONObject().put("schema",1).put("version",record.version.toString())
            .put("role",record.session.role.name).put("token",record.session.tokenForServer())
            .put("expires",record.session.expiresAt.toString()).put("approvalPending",record.session.pendingParentApproval)
            .put("pending",record.pending?.tokenForServer()?:JSONObject.NULL)
            .put("logoutPending",record.logoutPending)
            .put("deletion",record.deletion?.let{JSONObject().put("nonce",it.nonceForServer()).put("confirmed",it.confirmed)}?:JSONObject.NULL).toString().toByteArray(Charsets.UTF_8)
        try{
            val sealed=cipher.doFinal(plain)
            return prefs.edit().putString("sealed",Base64.encodeToString(cipher.iv,Base64.NO_WRAP)+"."+
                Base64.encodeToString(sealed,Base64.NO_WRAP)).commit()
        }finally{plain.fill(0)}
    }

    override fun read():RenewalRecord?=synchronized(gate){
        // Corruption or missing key is a storage failure, not a new session.
        prefs.getString("sealed",null)?.let(::decode)
    }

    /** Seed only from a successfully decrypted active v1 session. Do not
     * overwrite any existing journal or delete the legacy credential here.
     */
    override fun seedLegacy(session:CommercialFamilySession):Boolean=synchronized(gate){
        if(prefs.contains("sealed") || !session.valid())return@synchronized false
        runCatching{write(RenewalRecord(UUID.randomUUID(),session))}.getOrDefault(false)
    }

    override fun replace(expectedVersion:UUID,record:RenewalRecord):Boolean=synchronized(gate){
        runCatching{
            val before=read()?:return@synchronized false
            if(before.version!=expectedVersion || record.version==before.version ||
                record.session.role!=before.session.role ||
                record.session.pendingParentApproval!=before.session.pendingParentApproval)return@synchronized false
            // Persist local logout before any remote request. Both credentials
            // remain encrypted so an interrupted logout can still revoke them.
            if(before.logoutPending)return@synchronized false
            if(before.deletion!=null || record.deletion!=null){
                if(record.logoutPending||record.pending!=null||before.pending!=null||
                    record.session.tokenForServer()!=before.session.tokenForServer()||record.session.expiresAt!=before.session.expiresAt)
                    return@synchronized false
                val prior=before.deletion;val next=record.deletion
                if(prior==null){
                    if(next==null||next.confirmed)return@synchronized false
                }else{
                    if(prior.confirmed)return@synchronized false
                    // Unconfirmed -> clear (server canceled), or persist proof.
                    if(next!=null&&(next.nonceForServer()!=prior.nonceForServer()||!next.confirmed))return@synchronized false
                }
                return@synchronized write(record)
            }
            if(record.logoutPending){
                if(record.session.tokenForServer()!=before.session.tokenForServer() ||
                    record.session.expiresAt!=before.session.expiresAt || record.pending!=before.pending)return@synchronized false
                return@synchronized write(record)
            }
            val pending=before.pending
            if(pending==null){
                // Phase one: only add a new candidate, keep current credential.
                if(record.pending==null || record.pending.tokenForServer()==before.session.tokenForServer() ||
                    record.session.tokenForServer()!=before.session.tokenForServer() ||
                    record.session.expiresAt!=before.session.expiresAt)return@synchronized false
            }else{
                // Phase two: only commit the exact already persisted candidate.
                if(record.pending!=null || record.session.tokenForServer()!=pending.tokenForServer() ||
                    !record.session.valid())return@synchronized false
            }
            write(record)
        }.getOrDefault(false)
    }

    /** Local deletion on explicitly confirmed logout with CAS. Remote token
     * revocation is a separate step and must include any pending candidate.
     */
    override fun clear(expectedVersion:UUID):Boolean=synchronized(gate){
        runCatching{
            if(read()?.version!=expectedVersion)return@synchronized false
            if(!prefs.edit().remove("sealed").commit())return@synchronized false
            keystore().deleteEntry(alias)
            true
        }.getOrDefault(false)
    }

    companion object{private val gate=Any()}
}
