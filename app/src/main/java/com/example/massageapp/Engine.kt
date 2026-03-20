package com.example.massageapp

import android.content.Context
import android.util.Base64
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Collections.synchronizedList
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

data class tunnalStatus(var data: String? = null, var flag: String, var id: String)

class engine(
    val store: unknownStore,
    val serverIP: String,
    val session: session,
    val context: Context
) {

    val incomingMessages = ConcurrentHashMap(mutableMapOf<String, String>())
    val recivedMessageIds = synchronizedList(mutableListOf<String>())
    val sendStateBuffer = ConcurrentHashMap(mutableMapOf<String, Boolean>())
    var connections = ConcurrentHashMap(mutableMapOf<String, WebSocket>())
    var listner:unknownListner?=null
    val idSelf=session.manager.conveter.getSelfid()
    val mark= hashFactory().genarateHashFromString(idSelf+idSelf+idSelf)
    var RTT = false



    fun idUpdater(): String {
        return hashFactory().generateHash(context, isRandom = true)

    }

    @Synchronized


    fun flushRecivedMessageIds() {
        synchronized(recivedMessageIds) {
            val size = recivedMessageIds.size
            val difference = size - 10
            if (difference > 0) {
                for (i in 0..difference - 1) {
                    recivedMessageIds.removeAt(0)
                }

            }
        }

    }


    val client = OkHttpClient()

    @Synchronized
    fun receverConnections() {
        Log.d("functionCall", "engine/ReciverConnections accessed id:${session.id}")
        val store = session.store
        val NSHashes = store.getHashes_NonSelf() + store.getSkippedMessageHashes()
        Log.d("hashInf", "$NSHashes")
        var step = 1
        for ((_, v) in NSHashes) {
            Log.d("steps", "$step")
            step++
            if (connections!![v] == null) {
                if (RTT) {
                    return
                }
                buildConnection(v, false)
                Log.d(
                    "connectionInf",
                    " fun @receiverConnections /Receiver connections built with /id:${session.id}/hash:${v}"
                )
            }

        }


    }
    fun ACK_Delivered(id:String,messageId:String){
        Log.d("connectionInf","engine/fun ACK_delivered accessed")
        val message= hashFactory().genarateHashFromString(id+id+id)+ Gson().toJson(tunnalStatus(flag="DELIVERED",id=session.id,data=messageId))
        sendMessages(message)
        Log.d("connectionInf","engine/fun ACK_delivered finished")
    }
    fun check(message: String): Boolean {

        Log.d("CHECK_DEBUG", "check() called with message: $message")

        val prefix = message.slice(0..63)
        Log.d("CHECK_DEBUG", "Extracted prefix (0..63): $prefix")

        Log.d("CHECK_DEBUG", "Expected mark: $mark")

        if (prefix == mark) {
            Log.d("CHECK_DEBUG", "Prefix matches mark ✅")

            val data_raw = message.substring(64)
            Log.d("CHECK_DEBUG", "Extracted data_raw (after 64): $data_raw")

            val data_ = Gson().fromJson(data_raw, tunnalStatus::class.java)
            Log.d("CHECK_DEBUG", "Parsed JSON to object: $data_")

            val flag = data_.flag
            val data = data_.data
            val id = data_.id

            Log.d("CHECK_DEBUG", "Extracted flag: $flag")
            Log.d("CHECK_DEBUG", "Extracted data: $data")
            Log.d("CHECK_DEBUG", "Extracted id: $id")

            if (flag == "DELIVERED") {
                Log.d("CHECK_DEBUG", "Flag is DELIVERED ✅")

                listner?.onDelivered(messageId = data ?: "", u_id = id)
                Log.d("CHECK_DEBUG",if(listner==null) "listner is null" else "listner is not null")
                Log.d("CHECK_DEBUG", "Listener onDelivered triggered with messageId=${data ?: ""}, u_id=$id")

                return true
            } else {
                Log.d("CHECK_DEBUG", "Flag is NOT DELIVERED ❌")
            }

        } else {
            Log.d("CHECK_DEBUG", "Prefix does NOT match mark ❌")
        }

        Log.d("CHECK_DEBUG", "Returning false")
        return false
    }

    fun pushPendingMessages() {
        val pending = store.getPendingMessages()
        Log.d("messageInf", "pendingMap:$pending")
        for ((k, _) in pending) {
            synchronized(sendStateBuffer) {
                sendStateBuffer[k] = true
            }
            buildConnection(k, false)
        }

    }

    init {
        pushPendingMessages()
        receverConnections()
        Log.d("init", "engine/Init block accessed/fun pushPendingMessages(),receverConnections()")
    }

    @Synchronized
    fun closeConnection(hash: String) {
        var ws: WebSocket? = null
        synchronized(connections) {
            ws = connections[hash]
            connections.remove(hash)
        }
        ws?.close(1000, null)
    }

    fun encrypt(text: String): String {
        val key = store.getAESKey(session.id)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val textBytes = Base64.decode(text, Base64.NO_WRAP)
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.ENCRYPT_MODE, key, spec)
        val cipherBytes = cipher.doFinal(textBytes)
        val final = hashFactory().generateHash(context, isRandom = true) + Base64.encodeToString(
            iv + cipherBytes,
            Base64.NO_WRAP
        )
        return final
    }

    fun decrypt(text: String): String {
        val key = store.getAESKey(session.id)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val slicedText = text.slice(64..text.length - 1)
        val bytes = Base64.decode(slicedText, Base64.NO_WRAP)
        val iv = bytes.sliceArray(0..11)
        val cipherBytes = bytes.sliceArray(12..bytes.size - 1)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, key, spec)
        val decryptedBytes = cipher.doFinal(cipherBytes)
        val final = Base64.encodeToString(decryptedBytes, Base64.NO_WRAP)
        return final

    }

    var tikStatus = true
    fun stopTikking() {
        tikStatus = false
    }

    fun startTikking() {
        val reciverHash = hashFactory().genarateHashFromString(session.id)
        val text = Gson().toJson(tunnalStatus(flag = "ACTIVE", id = session.id))
        val encrypted = encrypt(text)
        val final = JSONObject().put("hash", reciverHash)
            .put("message", encrypted)
            .put("messageId", idUpdater())
        val randomHash = hashFactory().generateHash(context, isRandom = true)
        CoroutineScope(Dispatchers.IO).launch {
            buildConnection(
                randomHash, true
            )
            while (tikStatus) {
                if (RTT) {
                    return@launch
                }

                connections.get(randomHash)?.send(final.toString())
                delay(5000)

            }
            synchronized(connections) {
                connections.remove(randomHash)?.close(1000, null)
            }


        }


    }


    class webSocketListner(val engine: engine, val hashSocket: String) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {


            super.onOpen(webSocket, response)

            if (engine.store.getPendingMessages()[hashSocket] == null) {

                return
            }



            CoroutineScope(Dispatchers.IO).launch {


                while (engine.sendStateBuffer[hashSocket] == true) {
                    if (engine.RTT) {
                        return@launch
                    }
                    Log.d("connectionInf","CoroutineScope running")


                    if (engine.connections[hashSocket] != null) {



                        val msg = engine.store.getPendingMessages()[hashSocket].toString()


                        engine.connections[hashSocket]?.send(msg)


                        delay(100)

                    } else {

                        return@launch
                    }
                }


                engine.store.removePendingMessages(hashSocket)


                engine.closeConnection(hashSocket)


                engine.sendStateBuffer.remove(hashSocket)
                engine.listner?.onSent(engine.session.id,hashSocket)

            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            Log.d("functionCall","onMessage triggered")

            Log.d("WS_DEBUG", "onMessage() triggered")

            super.onMessage(webSocket, text)
            Log.d("WS_DEBUG", "Raw message received: $text")

            val json = JSONObject(text)
            Log.d("WS_DEBUG", "JSON parsed successfully")

            val requestedUsers = engine.session.manager.PendingRequestIdSet
            Log.d("WS_DEBUG", "requestedUsers: $requestedUsers")

            val ACKs = engine.session.manager.ACKIdList
            Log.d("WS_DEBUG", "ACKs list: $ACKs")

            val hash = json.getString("hash")
            Log.d("WS_DEBUG", "Extracted hash: $hash")

            val message = json.getString("message")
            Log.d("WS_DEBUG", "Extracted message: $message")

            val messageId = json.getString("messageId")
            Log.d("WS_DEBUG", "Extracted messageId: $messageId")

            val messageIdCli = json.getString("messageIdCli")
            Log.d("WS_DEBUG", "Extracted messageIdCli: $messageIdCli")
            Log.d("function call", "onMessage/hash:$hash/message:$message/messageId:$messageId")
            Log.d(
                "function call",
                "user state:${engine.session.manager.userStateChecker(engine.session.id)}"
            )
            Log.d(
                "function call",
                "onMessage/ACKList:${engine.session.manager.getOrSetOrRemoveACK(null)}"
            )

            if (message == "ok") {
                Log.d("function call", "onMessage/message==ok/ :ACCESSED /hash: $hash")
                engine.sendStateBuffer[hashSocket] = false

                return
            }


            if (engine.session.id in requestedUsers) {
                Log.d("engine.kt:onMessage", "Step 1 → session.id found in requestedUsers")

                Log.d("engine.kt:onMessage", "Checking if messageId already received")
                if (messageId !in engine.recivedMessageIds) {
                    Log.d(
                        "engine.kt:onMessage",
                        "Step 2 → messageId NOT in receivedMessageIds, processing message"
                    )

                    Log.d("engine.kt:onMessage", "Starting decryption process")
                    engine.incomingMessages[hash] = engine.session.cipher.decrypt(
                        message,
                        engine.store,
                        engine.context,
                        mode = "PRE"
                    ).also {

                        Log.d("engine.kt:onMessage", "Step 3 → message decrypted successfully")

                        Log.d(
                            "engine.kt:onMessage",
                            "Checking func_ callback → ${
                                if (engine.session.func_ != null) "func_ is NOT NULL (callback will run)"
                                else "func_ is NULL (callback skipped)"
                            }"
                        )

                        engine.session.func_?.invoke(
                            it,
                            engine.session.id,
                            "ON_RESPONSE",
                            hash,
                            engine.context,
                            engine.session
                        )
                        engine.listner?.onMessage(it,engine.session.id,hash,"RESPONSE")


                        Log.d(
                            "engine.kt:onMessage",
                            "Callback invocation completed (if func_ existed)"
                        )
                    }

                    Log.d("engine.kt:onMessage", "Adding messageId to receivedMessageIds")
                    engine.recivedMessageIds.add(messageId)

                    Log.d(
                        "engine.kt:onMessage",
                        "Flushing receivedMessageIds to persistent storage"
                    )
                    engine.flushRecivedMessageIds()

                    Log.d("engine.kt:onMessage", "Step 4 → message processing completed")
                } else {
                    Log.d("engine.kt:onMessage", "Message already processed before, skipping")
                }

                Log.d("engine.kt:onMessage", "Sending ACK (ok) back to sender")

                engine.connections[hash]?.send(
                    JSONObject()
                        .put("message", "ok")
                        .put("messageId", "RESPONSE")
                        .put("hash", hash)
                        .put("messageIdCli","none")
                        .toString()
                )

                Log.d("engine.kt:onMessage", "ACK sent successfully")

                Log.d(
                    "engine.kt:onMessage",
                    "Calling receiverConnections() to manage connection state"
                )
                engine.receverConnections()

                Log.d("engine.kt:onMessage", "Returning from onMessage after response handling")

                return
            }
            if (engine.session.id in ACKs) {
                Log.d(
                    "connectionInf",
                    "Engine.kt/fun @onMessage/cond: (engine.session.id in ACKs) :TRIGGERED/step 1"
                )
                if (messageId !in engine.recivedMessageIds) {
                    Log.d(
                        "connectionInf",
                        "Engine.kt/fun @onMessage/cond: (engine.session.id in ACKs)/cond:(messageId !in engine.recivedMessageIds) :TRIGGERED/step 2"
                    )
                    engine.session.manager.preferencesQueryHelper(engine.session.id, job = "REMOVE")
                    Log.d(
                        "connectionInf",
                        "Engine.kt/fun @onMessage/cond: (engine.session.id in ACKs)/cond:(messageId !in engine.recivedMessageIds) :TRIGGERED/step 3"
                    )
                    engine.incomingMessages[hash] =
                        engine.session.cipher.decrypt(message, engine.store, engine.context).also {
                            engine.session.func_?.invoke(
                                it,
                                engine.session.id,
                                null,
                                hash,
                                engine.context,
                                engine.session
                            )
                            engine.listner?.onMessage(it,engine.session.id,hash,"FROM_ACK")
                        }
                    Log.d(
                        "connectionInf",
                        "Engine.kt/fun @onMessage/cond: (engine.session.id in ACKs)/cond:(messageId !in engine.recivedMessageIds) :TRIGGERED/step 4"
                    )
                    synchronized(engine.recivedMessageIds) {
                        engine.recivedMessageIds.add(messageId)
                    }

                    engine.flushRecivedMessageIds()
                }
                Log.d(
                    "connectionInf",
                    "Engine.kt/fun @onMessage/cond: (engine.session.id in ACKs)/cond:(messageId !in engine.recivedMessageIds) :TRIGGERED/step 4"
                )

                engine.connections[hash]?.send(
                    JSONObject().put("message", "ok")
                        .put("messageId", "RESPONSE")
                        .put("messageIdCli","none")
                        .put("hash", hash)
                        .toString()
                )
                Log.d(
                    "connectionInf",
                    "Engine.kt/fun @onMessage/cond: (engine.session.id in ACKs)/cond:(messageId !in engine.recivedMessageIds) :TRIGGERED/step 5"
                )
                engine.receverConnections()
                Log.d(
                    "connectionInf",
                    "Engine.kt/fun @onMessage/cond: (engine.session.id in ACKs)/cond:(messageId !in engine.recivedMessageIds) :TRIGGERED/step 6"
                )

                return


            }

            if (engine.session.id == engine.session.manager.conveter.getSelfid()) {

                if (messageId !in engine.recivedMessageIds) {


                    if (engine.session.manager.selfMark == message.slice(0..63)) {
                        CoroutineScope(Dispatchers.IO).launch {
                            val messageSliced = message.slice(64..message.length - 1)
                            val sessionCreationData = engine.session.manager.slicer(messageSliced)
                            val u_id = sessionCreationData.u_id
                            engine.session.manager.sessionBuilder(
                                massaging(engine.context).genarateprekeybundle(),
                                sessionCreationData
                            )
                            Log.d("functionCall", "engine/websocketlistner/self section/func_")
                            engine.session.func_?.invoke(
                                messageSliced,
                                u_id!!,
                                "INCOMING_REQUEST",
                                hash,
                                engine.context,
                                engine.session
                            )
                            engine.listner?.onMessage(messageSliced,u_id!!,hash,"INCOMING_REQUEST")
                            Log.d(
                                "functionCall",
                                "engine/websocketlistner/self section/func_compleated"
                            )

                        }


                    } else {
                        CoroutineScope(Dispatchers.IO).launch {
                            val decryptedMessage = engine.decrypt(message)
                            val data_ = Gson().fromJson(decryptedMessage, tunnalStatus::class.java)
                            val id = data_.id
                            val flags = data_.flag
                            val data = data_.data
                            engine.session.func_?.invoke(
                                data,
                                id!!,
                                flags,
                                hash,
                                engine.context,
                                engine.session
                            )
                            engine.listner?.onMessage(data,id,hash,flags)
                        }
                    }
                    synchronized(engine.recivedMessageIds) {
                        engine.recivedMessageIds.add(messageId)
                    }



                    engine.flushRecivedMessageIds()
                }

                engine.connections[hash]?.send(
                    JSONObject()
                        .put("message", "ok")
                        .put("messageId", "RESPONSE")
                        .put("hash", hash)
                        .put("messageIdCli","none")
                        .toString()
                )
                engine.receverConnections()


                return
            }
            if (engine.session.manager.userStateChecker(engine.session.id) == engine.session.id) {

                Log.d(
                    "hashInf",
                    "skipped map size: ${
                        engine.session.manager.conveter.getSkippedMessageHashes_physical(engine.session.id).size
                    }"
                )
                Log.d(
                    "hashInf",
                    "NSHashMapSize: ${
                        engine.session.manager.conveter.getNonSelfHashes_physical(engine.session.id).size
                    }"
                )
                Log.d(
                    "connectionInf",
                    "Engine.kt/fun @onMessage/cond: (engine.session.manager.userStateChecker(engine.session.id)==engine.session.id) :TRIGGERED/step 1"
                )
                if (messageId !in engine.recivedMessageIds) {
                    Log.d(
                        "connectionInf",
                        "Engine.kt/fun @onMessage/cond: (engine.session.manager.userStateChecker(engine.session.id)==engine.session.id)/cond :(messageId !in engine.recivedMessageIds) :TRIGGERED/step 2"
                    )
                    engine.incomingMessages[hash] =
                        engine.session.cipher.decrypt(message, engine.store, engine.context).also {
                            CoroutineScope(Dispatchers.IO).launch {
                                if(engine.check(it)){}else{
                                engine.session.func_?.invoke(
                                    it,
                                    engine.session.id,
                                    null,
                                    hash,
                                    engine.context,
                                    engine.session
                                )
                                engine.listner?.onMessage(it,engine.session.id,hash,null)
                                engine.ACK_Delivered(engine.session.id,messageIdCli)
                            }
                        }

                        }
                    Log.d(
                        "functionCall",
                        "engine/onMessage/${if (engine.session.func_ == null) "Function is null" else "Function is not null"}"
                    )
                    Log.d(
                        "connectionInf",
                        "Engine.kt/fun @onMessage/cond: (engine.session.manager.userStateChecker(engine.session.id)==engine.session.id)/cond :(messageId !in engine.recivedMessageIds) :TRIGGERED/step 3"
                    )
                    synchronized(engine.recivedMessageIds) {
                        engine.recivedMessageIds.add(messageId)
                    }
                    engine.flushRecivedMessageIds()
                }

                engine.connections[hash]?.send(
                    JSONObject().put("message", "ok")
                        .put("messageId", "RESPONSE")
                        .put("hash", hash)
                        .put("messageIdCli","none")
                        .toString()
                )
                Log.d(
                    "connectionInf",
                    "Engine.kt/fun @onMessage/cond: (engine.session.manager.userStateChecker(engine.session.id)==engine.session.id)/cond :(messageId !in engine.recivedMessageIds) :TRIGGERED/step 4"
                )
                engine.receverConnections()

                return

            }


        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            super.onClosing(webSocket, code, reason)
            try {
                synchronized(engine.connections) {
                    engine.connections!!.remove(hashSocket)
                }

                Log.d("", "onClosed triggered")
                if (engine.session.id == engine.session.manager.conveter.getSelfid()) {
                    engine.buildConnection(hashSocket, false)
                    Log.d("", "self id detected")
                }
            } catch (e: Exception) {
                Log.e(
                    "functionCall",
                    "error occurred in webSocketListener/onClosing/hash:$hashSocket "
                )
            }


        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (engine.RTT) {
                return
            }
            try {
                Log.d("WS_DEBUG", "onFailure() triggered → hash: $hashSocket")

                super.onFailure(webSocket, t, response)
                Log.d(
                    "connectionInf",
                    if (engine.connections == null) "connections is null" else "connections ok"
                )
                Log.d(
                    "connectionInf",
                    if (engine.connections[hashSocket] == null) "connections[hashSocket] is null" else "connections[hashSocket] ok"
                )
                synchronized(engine.connections) { engine.connections.remove(hashSocket) }

                engine.buildConnection(hashSocket, false)
            } catch (e: Exception) {
                Log.e(
                    "functionCall",
                    "error occurred in webSocketListener/onFailure/hash:$hashSocket"
                )

            }

        }
    }

    @Synchronized

    fun buildConnection(hash: String, isAlert: Boolean): WebSocket? {
        if (RTT || connections[hash] != null) {
            return null
        }
        try {
            val requestBilder = Request.Builder()
            val request = requestBilder.url("${serverIP}${hash}?retry=false").build()
            Log.d("ipConfig", "${serverIP}${hash}")
            val ws = client.newWebSocket(request, webSocketListner(this, hash))
            synchronized(connections) {
                connections[hash] = ws
            }

            return ws
        } catch (e: Exception) {
            Log.e("functionCall", "error occurred in fun buildConnection")
            return null

        }


    }

    @Synchronized

    // FOR SECURITY REASONS, USING RANDOM HASH FOR "messageId" IS STRONGLY ENCOURAGED------------------------------------

    fun sendMessages(message_: String,messageId:String="none"): String? {
        receverConnections()
        Log.d("hashInf", "fun @sendMessages/ receiverConnections refresh successful ")
        var encrypted: String?
        var message = message_
        var hash = store.getHash_Self()
        Log.d("hashInf", "fun @sendMessages/ self hash extracted while sending messages : $hash")
        var alerts: String? = null
        Log.d("function call", "sendMessages : ACCESSED")
        if (session.manager.userStateChecker(session.id) == "UNREGISTERED_SECOND_STAGE") {
            session.func_?.invoke(message_, session.id,"UNREGISTERED_SECOND_STAGE","NONE",context,session)
            message = session.manager.preferencesSessionData.getString("data${session.id}", "null")
                ?: throw Exception("NO DATA FOUND FOR FIRST STAGE USER")
            Log.d("function call", "sendMessages : ACCESSED /step 1")
            alerts = "UNREGISTERED_SECOND_STAGE"
            val hash = session.manager.preferencesSessionData.getString(
                "randomHash_S${session.id}",
                null
            )!!.also {
                hash = it
                store.memory.selfHash = hash
            }
            Log.d("fun @sendMessages/ non self hash/Second state", "$hash")

            session.manager.conveter.storeSelfHash_physical(session.id, hash)
            Log.d("function call", "sendMessages : ACCESSED /step 2")

            encrypted = session.cipher.encrypt(message, store, context, state = "PRE")
            Log.d("function call", "sendMessages : ACCESSED /step 3")


        } else if (session.manager.userStateChecker(session.id) == "UNREGISTERED_FIRST_STAGE") {
            session.func_?.invoke(message_, session.id,"UNREGISTERED_FIRST_STAGE","NONE",context,session)

            message = session.manager.preferencesSessionData.getString("data${session.id}", null)
                ?: throw Exception("NO DATA FOUND FOR SECOND STAGE USER")

            alerts = "UNREGISTERED_FIRST_STAGE"
            hash = hashFactory().genarateHashFromString(session.id)
            encrypted = session.cipher.encrypt(message, store, context, state = "PRE")
            Log.d("path", "unregisterd first stage")

        } else {
            encrypted = session.cipher.encrypt(message, store, context)

        }

        val jsonFactory = JSONObject()
        Log.d("function call", "sendMessages : ACCESSED/step 1")
        val json = jsonFactory.put("hash", hash)
            .put("message", encrypted)
            .put("messageId", idUpdater())
            .put("messageIdCli", messageId)
        val hash_clint = hashFactory().generateHash(context, isRandom = true)
        store.storePendingMessages(hash_clint, json.toString())
        Log.d("messageInf", "${session.manager.conveter.getPendingMessages_physical(session.id)}")
        Log.d("msg send r_hash", hash_clint)
        buildConnection(hash_clint, false)
        synchronized(sendStateBuffer) {
            sendStateBuffer[hash_clint] = true
        }


        return alerts

    }

    @Synchronized
    fun shutDownEngine() {
        RTT = true
        tikStatus = false
        for ((_, v) in connections) {

            v.cancel()

        }
        synchronized(connections) {
            connections.clear()
        }


    }


}