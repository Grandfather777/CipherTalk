package com.example.massageapp

import android.content.Context
import android.util.Base64
import android.util.Log
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class unknownCipher(val store:unknownStore, val sessionManager: sessionManager,val id:String) {


val manager=hashManager(store,sessionManager)
    @Synchronized
    fun encrypt(
        plainText: String,
        store: unknownStore,
        context: Context,
        state: String? = null
    ): String {
       val key=store.getAESKey(id)

        Log.d("ENCRYPT", "encrypt() called")
        Log.d("ENCRYPT", "State = $state")
        Log.d("ENCRYPT", "PlainText length = ${plainText.length}")
        Log.d("ENCRYPT", "Key is null = ${key == null}")

        if (state == "PRE") {

            Log.d("ENCRYPT", "PRE state detected")

            if (key != null) {
                Log.d("ENCRYPT", "Calling SelfHashHelper in PRE mode")
                manager.SelfHashHelper(store, 10, key, context)
            } else {
                Log.d("ENCRYPT", "Key is null in PRE mode, skipping SelfHashHelper")
            }

            Log.d("ENCRYPT", "Returning plaintext directly")
            return plainText
        }

        Log.d("ENCRYPT", "Generating message hash using SelfHashHelper")
        val hash = manager.SelfHashHelper(store, 10, key!!, context)
        Log.d("ENCRYPT", "Generated hash = $hash")

        Log.d("ENCRYPT", "Initializing AES/GCM cipher")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        Log.d("ENCRYPT", "Generating random IV")
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv)
        Log.d("ENCRYPT", "IV generated, length = ${iv.size}")

        Log.d("ENCRYPT", "Creating GCMParameterSpec")
        val spec = GCMParameterSpec(128, iv)

        Log.d("ENCRYPT", "Initializing cipher in ENCRYPT_MODE")
        cipher.init(Cipher.ENCRYPT_MODE, key, spec)

        Log.d("ENCRYPT", "Encrypting plaintext")
        val cipherBytes = cipher.doFinal(plainText.toByteArray())
        Log.d("ENCRYPT", "Encryption complete, cipherBytes length = ${cipherBytes.size}")

        Log.d("ENCRYPT", "Encoding IV + cipherBytes with Base64")
        val encoded = Base64.encodeToString(iv + cipherBytes, Base64.NO_WRAP)
        Log.d("ENCRYPT", "Encoded length = ${encoded.length}")

        val finalCipherText = hash + encoded
        Log.d("ENCRYPT", "Final ciphertext length = ${finalCipherText.length}")

        Log.d("ENCRYPT", "Encryption complete")

        return finalCipherText
    }
    @Synchronized
    fun decrypt(
        cipherText: String,
        store: unknownStore,
        context: Context,
        mode: String? = null
    ): String {
        val key=store.getAESKey(id)

        Log.d("DECRYPT", "decrypt() called")
        Log.d("DECRYPT", "Mode = $mode")
        Log.d("DECRYPT", "CipherText length = ${cipherText.length}")
        Log.d("DECRYPT", "Key is null = ${key == null}")

        if (mode == "PRE") {
            Log.d("DECRYPT", "PRE mode detected, returning plaintext directly")
            return cipherText
        }

        if (key == null) {
            Log.d("DECRYPT", "Key is null, triggering sessionBuilder MODE_IN_RESPONSE")
            sessionManager.sessionBuilder(id, "MODE_IN_RESPONSE")
        }

        require(cipherText.length >= 64) {
            Log.e("DECRYPT", "Invalid cipherText length: ${cipherText.length}")
            "Invalid cipherText length"
        }

        Log.d("DECRYPT", "Extracting hash from ciphertext")
        val hashExtracted = cipherText.substring(0, 64)
        Log.d("DECRYPT", "Extracted hash = $hashExtracted")

        Log.d("DECRYPT", "Fetching NonSelf hash map")
        val map_NS = store.getHashes_NonSelf()
        Log.d("DECRYPT", "NonSelf map size = ${map_NS.size}")

        Log.d("DECRYPT", "Fetching skipped hash map")
        val mapSkipped = store.getSkippedMessageHashes()
        Log.d("DECRYPT", "Skipped map size = ${mapSkipped.size}")

        Log.d("DECRYPT", "Searching hash in NonSelf map:$hashExtracted")
        var entry = map_NS.entries.find { it.value == hashExtracted }

        if (entry == null) {
            Log.d("DECRYPT", "Hash not found in NonSelf map, searching skipped map$hashExtracted")
            entry = mapSkipped.entries.find { it.value == hashExtracted }

        }
        Log.d("DECRYPT", "${if (entry == null) "Hash not found" else "Hash found"}$hashExtracted")

        if (key == null) {
            Log.d("DECRYPT", "Key still null, building session with extracted hash$hashExtracted")
            sessionManager.sessionBuilder(id, "MODE_IN_RESPONSE", hashExtracted)
        }

        Log.d("DECRYPT", "Resolving hashId$hashExtracted")
        val hashId = (entry ?: throw IllegalArgumentException("Hash not found in non-self chain")).key
        Log.d("DECRYPT", "hashId resolved = $hashId")

        Log.d("DECRYPT", "Updating hash store$hashExtracted")
        manager.updateHashStoreNonSelf(hashId, maxAmount =  10, key=key!!, context = context)

        Log.d("DECRYPT", "Decoding Base64 payload$hashExtracted")
        val ctExHash = Base64.decode(cipherText.substring(64), Base64.NO_WRAP)
        Log.d("DECRYPT", "Decoded payload length = ${ctExHash.size}")

        Log.d("DECRYPT", "Extracting IV$hashExtracted")
        val iv = ctExHash.sliceArray(0..11)
        Log.d("DECRYPT", "IV length = ${iv.size}")

        Log.d("DECRYPT", "Extracting encrypted message$hashExtracted")
        val cipherTextMessageArray = ctExHash.sliceArray(12 until ctExHash.size)
        Log.d("DECRYPT", "$hashExtracted Encrypted message length = ${cipherTextMessageArray.size}")

        Log.d("DECRYPT", "Initializing AES/GCM cipher")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        val spec = GCMParameterSpec(128, iv)

        Log.d("DECRYPT", "Initializing cipher in DECRYPT_MODE")
        cipher.init(Cipher.DECRYPT_MODE, key, spec)

        Log.d("DECRYPT", "Running cipher.doFinal()$hashExtracted")
        val messageFinal = cipher.doFinal(cipherTextMessageArray)

        Log.d("DECRYPT", "Decryption successful: $hashExtracted, message length = ${messageFinal.size}")

        return String(messageFinal)
    }
}