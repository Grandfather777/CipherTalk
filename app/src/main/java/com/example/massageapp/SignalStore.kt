package com.example.massageapp

import android.content.Context
import android.graphics.Path
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.whispersystems.curve25519.Curve25519
import org.whispersystems.libsignal.IdentityKeyPair
import org.whispersystems.libsignal.SignalProtocolAddress
import org.whispersystems.libsignal.ecc.Curve
import org.whispersystems.libsignal.state.IdentityKeyStore
import org.whispersystems.libsignal.state.PreKeyRecord
import org.whispersystems.libsignal.state.SessionRecord
import org.whispersystems.libsignal.state.SignalProtocolStore
import org.whispersystems.libsignal.state.SignedPreKeyRecord
import org.whispersystems.libsignal.util.KeyHelper
import java.lang.Math.random
import java.util.Base64
import kotlin.math.sin
import kotlin.random.Random

val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())


class MySignalStore(val context: Context) : SignalProtocolStore {
    val db = getDB(context)
    fun getidentitykeypair(): IdentityKeyPair {
        val db = getDB(context)
        var string = db.getDB().IdentityKeys().load_Idkeys(1)?.IdentityKeyPair
        if (string == null) {
            val identitykeypair = KeyHelper.generateIdentityKeyPair()

            db.getDB().IdentityKeys().enter_Id_Keys(
                IdentityKey(
                    1, identitykeypair.serialize()


                )
            )


            return identitykeypair
        } else {
            return IdentityKeyPair(
                string
            )
        }


    }


    override fun getIdentityKeyPair(): IdentityKeyPair {
        return getidentitykeypair()
    }

    override fun getLocalRegistrationId(): Int = 1234
    override fun saveIdentity(
        address: SignalProtocolAddress?,
        identityKey: org.whispersystems.libsignal.IdentityKey?
    ): Boolean {
        val infromations = db.getDB().identitykeypublic_otherparty().load(address.toString())
        if (infromations == null) {
            db.getDB().identitykeypublic_otherparty().save(
                identitykeypublic_otherparty(address.toString(), identityKey!!.serialize())


            )
            return true
        } else {
            val Bytearray = infromations.key
            val key = org.whispersystems.libsignal.IdentityKey(Bytearray, 0)
            val isChanged = key.equals(identityKey)
            if (isChanged) {
                db.getDB().identitykeypublic_otherparty().update(
                    identitykeypublic_otherparty(
                        address.toString(),
                        identityKey!!.serialize()
                    )
                )

            }
            return isChanged

        }

    }

    override fun isTrustedIdentity(
        address: SignalProtocolAddress?,
        identityKey: org.whispersystems.libsignal.IdentityKey?,
        direction: IdentityKeyStore.Direction?
    ): Boolean {
        return true
    }

    override fun getIdentity(address: SignalProtocolAddress?): org.whispersystems.libsignal.IdentityKey? {
        val bytearray = db.getDB().identitykeypublic_otherparty().load(address.toString())?.key

        return org.whispersystems.libsignal.IdentityKey(bytearray, 0)

    }

    data class prekeydata(val prekeyrecoard: PreKeyRecord,val randomId:Int)
    fun getrandomprekey(min:Int,max:Int): prekeydata{
        genaratePrekeys(10)
        val random_id=Random.nextInt(min,max+1)
        return prekeydata(loadPreKey(random_id)!!,random_id)
    }
    fun genaratePrekeys(count:Int){
        val idlist=getDB(context).getDB().PreKey().getIdList()
        val fullrange=(1..count).toSet()
        val missingnumbers=fullrange-idlist.toSet()
        for(i in missingnumbers){
            val prekeyrecoard=PreKeyRecord(i,Curve.generateKeyPair())
            getDB(context).getDB().PreKey().enter_prekeys(PreKeyEntity(i,prekeyrecoard!!.serialize()))
        }
    }


    override fun removePreKey(preKeyId: Int) {
        db.getDB().PreKey().delete_prekeys(preKeyId)
    genaratePrekeys(10)}

    override fun loadPreKey(preKeyId: Int): PreKeyRecord? {
        val Bytes = db.getDB().PreKey().load_prekeys(preKeyId)?.record
        return PreKeyRecord(Bytes)
    }

    override fun storePreKey(preKeyId: Int, record: PreKeyRecord) {
        val preKeyBundle = PreKeyEntity(
            preKeyId, record.serialize()
        )
        db.getDB().PreKey().enter_prekeys(preKeyBundle)
    }


    override fun containsPreKey(preKeyId: Int): Boolean {
        TODO("Not yet implemented")
    }


    fun removeallprekeys() {
        db.getDB().PreKey().delete_all_prekeys()
    }


    override fun loadSession(address: SignalProtocolAddress): SessionRecord {
        val Bytes = db.getDB().SessionKey().load_sessions(address.toString())?.record
        if (Bytes == null) {
            return SessionRecord()
        } else {
            return SessionRecord(Bytes)
        }

    }

    override fun getSubDeviceSessions(name: String?): List<Int?>? {
        TODO("Not yet implemented")
    }

    override fun storeSession(address: SignalProtocolAddress, record: SessionRecord) {
        val sesonekeybundle = SessionKeyEntity(
            address.toString(), record.serialize()
        )
            db.getDB().SessionKey().enter_sessions(sesonekeybundle)

    }

    override fun containsSession(address: SignalProtocolAddress?): Boolean {
        val SessionRecord = loadSession(address!!)
        return !SessionRecord.isFresh
    }

    override fun deleteSession(address: SignalProtocolAddress) {
        CoroutineScope(Dispatchers.IO).launch { db.getDB().SessionKey().delete_sessions(address.toString()) }
    }

    override fun deleteAllSessions(name: String?) {
        TODO("Not yet implemented")
    }


    override fun loadSignedPreKey(id: Int): SignedPreKeyRecord? {
        val Bytes = db.getDB().signedPreKeys().load_prekeys(id)?.record
        if (Bytes == null) {
            return null
        } else {

            return SignedPreKeyRecord(Bytes)
        }
    }

    override fun loadSignedPreKeys(): List<SignedPreKeyRecord?>? {
        TODO("Not yet implemented")
    }

    override fun storeSignedPreKey(id: Int, record: SignedPreKeyRecord) {
        val signedPreKeyBundle = SignedPreKeyEntity(
            id, record.serialize()
        )
        db.getDB().signedPreKeys().enter_S_prekeys(signedPreKeyBundle)
    }

    override fun containsSignedPreKey(signedPreKeyId: Int): Boolean {
        TODO("Not yet implemented")
    }

    override fun removeSignedPreKey(id: Int) {
        db.getDB().signedPreKeys().delete_prekeys(id)
    }

    fun getsingedprekeys(): SignedPreKeyRecord {
        val signedprekeyrecoard = loadSignedPreKey(1)
        val identitykeypair = identityKeyPair
        val keypair = Curve.generateKeyPair()
        val signature =
            Curve.calculateSignature(identitykeypair.privateKey, keypair.publicKey.serialize())
        val signedprekeyrecord_new =
            SignedPreKeyRecord(1, System.currentTimeMillis(), keypair, signature)
        if (signedprekeyrecoard == null) {
            storeSignedPreKey(1, signedprekeyrecord_new)
            return signedprekeyrecord_new
        } else {
            return signedprekeyrecoard
        }


    }




}
