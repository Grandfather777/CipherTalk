package com.example.massageapp

import android.content.Context
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.room.util.joinIntoString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.collections.containsKey

class hashManager(val store: unknownStore,val manager: sessionManager) {
    var selfIdentifier: String? = null
    var AESKey: SecretKey? = null



    fun setSelfIdentifier(id: String): hashManager {
        selfIdentifier = id
        return this
    }

    fun setAESKey(Key: SecretKey): hashManager {
        AESKey = Key
        return this
    }

val hashGenarator= hashFactory()


    fun updateHashStoreNonSelf(
        toRemove: Int = 0,
        store: unknownStore=this.store,
        manager: sessionManager=this.manager,
        maxAmount: Int,
        key: SecretKey,
        context: Context,
        bypassAdvancing: Boolean = false
    ) {

        Log.d("updateHashStoreNonSelf","STEP 0 : function entered | toRemove=$toRemove maxAmount=$maxAmount bypass=$bypassAdvancing")

        if (maxAmount <= 0) {
            Log.d("updateHashStoreNonSelf","STEP 1 : maxAmount <= 0 -> return")
            return
        }

        Log.d("updateHashStoreNonSelf","STEP 2 : reading skippedMap")
        val skippedMap = store.getSkippedMessageHashes()
        Log.d("updateHashStoreNonSelf","STEP 2.1 : skippedMap size = ${skippedMap.size}")

        Log.d("updateHashStoreNonSelf","STEP 3 : reading idListGlobal")
        val idListGloble = manager.idList_NS
        Log.d("updateHashStoreNonSelf","STEP 3.1 : idListGlobal last = ${idListGloble?.lastOrNull()}")

        Log.d("updateHashStoreNonSelf","STEP 4 : checking skippedMap.containsKey($toRemove)")
        if (skippedMap.containsKey(toRemove)) {

            Log.d("updateHashStoreNonSelf","STEP 5 : toRemove exists in skippedMap")

            Log.d("updateHashStoreNonSelf","STEP 6 : removing skipped hash id=$toRemove")
            store.removeSkippedMessageHash(toRemove)

            Log.d("updateHashStoreNonSelf","STEP 7 : return because skipped message consumed")
            return
        }

        Log.d("updateHashStoreNonSelf","STEP 8 : reading hashMap")
        val hashMap = store.getHashes_NonSelf().toMutableMap()
        Log.d("updateHashStoreNonSelf","STEP 8 : hashMap read succussed : $hashMap")
        Log.d("updateHashStoreNonSelf","STEP 8.1 : hashMap size = ${hashMap.size}")

        Log.d("updateHashStoreNonSelf","STEP 9 : getting hashToRemove : $toRemove")
        val hashToRemove = hashMap[toRemove]
        Log.d("updateHashStoreNonSelf","STEP 9.1 : hashToRemove = $hashToRemove")

        Log.d("updateHashStoreNonSelf","STEP 10 : building orderedIds")
        var orderedIds = hashMap.keys.toMutableList()
        Log.d("updateHashStoreNonSelf","STEP 10.1 : orderedIds = $orderedIds")

        Log.d("updateHashStoreNonSelf","STEP 11 : finding indexInTable")
        val indexInTable = orderedIds.indexOf(toRemove)

        Log.d("updateHashStoreNonSelf","STEP 12 : indexInTable = $indexInTable")

        if (indexInTable >= 0) {

            Log.d("updateHashStoreNonSelf","STEP 13 : id found in table")

            if (indexInTable == 0) {

                Log.d("updateHashStoreNonSelf","STEP 14 : id is first element")

                if (!bypassAdvancing) {

                    Log.d("updateHashStoreNonSelf","STEP 15 : bypassAdvancing=true removing directly")

                    hashMap.remove(toRemove)
                    orderedIds.remove(toRemove)

                    store.removeHash_NonSelf(toRemove)

                    Log.d("updateHashStoreNonSelf","STEP 16 : removed id=$toRemove")
                }

            } else {

                Log.d("updateHashStoreNonSelf","STEP 17 : removing skipped earlier hashes before index=$indexInTable")

                for (i in 0 until indexInTable) {

                    val id = orderedIds[i]
                    Log.d("updateHashStoreNonSelf","STEP 18 : processing skipped id=$id")

                    val h = hashMap[id]

                    if (h == null) {
                        Log.d("updateHashStoreNonSelf","STEP 19 : hash null for id=$id continue")
                        continue
                    }

                    Log.d("updateHashStoreNonSelf","STEP 20 : storing skipped hash id=$id")

                    skippedMessageHashManager(id, h, store)

                    hashMap.remove(id)
                    store.removeHash_NonSelf(id)

                    Log.d("updateHashStoreNonSelf","STEP 21 : removed skipped id=$id")
                }

                Log.d("updateHashStoreNonSelf","STEP 22 : removing target id=$toRemove")

                if (!bypassAdvancing) {

                    hashMap.remove(toRemove)
                    store.removeHash_NonSelf(toRemove)

                    orderedIds = hashMap.keys.toMutableList()

                    Log.d("updateHashStoreNonSelf","STEP 23 : target removed")
                }
            }
        }

        Log.d("updateHashStoreNonSelf","STEP 24 : building hashList")

        val hashList = orderedIds.map { id -> hashMap[id]!! }.toMutableList()

        Log.d("updateHashStoreNonSelf","STEP 25 : orderedIds empty check")

        if (orderedIds.isEmpty()) {

            Log.d("updateHashStoreNonSelf","STEP 26 : orderedIds empty generating first hash")

            val h = hashGenarator.generateHash(context = context, hashToRemove, key)

            val newId = idListGloble!!.last() + 1

            Log.d("updateHashStoreNonSelf","STEP 27 : newId generated = $newId")

            hashMap[newId] = h
            orderedIds.add(newId)
            hashList.add(h)

            store.storeHash_NonSelf(newId, h)

            Log.d("updateHashStoreNonSelf","STEP 28 : first hash stored")
        }

        Log.d("updateHashStoreNonSelf","STEP 29 : calculating difference")

        val difference = maxAmount - orderedIds.size

        Log.d("updateHashStoreNonSelf","STEP 30 : difference=$difference currentSize=${orderedIds.size}")

        if (difference > 0) {

            Log.d("updateHashStoreNonSelf","STEP 31 : generating additional hashes")

            for (i in 1..difference) {

                Log.d("updateHashStoreNonSelf","STEP 32 : generating hash index=$i")

                val prevHash = hashList.lastOrNull() ?: break

                val nextHash = hashGenarator.generateHash(
                    context = context,
                    prev = prevHash,
                    key = key
                )
                Log.d("updateHashStoreNonSelf","STEP 33 : next hash generated = $nextHash, key:${Base64.encodeToString(key.encoded,
                    Base64.NO_WRAP)}")


                val nextId = idListGloble!!.last() + 1

                Log.d("updateHashStoreNonSelf","STEP 33 : nextId=$nextId")

                hashMap[nextId] = nextHash
                orderedIds.add(nextId)
                hashList.add(nextHash)

                store.storeHash_NonSelf(nextId, nextHash)

                Log.d("updateHashStoreNonSelf","STEP 34 : stored next hash id=$nextId")
            }
        }

        Log.d("updateHashStoreNonSelf","STEP 35 : function finished | finalSize=${orderedIds.size}")
    }
    fun SelfHashHelper(
        store: unknownStore=this.store,
        maxAmount: Int,
        key: SecretKey,
        context: Context
    ) :String? {
        if (maxAmount <= 0) {return null}
        val hash = store.getHash_Self()
        if(hash==null){return null}
        val hashToReturn=hash
        store.removeHash_Self()



        val nextHash = hashGenarator.generateHash(context = context, prev = hashToReturn, key = key)

        //--DEBUGGING ONLY--------------------------------------------------------------------------------------------------------------------------

            var hashPrev = hashToReturn
            for (i in 1..10) {
                hashPrev = hashGenarator.generateHash(context = context, prev = hashPrev, key = key)
                Log.d("hashInf", "fun @SelfHashHelper/next hash generated : $hashPrev, key:${Base64.encodeToString(key.encoded,
                    Base64.NO_WRAP)}")

            }

        //--END OF BLOCK----------------------------------------------------------------------------------------------------------------------------



        Log.d("hashInf","fun @SelfHashHelper/next hash generated : $nextHash, key:$key")
        store.storeHash_Self(nextHash )
        return hashToReturn

    }



    fun skippedMessageHashManager(hashId: Int, hash: String, store: unknownStore=this.store) {
        val skippedMap = store.getSkippedMessageHashes()
        val sortedIds = skippedMap.keys.sorted()
        if (sortedIds.size >= 100) {
            sortedIds.firstOrNull()?.let { store.removeSkippedMessageHash(it) }
        }
        store.storeSkippedMessageHash(hashId, hash)
    }

    // ===============================
// Non-Self Hash Map for server
// ===============================
    fun getNonSelfHashes(store: unknownStore=this.store): Map<Int, String> {
        val nonSkipped = store.getHashes_NonSelf()
        val skipped = store.getSkippedMessageHashes()
        return nonSkipped + skipped
    }

}