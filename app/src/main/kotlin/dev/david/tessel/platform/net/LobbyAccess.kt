package dev.david.tessel.platform.net

import dev.david.tessel.core.net.Wire
import java.security.SecureRandom
import java.util.UUID

internal data class NearbyInvite(val room:String,val pin:String) {
    fun encode()="$room:$pin"
    companion object {
        fun read(value:String):NearbyInvite? {
            val room=value.substringBefore(':')
            val pin=value.substringAfter(':',"")
            if(room.length!=12 || room.any{it !in "0123456789abcdef"} || !LobbyAccess.validPin(pin))return null
            return NearbyInvite(room,pin)
        }
    }
}

internal object LobbyAccess {
    private val random=SecureRandom()
    fun newPin()=random.nextInt(1_000_000).toString().padStart(6,'0')
    fun id()=UUID.randomUUID().toString().replace("-","")
    fun validPin(pin:String)=pin.length==6 && pin.all{it in '0'..'9'}
    fun title(value:String,limit:Int)=value.replace('|',' ').filterNot{it.isISOControl()}.trim().take(limit)
    fun advertisement(host:String,name:String,id:String)=
        "${title(host,18)}|76|$id|${title(name,32)}"
    fun found(endpoint:String,advertisement:String):FoundGame?{
        val fields=advertisement.split('|')
        if(fields.size!=4 || fields[1]!="76" || fields[2].isBlank())return null
        return FoundGame(endpoint,fields[0],fields[2],fields[3])
    }
    // Both message types are valid pre-match payloads on the frozen relay.
    fun proof(pin:String):ByteArray {
        require(validPin(pin))
        val b=Wire.buffer(18)
        Wire.begin(b,Wire.LOBBY_SYNC)
        b.putInt(0x50494e32);b.put(pin.toByteArray(Charsets.US_ASCII))
        return Wire.finish(b)
    }
    fun readProof(bytes:ByteArray):String?{
        if(Wire.typeOf(bytes)!=Wire.LOBBY_SYNC || bytes.size!=14 || Wire.open(bytes).int!=0x50494e32)return null
        return bytes.copyOfRange(8,14).toString(Charsets.US_ASCII).takeIf(::validPin)
    }
    fun challenge(wrong:Boolean):ByteArray{
        val b=Wire.buffer(9);Wire.begin(b,Wire.LOBBY_STATUS);b.putInt(0x50494e32);b.put(if(wrong)1 else 0)
        return Wire.finish(b)
    }
    fun isChallenge(bytes:ByteArray)=Wire.typeOf(bytes)==Wire.LOBBY_STATUS && bytes.size==9 && Wire.open(bytes).int==0x50494e32
}
