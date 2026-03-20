package com.example.massageapp

import javax.crypto.SecretKey

data class memory(var selfHash: String?,var nonSelfHashTable: LinkedHashMap<Int,String>,var skippedMessageHashes: LinkedHashMap<Int,String>,var pendingMessages: LinkedHashMap<String,String>)

class unknownStore(val memory: memory,val conveter: conveter,val manager: sessionManager,val u_id: String){
    val lock0=Any()

    fun storeAESKey(keyID:String,key: SecretKey){
        conveter.storeAESKey_physical(keyID,key)
    }
    fun getAESKey(keyID: String): SecretKey?{
        return conveter.getAESKey_physical(keyID)

    }
    fun storeHash_NonSelf(hashID:Int,hash:String){
        synchronized(lock0){
            memory.nonSelfHashTable.put(hashID,hash)
            manager.idList_NS?.add(hashID)
            conveter.storeNonSelfHashes_physical(hashID,u_id,hash)
        }



    }
    fun getHashes_NonSelf():LinkedHashMap<Int,String>{
        synchronized(lock0){
        return LinkedHashMap(memory.nonSelfHashTable)
        }
    }
    fun removeHash_NonSelf(hashId:Int){
        synchronized(lock0){
            memory.nonSelfHashTable.remove(hashId)
            manager.idList_NS?.remove(hashId)
            conveter.removeNonSelfHashes_physical(hashId,u_id)
        }





    }
    val lock1= Any()



    fun removeHash_Self(){
        synchronized(lock1){memory.selfHash=null
            conveter.removeSelfHash_physical(u_id)}


    }
    fun storeHash_Self(hash:String){
        synchronized(lock1){
            memory.selfHash=hash
            conveter.storeSelfHash_physical(u_id,hash)
        }


    }
    fun getHash_Self(): String?{
        synchronized(lock1){
        return memory.selfHash.toString()}
    }
    val lock2=Any()


    fun getSkippedMessageHashes(): LinkedHashMap<Int,String>{
        synchronized(lock2){
        return LinkedHashMap(memory.skippedMessageHashes)}
    }
    fun removeSkippedMessageHash(hashId:Int){
        synchronized(lock2){
        memory.skippedMessageHashes.remove(hashId)
        conveter.removeSkippedMessageHashes_physical(u_id,hashId)}

    }
    fun storeSkippedMessageHash(hashId:Int,hash:String){
        synchronized(lock2){
        memory.skippedMessageHashes.put(hashId,hash)
        conveter.storeSkippedMessageHashes_physical(u_id,hashId,hash)}

    }
    val lock3= Any()
    fun getPendingMessages():LinkedHashMap<String,String>{
        synchronized(lock3){

        return LinkedHashMap(memory.pendingMessages)}
    }

    fun storePendingMessages(hash:String,message:String) {
        synchronized(lock3){
        memory.pendingMessages.put(hash,message)
        conveter.storePendingMessages_physical(u_id, hash, message)}
    }
    fun removePendingMessages(hash:String) {
        synchronized(lock3){
        memory.pendingMessages.remove(hash)
        conveter.removePendingMessages_physical(u_id, hash)}
    }




}