package com.dlms.webpro

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.util.Base64
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {
    private lateinit var ytWebView: WebView
    private lateinit var dlmsWebView: WebView
    private lateinit var toggleBtn: Button
    private var isMiniMode = false
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cachedAudioFile: File? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        val uris = if (result.resultCode == Activity.RESULT_OK && data != null) {
            data.data?.let { arrayOf(it) }
        } else null
        filePathCallback?.onReceiveValue(uris)
        filePathCallback = null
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

        ytWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1.05f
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
                    ytWebView.layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dpToPx(165f)
                    )
                    text = "▲ Perbesar YouTube (Cari & Scroll Video)"
                } else {
                    ytWebView.layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0,
                        1.05f
                    )
                    text = "▼ Perkecil YouTube (Mini-Player 3.5 cm)"
                }
            }
        }

        dlmsWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1.05f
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

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = filePathCallback
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "application/ogg"))
                    }
                    fileChooserLauncher.launch(Intent.createChooser(intent, "Pilih File Musik"))
                    return true
                }
            }
            addJavascriptInterface(object {
                @JavascriptInterface
                fun fetchYouTubeToCache(ytUrl: String) {
                    Thread {
                        try {
                            val apiUrl = URL("https://cobalt.tools")
                            val conn = (apiUrl.openConnection() as HttpURLConnection).apply {
                                requestMethod = "POST"
                                setRequestProperty("Accept", "application/json")
                                setRequestProperty("Content-Type", "application/json")
                                doOutput = true
                                connectTimeout = 15000
                                readTimeout = 20000
                            }
                            val payload = JSONObject().apply {
                                put("url", ytUrl)
                                put("downloadMode", "audio")
                                put("audioFormat", "mp3")
                            }.toString()
                            conn.outputStream.use { it.write(payload.toByteArray()) }

                            val respText = conn.inputStream.bufferedReader().readText()
                            val json = JSONObject(respText)
                            val streamUrl = json.optString("url", "")
                            if (streamUrl.isEmpty()) throw Exception("Link dibatasi server")

                            val outFile = File(cacheDir, "dlms_temp_audio.mp3")
                            URL(streamUrl).openStream().use { input ->
                                FileOutputStream(outFile).use { output -> input.copyTo(output) }
                            }
                            cachedAudioFile = outFile
                            val b64 = Base64.encodeToString(outFile.readBytes(), Base64.NO_WRAP)
                            runOnUiThread {
                                dlmsWebView.evaluateJavascript("window.onCacheAudioReady('$b64');", null)
                            }
                        } catch (e: Exception) {
                            runOnUiThread {
                                dlmsWebView.evaluateJavascript("window.onCacheAudioError('${e.message ?: "Gagal"}');", null)
                            }
                        }
                    }.start()
                }

                @JavascriptInterface
                fun saveCacheToDownload() {
                    val src = cachedAudioFile
                    if (src != null && src.exists()) {
                        val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        val dest = File(dlDir, "DLMS_${System.currentTimeMillis()}.mp3")
                        src.copyTo(dest, overwrite = true)
                        runOnUiThread {
                            Toast.makeText(this@MainActivity, "Tersimpan di Download: ${dest.name}", Toast.LENGTH_LONG).show()
                        }
                    }
                }

                @JavascriptInterface
                fun clearAppCache() {
                    cachedAudioFile?.delete()
                    cachedAudioFile = null
                }
            }, "AndroidDLMS")
            loadUrl("file:///android_asset/index.html")
        }

        rootLayout.addView(ytWebView)
        rootLayout.addView(toggleBtn)
        rootLayout.addView(dlmsWebView)
        setContentView(rootLayout)

        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
    }

    override fun onDestroy() {
        cachedAudioFile?.delete()
        super.onDestroy()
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
