package com.example.massageapp

import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.util.Base64
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory
import org.whispersystems.libsignal.IdentityKeyPair
import org.whispersystems.libsignal.SignalProtocolAddress
import org.whispersystems.libsignal.state.PreKeyRecord
import org.whispersystems.libsignal.state.SessionRecord
import org.whispersystems.libsignal.state.SignedPreKeyRecord
import java.security.KeyPair
import java.security.SecureRandom
import javax.crypto.KeyGenerator


import kotlin.jvm.java


//preKeys------------------------------
@Entity(tableName = "PreKeys")
data class PreKeyEntity(
        @PrimaryKey val preKeyId:Int,
        val record: ByteArray
        )
@Entity(tableName = "Sessions")
data class SessionKeyEntity(
        @PrimaryKey val Sessionaddress: String,
        val record: ByteArray
)
@Entity(tableName = "SignedPreKey")
data class SignedPreKeyEntity(
        @PrimaryKey val id: Int,
        val record: ByteArray
)
@Entity(tableName = "Identity_keys")
data class IdentityKey(
        @PrimaryKey  val localRegId:Int,
        val IdentityKeyPair: ByteArray
)
@Entity(tableName = "storedmassages")
data class messsagedata(
        @PrimaryKey(autoGenerate = true) val msgid:Int=0,
       val address: String,
        val time: String?=null,
       val massage_tome: String?=null,
       val massage_fromme: String?=null,
        val timeStamp: Long?=null,
        var deliveryStatus: Boolean?=null
)

@Entity(tableName = "identitykeypublic_otherparty")
data class identitykeypublic_otherparty(
        @PrimaryKey val address:String,
       val key: ByteArray)

@Dao
interface preKeys{
        @Insert(onConflict = OnConflictStrategy.REPLACE)
        fun enter_prekeys(prekeys: PreKeyEntity)

        @Query("SELECT*FROM PreKeys WHERE preKeyId=:id")
        fun load_prekeys(id:Int): PreKeyEntity?

        @Query("DELETE FROM PreKeys WHERE preKeyId=:id")
        fun delete_prekeys(id:Int)
        @Query("DELETE FROM PreKeys")
        fun delete_all_prekeys()

        @Query("SELECT preKeyId FROM PreKeys")
        fun getIdList():List<Int>

        @Query("SELECT COUNT(*) FROM PreKeys")
        fun getcount():Int




}
@Dao
interface Sessions{
        @Insert(onConflict = OnConflictStrategy.REPLACE)
        fun enter_sessions(session: SessionKeyEntity)

        @Query("SELECT*FROM Sessions WHERE Sessionaddress=:sessionAdd")
        fun load_sessions(sessionAdd: String): SessionKeyEntity?

        @Query("DELETE FROM Sessions WHERE Sessionaddress=:sessionAdd")
        fun delete_sessions(sessionAdd: String)



}
@Dao
interface signedPreKeys{
        @Insert(onConflict = OnConflictStrategy.REPLACE)
        fun enter_S_prekeys(S_prekeys: SignedPreKeyEntity)

        @Query("SELECT*FROM SignedPreKey WHERE id=:id")
        fun load_prekeys(id:Int): SignedPreKeyEntity?

        @Query("DELETE FROM SignedPreKey WHERE id=:id")
        fun delete_prekeys(id:Int)
}
@Dao
interface IdentityKeys{
        @Insert
        fun enter_Id_Keys(Id_keys: IdentityKey)

        @Query("SELECT*FROM Identity_keys WHERE localRegId=:id")
        fun load_Idkeys(id:Int): IdentityKey?

        @Query("DELETE FROM Identity_keys WHERE localRegId=:id")
         fun delete_Idkeys(id:Int)

}
@Dao
interface managemassages{
        @Insert
        fun enter_massages(massages: messsagedata)
        @Query("SELECT*FROM storedmassages WHERE address=:address AND timeStamp<:timeStamp ORDER BY timeStamp DESC LIMIT :count")
        fun obtainmassages_desc(address: String,count:Int,timeStamp: Long): List<messsagedata>?
        @Query("SELECT*FROM storedmassages WHERE address=:address ORDER BY timeStamp DESC LIMIT :load")
        fun obtainmassages_first(address: String,load:Int): List<messsagedata>?
        @Query("SELECT*FROM storedmassages WHERE address=:address AND timeStamp>:timeStamp ORDER BY timeStamp ASC")
        fun obtainmassages_furure_msg(address: String, timeStamp: Long): List<messsagedata>?
        @Query("DELETE FROM storedmassages WHERE msgid=:id")
        fun delete_massage(id: Int)
        @Query("DELETE FROM storedmassages WHERE address=:address")
        fun delete_massage_all(address:String)
        @Query("SELECT*FROM storedmassages WHERE address=:address ORDER BY timeStamp ASC LIMIT 1 ")
        fun getMaxmessageId(address:String):messsagedata?
        @Query("SELECT COUNT(*) FROM storedmassages")
        fun getcount():Int
        @Query("UPDATE storedmassages SET deliveryStatus=:status WHERE timeStamp=:id")
        fun updateDeliveryStatus(id: Long, status:Boolean)




}
@Dao
interface identitykeypublic_ptherparty{
        @Insert(onConflict = OnConflictStrategy.REPLACE)
        fun save(informations: identitykeypublic_otherparty)

        @Query("SELECT*FROM identitykeypublic_otherparty WHERE address=:address")
        fun load(address: String): identitykeypublic_otherparty?

        @Update
        fun update(informations: identitykeypublic_otherparty)
        @Query("DELETE FROM identitykeypublic_otherparty WHERE address=:address")
        fun delete(address: String)


}
@Database(entities = [PreKeyEntity::class,SessionKeyEntity::class,SignedPreKeyEntity::class,IdentityKey::class,messsagedata::class,identitykeypublic_otherparty::class],version=1)
abstract class secure_db: RoomDatabase(){
        abstract fun PreKey(): preKeys
        abstract fun SessionKey(): Sessions
        abstract fun signedPreKeys():signedPreKeys
        abstract fun IdentityKeys():IdentityKeys

        abstract fun storedmassages():managemassages
        abstract fun identitykeypublic_otherparty():identitykeypublic_ptherparty
}

class getDB(val context: Context){
        fun getDB(): secure_db{
        val shairedPrf=context.getSharedPreferences("DBkeyEncrypted",MODE_PRIVATE)
        val sub_securedata=shairedPrf.getString("DBkeyEncrypted",null)
        var key: ByteArray?=null
        if(sub_securedata==null){
                val random= SecureRandom()
                key= ByteArray(256)
                random.nextBytes(key)
                val bundle=encryptOrDecrypt(key,getOrCreateKey(),"Encrypt")
                val securedata=bundle!!
                shairedPrf.edit().putString("DBkeyEncrypted", Base64.encodeToString(securedata, 
Base64.DEFAULT






)).apply()

        }else{
                val securedata= Base64.decode(sub_securedata, 
Base64.DEFAULT






)
                key=encryptOrDecrypt(securedata,getOrCreateKey(),"Decrypt")!!
        }



        SQLiteDatabase.loadLibs(context)

        val passphrase: ByteArray= net.sqlcipher.database.SQLiteDatabase.getBytes(Base64.encodeToString(key, 
Base64.DEFAULT






).toCharArray())

        val factory= SupportFactory(passphrase)
        val db = Room.databaseBuilder(
                context,
                secure_db::class.java,
                "secure_db.db"
        ).openHelperFactory(factory).build()
        return db

}

}

