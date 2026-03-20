package com.example.massageapp

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class adapter(val list: List<data>,val context: Context): RecyclerView.Adapter<adapter.view_holder>(){
    class view_holder(val ItemView: View): RecyclerView.ViewHolder(ItemView){
        var body=ItemView.findViewById<TextView>(R.id.massage)
        var date=ItemView.findViewById<TextView>(R.id.date)
        var address=ItemView.findViewById<TextView>(R.id.address)

    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): view_holder {
        val view= LayoutInflater.from(context).inflate(R.layout.viewforrecyclerview,parent,false)
        return view_holder(view)
    }

    override fun onBindViewHolder(holder: view_holder, position: Int) {
        holder.body.text=list[position].body
        holder.address.text="from ${list[position].address}"
        holder.date.text=list[position].date


    }

    override fun getItemCount(): Int {
        return list.size
    }

}
