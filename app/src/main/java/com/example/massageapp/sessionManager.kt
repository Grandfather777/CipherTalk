package com.example.massageapp

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.protobuf.ByteString
import org.whispersystems.libsignal.ecc.Curve
import org.whispersystems.libsignal.state.PreKeyBundle
import java.security.PrivateKey
import java.security.PublicKey
import java.util.Collections
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

data class sessionCreationData(
    var publicKey: String? = null,
    var u_id: String? = null,
    var PreKeyBundle: PreKeyBundle? = null,
    var hash_NS: String? = null,
    var hash_S: String? = null,
    var encryptedCloudData:String?=null,
    var hash_S_Grand: String?=null)

interface conveter {

    fun getNonSelfHashes_physical(id: String): LinkedHashMap<Int, String>
    fun getSelfHashe_physical(id: String): String
    fun getSkippedMessageHashes_physical(id: String): LinkedHashMap<Int, String>
    fun getAESKey_physical(id: String): SecretKey?
    fun storeAESKey_physical(id: String, key: SecretKey)
    fun removeNonSelfHashes_physical(id: Int,u_id: String)
    fun removeSelfHash_physical(id: String)
    fun removeSkippedMessageHashes_physical(u_id:String,id: Int)
    fun storeNonSelfHashes_physical(id: Int, u_id: String, hash: String)
    fun storeSelfHash_physical(id: String, hash: String)
    fun storeSkippedMessageHashes_physical(u_id:String,id: Int, hash: String)
    fun getIdList_NS(): MutableList<Int>
    fun clearAllTables(id: String)
    fun getSelfid():String
    fun storePendingMessages_physical(u_id:String,hash: String, message: String)
    fun getPendingMessages_physical(u_id:String): LinkedHashMap<String,String>
    fun removePendingMessages_physical(u_id:String,hash: String)




    fun buildMemory(id: String, manager: sessionManager): unknownStore {
        val self = getSelfHashe_physical(id)
        Log.d("hashInf","fun @buildMemory/self hash extracted from physical : $self")
        val nonSelf = getNonSelfHashes_physical(id)
        Log.d("hashInf","fun @buildMemory/non self hashes extracted from physical : $nonSelf")
        val skipped = getSkippedMessageHashes_physical(id)
        Log.d("hashInf","fun @buildMemory/skipped hashes extracted from physical : $skipped")
        val pending=getPendingMessages_physical(id)


        val memory_main = memory(self, nonSelf, skipped,pending)
        return unknownStore(memory_main, this, manager, id)

    }
}

class session(val id: String, conveter: conveter, val manager: sessionManager,serverIP:String,val context: Context) {
    lateinit var store: unknownStore
    lateinit var sessionState:String


    var func_: ((data:String?,u_id:String,flags:String?,hash:String,context:Context,session:session) -> Unit)?=null
    var engine:engine?=null
    var SFALock=true
    fun overrideSFALock():session{
        SFALock=false
        return this
    }
    fun setCallback(func: ((data:String?,u_id:String,flags:String?,hash:String,context:Context,session:session) -> Unit)?=null){
        if(SFALock){
        if(id in manager.PendingRequestIdSet){
            Log.d("CALLBACK SET ERROR","CAN NOT SET CALLBACK WHILE USER IN STATE OF REQUEST,OVERRIDE SFA LOCK INSTEAD")
            return
        }
        }
        func_=func
        SFALock=true


    }


    init {
        store = conveter.buildMemory(id, manager)
        sessionState=manager.preferencesSessionData.getString("${id}",null).let{
            if(it==id){
                "NORMAL_STAGE"
            }else{
                it
            }
        }?:throw IllegalStateException("Session state not found:TRYING TO CREATE SESSION WITH NULL ID")
        Log.d("init","session/Init block accessed step 1 ")



    }
    init{
        engine= engine(store,serverIP,this, context)
        Log.d("init","session/Init block accessed step 2 ")


    }
    val cipher = unknownCipher(store, manager,id)

    fun setListner(listner_:unknownListner):session{
        engine?.listner=listner_
        return this
    }
}

class sessionManager(val conveter: conveter, val context: Context,val serverIP:String) {
    var idList_NS: MutableList<Int>? = null
    val sessionMap: MutableMap<String, session?> = mutableMapOf()

    // REFERENCE FUNCTION MUST PROTECT AGAINST CONCURRENT EXECUTION (USE @Synchronised )

    var func_: ((data:String?,u_id:String,flags:String?,hash:String,context:Context,session:session) -> Unit)?=null

    fun setCallback(func: ((data:String?,u_id:String,flags:String?,hash:String,context:Context,session:session) -> Unit)?=null):sessionManager{
        func_=func
        return this
    }

    private val masterKeyAlias: MasterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()
    val preferencesSessionData = EncryptedSharedPreferences.create(
        context,
        "Sessions",
        masterKeyAlias,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    fun refreshSessions(){
        Log.d("init","class @sessionManager/ init/ accessed, allIds")
        val allIds=preferencesSessionData.getStringSet("allIds", mutableSetOf<String>())!!.toMutableSet()
        Log.d("init","class @sessionManager/ init/ allIds: $allIds")
        for(i in allIds){

            val state=userStateChecker(i)
            Log.d("init","class @sessionManager/ init/ state of$i=$state")
                if(state!="UNREGISTERED_FIRST_STAGE"){
                    getSession(i)?.overrideSFALock()?.setCallback(func_)
                    Log.d("init","class @sessionManager/ init/ got session for id :$i")}


        }

    }


    var PendingRequestIdSet=preferencesSessionData.getStringSet("UNREGISTERED_REQUESTED USERS",setOf<String>())!!
    val massaging= massaging(context)

    fun sessionFinalizer(hash:String,id:String,message:String){
        Log.d("function call","sessionFinalizer accessed/step 1")
        val preKeyBundle=sessionBuilder(id,"MODE_IN_RESPONSE",toRemoveHash = hash,message).PreKeyBundle?:throw IllegalStateException("PreKeyBundle is null")
        massaging.createsession(preKeyBundle,id)
        closeSession(id)
        refreshSessions()
        Log.d("function call","sessionFinalizer accessed/tep 2")

    }

    fun refresh_SFA(){
        PendingRequestIdSet=preferencesSessionData.getStringSet("UNREGISTERED_REQUESTED USERS",setOf<String>())!!
        if(PendingRequestIdSet.size==0){
            return
        }
        for(i in PendingRequestIdSet){
            Log.d("","pendingRequestIdListSize=${PendingRequestIdSet.size}")
            (getSession(i)?:throw Exception("No sessons found for pending request users") ).overrideSFALock().setCallback{ message, u_id, alert, hash, context,session->
               func_?.invoke(message,u_id,"RESPONSE",hash,context,session)}
            Log.d("SFA","sfa triggered")
        }
    }




    fun getOrSetOrRemoveUnregisteredRequestedUsers(id:String?=null,flags:String?=null): MutableSet<String>{

        if(id==null){
        return preferencesSessionData.getStringSet("UNREGISTERED_REQUESTED USERS", mutableSetOf<String>())!!}
        else{
            if(flags=="ADD"){
            val set=preferencesSessionData.getStringSet("UNREGISTERED_REQUESTED USERS", mutableSetOf<String>())!!
            set.add(id)
            preferencesSessionData.edit().putStringSet("UNREGISTERED_REQUESTED USERS",set).apply()
            return set}else if (flags=="REMOVE"){
                val set=preferencesSessionData.getStringSet("UNREGISTERED_REQUESTED USERS", mutableSetOf<String>())!!
                set.remove(id)
                preferencesSessionData.edit().putStringSet("UNREGISTERED_REQUESTED USERS",set).apply()
                return set

            }else{
                return preferencesSessionData.getStringSet("UNREGISTERED_REQUESTED USERS", mutableSetOf<String>())!!
            }

        }

    }
    fun getOrSetOrRemoveACK(id:String?=null,flags:String?=null): MutableSet<String>{

        if(id==null){
            return preferencesSessionData.getStringSet("ACKs", mutableSetOf<String>())!!.toMutableSet()}
        else{
            if(flags=="ADD"){
                val set=preferencesSessionData.getStringSet("ACKs", mutableSetOf<String>())!!.toMutableSet()
                set.add(id)
                preferencesSessionData.edit { putStringSet("ACKs",set)}
                updateACKIdList()
                return set}else if (flags=="REMOVE"){
                val set=preferencesSessionData.getStringSet("ACKs", mutableSetOf<String>())!!.toMutableSet()
                set.remove(id)
                preferencesSessionData.edit { putStringSet("ACKs",set)}
                updateACKIdList()
                return set

            }else{
                return preferencesSessionData.getStringSet("ACKs", mutableSetOf<String>())!!
            }

        }


    }



    fun init(): sessionManager {
        idList_NS = conveter.getIdList_NS().let {
            if (it.isEmpty()) {
                it.add(0)
                it
            } else {
                it
            }
        }
        return this
    }


    fun accaptReq(id:String){
        Log.d("functionCall","sessionManager/accaptReq accessed/step 1")
        val cloudData=sessionBuilder(u_id = id).encryptedCloudData
        Log.d("functionCall","sessionManager/accaptReq accessed/step 2")
        sendRequest(cloudData?:throw Exception("CLOUD DATA IS NULL"),id,2)
        Log.d("functionCall","sessionManager/accaptReq accessed/step 3")

    }
    fun cancelRequest(id:String){
        preferencesQueryHelper(id=id,job="REMOVE")
    }


    fun initSelf() {

        Log.d("init", "SessionManager init started")

        val idSelf = conveter.getSelfid()
        Log.d("init", "Fetched idSelf: $idSelf")

        val prefValue = preferencesSessionData.getString(idSelf, null)
        Log.d("init", "Preference value for idSelf: $prefValue")

        if (prefValue == null) {

            Log.d("init", "idSelf not found in preferences, initializing...")

            preferencesSessionData.edit().putString(idSelf, idSelf).apply()
            Log.d("init", "Stored idSelf in SharedPreferences")

            val lastId = idList_NS?.last()
            Log.d("init", "Last ID from idList_NS: $lastId")

            val newId = lastId?.plus(1)
            Log.d("init", "Generated new ID: $newId")

            val hash = hashFactory().genarateHashFromString(idSelf)
            Log.d("init", "Generated hash for idSelf: $hash")

            if (idList_NS == null) {
                Log.e("init", "ERROR: idList_NS is NULL !!")
            } else {
                conveter.storeNonSelfHashes_physical(newId!!, idSelf, hash)
                Log.d("init", "Stored non-self hash successfully")
            }
        } else {
            Log.d("init", "idSelf already exists in preferences, skipping initialization")
        }

        val session = getSession(idSelf)
        Log.d("init", "Session fetched: $session")

        session?.overrideSFALock()
        Log.d("init", "overrideSFALock called")

        session?.setCallback(func_)
        Log.d("functionCall",if(func_==null)"function is null" else "Function is not null")
        Log.d("init", "Callback set on SFALock")

        Log.d("init", "SessionManager init completed")
    }

    fun getSession(id: String): session? {
        Log.d("functionCall","sessonManager/getSession accessed")
        preferencesSessionData.getString(id, null) ?: return null // no session exists

        if(sessionMap[id]==null){
            Log.d("","id : $id")

            //SERVER IP HARDCODED----- REPLACE FROM serverIP AFTER DEBUGGING

        sessionMap[id] = session(id, conveter, this,serverIP,context)}



        return sessionMap[id]
    }
    fun closeSession(id:String){
        refresh_SFA()
        if(id in PendingRequestIdSet){ return}
        sessionMap[id]?.engine?.shutDownEngine()

        sessionMap.remove(id)

    }

    var ACKIdList=preferencesSessionData.getStringSet("ACKs",setOf<String>())!!
    fun updatePendingRequestIdSet(){
        PendingRequestIdSet= preferencesSessionData.getStringSet("UNREGISTERED_REQUESTED USERS",setOf<String>())!!

    }
    fun updateACKIdList(){
        ACKIdList= preferencesSessionData.getStringSet("ACKs",setOf<String>())!!

    }
    fun sendRequest(text:String,id:String,stage:Int):session?{
        if(stage==1){
        getOrSetOrRemoveUnregisteredRequestedUsers(id,"ADD")
            updatePendingRequestIdSet()
            refresh_SFA()
            val session=getSession(id)?:throw IllegalStateException("Session not found.You must create session before sending new request")
            session.engine?.sendMessages(text)
            return session


        }else if(stage==2){
            updateACKIdList()
            getSession(id)?.engine?.sendMessages(text)
            Log.d("function call","SEND REQUEST/STAGE 2 : ACCESSED")
            return null

        }else{
            throw IllegalArgumentException("Invalid stage: $stage")
            return null
        }


    }
    fun idSetUpdater(id:String,mode:String){
        if(mode=="ADD"){
            val set=preferencesSessionData.getStringSet("allIds", mutableSetOf<String>())!!.toMutableSet()
            set.add(id)
            preferencesSessionData.edit { putStringSet("allIds", set)

            }
            Log.d("function call","idSetUpdater/ADD/ id added: $id ,allIds: ${preferencesSessionData.getStringSet("allIds", mutableSetOf<String>())!!.toMutableSet()}")

        }else if(mode=="REMOVE"){
            val set=preferencesSessionData.getStringSet("allIds", mutableSetOf<String>())!!.toMutableSet()
            set.remove(id)
            preferencesSessionData.edit {putStringSet("allIds",set)}
            Log.d("function call","idSetUpdater/REMOVE/ id removed: $id")



        }


    }

    fun preferencesQueryHelper(
        id:String,
        stage:Int?=null,
        job:String,
        hashS:String?=null,
        hashNs:String?=null,
        publicKey:String?=null,
        privateKey:String?=null,
        AesKey:String?=null,
        data:String?=null
    ){

        Log.d("SessionManager.preferencesQueryHelper","Function started with id=$id stage=$stage job=$job")

        fun removeAll(){

            Log.d("SessionManager.preferencesQueryHelper","removeAll() called for id=$id")

            Log.d("SessionManager.preferencesQueryHelper","Writing base id key")
            preferencesSessionData.edit()
                .putString(id,id)

                .also { Log.d("SessionManager.preferencesQueryHelper","Removing randomHash_${id}") }
                .remove("randomHash_${id}")

                .also { Log.d("SessionManager.preferencesQueryHelper","Removing publicKey${id}") }
                .remove("publicKey${id}")

                .also { Log.d("SessionManager.preferencesQueryHelper","Removing privateKey${id}") }
                .remove("privateKey${id}")

                .also { Log.d("SessionManager.preferencesQueryHelper","Removing AesKey${id}") }
                .remove("AesKey${id}")

                .also { Log.d("SessionManager.preferencesQueryHelper","Removing randomHash_S${id}") }
                .remove("randomHash_S${id}")

                .also { Log.d("SessionManager.preferencesQueryHelper","Removing data${id}") }
                .remove("data${id}")

                .also { Log.d("SessionManager.preferencesQueryHelper","Updating UNREGISTERED_REQUESTED USERS set") }
                .putStringSet(
                    "UNREGISTERED_REQUESTED USERS",
                    getOrSetOrRemoveUnregisteredRequestedUsers(id,"REMOVE")
                )

                .also { Log.d("SessionManager.preferencesQueryHelper","Committing removeAll changes") }
                .commit()

            Log.d("SessionManager.preferencesQueryHelper","Calling updatePendingRequestIdSet()")
            updatePendingRequestIdSet()
            getOrSetOrRemoveACK(id,"REMOVE")

            Log.d("SessionManager.preferencesQueryHelper","Calling updateACKIdList()")
            updateACKIdList()

            Log.d("SessionManager.preferencesQueryHelper","removeAll() finished")
        }

        if(stage==1){

            Log.d("SessionManager.preferencesQueryHelper","Entered stage 1 block")

            if(job=="ADD"){

                Log.d("SessionManager.preferencesQueryHelper","Stage1 ADD started")

                removeAll()

                Log.d("SessionManager.preferencesQueryHelper","Writing stage1 preferences")

                preferencesSessionData.edit()
                    .putString(id, "UNREGISTERED_FIRST_STAGE")
                    .also { Log.d("SessionManager.preferencesQueryHelper","Saving randomHash_${id} = $hashNs") }
                    .putString("randomHash_${id}", hashNs)

                    .also { Log.d("SessionManager.preferencesQueryHelper","Saving publicKey${id}") }
                    .putString("publicKey${id}", publicKey)

                    .also { Log.d("SessionManager.preferencesQueryHelper","Saving privateKey${id}") }
                    .putString("privateKey${id}", privateKey)

                    .also { Log.d("SessionManager.preferencesQueryHelper","Committing stage1 data") }
                    .commit()

                Log.d("SessionManager.preferencesQueryHelper","Stage1 ADD completed for id=$id")
            }

        }else if(stage==2){

            Log.d("SessionManager.preferencesQueryHelper","Entered stage 2 block")

            if(job=="ADD"){

                Log.d("SessionManager.preferencesQueryHelper","Stage2 ADD started")

                removeAll()
                removeAll()

                Log.d("SessionManager.preferencesQueryHelper","Writing stage2 preferences")

                preferencesSessionData.edit()
                    .putString(id,"UNREGISTERED_SECOND_STAGE")

                    .also { Log.d("SessionManager.preferencesQueryHelper","Saving randomHash_${id} = $hashNs") }
                    .putString("randomHash_${id}",hashNs)

                    .also { Log.d("SessionManager.preferencesQueryHelper","Saving randomHash_S${id} = $hashS") }
                    .putString("randomHash_S${id}",hashS)

                    .also { Log.d("SessionManager.preferencesQueryHelper","Saving publicKey${id}") }
                    .putString("publicKey${id}",publicKey)

                    .also { Log.d("SessionManager.preferencesQueryHelper","Saving AesKey${id}") }
                    .putString("AesKey${id}",AesKey)

                    .also { Log.d("SessionManager.preferencesQueryHelper","Saving data${id}") }
                    .putString("data${id}",data)

                    .also { Log.d("SessionManager.preferencesQueryHelper","Committing stage2 data") }
                    .commit()
                getOrSetOrRemoveACK(id,"ADD")

                Log.d("SessionManager.preferencesQueryHelper","Stage2 ADD completed for id=$id")
            }

        }

        if(job=="REMOVE"){

            Log.d("SessionManager.preferencesQueryHelper","REMOVE job detected -> calling removeAll()")
            removeAll()
        }

        Log.d("SessionManager.preferencesQueryHelper","Function finished for id=$id")
    }


    fun sessionBuilderHelper(id:String):sessionCreationData{
        val idList = idList_NS ?: throw IllegalStateException("idList_NS not initialized")

        val randomHash = hashFactory().generateHash(context, isRandom = true)
        val keyPair = keyManager().genarateRSAKeyPair().keyPair
            ?: throw IllegalStateException("Key pair generation failed")
        preferencesQueryHelper(id,1,"ADD",hashNs = randomHash,publicKey = keyPair["public"],privateKey = keyPair["private"])



        conveter.storeNonSelfHashes_physical(idList.last() + 1, id, randomHash)
        init()


        val data=sessionCreationData(
            publicKey = keyPair["public"],
            hash_NS = randomHash,
            u_id = conveter.getSelfid()
        )
        preferencesSessionData.edit().putString("data${id}",finalize(data,id)).apply()
        return data

    }


    fun sessionBuilder(
        id: String,
        mode: String,
        toRemoveHash: String? = null,
        encrypted: String? = null
    ): sessionCreationData {

        if (mode == "MODE_NEW") {
            idSetUpdater(id,"ADD")
            val u_id = preferencesSessionData.getString(id, null)
            if (u_id == null) {

                return sessionBuilderHelper(id)



            } else if(u_id=="UNREGISTERED_FIRST_STAGE"){


                val keyPublic = preferencesSessionData.getString("publicKey${id}", null)
                    ?: throw IllegalStateException("Public key missing in preferences")
                val hash = preferencesSessionData.getString("randomHash_${id}", null)
                    ?: throw IllegalStateException("Non-self hash missing in preferences")
                Log.d("NSH check","sessionBuilder/UNREGISTERED_FIRST_STAGE/hash from pref. : $hash")
                closeSession(id)
                getSession(id)
                val data =sessionCreationData(
                    publicKey = keyPublic,
                    hash_NS = hash,
                    u_id = id
                )

                return data
            }else{
                closeSession(id)
                conveter.clearAllTables(id)
                return sessionBuilderHelper(id)
            }

        } else if (mode == "MODE_IN_RESPONSE") {
            Log.d("","MODE_IN_RESPONSE:ACCESSed")

            val privateKeyString = preferencesSessionData.getString("privateKey${id}", null)
                ?: throw IllegalStateException("Private key missing")
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 1")


            val encryptedPayload = encrypted
                ?: throw IllegalArgumentException("Encrypted payload missing")
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 2")

            val privateKey = keyManager().toKey(privateKeyString, "private") as? PrivateKey
                ?: throw IllegalStateException("Private key conversion failed")
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 3")

            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.DECRYPT_MODE, privateKey)
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 4")

            val decrypted_bytes = cipher.doFinal(Base64.decode(encryptedPayload, Base64.NO_WRAP))
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 5")


            val dataList = unwrapper(decrypted_bytes)
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 6")

            val preKeyBundle = dataList[0] as? PreKeyBundle
                ?: throw IllegalStateException("PreKeyBundle is null")
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 7")
            val hash = dataList[1] as? String
                ?: throw IllegalStateException("Hash is null")
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 8")
            val AESKey = dataList[2] as? SecretKey
                ?: throw IllegalStateException("AESKey is null")
            val session = getSession(id)
                ?: throw IllegalStateException("Session not found")
            session.store.storeAESKey(id, AESKey)
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 9")
            session.store.storeHash_Self(hash)

            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 10/ stored self hash: $hash")

            init()
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 11")

            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 12")
            val manager = session.cipher.manager
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 13")
            val storeRef = session.store
                ?: throw IllegalStateException("Session store not initialized")
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 14")
            val removeIndex = storeRef.getHashes_NonSelf().filterValues{ it==toRemoveHash }.keys.firstOrNull()
                ?: throw IllegalArgumentException("toRemove cannot be null")
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 15")


            manager.updateHashStoreNonSelf(
                removeIndex,
                storeRef,
                maxAmount = 10,
                key = AESKey,
                context = context
            )
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 16")


            init()
            preferencesQueryHelper(id,1,"REMOVE")
            getSession(id)?.overrideSFALock()?.setCallback { massage, u_id, alerts, hash, context, session ->  func_?.invoke(massage,hash,alerts,u_id,context,session)}
            Log.d("","MODE_IN_RESPONSE:ACCESSED/ step 17")

            return sessionCreationData(PreKeyBundle = preKeyBundle)
        }

        throw IllegalArgumentException("Invalid mode: $mode")
    }
    val selfMark=hashFactory().genarateHashFromString(conveter.getSelfid()+conveter.getSelfid())
    fun encryptPreData(receverId: String, text:String):String{
        val key= SecretKeySpec(hashFactory().genarateHashFromString(receverId).toByteArray().copyOf(32),"AES")
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        val iv= ByteArray(12)
        SecureRandom().nextBytes(iv)
        val spec= GCMParameterSpec(128,iv)
        cipher.init(Cipher.ENCRYPT_MODE,key,spec)
        val mark= hashFactory().genarateHashFromString(receverId+receverId)
       return mark+ Base64.encodeToString(iv+cipher.doFinal(text.toByteArray()),
           Base64.NO_WRAP)


    }
    fun decryptPreData(text:String):String{
        val selfId=conveter.getSelfid()
        val key= SecretKeySpec(hashFactory().genarateHashFromString(selfId).toByteArray().copyOf(32),"AES")
        val bytes= Base64.decode(text, Base64.NO_WRAP)
        val iv=bytes.sliceArray(0..11)
        val cipherBytes=bytes.sliceArray(12..bytes.size-1)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        val spec= GCMParameterSpec(128,iv)
        cipher.init(Cipher.DECRYPT_MODE,key,spec)
        return String(cipher.doFinal(cipherBytes))

    }

    fun finalize(data: sessionCreationData,reciverId: String): String {
        val publicKey = data.publicKey
            ?: throw IllegalStateException("Public key is null")
        val u_id = data.u_id
            ?: throw IllegalStateException("u_id is null")
        val keyLength = publicKey.length.toString().padStart(3, '0')
        val hash = data.hash_NS
            ?: throw IllegalStateException("hash_NS is null")
        return encryptPreData(reciverId,hash + keyLength + publicKey + u_id)
    }

    fun slicer(data_:String): sessionCreationData {
        val data = decryptPreData(data_)

        if (data.length < 67) throw IllegalArgumentException("String too short to slice")
        val hash_S = data.slice(0..63)
        val keyLength = data.slice(64..66).toInt()
        val publicKey = data.slice(67..66 + keyLength)
        val u_id = data.slice(67 + keyLength until data.length)
        return sessionCreationData(publicKey = publicKey, u_id = u_id, hash_S = hash_S)
    }

    fun wrapper(bundle: PreKeyBundle, AESKey: String, hash: String): ByteArray {
        val preKeyPublic = bundle.preKey
        val signedPreKeyPublic = bundle.signedPreKey
        val signedPreKeySignature = bundle.signedPreKeySignature
        val identityKey = bundle.identityKey

        val protoBundle = PreKeyBundleProto.PreKeyBundle.newBuilder()
            .setRegistrationId(bundle.registrationId)
            .setDeviceId(bundle.deviceId)
            .setPreKeyId(bundle.preKeyId)
            .setPreKeyPublic(ByteString.copyFrom(preKeyPublic.serialize()))
            .setSignedPreKeyId(bundle.signedPreKeyId)
            .setSignedPreKeyPublic(ByteString.copyFrom(signedPreKeyPublic.serialize()))
            .setSignedPreKeySignature(ByteString.copyFrom(signedPreKeySignature))
            .setIdentityKey(ByteString.copyFrom(identityKey.serialize()))
            .setAESKey(AESKey)
            .setHash(hash)
            .build()

        return protoBundle.toByteArray()
    }

    fun unwrapper(encrypted_bytes: ByteArray): List<Any> {
        val receivedBundle = PreKeyBundleProto.PreKeyBundle.parseFrom(encrypted_bytes)

        val preKeyBundle = PreKeyBundle(
            receivedBundle.registrationId,
            receivedBundle.deviceId,
            receivedBundle.preKeyId,
            Curve.decodePoint(receivedBundle.preKeyPublic.toByteArray(), 0),
            receivedBundle.signedPreKeyId,
            Curve.decodePoint(receivedBundle.signedPreKeyPublic.toByteArray(), 0),
            receivedBundle.signedPreKeySignature.toByteArray(),
            org.whispersystems.libsignal.IdentityKey(receivedBundle.identityKey.toByteArray(), 0)
        )

        val aesKey = SecretKeySpec(Base64.decode(receivedBundle.aesKey, Base64.NO_WRAP),"AES") as SecretKey
        val hash = receivedBundle.hash

        return listOf(preKeyBundle, hash, aesKey)
    }

    fun userStateChecker(id:String):String?{
        return preferencesSessionData.getString(id,null)

    }

    fun sessionBuilder(bundle: PreKeyBundle?=null, data: sessionCreationData?=null,u_id:String?=null): sessionCreationData {
        var uIdCommon=u_id
        var AESKey: SecretKey?=null
        var hash_nonSelf_random: String?=null
        var hash_S: String?=null
        var encrypted:String?=null
        if(u_id==null){
            idSetUpdater(data?.u_id!!,"ADD")


        uIdCommon = data!!.u_id.also{uIdCommon=it}
            ?: throw IllegalStateException("u_id is null")


        AESKey = keyManager().genarateAESKey().AESkey
            ?: throw IllegalStateException("AESKey generation failed")

        hash_nonSelf_random = hashFactory().generateHash(context, isRandom = true)
            Log.d("hash","fun @sessionBuilder/Non self hash 2nd stage: $hash_nonSelf_random")


        hash_S = data.hash_S
            ?: throw IllegalStateException("hash_S is null")

            val wrapper_bytes = wrapper(
                bundle!!,
                Base64.encodeToString((AESKey?:throw IllegalStateException("AESKey is null")).encoded, Base64.NO_WRAP),
                hash_nonSelf_random?:throw IllegalStateException("hash_nonSelf_random is null")
            )
            Log.d("function call","sessionBuilder : ACCESSED step 1")

            val publicKey = keyManager().toKey(data.publicKey?:throw Exception("Public key is null"),"public") as PublicKey
            Log.d("function call","sessionBuilder : ACCESSED step 2")



            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.ENCRYPT_MODE, publicKey)
            encrypted = Base64.encodeToString(cipher.doFinal(wrapper_bytes), Base64.NO_WRAP)
            Log.d("function call","sessionBuilder : ACCESSED step 3")



        preferencesQueryHelper(uIdCommon,2,"ADD",hashS = hash_S,AesKey = Base64.encodeToString(AESKey.encoded, Base64.NO_WRAP), hashNs = hash_nonSelf_random, publicKey = data.publicKey,data=encrypted)
            Log.d("function call","sessionBuilder : ACCESSED step 4/self hash stored in prefarances=$hash_S")


            Log.d("function call","sessionBuilder : current ACK list: ${getOrSetOrRemoveACK(null)}")


        }else{
            hash_nonSelf_random=preferencesSessionData.getString("randomHash_${uIdCommon}",null)
            hash_S=preferencesSessionData.getString("randomHash_S${uIdCommon}",null)
            encrypted=preferencesSessionData.getString("data${uIdCommon}",null)
            AESKey=conveter.getAESKey_physical(uIdCommon)


        }


        closeSession(uIdCommon)
        Log.d("functionCall","sessionManager/closeSession called")
        conveter.clearAllTables(uIdCommon)
        Log.d("functionCall","sessionManager/clearAllTables called")


        //STORE NON-SELF HASH TO STORAGE
        var toRemove:Int?=null
        conveter.storeNonSelfHashes_physical((idList_NS!!.last()+1).also { toRemove=it }, uIdCommon, hash_nonSelf_random?:throw IllegalStateException("hash_nonSelf_random is null"))
        Log.d("functionCall","sessionManager/NS hashes stored")
        init()
        hashManager(conveter.buildMemory(uIdCommon,this),this).updateHashStoreNonSelf(toRemove!!, maxAmount = 10, key = AESKey?:throw IllegalStateException("AESKey is null"), context = context, bypassAdvancing = true)


        //STORE SELF HASH TO STORAGE
        conveter.storeSelfHash_physical(uIdCommon, hash_S?:throw IllegalStateException("hash_S is null"))
        // STORE AES KEY
        conveter.storeAESKey_physical(uIdCommon,AESKey)
        refreshSessions()
        Log.d("functionCall","sessionManager/function finished")
        return sessionCreationData(encryptedCloudData = encrypted)
    }
    fun initialize():sessionManager{
        init()
        refreshSessions()
        refresh_SFA()
        initSelf()

        return this


    }
}