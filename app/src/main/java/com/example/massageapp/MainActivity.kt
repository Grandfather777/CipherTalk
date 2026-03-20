package com.example.massageapp

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.telephony.SmsManager
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Telephony
import android.telephony.SmsMessage
import android.util.DisplayMetrics
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.whispersystems.libsignal.SignalProtocolAddress
import org.whispersystems.libsignal.state.PreKeyBundle
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.jvm.java
import kotlin.math.abs
import androidx.core.content.edit

data class data(var body: String, var date: String, var address: String, var id: Int)
object timeHolder{
    fun getTime(): Long{
        return System.currentTimeMillis()

    }
}
class timeInfReciver(): BroadcastReceiver(){
    override fun onReceive(context: Context?, intent: Intent?) {
        if(intent?.action==Intent.ACTION_BOOT_COMPLETED){
        val savedWallClock = System.currentTimeMillis()
        val savedElapsed = SystemClock.elapsedRealtime()
        val difference=savedWallClock-savedElapsed
        val pref=context?.getSharedPreferences("timeDifference", Context.MODE_PRIVATE)!!
        pref.edit().putLong("timeDifference",difference).apply()
        Log.d("time","$difference")}
    }

}


class MainActivity : AppCompatActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    fun checkPermissions() {
        if ((ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.SEND_SMS
            ) != PackageManager.PERMISSION_GRANTED
                    ) || (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECEIVE_SMS
            ) != PackageManager.PERMISSION_GRANTED) || (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_SMS
            ) != PackageManager.PERMISSION_GRANTED) || ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.SEND_SMS,
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.READ_SMS,
                    Manifest.permission.POST_NOTIFICATIONS
                ),
                1
            )
        }

    }


    fun createSession_request(manager: sessionManager,u_id:String):session?{
        val sessionData=manager.sessionBuilder(u_id,"MODE_NEW",null,null)
        val session=manager.sendRequest(manager.finalize(sessionData,u_id),u_id,1)
        manager.getSession(u_id)
        manager.refresh_SFA()
        return session


    }


    fun timeFidelityCheck(): Boolean {
        val pref=getSharedPreferences("timeDifference", Context.MODE_PRIVATE)
        val currentDifference=System.currentTimeMillis()-SystemClock.elapsedRealtime()
        try {
            val url = URL("https://google.com")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "HEAD"
            connection.connect()

            val networkTime = connection.date
            connection.disconnect()

            val systemTime = System.currentTimeMillis()

            val difference = kotlin.math.abs(systemTime - networkTime)
            if(difference <= 10000){
                pref.edit().putLong("timeDifference",currentDifference).apply()
                return true
            }else{
                pref.edit().putLong("timeDifference",currentDifference+1000000)
                return false
            }

        } catch (e: Exception) {

            val savedDifference=pref.getLong("timeDifference",currentDifference)
            val Masterdifference=abs(currentDifference-savedDifference)
            if(Masterdifference>10000){
                return false
            }else{
                return true
            }

            // fallback if internet fails
        }
    }
    fun pooledMessageUpdater(message:String,id:String,job:String?=null){
        val prfObj= getPrf(this@MainActivity)
        val prf=prfObj.prf("pooledMessages$id")
        if(job=="REMOVE"){
            prf.edit().clear().apply()
            return

        }

        val maxInt=(((prf.all.keys.maxOfOrNull { it.toInt() } ?:0) + 1)).toString()
        prf.edit { putString(maxInt, message) }

    }



    fun newSessionPopup(u_id:String?="null",context: Activity,callback:()->Unit){
        AlertDialog.Builder(context)
            .setTitle("Session not found")
            .setMessage("No session was found for ${u_id}. Your security data associated with this user will be deleted if this request is processed to ensure secure messaging.")
            .setPositiveButton("Send request"){
                popup,_-> callback()
                Toast.makeText(context,"request sent",Toast.LENGTH_LONG).show()
                popup.dismiss()
            }
            .setNegativeButton("Cancel"){
                popup,_->
                Toast.makeText(context,"Canceled",Toast.LENGTH_LONG).show()
                popup.dismiss()

            }
            .show()
        Log.d("popup", "newSessionPopup: triggered")

    }
    lateinit var metaManager: sessionManager

    @Synchronized
    fun messageReciver(message:String?,id:String,flags:String?=null,hash:String,context:Context,session: session,massanger: massaging){
        Log.d("functionCall","mainActivity/messageReciver accessed/alert:$flags")
        if(flags=="INCOMING_REQUEST"){
            Log.d("functionCall","mainActivity/messageReciver , incoming request sec accessed")
            metaManager.accaptReq(id)
            Log.d("functionCall","mainActivity/messageReciver , incoming request sec finished")
            return

        }
        if(flags=="RESPONSE"){
            try{metaManager.sessionFinalizer(hash,id,message!!)
            }catch(e: Exception){
                Log.e("sessionInf","BAD SESSION FINALIZING DATA")
                return
            }

        }
        if(flags=="UNREGISTERED_FIRST_STAGE"||flags=="UNREGISTERED_SECOND_STAGE"){
            pooledMessageUpdater(message?:"",id)
            return
        }
        Log.d("functionCall","mainActivity/messageReciver , cloud messaging sec accessed")
        val intent= Intent("MESSAGE FROM CLOUD").putExtra("message",message)
        context.sendBroadcast(intent)
    }

    fun addaddresshandler() {
        val edittext_address = EditText(this)
        edittext_address.hint = "Address"
        val name = EditText(this)
        name.hint = "Name"
        val addressview = findViewById<TextView>(R.id.addaddress)
        var address = ""
        val shairedpref_address = getSharedPreferences("my_address", MODE_PRIVATE)
        val shairedpref_name = getSharedPreferences("contact_names", MODE_PRIVATE)
        val address_sub = shairedpref_address.getString("my_address", null) ?: ""
        shairedpref_name.getString(address_sub, "Me")
        val sendbutton = findViewById<Button>(R.id.send)
        if (address_sub.length != 10) {
            addressview.text = "Your address not added. Tap to add."
            sendbutton.apply {
                isEnabled = false
                backgroundTintList = ColorStateList.valueOf(Color.GRAY)
            }

        } else {
            addressview.text = "Your Id: " + address_sub
            sendbutton.apply {
                backgroundTintList = ColorStateList.valueOf(Color.BLACK)
                isEnabled = true
            }
        }

        fun alertdialog(title: String, positivebutton: String, hint: String) {
            val linearlayout = LinearLayout(this)
            linearlayout.orientation = LinearLayout.VERTICAL
            linearlayout.addView(edittext_address)
            linearlayout.addView(name)

            val alertdialog = AlertDialog.Builder(this)
                .setView(linearlayout)
                .setPositiveButton(positivebutton, null)
                .setTitle(title)
                .setMessage("App will be restarted to apply changes")
                .setNegativeButton("cancel") { cancel, which -> cancel.dismiss() }
                .show()
            alertdialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {
                    address = edittext_address.text.toString()
                    if (address.length == 10) {
                        addressview.text = "Your Id: " + address
                        shairedpref_address.edit().putString("my_address", address).apply()
                        if (name.text.toString() == "") {
                            shairedpref_name.edit().putString(address, "Me").apply()
                        } else {
                            shairedpref_name.edit().putString(address, name.text.toString()).apply()
                        }
                        sendbutton.backgroundTintList = ColorStateList.valueOf(Color.BLACK)
                        sendbutton.isEnabled = true
                        alertdialog.dismiss()
                    } else {
                        Toast.makeText(this, "Enter valid address", Toast.LENGTH_LONG).show()
                    }
                    val intent = Intent(this, MainActivity::class.java)
                    intent.flags =
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK

                    startActivity(intent)
                }

        }

        addressview.setOnClickListener {
            if (address_sub.length != 10) {
                alertdialog("Enter address", "add", "")


            } else {
                alertdialog("Update address", "Confirm", "")


            }
            addaddresshandler()


        }

    }



    data class messageData(val header:String,val flagStat:Int,val address:String,val hash:String,val time:String,val name:String,val encryptedPayload:String,val timeStamp: Long)

    fun finalize(encryptedmassage: String, address: String, name: String,time:String, flags: Int,timeStamp:Long): String {
        val bytearray = ByteArray(16)
        val random = SecureRandom()
        random.nextBytes(bytearray)
        val hash = bytearray.joinToString("") { "%02x".format(it) }
        if (flags == 1) {

            val json= Gson().toJson(messageData(header="mymassageapp", flagStat = 1, address = address, hash = hash, time=time, name = name, encryptedPayload = encryptedmassage, timeStamp = timeStamp ) )

            return json
        } else {
            val json= Gson().toJson(messageData(header="mymassageapp", flagStat = 0, address = address, hash = hash, time=time, name = name, encryptedPayload = encryptedmassage, timeStamp = timeHolder.getTime()))
            return json
        }
    }

    data class messageDataWrapper(
        var header: Boolean? = null,
        var requeststate: Boolean? = null,
        var address: String? = null,
        var name: String = "",
        var hash: String? = null,
        var time:String="00:00",
        var message: String? = null,
        var timeStamp:Long?=null
    )

    fun messagefilter(massage_unfinished: String): messageDataWrapper {
        var header: String?=null
        var address: String?=null
        var hash: String?=null
        var time:String?=null
        var userName: String?=null
        var Payload: String?=null
        var timeStamp: Long?=null

        try{
            val data=Gson().fromJson(massage_unfinished,messageData::class.java)
            header=data.header
            address=data.address
            hash=data.hash
            time=data.time
            userName=data.name
            Payload=data.encryptedPayload
            timeStamp=data.timeStamp
            if(header=="mymassageapp"){
            return messageDataWrapper(header = true,message=Payload, requeststate = true.let{if(data.flagStat==1){true}else{false}}, time = time,address = address,name = userName.let{if(it==""){"Unknown user"}else{it}},hash = hash, timeStamp = timeStamp)}
            else{
                return messageDataWrapper(header = false,message=massage_unfinished)
            }

        }catch(e: Exception){
            Payload=massage_unfinished
            return messageDataWrapper(header=false,message=Payload)

        }

    }
    suspend fun errorPopup(){
        CoroutineScope(Dispatchers.Main).launch {
            val dialog=AlertDialog.Builder(this@MainActivity)
                .setTitle("Suspicious system clock detected.")
                .setMessage("System clock verification failed. The device time appears incorrect or has been modified. For security reasons, please correct your system date and time settings and restart the application.")
                .setPositiveButton("Ok"){
                        popup,_->finishAffinity()
                    popup.dismiss()
                }
                .create()
            dialog.setCanceledOnTouchOutside(false)
            dialog.setCancelable(false)
            dialog.show()

        }

    }

    fun checkDefaultSms(context: Context){
        val isDefault = Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        if(!isDefault){
        val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
        intent.putExtra(
            Telephony.Sms.Intents.EXTRA_PACKAGE_NAME,
            context.packageName
        )
        startActivity(intent)}
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        Log.d("update check","Main activity accessed:tiiiiiik")
        super.onCreate(savedInstanceState)
        // create notification channel-------------------
        Log.d("time","${timeHolder.getTime()}")


        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val notificationmanager =
                ContextCompat.getSystemService(this, NotificationManager::class.java)
            val channel = NotificationChannel(
                "massage app",
                "massage",
                NotificationManager.IMPORTANCE_HIGH
            )
            notificationmanager.createNotificationChannel(channel)
        }
        var serverIp=getSharedPreferences("serverIp",MODE_PRIVATE).getString("serverIp","ws://10.0.999.2:8000/ws/")
        metaManager= sessionManager(Convete(this).also { it.selfId = getSharedPreferences("my_address", MODE_PRIVATE).getString("my_address","noId")!! },this@MainActivity,serverIp!!).setCallback { massage, id, flags, hash, context, session ->  messageReciver(message = massage,id=id,hash=hash,context=context, session = session,massanger = massaging(this), flags = flags)}.initialize()


        //--------------------------------------------------
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        addaddresshandler()
        CoroutineScope(Dispatchers.IO).launch {
            if(!timeFidelityCheck()){
                errorPopup()
            }
        }




        findViewById<TextView>(R.id.savedcontacts).setOnClickListener {
            startActivity(
                Intent(
                    this,
                    saved_contacts::class.java
                )
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        checkPermissions()
        val viewrequests = findViewById<TextView>(R.id.requeste)
        viewrequests.setOnClickListener {
            startActivity(Intent(this, pending_requests::class.java))
        }

        val reciver = reciver().apply {
            getFilter { messagefilter(it) }
        }




        registerReceiver(reciver, IntentFilter().apply {
            addAction("Massage sent")
            addAction("Massage delevary")
            addAction("MESSAGE FROM CLOUD")
            addAction("android.provider.Telephony.SMS_RECEIVED")
        }, RECEIVER_EXPORTED)
        val send = findViewById<Button>(R.id.send)
        val send_text=findViewById<TextView>(R.id.xxxx)

        PendingIntent.getBroadcast(
            this,
            0,
            Intent("Massage sent"),
            PendingIntent.FLAG_IMMUTABLE
        )
        PendingIntent.getBroadcast(
            this,
            0,
            Intent("Massage delevary"),
            PendingIntent.FLAG_IMMUTABLE
        )
        val massenger = massaging(this)
        var key_ready = false
        lifecycleScope.launch(Dispatchers.IO) {
            massenger.genaratekeys()
            key_ready = true
        }
        val smsManager = SmsManager.getDefault()

        fun getCurrentTimeFormattedOld(): String {
            val date = Date()
            val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
            return formatter.format(date)

        }



        val send_command = object : BroadcastReceiver() {

            override fun onReceive(context: Context?, intent: Intent) {
                Toast.makeText(this@MainActivity, "on track", Toast.LENGTH_LONG).show()
                var number = intent.getStringExtra("number")
                var massage = intent.getStringExtra("massage")
                val myName = intent.getStringExtra("name")
                val working_mode=intent.getStringExtra("workingMode")
                val timeStamp=intent.getLongExtra("timeStamp",0)

                // "Internet" or "GSM"

                lateinit var status: Array<String>
                lateinit var encrypted: String

                suspend fun sendrequest() {

                    val encodedprekeybundle =
                        massaging.prekeybundleconveter().encode(massenger.genarateprekeybundle())
                    withContext(Dispatchers.Main){
                        Toast.makeText(this@MainActivity,"sending",Toast.LENGTH_LONG).show()
                    }
                    val address_my = getSharedPreferences("my_address", MODE_PRIVATE).getString(
                        "my_address",
                        "0000000000"
                    )


                    encrypted = finalize(encodedprekeybundle, address_my!!, myName!!, getCurrentTimeFormattedOld(),1,timeStamp)

                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@MainActivity,
                            "$address_my ###",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }





                lifecycleScope.launch(Dispatchers.IO) {
                    status = massenger.chat_send(number!!, massage!!)



                    if (status[0] == "No session found") {


                        sendrequest()


                    } else {
                        val address_my = getSharedPreferences("my_address", MODE_PRIVATE).getString(
                            "my_address",
                            "0000000000"
                        )



                        encrypted = finalize(status[1], address_my!!, myName!!, getCurrentTimeFormattedOld(),0,timeStamp)

                    }
                    if (encrypted.isEmpty()) {
                        encrypted = "Empty massage"
                    }
                    suspend fun send_massage(number_: String) {
                        if (!number_!!.isEmpty()) {
                            sendBroadcast(Intent("massagefrommainactivity"))

                            if(working_mode=="GSM"){
                            val parts = smsManager.divideMessage(encrypted)
                            smsManager.sendMultipartTextMessage(
                                number_, null, parts, null, null
                            )}else if(working_mode=="Internet"){


                                val session=metaManager.getSession(number_)

                                if(session==null){//------------------------------------------------------
                                    //-------------------------------------------------------------
                                    Log.d("transfer mode" ,"Selected-internet")
                                    fun callback(){
                                        CoroutineScope(Dispatchers.IO).launch {
                                            createSession_request(metaManager, number_)
                                        }
                                    }
                                    //-------------------------------------------------------------
                                    withContext(Dispatchers.Main){
                                        val intent= Intent(this@MainActivity,MainActivity::class.java)
                                        intent.flags=
                                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        startActivity(intent)
                                        newSessionPopup(number_,this@MainActivity){
                                            callback()
                                        }
                                    }
                                    //----------------------------------------------------------------------


                                    pooledMessageUpdater(encrypted,number_)

                                    return

                                }//---------------------------------------------------------------


                                session.setListner(myListner(this@MainActivity))
                                session.engine?.sendMessages(encrypted,timeStamp.toString())



                            }else{
                                return
                            }

                        }

                    }
                    send_massage(number)


                }
            }
        }

        fun sendmassagerequest_createprekeybundle(address: String, myName: String): String {
            val encodedprekeybundle =
                massaging.prekeybundleconveter().encode(massenger.genarateprekeybundle())
            return finalize(encodedprekeybundle, address!!, myName!!, getCurrentTimeFormattedOld(),1,0)


        }


        fun sendmassagerequest_sendmassage(encrypted: String, number_distinction: String) {
            val parts = smsManager.divideMessage(encrypted)
            smsManager.sendMultipartTextMessage(
                number_distinction, null, parts, null, null
            )

        }
        if (intent.action == "massagerequest") {

            CoroutineScope(Dispatchers.IO).launch {
                while (!key_ready) {
                    Thread.sleep(1)
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@MainActivity,
                        "${intent.getStringExtra("sender_number")}",
                        Toast.LENGTH_LONG
                    ).show()
                }
                val address_my = getSharedPreferences("my_address", MODE_PRIVATE).getString(
                    "my_address",
                    "0000000000"
                )
                val my_name =
                    getSharedPreferences("contact_names", MODE_PRIVATE).getString(address_my, "")
                val encrypted = sendmassagerequest_createprekeybundle(address_my!!, my_name!!)
                withContext(Dispatchers.Main) {
                    androidx.appcompat.app.AlertDialog.Builder(this@MainActivity)
                        .setTitle("${intent.getStringExtra("sender_number")} try to connect with you. Send him details?")
                        .setPositiveButton("Ok") { cancel, which ->
                            try {
                                sendmassagerequest_sendmassage(
                                    encrypted,
                                    intent.getStringExtra("sender_number")!!
                                )
                            } catch (e: Exception) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "${intent.getStringExtra("sender_number")}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            cancel.dismiss()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }

            }


        }











        registerReceiver(send_command, IntentFilter("send"), RECEIVER_EXPORTED)


        send.setOnClickListener {


            val shairedpref = getSharedPreferences("contacts", MODE_PRIVATE)
            val names = getSharedPreferences("contact_names", MODE_PRIVATE)
            var numberview = findViewById<EditText>(R.id.number)
            val intent = Intent(this, chat_chatwal::class.java).putExtra(
                "address",
                numberview.text.toString()
            )
                .putExtra("name", names.getString(numberview.text.toString(), ""))

            val contains = shairedpref.contains(numberview.text.toString())
            val nameedit = EditText(this)
            nameedit.hint = "Name (optional)"
            if (numberview.text.toString().length == 10) {
                if (!contains) {
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Address not saved. Save it now?")
                        .setView(nameedit)
                        .setPositiveButton("Save") { cancel, which ->

                            shairedpref.edit().putString(numberview.text.toString(), "").apply()
                            if (nameedit.text.toString() != "") {
                                names.edit()
                                    .putString(numberview.text.toString(), nameedit.text.toString())
                                    .apply()
                            } else {
                                names.edit().putString(numberview.text.toString(), "").apply()
                            }
                            cancel.dismiss()
                            startActivity(intent)

                        }
                        .setNegativeButton("Cancel") { cancel, which ->
                            startActivity(intent)
                            cancel.dismiss()
                        }
                        .show()

                } else {
                    startActivity(intent)
                }
            } else if(numberview.text.toString().slice(0..5)=="wss://"||numberview.text.toString().slice(0..4)=="ws://"){
                getSharedPreferences("serverIp",MODE_PRIVATE).edit().putString("serverIp",(numberview.text.toString()).also{
                    serverIp=it
                }).apply()
                Toast.makeText(this,"server ip set to:${numberview.text}",Toast.LENGTH_LONG).show()
                numberview.text.clear()
                val intent = Intent(this, MainActivity::class.java)
                intent.flags =
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK

                startActivity(intent)
                return@setOnClickListener
            } else {
                Toast.makeText(this, "Enter valid number", Toast.LENGTH_LONG).show()
            }


        }
        val recivedmassages = findViewById<TextView>(R.id.recived)
        val sentmassages = findViewById<TextView>(R.id.sent)
        val intent_inbox = Intent(this, recived_massages::class.java).putExtra("type", "inbox")
        val intent_sent = Intent(this, recived_massages::class.java).putExtra("type", "sent")
        recivedmassages.setOnClickListener {
            startActivity(intent_inbox)
        }
        sentmassages.setOnClickListener {
            startActivity(intent_sent)
        }


    }


    class reciver() : BroadcastReceiver() {
        fun getFilter(func:(massage_unfinished:String)->messageDataWrapper){
            messageFilter=func
        }
        var messageFilter:((massage_unfinished:String)->messageDataWrapper)?=null
        override fun onReceive(context: Context, intent: Intent?) {
            val E2EChat = massaging(context)

            if (intent?.action == "Massage sent") {
                val resultCode = getResultCode()
                when (resultCode) {
                    RESULT_OK -> {
                        Toast.makeText(context, "RESULT_OK ", Toast.LENGTH_SHORT).show()
                    }

                    SmsManager.RESULT_ERROR_GENERIC_FAILURE -> {
                        Toast.makeText(context, "RESULT_ERROR_GENERIC_FAILURE ", Toast.LENGTH_SHORT)
                            .show()
                    }

                    SmsManager.RESULT_ERROR_NO_SERVICE -> {
                        Toast.makeText(context, "RESULT_ERROR_NO_SERVICE ", Toast.LENGTH_SHORT)
                            .show()
                    }

                    SmsManager.RESULT_ERROR_NULL_PDU -> {
                        Toast.makeText(context, "RESULT_ERROR_NULL_PDU ", Toast.LENGTH_SHORT).show()
                    }

                    SmsManager.RESULT_ERROR_RADIO_OFF -> {
                        Toast.makeText(context, "RESULT_ERROR_RADIO_OFF ", Toast.LENGTH_SHORT)
                            .show()

                    }
                }

            }
            fun hasshscheck(newhash: String): Boolean {
                val shairedpref = context.getSharedPreferences("duplicatedetection", MODE_PRIVATE)
                val pduhash = shairedpref.getString("hash", "")
                if (pduhash == newhash) {
                    return true
                } else {
                    shairedpref.edit().putString("hash", newhash).apply()
                    return false
                }
            }
            if (intent?.action == "android.provider.Telephony.SMS_RECEIVED"||intent?.action=="MESSAGE FROM CLOUD") {
                var massage: String = ""
                Log.d("messageInf","class mainActivity/ reciver @broadcastReciver/ triggered :step 1")

                if(intent.action=="MESSAGE FROM CLOUD"){
                    Log.d("messageInf","class mainActivity/ reciver @broadcastReciver/ triggered : MESSAGE FROM CLOUD:step 2")

                    massage=intent.getStringExtra("message")!!
                    Log.d("messageInf","class mainActivity/ reciver @broadcastReciver/ triggered : MESSAGE FROM CLOUD:step 3")



                }

                if(intent.action=="android.provider.Telephony.SMS_RECEIVED"){
                    Log.d("messageInf","class mainActivity/ reciver @broadcastReciver/ triggered :android.provider.Telephony.SMS_RECEIVED :step 2")

                val bundle = intent.extras
                val pdus = bundle?.get("pdus") as? Array<ByteArray> ?: return
                pdus.contentDeepHashCode()

                if (pdus.isNotEmpty()) {
                    for (pdu in pdus) {
                        val body = SmsMessage.createFromPdu(pdu).messageBody
                        massage += body


                    }
                } else {
                    massage = "Empty"
                }
                }




                //create notification---------------------------------
                //----------------------------------------------------




                //-------------------------------------------------------------


                fun shownotification(
                    massage: String,
                    class_type: String?,
                    name: String = "",
                    address: String = ""
                ) {


                    val notification_title = massage.let {
                        if (it.length <= 5) {
                            it
                        } else {
                            it.take(150) + "..."
                        }
                    }
                    lateinit var intent: Intent
                    if (class_type == "pending") {
                        intent = Intent(context, pending_requests::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                    } else {
                        intent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                    }
                    val pendingIntent =
                        PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
                    val builder = NotificationCompat.Builder(context, "massage app")
                        .setSmallIcon(R.drawable.ic_launcher_background)
                        .setContentTitle("".let {
                            if (name == "" && address == "") {
                                "New massage"
                            } else if (address != "" && name == "") {
                                "New massage from $address"
                            } else {
                                "New massage from $name ($address)"
                            }
                        })
                        .setContentText(notification_title)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setContentIntent(pendingIntent)
                        .setAutoCancel(false)
                        .build()
                    val manager = NotificationManagerCompat.from(context)
                    if (ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        manager.notify(0, builder)
                    } else {
                        Toast.makeText(context, "grant notification permissions", Toast.LENGTH_LONG)
                            .show()
                    }
                }

                //-------------------------------------------------------------------
                //-------------------------------------------------------------------


                fun storenewpersonedata(massage: String, address: String) {
                    val shairedpref = context.getSharedPreferences("newpersonedata", MODE_PRIVATE)
                    val editor = shairedpref.edit()
                    editor.putString(address, massage)
                    editor.apply()

                }

                fun notificationhandler() {
                    val data = messageFilter?.invoke(massage)


                    if (data!!.header == false) {
                        shownotification(data.message?:"", null)
                        return
                    }
                    if (!hasshscheck(data.hash!!)) {
                        if ((data.header == true) && (data.requeststate == true)) {
                            shownotification(
                                "Someone wants to chat: ${data.address}",
                                "pending",
                                data.name,
                                data.address!!
                            )
                            storenewpersonedata(data.message!!, data.address!!)

                        }
                        if ((data.header == true) && (data.requeststate == false)) {
                            val db = getDB(context).getDB()

                            CoroutineScope(Dispatchers.IO).launch {
                                val decrypted = E2EChat.chat_recive(data.address!!, data.message!!)
                                if (decrypted != "") {

                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(
                                            context,
                                            "decrypted: $decrypted",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    shownotification(decrypted, null, data.name, data.address!!)
                                    val address = data.address
                                    val time=data.time
                                    db.storedmassages().enter_massages(
                                        messsagedata(
                                            address = address!!,
                                            time=time,
                                            massage_tome = decrypted,
                                            timeStamp = data.timeStamp
                                        )
                                    )

                                    context.sendBroadcast(Intent("massagefrommainactivity"))
                                }
                            }


                        }
                    } else {
                        Toast.makeText(context, "triggered", Toast.LENGTH_SHORT).show()
                        return
                    }


                }


                notificationhandler()
            }


        }
    }


    class recived_massages : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            var uri = ""
            if (intent.getStringExtra("type") == "inbox") {
                uri = "content://sms/inbox"
                setContentView(R.layout.recived_massages)
            } else {
                uri = "content://sms/sent"
                setContentView(R.layout.sent_massages)
            }
            fun changePadding() {
                val displaymatrics = resources.displayMetrics
                val height = displaymatrics.heightPixels / 40
                val width = displaymatrics.widthPixels / 20
                val root = findViewById<View>(android.R.id.content)
                root.setPadding(width, height, width, height)
            }
            changePadding()

            val cursor =
                contentResolver.query(Uri.parse(uri), null, null, null, "date DESC")


            val data_array = mutableListOf<data>()
            if (cursor!!.moveToFirst()) {
                do {
                    val address = cursor.getString(cursor.getColumnIndexOrThrow("address"))

                    val id = cursor.getInt(cursor.getColumnIndexOrThrow("_id"))
                    val body = cursor.getString(cursor.getColumnIndexOrThrow("body"))
                    fun getTime(): String {
                        val msg_time =
                            cursor.getString(cursor.getColumnIndexOrThrow("date")).toDouble()
                        val now = System.currentTimeMillis()
                        val diff = now - msg_time
                        val days = diff / (1000 * 3600 * 24)
                        val hours = days * 24
                        if (days < 1) {
                            return "${hours.toInt()} h"

                        } else {
                            return "${days.toInt()} days"
                        }
                    }
                    data_array.add(data(body, getTime(), address, id))
                } while (cursor!!.moveToNext())
            }
            val recyclerview: RecyclerView = findViewById<RecyclerView>(R.id.recived_msg_list)
            recyclerview.layoutManager = LinearLayoutManager(this)
            recyclerview.adapter = adapter(data_array, this)


        }
    }
}
