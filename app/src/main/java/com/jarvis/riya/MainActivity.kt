package com.jarvis.riya

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var tts: TextToSpeech? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        requestRuntimePermissions()
        ensureOverlayPermission()
        startOverlayServiceSafely()

        webView = findViewById(R.id.webView)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    request.grant(request.resources)
                }
            }
        }

        if (tts == null) {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val hiRes = tts?.isLanguageAvailable(Locale("hi", "IN")) ?: TextToSpeech.LANG_MISSING_DATA
                    tts?.language = if (hiRes >= TextToSpeech.LANG_AVAILABLE) {
                        Locale("hi", "IN")
                    } else {
                        Locale("en", "IN")
                    }
                }
            }
        }

        webView.addJavascriptInterface(object : Any() {
            @JavascriptInterface
            fun wakeRiya() {
                runOnUiThread {
                    triggerOverlayWake()
                }
            }

            @JavascriptInterface
            fun speakReply(text: String) {
                val clean = text.trim()
                if (clean.isEmpty()) return
                runOnUiThread {
                    if (clean.lowercase(Locale.ROOT).contains("riya")) {
                        triggerOverlayWake()
                    }
                    try {
                        val hasHindi = clean.any { it.code in 0x0900..0x097F }
                        tts?.language = if (hasHindi) Locale("hi", "IN") else Locale("en", "IN")
                        tts?.speak(
                            clean,
                            TextToSpeech.QUEUE_FLUSH,
                            null,
                            "riya_utt_${System.currentTimeMillis()}"
                        )
                    } catch (_: Exception) {
                    }
                }
            }
        }, "JarvisBridge")

        webView.loadUrl("http://127.0.0.1:8765")
    }

    private fun triggerOverlayWake() {
        try {
            val intent = Intent(this, RiyaOverlayService::class.java).apply {
                action = RiyaOverlayService.ACTION_WAKE_RIYA
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, intent)
            } else {
                startService(intent)
            }
        } catch (_: Exception) {
        }
    }

    private fun requestRuntimePermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1001)
        }
    }

    private fun ensureOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivityForResult(intent, 1002)
        }
    }

    private fun startOverlayServiceSafely() {
        val intent = Intent(this, RiyaOverlayService::class.java).apply {
            action = RiyaOverlayService.ACTION_HIDE_RIYA
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(this, intent)
        } else {
            startService(intent)
        }
    }

    override fun onDestroy() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        super.onDestroy()
    }
}
