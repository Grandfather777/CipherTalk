package com.example.massageapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.PersistableBundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.whispersystems.libsignal.SignalProtocolAddress

data class contactData(var address: String = "", var name: String = "")

class saved_contacts : AppCompatActivity() {
    lateinit var reciver: BroadcastReceiver
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.saved_contacts)
        val shairedpref = getSharedPreferences("contacts", MODE_PRIVATE)
        val contactlist = shairedpref.all
        val shairedpref_name = getSharedPreferences("contact_names", MODE_PRIVATE)


        val dataList = mutableListOf<contactData>()
        for (i in contactlist.keys) {
            val name = shairedpref_name.getString(i, "")
            dataList.add(contactData(i, name!!.let {
                if (it == "") {
                    "No name found"
                } else {
                    it
                }
            }))
        }
       val visibility=findViewById<TextView>(R.id.frame_layout_contactsview)
        if (dataList.isEmpty()) {
            visibility.visibility = View.VISIBLE}else{
            visibility.visibility = View.GONE
        }
          reciver=object: BroadcastReceiver(){
            override fun onReceive(context: Context?, intent: Intent?) {
                visibility.visibility = View.VISIBLE
            }
        }


        val recyclerview = findViewById<RecyclerView>(R.id.contact_list)
        recyclerview.layoutManager = LinearLayoutManager(this)
        recyclerview.adapter = contact_list_adapter(dataList, this)

    }

    override fun onStart() {
        super.onStart()
        registerReceiver(reciver, IntentFilter("no contacts"),RECEIVER_EXPORTED)
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(reciver)
    }

}

class contact_list_adapter(val data: MutableList<contactData>, val context: Context) :
    RecyclerView.Adapter<contact_list_adapter.ViewHolder>() {
    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name = view.findViewById<TextView>(R.id.contact_name)
        val delete_btn = view.findViewById<Button>(R.id.delete_contact)
        val address = view.findViewById<TextView>(R.id.contact_address)

    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.name.text = data[position].name
        holder.address.text = data[position].address
        val intent =
            Intent(context, chat_chatwal::class.java).putExtra("address", data[position].address)
                .putExtra("name", data[position].name.let {
                    if (it == "No name found") {
                        ""
                    } else {
                        it
                    }
                })
        holder.itemView.setOnClickListener {
            context.startActivity(intent)
        }
        holder.delete_btn.setOnClickListener {
            suspend fun delete() {
                val shairedpref = context.getSharedPreferences("contacts", Context.MODE_PRIVATE)
                val shairedpref_name =
                    context.getSharedPreferences("contact_names", Context.MODE_PRIVATE)
                shairedpref.edit { remove(data[position].address) }
                shairedpref_name.edit { remove(data[position].address) }
                val db = getDB(context).getDB()
                db.storedmassages().delete_massage_all(data[position].address)
                db.SessionKey().delete_sessions(SignalProtocolAddress(data[position].address, 1).toString())
                db.identitykeypublic_otherparty().delete(SignalProtocolAddress(data[position].address, 1).toString())
                data.removeAt(position)
                withContext(Dispatchers.Main){notifyItemRemoved(position)}
                if(data.size==0){
                    context.sendBroadcast(Intent("no contacts"))
                }

            }
            androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle("Are you sure ?")
                .setPositiveButton("Yes") { cancel, which -> CoroutineScope(Dispatchers.IO).launch {delete()} }
                .setNegativeButton("No") { cancel, which -> cancel.dismiss() }
                .show()





        }


    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(context).inflate(R.layout.contact_view, parent, false)
        return ViewHolder(view)
    }

    override fun getItemCount(): Int {
        return data.size

    }


}