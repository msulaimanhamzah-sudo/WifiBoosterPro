package com.suzyndep.wifibooster

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Jembatan JavaScript <-> Android. Semua nilai diambil dari API sistem asli.
 * Nilai yang tidak bisa dibaca dikembalikan sebagai null (UI menampilkan "Tidak tersedia").
 */
class NativeBridge(private val activity: Activity, private val web: WebView) {

    private val wifi = activity.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val cm = activity.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val pool = Executors.newSingleThreadExecutor()
    private val testRunning = AtomicBoolean(false)

    fun shutdown() = pool.shutdownNow()

    // ---------------- Izin ----------------

    @JavascriptInterface
    fun hasLocationPermission(): Boolean =
        activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @JavascriptInterface
    fun requestLocationPermission() {
        activity.runOnUiThread {
            activity.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
        }
    }

    // ---------------- Info WiFi ----------------

    @Suppress("DEPRECATION")
    @JavascriptInterface
    fun getWifiInfo(): String {
        val o = JSONObject()
        try {
            val net = cm.activeNetwork
            val caps = if (net != null) cm.getNetworkCapabilities(net) else null
            val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            o.put("connected", onWifi)
            o.put("internetValidated", caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
            o.put("locationPermission", hasLocationPermission())
            if (!onWifi) return o.toString()

            val info = wifi.connectionInfo
            val ssid = info?.ssid?.removeSurrounding("\"")
            o.put("ssid", if (ssid == null || ssid == WifiManager.UNKNOWN_SSID) JSONObject.NULL else ssid)

            val bssid = info?.bssid
            o.put("bssid", if (bssid == null || bssid == "02:00:00:00:00:00") JSONObject.NULL else bssid)

            val rssi = info?.rssi ?: -127
            o.put("rssi", if (rssi <= -127 || rssi > 0) JSONObject.NULL else rssi)

            val freq = info?.frequency ?: -1
            if (freq > 0) {
                o.put("frequencyMhz", freq)
                o.put("band", when { freq < 3000 -> "2.4 GHz"; freq < 5925 -> "5 GHz"; else -> "6 GHz" })
                o.put("channel", channelOf(freq))
            } else {
                o.put("frequencyMhz", JSONObject.NULL); o.put("band", JSONObject.NULL); o.put("channel", JSONObject.NULL)
            }

            val link = info?.linkSpeed ?: -1
            o.put("linkSpeedMbps", if (link > 0) link else JSONObject.NULL)

            // Alamat IP, gateway, DNS dari LinkProperties
            val lp = if (net != null) cm.getLinkProperties(net) else null
            val ip = lp?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address }?.hostAddress
            o.put("ip", ip ?: JSONObject.NULL)
            val gw = lp?.routes?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress
            o.put("gateway", gw ?: JSONObject.NULL)
            val dns = JSONArray()
            lp?.dnsServers?.forEach { dns.put(it.hostAddress) }
            o.put("dns", dns)

            // Jenis keamanan baru dibaca lewat hasil pemindaian (tahap berikutnya)
            o.put("security", JSONObject.NULL)
        } catch (e: Exception) {
            o.put("error", e.message ?: e.javaClass.simpleName)
        }
        return o.toString()
    }

    private fun channelOf(f: Int): Int = when {
        f == 2484 -> 14
        f in 2412..2472 -> (f - 2407) / 5
        f in 5160..5885 -> (f - 5000) / 5
        f >= 5955 -> (f - 5950) / 5
        else -> -1
    }

    // ---------------- Tes latensi (TCP connect, nilai nyata) ----------------

    /** Hasil dikirim ke window.onLatency(json) / window.onLatencyProgress(json). */
    @JavascriptInterface
    fun startLatencyTest(host: String, port: Int, count: Int) {
        if (!Regex("^[A-Za-z0-9.-]{1,253}$").matches(host) || port !in 1..65535 || count !in 1..30) {
            emit("onLatency", JSONObject().put("error", "Input tidak valid"))
            return
        }
        if (!testRunning.compareAndSet(false, true)) {
            emit("onLatency", JSONObject().put("error", "Tes sedang berjalan"))
            return
        }
        pool.execute {
            val rtts = ArrayList<Double>()
            var lost = 0
            try {
                for (i in 1..count) {
                    val t0 = System.nanoTime()
                    try {
                        Socket().use { s -> s.connect(InetSocketAddress(host, port), 2000) }
                        rtts.add((System.nanoTime() - t0) / 1_000_000.0)
                    } catch (e: Exception) {
                        lost++
                    }
                    emit("onLatencyProgress", JSONObject().put("done", i).put("total", count))
                    Thread.sleep(150)
                }
                val r = JSONObject().put("host", host).put("port", port).put("sent", count).put("lost", lost)
                    .put("lossPercent", lost * 100.0 / count)
                if (rtts.isNotEmpty()) {
                    var jit = 0.0
                    for (k in 1 until rtts.size) jit += Math.abs(rtts[k] - rtts[k - 1])
                    r.put("minMs", rtts.minOrNull()).put("avgMs", rtts.average()).put("maxMs", rtts.maxOrNull())
                    r.put("jitterMs", if (rtts.size > 1) jit / (rtts.size - 1) else 0.0)
                } else {
                    r.put("minMs", JSONObject.NULL).put("avgMs", JSONObject.NULL)
                        .put("maxMs", JSONObject.NULL).put("jitterMs", JSONObject.NULL)
                }
                emit("onLatency", r)
            } catch (e: InterruptedException) {
                // aplikasi ditutup
            } finally {
                testRunning.set(false)
            }
        }
    }

    private fun emit(fn: String, json: JSONObject) {
        web.post { web.evaluateJavascript("window.$fn && window.$fn($json)", null) }
    }
}
