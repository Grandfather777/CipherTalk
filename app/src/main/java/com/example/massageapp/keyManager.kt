package com.example.massageapp

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class keyManager(){
    var AESkey: SecretKey?=null
    var keyPair: Map<String, String>?=null
    private val keyFactory = KeyFactory.getInstance("RSA")
    fun toKey(string:String,mode:String):Any?{
if(mode=="private"){
    val privateKeyBytes = Base64.decode(string, Base64.NO_WRAP)
    val keySpec=PKCS8EncodedKeySpec(privateKeyBytes)
    val privateKey=keyFactory.generatePrivate(keySpec)
    return privateKey
}else if(mode=="public"){
    val publicKeyBytes = Base64.decode(string, Base64.NO_WRAP)
    val keySpec= X509EncodedKeySpec(publicKeyBytes)
    val publicKey=keyFactory.generatePublic(keySpec)
    return publicKey
}else{
    return null
}
    }

    fun genarateRSAKeyPair():keyManager{
        val keyPairGenerator= KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA)
        keyPairGenerator.initialize(4096)
        val key=keyPairGenerator.generateKeyPair()
        val publicKey= Base64.encodeToString(key.public.encoded,Base64.NO_WRAP)
        val privateKey= Base64.encodeToString(key.private.encoded,Base64.NO_WRAP)
        keyPair=mapOf("public" to publicKey, "private" to privateKey)
        return this

    }
    fun genarateAESKey():keyManager{
        val keyGenerator= KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES)
        keyGenerator.init(256)

        AESkey= keyGenerator.generateKey()
        return this
    }





}