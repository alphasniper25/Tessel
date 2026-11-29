package dev.david.tessel.platform.net

/** Public certificate identity supplied by the owner after a successful test.
 * No private key, passwords or automatic insecure downgrade. */
internal object DefaultRelay{
    const val URL="https://193.77.186.236/tessel"
    const val PIN="51:26:5B:B2:84:01:D1:D6:E8:2A:D6:71:7B:FE:CC:33:80:F2:DD:34:D4:89:50:E4:F2:33:C5:55:D0:34:BE:AE"
    fun isPinnedDefault(address:String,pin:String)=address==URL&&RelayCertificate.normalize(pin)==RelayCertificate.normalize(PIN)
}
