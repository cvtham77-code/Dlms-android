package com.dlms.webpro

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, AudioCaptureService::class.java).apply {
                putExtra("RESULT_CODE", result.resultCode)
                putExtra("DATA", result.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            Toast.makeText(this, "Penangkap Audio GoTube Aktif!", Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        webView = WebView(this)
        setContentView(webView)

        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.grant(request.resources)
            }
        }

        AudioCaptureService.onAudioChunk = { b64 ->
            runOnUiThread {
                webView.evaluateJavascript("if(window.receiveGoTubePCM) window.receiveGoTubePCM('$b64');", null)
            }
        }

        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun startGoTubeCapture() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val mpManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    captureLauncher.launch(mpManager.createScreenCaptureIntent())
                } else {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "Fitur ini butuh minimal Android 10", Toast.LENGTH_LONG).show()
                    }
                }
            }

            @JavascriptInterface
            fun stopGoTubeCapture() {
                stopService(Intent(this@MainActivity, AudioCaptureService::class.java))
            }
        }, "AndroidDLMS")

        webView.loadUrl("file:///android_asset/index.html")
    }
}
