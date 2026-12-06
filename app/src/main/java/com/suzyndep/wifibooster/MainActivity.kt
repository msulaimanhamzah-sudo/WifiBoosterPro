package com.suzyndep.wifibooster

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Host aplikasi: WebView untuk UI + NativeBridge untuk data Android asli.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var bridge: NativeBridge

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#000814")
        window.navigationBarColor = Color.parseColor("#000814")

        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#000814"))
        setContentView(web)

        with(web.settings) {
            javaScriptEnabled = true
            allowFileAccess = false      // file:///android_asset tetap bisa diakses
            allowContentAccess = false
            domStorageEnabled = true     // localStorage untuk riwayat
        }
        web.webViewClient = WebViewClient()

        bridge = NativeBridge(this, web)
        web.addJavascriptInterface(bridge, "Android")
        web.loadUrl("file:///android_asset/www/index.html")
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        web.post { web.evaluateJavascript("window.onPermissionResult && window.onPermissionResult()", null) }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        bridge.shutdown()
        web.destroy()
        super.onDestroy()
    }
}
