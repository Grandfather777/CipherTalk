package com.example.massageapp

import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class myListner(val context: Context): unknownListner {
    val db=getDB(context).getDB()

    override fun onDelivered(messageId: String, u_id: String) {
        CoroutineScope(Dispatchers.Main).launch{

            Toast.makeText(context, "delivered :$u_id, m_id:$messageId", Toast.LENGTH_LONG).show()
            CoroutineScope(Dispatchers.IO).launch {
                    db.storedmassages().updateDeliveryStatus(messageId.toLong(), true)
            }
            val intent= Intent("DELIVERED").putExtra("messageId",messageId.toLong())
            context.sendBroadcast(intent)
            Log.d("tost", "tost triggered")
        }

    }


}