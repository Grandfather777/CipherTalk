package com.example.massageapp

import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import javax.crypto.SecretKey
import java.util.LinkedHashMap
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Base64
import javax.crypto.spec.SecretKeySpec
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class getPrf(val context: Context){
    val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    fun prf(prefName: String): SharedPreferences {


        // Step 2: Create the encrypted SharedPreferences
        val encryptedPrefs = EncryptedSharedPreferences.create(
            context,
            prefName,          // file name
            masterKey,                  // master key
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        return encryptedPrefs


    }}


class Convete(val context: Context) : conveter {


    var selfId: String = "self"
    val gson = Gson()
    val prfObj= getPrf(context)


    @Synchronized

    override fun clearAllTables(id: String) {
        prfObj.prf("AESKeys").edit { remove("AESKey$id") }
        prfObj.prf("nonselfHashesTables").edit { remove(id) }
        prfObj.prf("skippedMessageHashes").edit { remove(id) }
        removeSelfHash_physical(id)
    }

    @Synchronized

    override fun getAESKey_physical(id: String): SecretKey? {
        val aesKeyString = prfObj.prf("AESKeys").getString("AESKey$id", null) ?: return null
        val bytes = android.util.Base64.decode(aesKeyString, android.util.Base64.NO_WRAP)
        val key = SecretKeySpec(bytes, "AES") as SecretKey
        return key


    }

    @Synchronized

    override fun getIdList_NS(): MutableList<Int> {
        val allNonSelfHashTables =prfObj.prf("nonselfHashesTables").all
        val idList = mutableListOf<Int>()
        for ((k, _) in allNonSelfHashTables) {
            val table = getNonSelfHashes_physical(k)
            idList.addAll(table.keys)

        }
        return idList.sorted().toMutableList()
    }

    @Synchronized
    override fun getNonSelfHashes_physical(id: String): LinkedHashMap<Int, String> {
        val nonselfHashesTables = prfObj.prf("nonselfHashesTables")
        val userTable = nonselfHashesTables.getString(id, gson.toJson(linkedMapOf<Int, String>()))!!
        val type = object : TypeToken<LinkedHashMap<Int, String>>() {}.type
        return LinkedHashMap<Int, String>(
            gson.fromJson<LinkedHashMap<Int, String>>(userTable, type).toSortedMap()
        )

    }

    @Synchronized

    override fun getSelfHashe_physical(id: String): String {
        return prfObj.prf("selfHashes").getString(id, "") ?: throw Exception("SELF HASH CAN NOT BE NULL")

    }

    @Synchronized

    override fun getSelfid(): String {
        return selfId
    }

    @Synchronized

    override fun getSkippedMessageHashes_physical(id: String): LinkedHashMap<Int, String> {
        val nonselfHashesTables = prfObj.prf("skippedMessageHashes")
        val userTable = nonselfHashesTables.getString(id, gson.toJson(linkedMapOf<Int, String>()))!!
        val type = object : TypeToken<LinkedHashMap<Int, String>>() {}.type
        return LinkedHashMap<Int, String>(
            gson.fromJson<LinkedHashMap<Int, String>>(userTable, type).toSortedMap()
        )
    }

    @Synchronized

    override fun removeNonSelfHashes_physical(id: Int, u_id: String) {
        val table =
            prfObj.prf("nonselfHashesTables").getString(u_id, gson.toJson(linkedMapOf<Int, String>()))!!
        val type = object : TypeToken<LinkedHashMap<Int, String>>() {}.type
        val map: LinkedHashMap<Int, String> = gson.fromJson(table, type)

        map.remove(id)

        val updated = gson.toJson(map)

        val editor = prfObj.prf("nonselfHashesTables").edit()
        editor.putString(u_id, updated)
        editor.commit()
    }

    @Synchronized

    override fun removeSelfHash_physical(id: String) {
        val editor = prfObj.prf("selfHashes").edit()
        editor.remove(id)
        editor.commit()
    }

    @Synchronized

    override fun removeSkippedMessageHashes_physical(u_id: String, id: Int) {
        val table =
            prfObj.prf("skippedMessageHashes").getString(u_id, gson.toJson(linkedMapOf<Int, String>()))!!
        val type = object : TypeToken<LinkedHashMap<Int, String>>() {}.type
        val map: LinkedHashMap<Int, String> = gson.fromJson(table, type)

        map.remove(id)

        val updated = gson.toJson(map)

        val editor = prfObj.prf("skippedMessageHashes").edit()
        editor.putString(u_id, updated)
        editor.commit()
    }

    @Synchronized
    override fun storeAESKey_physical(id: String, key: SecretKey) {
        val editor = prfObj.prf("AESKeys").edit()
        editor.putString(
            "AESKey$id",
            android.util.Base64.encodeToString(key.encoded, android.util.Base64.NO_WRAP)
        )
        editor.commit()
    }

    @Synchronized
    override fun storeNonSelfHashes_physical(id: Int, u_id: String, hash: String) {
        val nonselfHashesTables = prfObj.prf("nonselfHashesTables")
        val userTable =
            nonselfHashesTables.getString(u_id, gson.toJson(linkedMapOf<Int, String>()))!!

        val type = object : TypeToken<LinkedHashMap<Int, String>>() {}.type
        val mapForTheUser: LinkedHashMap<Int, String> = gson.fromJson(userTable, type)

        mapForTheUser[id] = hash

        val newUserHashJson = gson.toJson(mapForTheUser)

        val editor = nonselfHashesTables.edit()
        editor.putString(u_id, newUserHashJson)
        editor.commit()
    }

    @Synchronized

    override fun storeSelfHash_physical(id: String, hash: String) {
        val editor = prfObj.prf("selfHashes").edit()
        editor.putString(id, hash)
        editor.commit()
    }

    @Synchronized
    override fun storeSkippedMessageHashes_physical(u_id: String, id: Int, hash: String) {
        val nonselfHashesTables = prfObj.prf("skippedMessageHashes")
        val userTable =
            nonselfHashesTables.getString(u_id, gson.toJson(linkedMapOf<Int, String>()))!!

        val type = object : TypeToken<LinkedHashMap<Int, String>>() {}.type
        val mapForTheUser: LinkedHashMap<Int, String> = gson.fromJson(userTable, type)

        mapForTheUser[id] = hash

        val newUserHashJson = gson.toJson(mapForTheUser)

        val editor = nonselfHashesTables.edit()
        editor.putString(u_id, newUserHashJson)
        editor.commit()
    }
    @Synchronized

    override fun storePendingMessages_physical(u_id: String, hash: String, message: String) {
        val pendingMessageTables = prfObj.prf("pendingMessages")
        val userTable =
            pendingMessageTables.getString(u_id, gson.toJson(linkedMapOf<String, String>()))!!

        val type = object : TypeToken<LinkedHashMap<String, String>>() {}.type
        val mapForTheUser: LinkedHashMap<String, String> = gson.fromJson(userTable, type)

        mapForTheUser[hash] = message

        val newUserHashJson = gson.toJson(mapForTheUser)

        val editor = pendingMessageTables.edit()
        editor.putString(u_id, newUserHashJson)
        editor.commit()

    }
    @Synchronized

    override fun removePendingMessages_physical(u_id: String, hash: String) {
        val table =
            prfObj.prf("pendingMessages").getString(u_id, gson.toJson(linkedMapOf<String, String>()))!!
        val type = object : TypeToken<LinkedHashMap<String, String>>() {}.type
        val map: LinkedHashMap<String, String> = gson.fromJson(table, type)

        map.remove(hash)

        val updated = gson.toJson(map)

        val editor = prfObj.prf("pendingMessages").edit()
        editor.putString(u_id, updated)
        editor.commit()
    }
    @Synchronized

    override fun getPendingMessages_physical(u_id: String): LinkedHashMap<String, String> {
        val nonselfHashesTables = prfObj.prf("pendingMessages")
        val userTable = nonselfHashesTables.getString(u_id, gson.toJson(linkedMapOf<String, String>()))!!
        val type = object : TypeToken<LinkedHashMap<String, String>>() {}.type
        return LinkedHashMap<String, String>(
            gson.fromJson<LinkedHashMap<String, String>>(userTable, type)
        )

    }
}