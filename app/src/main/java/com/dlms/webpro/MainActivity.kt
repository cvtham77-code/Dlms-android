package com.dlms.webpro

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    private lateinit var ytWebView: WebView
    private lateinit var dlmsWebView: WebView
    private lateinit var toggleBtn: Button
    private var isMiniMode = false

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
            Toast.makeText(this, "Audio YouTube terhubung ke DLMS!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun dpToPx(dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics
        ).toInt()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0b1018"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // 1. WebView Atas: YouTube Mobile
        ytWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1.1f
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                userAgentString = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
            }
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            loadUrl("https://youtube.com")
        }

        // 2. Tombol Bar Pengubah Ukuran Layar YouTube (Penuh <-> Mini 3.5 cm)
        toggleBtn = Button(this).apply {
            text = "▼ Perkecil YouTube (Mini-Player 3.5 cm)"
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#174e76"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(36f)
            )
            setOnClickListener {
                isMiniMode = !isMiniMode
                if (isMiniMode) {
                    // Tinggi sekitar 3.5 cm (165dp) dari kiri ke kanan
                    ytWebView.layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dpToPx(165f)
                    )
                    text = "▲ Perbesar YouTube (Cari & Scroll Lagu)"
                } else {
                    ytWebView.layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0,
                        1.1f
                    )
                    text = "▼ Perkecil YouTube (Mini-Player 3.5 cm)"
                }
            }
        }

        // 3. WebView Bawah: Panel DLMS Pro
        dlmsWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1.0f
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = true
            }
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.grant(request.resources)
                }
            }
            addJavascriptInterface(object {
                @JavascriptInterface
                fun startYouTubeAudio() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val mpManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        captureLauncher.launch(mpManager.createScreenCaptureIntent())
                    } else {
                        runOnUiThread {
                            Toast.makeText(this@MainActivity, "Butuh minimal Android 10", Toast.LENGTH_LONG).show()
                        }
                    }
                }

                @JavascriptInterface
                fun stopYouTubeAudio() {
                    stopService(Intent(this@MainActivity, AudioCaptureService::class.java))
                }
            }, "AndroidDLMS")
            loadUrl("file:///android_asset/index.html")
        }

        rootLayout.addView(ytWebView)
        rootLayout.addView(toggleBtn)
        rootLayout.addView(dlmsWebView)
        setContentView(rootLayout)

        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)

        AudioCaptureService.onAudioChunk = { b64 ->
            runOnUiThread {
                dlmsWebView.evaluateJavascript("if(window.receiveYouTubePCM) window.receiveYouTubePCM('$b64');", null)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (ytWebView.canGoBack()) {
            ytWebView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
