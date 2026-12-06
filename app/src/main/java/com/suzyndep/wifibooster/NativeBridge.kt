package com.suzyndep.wifibooster

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.*
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class NativeBridge(private val activity: Activity, private val web: WebView) {
 private val app = activity.applicationContext
 private val wifi = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
 private val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
 private val pool = Executors.newSingleThreadExecutor()
 private val running = AtomicBoolean(false)
 @Volatile private var pendingCallback: ConnectivityManager.NetworkCallback? = null
 fun shutdown() { try { pendingCallback?.let { cm.unregisterNetworkCallback(it) } } catch (_: Exception) {}; pool.shutdownNow() }
 private fun permitted() = activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
 @JavascriptInterface fun hasLocationPermission() = permitted()
 @JavascriptInterface fun requestLocationPermission() { activity.runOnUiThread { if (Build.VERSION.SDK_INT >= 33) activity.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES),100) else activity.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),100) } }
 @Suppress("DEPRECATION") @JavascriptInterface fun getWifiInfo(): String {
  val o=JSONObject()
  try {
   val n=cm.activeNetwork; val c=if(n!=null) cm.getNetworkCapabilities(n) else null; val on=c?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true
   o.put("connected",on).put("internetValidated",c?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true).put("locationPermission",permitted())
   if(!on) return o.toString()
   val i=wifi.connectionInfo; val ss=i?.ssid?.removeSurrounding("\""); o.put("ssid",if(ss.isNullOrBlank()||ss==WifiManager.UNKNOWN_SSID) JSONObject.NULL else ss)
   val b=i?.bssid; o.put("bssid",if(b.isNullOrBlank()||b=="02:00:00:00:00:00") JSONObject.NULL else b)
   val r=i?.rssi?:-127; o.put("rssi",if(r<=-127||r>0) JSONObject.NULL else r)
   val f=i?.frequency?:-1; o.put("frequencyMhz",if(f>0) f else JSONObject.NULL).put("band",when { f<1->JSONObject.NULL; f<3000->"2.4 GHz"; f<5925->"5 GHz"; else->"6 GHz" }).put("channel",if(f>0) channelOf(f) else JSONObject.NULL)
   o.put("linkSpeedMbps",if((i?.linkSpeed?:-1)>0)i!!.linkSpeed else JSONObject.NULL)
   val lp=if(n!=null)cm.getLinkProperties(n) else null
   o.put("ip",lp?.linkAddresses?.map{it.address}?.firstOrNull{it is Inet4Address}?.hostAddress?:JSONObject.NULL)
   o.put("gateway",lp?.routes?.firstOrNull{it.isDefaultRoute&&it.gateway is Inet4Address}?.gateway?.hostAddress?:JSONObject.NULL)
   val dns=JSONArray(); lp?.dnsServers?.forEach{dns.put(it.hostAddress)}; o.put("dns",dns)
  } catch(e:Exception){o.put("error",e.message?:"Gagal membaca info WiFi")}; return o.toString()
 }
 private fun channelOf(f:Int)=when { f==2484->14; f in 2412..2472->(f-2407)/5; f in 5160..5885->(f-5000)/5; f>=5955->(f-5950)/5; else->-1 }
 @Suppress("DEPRECATION") @JavascriptInterface fun scanWifi() {
  if(!permitted()){ emit("onScan",JSONObject().put("error","Izin lokasi belum diberikan. Tekan Izinkan lalu pindai ulang.")); return }
  pool.execute {
   try {
    val started=wifi.startScan(); Thread.sleep(1800)
    val arr=JSONArray(); val results=wifi.scanResults
    results.sortedByDescending{it.level}.take(60).forEach { s ->
     val caps=s.capabilities?:""; val sec=when { caps.contains("WPA3")->"WPA3"; caps.contains("WPA2")->"WPA2"; caps.contains("WPA")->"WPA/WPA2"; caps.contains("WEP")->"WEP"; else->"Terbuka" }
     val freq=s.frequency; arr.put(JSONObject().put("ssid",s.SSID.ifBlank{"(Hidden network)"}).put("bssid",s.BSSID).put("rssi",s.level).put("frequency",freq).put("band",if(freq<3000)"2.4 GHz" else if(freq<5925)"5 GHz" else "6 GHz").put("channel",channelOf(freq)).put("security",sec).put("capabilities",caps))
    }
    emit("onScan",JSONObject().put("networks",arr).put("count",arr.length()).put("scanStarted",started).put("note",if(!started)"Android membatasi pemindaian; hasil mungkin berasal dari cache." else "Hasil pemindaian perangkat."))
   } catch(e:Exception){emit("onScan",JSONObject().put("error",e.message?:"Pemindaian gagal"))}
  }
 }
 @JavascriptInterface fun connectWifi(ssid:String,password:String,open:Boolean) {
  if(Build.VERSION.SDK_INT<29){emit("onConnect",JSONObject().put("error","Fitur membutuhkan Android 10+"));return}
  if(ssid.isBlank()||ssid.length>32||password.length>63){emit("onConnect",JSONObject().put("error","Nama WiFi atau password tidak valid"));return}
  try {
   val b=WifiNetworkSpecifier.Builder().setSsid(ssid)
   if(!open){if(password.length<8){emit("onConnect",JSONObject().put("error","Password WPA minimal 8 karakter"));return}; b.setWpa2Passphrase(password)}
   val req=NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(b.build()).build()
   pendingCallback?.let{try{cm.unregisterNetworkCallback(it)}catch(_:Exception){}}
   val cb=object:ConnectivityManager.NetworkCallback(){ override fun onAvailable(network:Network){emit("onConnect",JSONObject().put("success",true).put("message","Permintaan koneksi disetujui Android. Periksa ikon WiFi.")); try{cm.bindProcessToNetwork(network)}catch(_:Exception){} }; override fun onUnavailable(){emit("onConnect",JSONObject().put("error","Permintaan koneksi tidak tersedia atau ditolak."))}; override fun onLost(network:Network){emit("onConnect",JSONObject().put("message","Koneksi jaringan terputus."))} }
   pendingCallback=cb; cm.requestNetwork(req,cb)
   emit("onConnect",JSONObject().put("pending",true).put("message","Konfirmasi koneksi akan muncul dari Android."))
  }catch(e:Exception){emit("onConnect",JSONObject().put("error",e.message?:"Tidak dapat meminta koneksi"))}
 }
 @JavascriptInterface fun startLatencyTest(host:String,port:Int,count:Int){
  if(!Regex("^[A-Za-z0-9.-]{1,253}$").matches(host)||port !in 1..65535||count !in 1..30){emit("onLatency",JSONObject().put("error","Input tidak valid"));return}
  if(!running.compareAndSet(false,true)){emit("onLatency",JSONObject().put("error","Tes sedang berjalan"));return}
  pool.execute { val a=ArrayList<Double>(); var lost=0; try { for(k in 1..count){val t=System.nanoTime();try{Socket().use{it.connect(InetSocketAddress(host,port),1800)};a.add((System.nanoTime()-t)/1e6)}catch(_:Exception){lost++};emit("onLatencyProgress",JSONObject().put("done",k).put("total",count));Thread.sleep(120)}; val o=JSONObject().put("host",host).put("sent",count).put("lost",lost).put("lossPercent",lost*100.0/count); if(a.isNotEmpty()){var j=0.0;for(i in 1 until a.size)j+=kotlin.math.abs(a[i]-a[i-1]);o.put("minMs",a.minOrNull()).put("avgMs",a.average()).put("maxMs",a.maxOrNull()).put("jitterMs",if(a.size>1)j/(a.size-1)else 0.0)}else{o.put("avgMs",JSONObject.NULL).put("jitterMs",JSONObject.NULL)};emit("onLatency",o) }catch(_:Exception){}finally{running.set(false)} }
 }
 private fun emit(fn:String,o:JSONObject){web.post{web.evaluateJavascript("window.$fn && window.$fn($o)",null)}}
}
