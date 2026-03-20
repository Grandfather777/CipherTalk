


to me
import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// ===============================
// Hash Generation
// ===============================
fun generateHash(
    context: Context,
    prev: String? = null,
    key: SecretKey? = null,
    isRandom: Boolean = false
): String {
    if (!isRandom) {
        require(key != null) { "SecretKey required for deterministic hash" }
        val mac = Mac.getInstance("HmacSHA256")

        val prefs = context.getSharedPreferences("hash_store", Context.MODE_PRIVATE)
        var constant = prefs.getString("hash_constant", null)
        if (constant == null) {
            val constantBytes = ByteArray(32)
            SecureRandom().nextBytes(constantBytes)
            constant = constantBytes.joinToString("") { "%02x".format(it) }
            prefs.edit().putString("hash_constant", constant).apply()
        }

        val data = (prev ?: "") + constant
        mac.init(key)
        val result = mac.doFinal(data.toByteArray())
        return result.joinToString("") { "%02x".format(it) }
    } else {
        val randomBytes = ByteArray(512)
        SecureRandom().nextBytes(randomBytes)
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(randomBytes)
        return hash.joinToString("") { "%02x".format(it) }
    }
}


// ===============================
// Non-Self Hash Chain
// ===============================
fun updateHashStoreNonSelf(
    toRemove: Int=0,
    store: unknownStore,
    maxAmount: Int,
    key: SecretKey,
    context: Context
) {
    if (maxAmount <= 0) return

    val skippedMap = store.getSkippedMessageHashes()
    val idListGloble=manager.idList
    if (skippedMap.containsKey(toRemove)) {
        store.removeSkippedMessageHash(toRemove)
        return
    }

    val hashMap = store.getHashes_NonSelf().toMutableMap()
    var hashToRemove=hashMap[toRemove]
    var orderedIds = hashMap.keys.toMutableList()
    val indexInTable = orderedIds.indexOf(toRemove)

    if (indexInTable >= 0) {
        if (indexInTable == 0) {
            hashMap.remove(toRemove)
            orderedIds.remove(toRemove)
            store.removeHash_NonSelf(toRemove)
        } else {
            for (i in 0 until indexInTable) {
                val id = orderedIds[i]
                val h = hashMap[id] ?: continue
                skippedMessageHashManager(id, h, store)
                hashMap.remove(id)
                store.removeHash_NonSelf(id)
            }
            hashMap.remove(toRemove)
            store.removeHash_NonSelf(id)
            orderedIds=hashMap.keys.toMutableList()
        }
    }

    val hashList = orderedIds.map { id -> hashMap[id]!! }.toMutableList()

    if (orderedIds.isEmpty()) {
        val h = generateHash(context = context, hashToRemove)
        hashMap[idListGloble+1] = h
        orderedIds.add(idListGloble.last()+1)
        hashList.add(h)
        store.storeHash_NonSelf(idListGloble.last()+1, h)

    }

    val difference = maxAmount - orderedIds.size
    if (difference > 0) {
        for (i in 1..difference) {
            val prevHash = hashList.lastOrNull() ?: break
            val nextHash = generateHash(context = context, prev = prevHash, key = key)
            val nextId = idListGloble.last() + 1
            hashMap[nextId] = nextHash
            orderedIds.add(nextId)
            hashList.add(nextHash)
            store.storeHash_NonSelf(nextId,nextHash )
        }
    }

}

// ===============================
// Skipped Cache
// ===============================
fun skippedMessageHashManager(hashId: Int, hash: String, store: unknownStore) {
    val skippedMap = store.getSkippedMessageHashes()
    val sortedIds = skippedMap.keys.toList()
    if (sortedIds.size >= 100) {
        sortedIds.firstOrNull()?.let { store.removeSkippedMessageHash(it) }
    }
    store.storeSkippedMessageHash(hashId, hash)
}

// ===============================
// Non-Self Hash Map for server
// ===============================
fun getNonSelfHashes(store: unknownStore): Map<Int, String> {
    val nonSkipped = store.getHashes_NonSelf()
    val skipped = store.getSkippedMessageHashes()
    return nonSkipped + skipped
}

// ===============================
// Encryption / Decryption
// ===============================
fun encrypt(
    plainText: String,
    key: SecretKey,
    store: unknownStore,
    context: Context
): String {
    val firstEntry = store.getHashes_Self().entries.firstOrNull()
        ?: throw IllegalStateException("No self hashes available")
    val hash = firstEntry.value
    val id = firstEntry.key
    updateHashStoreSelf(id, store, 10, key, context)

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    val iv = ByteArray(12)
    SecureRandom().nextBytes(iv)
    val spec = GCMParameterSpec(128, iv)
    cipher.init(Cipher.ENCRYPT_MODE, key, spec)
    val cipherBytes = cipher.doFinal(plainText.toByteArray())
    val encoded = Base64.encodeToString(iv + cipherBytes, Base64.NO_WRAP)
    return hash + encoded
}

fun decrypt(
    cipherText: String,
    key: SecretKey,
    store: unknownStore,
    context: Context
): String {
    require(cipherText.length >= 64) { "Invalid cipherText length" }
    val hashExtracted = cipherText.substring(0, 64)
    val map = store.getHashes_NonSelf()
    val entry = map.entries.find { it.value == hashExtracted }
        ?: throw IllegalArgumentException("Hash not found in non-self chain")
    val hashId = entry.key
    updateHashStoreNonSelf(hashId, store, 10, key, context)

    val ctExHash = Base64.decode(cipherText.substring(64), Base64.NO_WRAP)
    val iv = ctExHash.sliceArray(0..11)
    val cipherTextMessageArray = ctExHash.sliceArray(12 until ctExHash.size)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    val spec = GCMParameterSpec(128, iv)
    cipher.init(Cipher.DECRYPT_MODE, key, spec)
    val messageFinal = cipher.doFinal(cipherTextMessageArray)
    return String(messageFinal)
}







class sessionManager(context:Context){

    fun sessionBuilder(id:String,mode:String,toRemove:Int?=null):sessionCreationData{

        val masterKeyAlias = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val preferences = EncryptedSharedPreferences.create(
            context,
            "Sessions",
            masterKeyAlias,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        if(mode=="MODE_NEW"){
            val u_id=preferences.getString(id,null)
            if(u_id==null){
                val randomHash=genarateRandomHash()
                val keyPair=genarateKeyPair()
                preferences.edit().putString(id,id)
                    .putString("randomHash",randomHash)
                    .putString("publicKey",keyPair.publicKey)
                    .putString("privateKey",keyPair.privateKey)
                    .apply()
                conveter.storeHashNonSelf_physical(idList_NS.last()+1,id,randomHash)
                return sessionCreationData(publicKey=keyPair.publicKey,hash_NS=hash,u_id=id) }else{
                val keyPublic=preferences.getString("publicKey",null)
                val hash=preferences.getString("randomHash",null)
                return sessionCreationData(publicKey=keyPublic,hash_NS=hash,u_id=id)
            }


        }}else if(mode=="MODE_IN_RESPONSE"){
        val keySpec = X509EncodedKeySpec(preferences.getString("privateKey",null)
            val keyFactory = KeyFactory.getInstance("RSA")
        val private Key=keyFactory.generatePublic(keySpec)
        val cipher= Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.DECRYPT_MODE, private Key)
        val decrypted_bytes=cipher.doFinal(Base64.decode(id,Base64.NO_WRAP))
        val dataList=unwrapper(decrypted_bytes)
        val preKeyBundle= dataList[0] as PreKeyBundle
        val hash=dataList[1] as String
        val AESKey= dataList[2] as
                sessionMap.remove(data.u_id)
        init()
        session= session(data.u_id,conveter,this)
        val manager=session.cipher.manager
        manager.updateHashStoreNonSelf(toRemove,store,10,AESKey,context
        )
        conveter.storeSelfHash(data.u_id,hash)
        return sessionCreationData(preKeyBundle=preKeyBundle)
    }
}



data class sessionCreationData(var publicKey:String?=null,u_id:String?=null,PreKeyBundle:PreKeyBundle?=null,hash_NS:String?=null,hash_S:String=null)
.

fun sessionCreationData.finalize():String{
    val publicKey=this.publicKey
    val u_id=this.u_id
    val keyLength=publicKey.length.toString.padStart(2,"0")
    return this.hash_NS,keyLength+publicKey+u_id
}
fun String.slicer():sessionCreationData{
    val hash_S=this.slice(0..31)
    val keyLength=this.slice(32..33).toInt
    val publicKey=this.slice(34..33+keyLength)
    val u_id=this.slice(34+keyLength..this.size-1)
    return sessionCreationData(publicKey=publicKey,u_id=u_id,hash_S=hash_S)

}



// -------------------------

syntax = "proto3";

package messaging;

// PreKeyBundle message for serialization
message PreKeyBundle {
    int32 registrationId = 1;
    int32 deviceId = 2;
    int32 preKeyId = 3;
    bytes preKeyPublic = 4;
    int32 signedPreKeyId = 5;
    bytes signedPreKeyPublic = 6;
    bytes signedPreKeySignature = 7;
    bytes identityKey = 8;
    String aESKey=9;
    String hash=10;
}
//--------------------------------







fun wrapper(bundle:PreKeyBundle,AESKey: String,hash:String):ByteArray{
    val registrationId=bundle.registrationId
    val deviceId=bundle.deviceId
    val preKeyId=bundle.preKeyId
    val preKeyPublic=bundle.preKeyPublic
    val signedPreKeyId=bundle.signedPreKeyId
    val signedPreKeyPublic= bundle.signedPreKeyPublic
    val signedPreKeySignature=bundle.signedPreKeySignature
    val identityKey=bundle.identityKey

    val protoBundle = PreKeyBundle.newBuilder()
        .setRegistrationId(bundle.registrationId)
        .setDeviceId(bundle.deviceId)
        .setPreKeyId(bundle.preKeyId)
        .setPreKeyPublic(preKey.serialize())
        .setSignedPreKeyId(bundle.signedPreKeyId)
        .setSignedPreKeyPublic(signedPreKey.serialize())
        .setSignedPreKeySignature(signedPreKeySignature)
        .setIdentityKey(identityKey.serialize())
        .setAESKey(AESKey)
        .setHash(hash)
        .build()

    val bytesToSend = protoBundle.toByteArray()
    return bytesToSend
}







fun unwrapper(encrypted_bytes: ByteArray): List<Any> {

    val receivedBundle = PreKeyBundle.parseFrom(encrypted_bytes)

    val registrationId = receivedBundle.registrationId
    val deviceId = receivedBundle.deviceId
    val preKeyId = receivedBundle.preKeyId

    val preKeyPublic = Curve.decodePoint(receivedBundle.preKeyPublic, 0)
    val signedPreKeyId = receivedBundle.signedPreKeyId
    val signedPreKeyPublic = Curve.decodePoint(receivedBundle.signedPreKeyPublic, 0)
    val signedPreKeySignature = receivedBundle.signedPreKeySignature
    val identityKey = IdentityKey(receivedBundle.identityKey, 0)

    val aesKey = receivedBundle.aESKey
    val hash = receivedBundle.hash

    val preKeyBundle = PreKeyBundle(
        registrationId,
        deviceId,
        preKeyId,
        preKeyPublic,
        signedPreKeyId,
        signedPreKeyPublic,
        signedPreKeySignature,
        identityKey
    )

    val dataList = listOf<Any>(preKeyBundle, hash, aesKey)

    return dataList
}





fun sessionBuilder(bundle:PreKeyBundle,data:sessionCreationData):String{
    val publicKey_bytes= Base64.decode(data.publicKey,Base64.NO_WRAP)
    val AESKey= genarateAESKey()
    val u_id= data.u_id
    val hash_nonSelf_random=genarateRandomHash()
    val hash_S=data.hash_S
    val wrapper_bytes=wrapper(bundle,AESKey,hash_nonSelf_random)
    val keySpec = X509EncodedKeySpec(publicKey_bytes)
    val keyFactory = KeyFactory.getInstance("RSA")
    val publicKey=keyFactory.generatePublic(keySpec)
    val cipher= Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE,publicKey)
    val encrypted=Base64.encodeToString(cipher.doFinal(wrapper_bytes), Base64.NO_WRAP)
    sessionMap.remove(u_id)
    converter.clearAllTables(u_id)
    lateinit var toRemove_NS:Int
    converter.storeNonSelfHashes_physical(idList_NS.last().also{
        toRemove_NS=it}+1,u_id,hash_nonSelf_random)
    converter.storeSelfHash_physical(u_id,hash_S)
    converter.storeAESKey_physical(data.u_id,AESKey)
    init()
    session= session(u_id,conveter,this)
    val manager=session.cipher.manager
    return encrypted
}




fun SelfHashHelper(
    store: unknownStore,
    maxAmount: Int,
    key: SecretKey,
    context: Context
) :String? {
    if (maxAmount <= 0) {return null}
    val hash = store.getHash_Self()
    if(hash==null){return}
    val hashToReturn=hash
    store.removeHash_Self()



    val nextHash = generateHash(context = context, prev = hashToReturn, key = key)
    store.storeHash_Self(nextHash )
    return hashToReturn

}
