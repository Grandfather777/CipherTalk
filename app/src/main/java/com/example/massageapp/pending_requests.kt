package com.example.massageapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.whispersystems.libsignal.state.PreKeyBundle

class pending_requests: AppCompatActivity() {

    data class pendingrequest(val address: String, val massage: String)
    lateinit var reciver: BroadcastReceiver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.pending_requests)
        val pendingrequstslist=mutableListOf<pendingrequest>()
        val shairedpref= getSharedPreferences("newpersonedata",MODE_PRIVATE)
        val allrequsts=shairedpref.all
        for(i in allrequsts){
            val address=i.key
            val massage=i.value.toString()
            pendingrequstslist.add(pendingrequest(address,massage))

        }
        if(pendingrequstslist.size==0){
            findViewById<TextView>(R.id.no_request_window).visibility=View.VISIBLE
        }
        reciver=object: BroadcastReceiver(){
            override fun onReceive(context: Context?, intent: Intent?) {
                this@pending_requests.findViewById<TextView>(R.id.no_request_window).visibility=View.VISIBLE
            }
        }
        val recyclerview=findViewById<RecyclerView>(R.id.pending_requests_list)
        recyclerview.layoutManager=androidx.recyclerview.widget.LinearLayoutManager(this)
        recyclerview.adapter=pendingrequestsadapter(pendingrequstslist,this)


    }
    override fun onStart() {
        super.onStart()
        registerReceiver(reciver, IntentFilter("no pending requests"),RECEIVER_EXPORTED)}

    override fun onStop() {
        super.onStop()
        unregisterReceiver(reciver)
    }



}
class pendingrequestsadapter(val data: MutableList<pending_requests.pendingrequest>,val context: Context): RecyclerView.Adapter<pendingrequestsadapter.view_holder>(){
    val mainview= LayoutInflater.from(context).inflate(R.layout.activity_main,null)
    fun hiderecyclerview(data: MutableList<pending_requests.pendingrequest>){
        if(data.size==0){
            context.sendBroadcast(Intent("no pending requests"))

        }
    }
    class view_holder(val itemview: View): RecyclerView.ViewHolder(itemview){
        val address=itemview.findViewById<TextView>(R.id.address)
        val send=itemview.findViewById<Button>(R.id.send_secure_data)
        val reject=itemview.findViewById<Button>(R.id.reject)

    }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): view_holder {
        val view= LayoutInflater.from(context).inflate(R.layout.pendingrequestsview,parent,false)
        return view_holder(view)
    }

    override fun onBindViewHolder(holder: view_holder, position: Int) {
        holder.address.text=data[position].address
        lateinit var prekeybundle: PreKeyBundle
        val massage=data[position].massage
        val massageobject= massaging(context)
        holder.send.setOnClickListener { prekeybundle=massaging.prekeybundleconveter().decode(massage)
            CoroutineScope(Dispatchers.IO).launch{
            massageobject.createsession(prekeybundle,data[position].address)
                data.removeAt(position)
                withContext(Dispatchers.Main){
                    notifyItemRemoved(position)
                    hiderecyclerview(data)
                }
                 }
            context.getSharedPreferences("newpersonedata",Context.MODE_PRIVATE).edit().remove(data[position].address).apply()


        }
        holder.reject.setOnClickListener {
            data.removeAt(position)
            notifyItemRemoved(position)
            hiderecyclerview(data)
            context.getSharedPreferences("newpersonedata",Context.MODE_PRIVATE).edit().remove(data[position].address).apply()
        }

    }

    override fun getItemCount(): Int {
        return data.size

    }
}