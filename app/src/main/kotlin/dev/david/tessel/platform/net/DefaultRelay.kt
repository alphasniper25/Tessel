package dev.david.tessel.platform.net

/** Owner-provided DNS endpoint. Use normal platform CA and hostname verification
 * so renewal of the trusted HTTPS certificate does not require an app update.
 * No insecure downgrade or fallback to the previous IP. */
internal object DefaultRelay{
    const val URL="https://tessel.keko.win/tessel"
    const val PIN=""
    fun isPinnedDefault(address:String,pin:String)=address==URL&&
        RelayCertificate.normalize(PIN)?.let{it==RelayCertificate.normalize(pin)}==true
}
