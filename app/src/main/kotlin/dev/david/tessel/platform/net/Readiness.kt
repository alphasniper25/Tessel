package dev.david.tessel.platform.net

import android.Manifest
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

/** Active route, not a radio switch. Private VPN/LAN routes need not be internet-validated. */
enum class InternetReadiness(val canAttempt:Boolean,val detail:String){
    OFFLINE(false,"No active network. Turn on Wi-Fi or mobile data, then connect to a network."),
    CAPTIVE(true,"Wi-Fi sign-in required. Open network settings and complete the sign-in."),
    UNVALIDATED(true,"Network has no verified internet. Check Wi-Fi/mobile data or the private VPN."),
    READY(true,"Network available"),
    UNKNOWN(true,"Network status unavailable. Try connecting to verify the server.");
    companion object{
        fun classify(hasRoute:Boolean,validated:Boolean,captive:Boolean)=when{
            !hasRoute->OFFLINE
            captive->CAPTIVE
            validated->READY
            else->UNVALIDATED
        }
    }
}

/** What has to be true on this phone before it can find another one. */
object Readiness {
    fun internet(context:Context):InternetReadiness=runCatching{
        val cm=context.getSystemService(ConnectivityManager::class.java)?:return@runCatching InternetReadiness.UNKNOWN
        val network=cm.activeNetwork?:return@runCatching InternetReadiness.OFFLINE
        val caps=cm.getNetworkCapabilities(network)?:return@runCatching InternetReadiness.UNKNOWN
        InternetReadiness.classify(true,caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))
    }.getOrDefault(InternetReadiness.UNKNOWN)

    /** Runtime permissions Nearby Connections needs on this Android version. */
    fun permissions(): Array<String> {
        val list = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            list += Manifest.permission.BLUETOOTH_SCAN
            list += Manifest.permission.BLUETOOTH_ADVERTISE
            list += Manifest.permission.BLUETOOTH_CONNECT
        }
        if (Build.VERSION.SDK_INT >= 33) list += Manifest.permission.NEARBY_WIFI_DEVICES
        if (Build.VERSION.SDK_INT <= 32) {
            list += Manifest.permission.ACCESS_COARSE_LOCATION
            list += Manifest.permission.ACCESS_FINE_LOCATION
        }
        // Only enforced for the Wi-Fi LAN medium on Android 17 and later.
        if (Build.VERSION.SDK_INT >= 37) list += "android.permission.ACCESS_LOCAL_NETWORK"
        return list.toTypedArray()
    }

    fun missingPermissions(context: Context): List<String> =
        permissions().filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }

    fun playServices(context: Context): Boolean =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    fun bluetoothOn(context: Context): Boolean = runCatching{
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    }.getOrDefault(false)

    fun wifiOn(context: Context): Boolean =
        context.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == true

    /** Older Android versions only discover nearby devices with location switched on. */
    fun locationOk(context: Context): Boolean {
        if (Build.VERSION.SDK_INT > 32) return true
        val lm = context.getSystemService(LocationManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled else lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }
}
