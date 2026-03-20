package com.example.massageapp

import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.util.Base64
import android.widget.Toast
import java.security.SecureRandom

val keyAlias="KeystoreKey"
val keystore= KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }
fun getOrCreateKey(): SecretKey{
    if(!keystore.containsAlias("KeystoreKey")){
        val keygen= KeyGenerator.getInstance("AES","AndroidKeyStore")
        val keygenSpec= KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()

        keygen.init(keygenSpec)
        keygen.generateKey()

    }
    val keystoreKey=(keystore.getEntry("KeystoreKey",null) as KeyStore.SecretKeyEntry).secretKey
    return keystoreKey

}
fun encryptOrDecrypt(data: ByteArray, KeystoreKey: SecretKey,state: String): ByteArray?{
    val cipher= Cipher.getInstance("AES/GCM/NoPadding")
    if(state=="Encrypt"){
        cipher.init(Cipher.ENCRYPT_MODE,KeystoreKey)
        val secure_data=(cipher.iv +cipher.doFinal(data))
        return secure_data
    }
    if(state=="Decrypt"){
        val iv=data.copyOfRange(0,12)
        val encrypted=data.copyOfRange(12,data.size)
        cipher.init(Cipher.DECRYPT_MODE,KeystoreKey, GCMParameterSpec(128,iv))
        try{
        return cipher.doFinal(encrypted)}catch (e: Exception){
            return null
        }


    }else{
        return null}

}
