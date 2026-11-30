package dev.david.tessel.platform.store

import android.content.SharedPreferences
import dev.david.tessel.core.balance.GameBalance.Playtest.Rooms
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.security.MessageDigest
import java.util.UUID

/** Install-local suggestions. A saved alias is exclusively a decision by this user. */
class LocalPlayers(private val prefs: SharedPreferences) {
    data class Person(val key: String, val label: String, val alias: String, val saved: Boolean, val blocked: Boolean, val seen: Long)
    private val salt = prefs.getString("salt", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("salt", it).commit() }
    private val rows = linkedMapOf<String, Person>()
    private val flow = MutableStateFlow<List<Person>>(emptyList())
    val people: StateFlow<List<Person>> = flow
    init {
        runCatching {
            val list = JSONArray(prefs.getString("rows","[]"))
            repeat(minOf(list.length(),Rooms.maxFriends*3)) { i ->
                val a = list.getJSONArray(i)
                rows[a.getString(0)] = Person(a.getString(0),a.getString(1),a.getString(2),a.getBoolean(3),a.getBoolean(4),a.getLong(5))
            }
        }
        publish()
    }
    fun key(id: Long, encounter: String, seat: Int): String {
        val subject = if(id != 0L) "install/$id" else "seat/$encounter/$seat"
        return MessageDigest.getInstance("SHA-256").digest("$salt/$subject".toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    }
    private fun publish(){ flow.value = rows.values.sortedByDescending { it.seen } }
    private fun persist() {
        val list=JSONArray()
        rows.values.forEach { p->list.put(JSONArray().put(p.key).put(p.label).put(p.alias).put(p.saved).put(p.blocked).put(p.seen)) }
        prefs.edit().putString("rows",list.toString()).apply()
        publish()
    }
    // Guests cannot authenticate roster names. Collapse repeated suggestions only; never
    // infer that a new peer owns an existing saved alias or is a verified account friend.
    @Synchronized fun recentSeat(encounter:String,seat:Int,label:String){
        val name=displayName(label,"Player")
        val id=key(0,encounter,seat)
        if(id !in rows && rows.values.any{it.label==name})return
        met(id,label)
    }
    @Synchronized fun met(key: String,label: String) {
        if(label.isBlank() || rows[key]?.blocked==true)return
        if(key !in rows && rows.size>=Rooms.maxFriends*3){
            val oldest=rows.values.filter{!it.saved&&!it.blocked}.minByOrNull{it.seen}?:return
            rows.remove(oldest.key)
        }
        val name=displayName(label,"Player")
        val old=rows[key]
        rows[key]=old?.copy(label=name,seen=System.currentTimeMillis())?:Person(key,name,"",false,false,System.currentTimeMillis())
        persist()
    }
    @Synchronized fun save(key:String,alias:String):Boolean {
        val p=rows[key]?:return false
        if(p.blocked||!p.saved&&rows.values.count{it.saved}>=Rooms.maxFriends)return false
        rows[key]=p.copy(saved=true,alias=displayName(alias,p.label));persist();return true
    }
    @Synchronized fun remove(key:String){ rows.remove(key);persist() }
    @Synchronized fun block(key:String){rows[key]?.let{rows[key]=it.copy(saved=false,blocked=true,alias="");persist()}}
}
