package com.example.massageapp

import android.content.Context
import android.util.Log
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKey

class hashFactory(){


    fun genarateHashFromString(text:String):String{
           val digest= MessageDigest.getInstance("SHA-256")
        val hash=digest.digest(text.toByteArray())
        val hashString=hash.joinToString("") { "%02x".format(it) }
return hashString

    }
    fun generateHash(
        context: Context,
        prev: String? = null,
        key: SecretKey? = null,
        isRandom: Boolean = false
    ): String {

        Log.d("generateHash", "STEP 0 : function entered")

        if (!isRandom) {

            Log.d("generateHash", "STEP 1 : deterministic branch")

            require(key != null) { "SecretKey required for deterministic hash" }

            Log.d("generateHash", "STEP 2 : key validated")

            val mac = Mac.getInstance("HmacSHA256")

            Log.d("generateHash", "STEP 3 : Mac instance created")


            Log.d("generateHash", "STEP 4 : SharedPreferences loaded")

            var constant = "HYBRID MESSAGING"



            val data = (prev ?: "") + constant

            Log.d("generateHash", "STEP 10 : data prepared")

            mac.init(key)

            Log.d("generateHash", "STEP 11 : Mac initialized with key")

            val result = mac.doFinal(data.toByteArray())

            Log.d("generateHash", "STEP 12 : HMAC computed")

            val finalHash = result.joinToString("") { "%02x".format(it) }

            Log.d("generateHash", "STEP 13 : hash converted to hex")

            return finalHash

        } else {

            Log.d("generateHash", "STEP 20 : random branch")

            val randomBytes = ByteArray(512)

            SecureRandom().nextBytes(randomBytes)

            Log.d("generateHash", "STEP 21 : random bytes generated")

            val digest = MessageDigest.getInstance("SHA-256")

            Log.d("generateHash", "STEP 22 : MessageDigest instance created")

            val hash = digest.digest(randomBytes)

            Log.d("generateHash", "STEP 23 : SHA256 computed")

            val finalHash = hash.joinToString("") { "%02x".format(it) }

            Log.d("generateHash", "STEP 24 : hash converted to hex")

            return finalHash
        }
    }
}