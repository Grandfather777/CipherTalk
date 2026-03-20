package com.example.massageapp

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.Intent
import android.widget.Toast
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.whispersystems.libsignal.IdentityKey
import org.whispersystems.libsignal.SessionBuilder
import org.whispersystems.libsignal.SessionCipher
import org.whispersystems.libsignal.SignalProtocolAddress
import org.whispersystems.libsignal.ecc.Curve
import org.whispersystems.libsignal.ecc.ECPublicKey
import org.whispersystems.libsignal.protocol.PreKeySignalMessage
import org.whispersystems.libsignal.protocol.SignalMessage
import org.whispersystems.libsignal.state.PreKeyBundle
import org.whispersystems.libsignal.state.PreKeyRecord
import org.whispersystems.libsignal.state.SessionRecord
import java.util.Base64

class massaging(val context: Context) {
    val mystore = MySignalStore(context)
    fun genaratekeys() {
        mystore.getsingedprekeys()
        mystore.getidentitykeypair()
        mystore.genaratePrekeys(10)
    }

    fun genarateprekeybundle(): PreKeyBundle {
        val keydata = mystore.getrandomprekey(1,10)
        val randomid=keydata.randomId
        val key=keydata.prekeyrecoard
        val signedprekeyrecord = mystore.getsingedprekeys()
        val identitykey = mystore.getidentitykeypair()
        val prekeybundle = PreKeyBundle(
            1,
            1,
            randomid,
            key.keyPair.publicKey,
            1,
            signedprekeyrecord.keyPair.publicKey,
            signedprekeyrecord.signature,
            identitykey.publicKey
        )
        return prekeybundle
    }

    fun createsession(prekeybundle: PreKeyBundle, address: String){


        CoroutineScope(Dispatchers.IO).launch { getDB(context).getDB().SessionKey().delete_sessions(SignalProtocolAddress(address, 1).toString())

            val session = SessionBuilder(mystore, SignalProtocolAddress(address, 1))
            session.process(prekeybundle)
        }

    }

    fun chat_send(address: String, massage: String): Array<String> {
        val session = mystore.loadSession(SignalProtocolAddress(address, 1))
        if (session.isFresh) {
            return arrayOf("No session found", "")
        } else {
            val cipher = SessionCipher(mystore, SignalProtocolAddress(address, 1))
            val encrypted = cipher.encrypt(massage.toByteArray())
            return arrayOf(
                "Session found", android.util.Base64.encodeToString(
                    encrypted.serialize(),
                    android.util.Base64.DEFAULT


                )
            )


        }

    }



    class prekeybundleconveter() {
        fun encode(bundle: PreKeyBundle): String {
            val registrationid = bundle.registrationId
            val deviceid = bundle.deviceId
            val prekeyid = bundle.preKeyId
            val prekeypublic = bundle.preKey
            val signedprekeyid = bundle.signedPreKeyId
            val signedprekey = bundle.signedPreKey
            val signature = bundle.signedPreKeySignature
            val identitykey = bundle.identityKey
            val json = JSONObject()
            json.put("registrationid", registrationid)
            json.put("deviceid", deviceid)
            json.put("prekeyid", prekeyid)
            json.put(
                "prekeypublic", android.util.Base64.encodeToString(
                    prekeypublic.serialize(),
                    android.util.Base64.DEFAULT


                )
            )
            json.put("signedprekeyid", signedprekeyid)
            json.put(
                "signedprekey", android.util.Base64.encodeToString(
                    signedprekey.serialize(),
                    android.util.Base64.DEFAULT


                )
            )
            json.put(
                "signature", android.util.Base64.encodeToString(
                    signature,
                    android.util.Base64.DEFAULT


                )
            )
            json.put(
                "identitykey", android.util.Base64.encodeToString(
                    identitykey.serialize(),
                    android.util.Base64.DEFAULT


                )
            )
            return json.toString()
        }

        fun decode(encodedstring: String): PreKeyBundle {
            val json = JSONObject(encodedstring)
            val registrationid = json.getInt("registrationid")
            val deviceid = json.getInt("deviceid")
            val prekeyid = json.getInt("prekeyid")
            val prekeypublic = Curve.decodePoint(
                android.util.Base64.decode(
                    json.getString("prekeypublic"), android.util.Base64.DEFAULT


                ), 0
            )
            val signedprekeyid = json.getInt("signedprekeyid")
            val signedprekey = Curve.decodePoint(
                android.util.Base64.decode(
                    json.getString("signedprekey"), android.util.Base64.DEFAULT
                ), 0
            )
            val signature = android.util.Base64.decode(
                json.getString("signature"), android.util.Base64.DEFAULT


            )
            val identitykey = IdentityKey(
                android.util.Base64.decode(
                    json.getString("identitykey"), android.util.Base64.DEFAULT


                ), 0
            )
            return PreKeyBundle(
                registrationid,
                deviceid,
                prekeyid,
                prekeypublic,
                signedprekeyid,
                signedprekey,
                signature,
                identitykey
            )

        }
    }

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    suspend fun chat_recive(sender_address: String, encrypted: String): String {
        val cipher = SessionCipher(mystore, SignalProtocolAddress(sender_address, 1))
        val decrypted_serialized =
            android.util.Base64.decode(encrypted, android.util.Base64.DEFAULT)
        var decrypted = ""
        try {
            decrypted = cipher.decrypt(SignalMessage(decrypted_serialized)).toString(Charsets.UTF_8)
        } catch (e: Exception){try{decrypted = cipher.decrypt(PreKeySignalMessage(decrypted_serialized)).toString(Charsets.UTF_8)}catch(e: Exception){

            val intent=Intent(context, MainActivity::class.java)
            intent.action="massagerequest"
            intent.flags= Intent.FLAG_ACTIVITY_CLEAR_TOP
            intent.putExtra("sender_number",sender_address)
            val notification= NotificationCompat.Builder(context, "massage app")
                .setSmallIcon(R.drawable.ic_launcher_background)
                .setContentTitle("Massage request")
                .setContentText("$sender_address try to massage with you.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(false)
                .setContentIntent(PendingIntent.getActivity(context,2,intent,PendingIntent.FLAG_IMMUTABLE))
                .build()
            val manager= NotificationManagerCompat.from(context)
            manager.notify(0,notification)

        }
        }






        return decrypted

    }

}