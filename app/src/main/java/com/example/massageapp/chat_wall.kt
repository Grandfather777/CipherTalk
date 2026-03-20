package com.example.massageapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.setPadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.core.graphics.toColorInt

class chat_chatwal() : AppCompatActivity() {

    var data: MutableList<messsagedata>? = null

    lateinit var recyclerview: RecyclerView
    lateinit var address: String
    lateinit var name: String
    lateinit var adapter: adapterchatwall


    suspend fun refresh() {

        lateinit var data: List<messsagedata>
        if (adapter.data.size != 0) {
            val last_msg_id = adapter.data[adapter.data.size - 1].timeStamp
            data = getDB(this@chat_chatwal).getDB().storedmassages()
                .obtainmassages_furure_msg(address, last_msg_id!!)!!
        } else {
            data = getDB(this@chat_chatwal).getDB().storedmassages()
                .obtainmassages_furure_msg(address, -1)!!
        }

        val new_datasize = data.size
        val adapterprevioslastindex = (adapter.data.size - 1).let {
            if (it < 0) {
                0
            } else {
                it
            }
        }
        adapter.data.addAll(data)
        withContext(Dispatchers.Main){

            Toast.makeText(this@chat_chatwal,"notified",Toast.LENGTH_SHORT).show()



            adapter.notifyItemRangeInserted(adapterprevioslastindex+1,new_datasize)
            recyclerview.scrollToPosition(adapter.data.size - 1)


        }




    }
    fun markDelivered(messageId:Long){
        val data=adapter.data
        val message=data.find { it.timeStamp==messageId }
        val position=data.indexOf(message)
        message?.deliveryStatus=true
        if(position<0){
            return
        }
        adapter.notifyItemChanged(position,"DELIVERED")
    }


    val reciver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if(intent?.action=="DELIVERED"){
                markDelivered(intent.getLongExtra("messageId",-1))
            }
            val shairerpref = context!!.getSharedPreferences("test", MODE_PRIVATE)
            val int = shairerpref.getInt("test", 0)

            Toast.makeText(context, int.toString(), Toast.LENGTH_SHORT).show()
            CoroutineScope(Dispatchers.IO).launch { refresh() }


            shairerpref.edit().putInt("test", int + 1).apply()


        }

    }
    class popup_Mode(val instance: chat_chatwal) {
        val modeView = LayoutInflater.from(instance).inflate(R.layout.transfer_mode_selection, null)
        lateinit var workingMode: String

    fun showPopup_modeSelection():popup_Mode{
        val mode_btn = instance.findViewById<ImageView>(R.id.transferMode)
        val popupWindow = PopupWindow(
            modeView,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        )
        popupWindow.isOutsideTouchable = true

        mode_btn.setOnClickListener { view ->
            modeView.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)

            val x = 0
            val y = -(modeView.measuredHeight + view.height + 30)
            if (popupWindow.isShowing) {
                popupWindow.dismiss()
            }
            popupWindow.showAsDropDown(mode_btn, x, y)
        }
        return this
    }

        val prefarances=instance.getSharedPreferences("transferMode",MODE_PRIVATE)
        val transferMode=prefarances.getString("transferMode","Internet")
    fun changeModeIcons():popup_Mode{
        val fromInternet=modeView.findViewById<TextView>(R.id.fromInternet)
        val fromGSM=modeView.findViewById<TextView>(R.id.fromGSM)
        val modeSelection=instance.findViewById<ImageView>(R.id.transferMode)
        val popup_modeselection_textView_layout_internet=modeView.findViewById<LinearLayout>(R.id.popup_modeselection_textView_layout_colour_internet)
        val popup_modeselection_textView_layout_GSM=modeView.findViewById<LinearLayout>(R.id.popup_modeselection_textView_layout_colour_GSM)
        if(transferMode=="Internet"){
            modeSelection.setImageResource(R.drawable.internet_icon)
            popup_modeselection_textView_layout_internet.setBackgroundResource(R.drawable.popupmodemenu_layout_background)
            popup_modeselection_textView_layout_GSM.setBackground(null)
            workingMode="Internet"
        }else{
            modeSelection.setImageResource(R.drawable.sms_email)
            popup_modeselection_textView_layout_internet.setBackground(null)
            popup_modeselection_textView_layout_GSM.setBackgroundResource(R.drawable.popupmodemenu_layout_background)
            workingMode="GSM"
        }
        fromInternet.setOnClickListener {
            modeSelection.setImageResource(R.drawable.internet_icon)
            popup_modeselection_textView_layout_internet.setBackgroundResource(R.drawable.popupmodemenu_layout_background)
            popup_modeselection_textView_layout_GSM.setBackground(null)
            prefarances.edit().putString("transferMode","Internet").apply()
            workingMode="Internet"
        }
        fromGSM.setOnClickListener { modeSelection.setImageResource(R.drawable.sms_email)
            popup_modeselection_textView_layout_internet.setBackground(null)
        popup_modeselection_textView_layout_GSM.setBackgroundResource(R.drawable.popupmodemenu_layout_background)
        prefarances.edit().putString("transferMode","GSM").apply()
        workingMode="GSM"}
        return this
    }
    }



    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.chat_wall)
        val popum_mode_selection=popup_Mode(this)
            .showPopup_modeSelection()
            .changeModeIcons()
        val root = findViewById<View>(android.R.id.content)
        val address_textview = findViewById<TextView>(R.id.address_chatwall)
        val container = findViewById<View>(R.id.constrainlayout_2)

        ViewCompat.setWindowInsetsAnimationCallback(
            root,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: List<WindowInsetsAnimationCompat>
                ): WindowInsetsCompat {
                    val imeHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                    container.translationY = -imeHeight.toFloat() // move smoothly with keyboard
                    return insets
                }
            })
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val statusbarhight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            view.setPadding(0, statusbarhight, 0, 0)
            return@setOnApplyWindowInsetsListener insets
        }
        address = intent.getStringExtra("address")!!
        name = intent.getStringExtra("name")!!

        address_textview.text = name.let {
            if (it == "") {
                "You're in line with ${address}"
            } else {
                "You're in line with $name ($address)"
            }
        }


        recyclerview = findViewById<RecyclerView>(R.id.chatList)
        val inputbar = findViewById<TextView>(R.id.inputMessage)
        val sendbtn = findViewById<ImageView>(R.id.sendBtn)
        var lockstate = false
        suspend fun loadMore(timeStamp: Long, load: Int) {

            val data = getDB(this@chat_chatwal).getDB().storedmassages()
                .obtainmassages_desc(address, load, timeStamp)!!.reversed()
            adapter.data.addAll(0, data)
            withContext(Dispatchers.Main) {
                adapter.notifyItemRangeInserted(0, data.size)
                lockstate = false
            }
        }
        recyclerview.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val layoutManager = recyclerView.layoutManager as LinearLayoutManager
                val firstVisible = layoutManager.findFirstVisibleItemPosition()
                if (firstVisible == 0 && !lockstate) {
                    lockstate = true
                    CoroutineScope(Dispatchers.IO).launch {
                        loadMore(adapter.data[0].timeStamp!!, 20)
                    }

                }


            }
        })




        CoroutineScope(Dispatchers.IO).launch {

            if (address != null) {
                data = getDB(this@chat_chatwal).getDB().storedmassages()
                    .obtainmassages_first(address!!, 20)!!.reversed()!!.toMutableList()


            }

            if (data != null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@chat_chatwal, "size = ${data!!.size}", Toast.LENGTH_LONG)
                        .show()
                }
                withContext(Dispatchers.Main) {
                    adapter = adapterchatwall(data!!, this@chat_chatwal)
                    recyclerview.adapter = adapter
                    recyclerview.layoutManager = LinearLayoutManager(this@chat_chatwal)
                    recyclerview.scrollToPosition(data!!.size - 1)
                    Toast.makeText(this@chat_chatwal, "database accessed", Toast.LENGTH_LONG).show()
                }
            }
        }
        sendbtn.setOnClickListener {

            val massage = inputbar.text.toString()
            if (massage.isNotEmpty()) {
                val myaddress = getSharedPreferences("my_address", MODE_PRIVATE).getString(
                    "my_address",
                    "0000000000"
                )

                val my_name =
                    getSharedPreferences("contact_names", MODE_PRIVATE).getString(myaddress, "")
                fun getCurrentTimeFormattedOld(): String {
                    val date = Date()
                    val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
                    return formatter.format(date)
                }
                val timeStamp= timeHolder.getTime()
                CoroutineScope(Dispatchers.IO).launch {
                    val db = getDB(this@chat_chatwal).getDB()

                    db.storedmassages()
                        .enter_massages(messsagedata(massage_fromme = massage, address = address, time = getCurrentTimeFormattedOld(), timeStamp = timeStamp, deliveryStatus = false))
                    refresh()
                }



                sendBroadcast(
                    Intent("send").putExtra("massage", massage).putExtra("number", address).putExtra("workingMode",popum_mode_selection.workingMode)
                        .putExtra("name", my_name)
                        .putExtra("timeStamp",timeStamp)
                )
                Log.d("transfer mode", popum_mode_selection.workingMode)
            }
        }

    }

    override fun onStart() {
        super.onStart()
        registerReceiver(reciver, IntentFilter().apply{
            addAction("DELIVERED")
            addAction("massagefrommainactivity")
        }, RECEIVER_EXPORTED)
    }


    override fun onStop() {
        super.onStop()
        unregisterReceiver(reciver)
    }

}

class adapterchatwall(val data: MutableList<messsagedata>, val context: Context) :
    RecyclerView.Adapter<adapterchatwall.viewHolder>() {

    class viewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val massage = itemView.findViewById<TextView>(R.id.recived_massages_wall)
        val linearlayout = itemView.findViewById<LinearLayout>(R.id.linearLayout)
        val time=itemView.findViewById<TextView>(R.id.time)
        val deliveryStatus=itemView.findViewById<ImageView>(R.id.deliveryStatus)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): viewHolder {
        val layout =
            LayoutInflater.from(context)
                .inflate(R.layout.recived_massages_recyclerview, parent, false)
        return viewHolder(layout)
    }

    fun fromMe(holder: viewHolder,position:Int){
        holder.linearlayout.gravity = Gravity.END
        holder.massage.text = data[position].massage_fromme
        holder.deliveryStatus.visibility=View.VISIBLE
        if(data[position].deliveryStatus?:false){
            holder.deliveryStatus.setColorFilter("#34B7F1".toColorInt())
        }else{
            holder.deliveryStatus.setColorFilter(Color.GRAY)
        }

    }
    fun toMe(holder: viewHolder,position:Int){
        holder.linearlayout.gravity = Gravity.START
        holder.massage.text = data[position].massage_tome
        holder.deliveryStatus.visibility=View.INVISIBLE


    }

    override fun onBindViewHolder(holder: viewHolder, position: Int) {
        val max_wid = context.resources.displayMetrics.widthPixels * 1/2
        holder.massage.maxWidth = max_wid
        val state = data[position].massage_tome.let {
            if (it == null) {
                "fromme"
            } else {

                "tome"
            }
        }
        if (state == "fromme") {
            fromMe(holder,position)

        } else {
            toMe(holder,position)

        }
        holder.time.text=data[position].time

    }
    override fun onBindViewHolder(holder: viewHolder, position: Int, payloads: MutableList<Any>) {
        if(payloads.isNotEmpty()){
            for(i in payloads){
                when(i){
                    "DELIVERED"->holder.deliveryStatus.setColorFilter("#34B7F1".toColorInt())
                }
            }
        }else{
            super.onBindViewHolder(holder, position, payloads)
        }

    }


    override fun getItemCount(): Int {
        return data.size
    }

}