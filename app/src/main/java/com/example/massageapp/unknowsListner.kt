package com.example.massageapp

interface unknownListner{
    fun onSent(id:String,hash:String){

    }
    fun onMessage(message:String?,id:String,hash:String,flags:String?){

    }
    fun onDelivered(messageId:String,u_id:String){

    }
}