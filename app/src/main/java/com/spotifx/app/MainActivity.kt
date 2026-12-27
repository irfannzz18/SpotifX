package com.spotifx.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.graphics.Color
import android.view.View
import androidx.core.view.WindowCompat
import android.os.Environment
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val requestCodeAudio = 412
    private val requestCodeLyrics = 413
    private lateinit var assetLoader: WebViewAssetLoader

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility = 0
        PlaybackService.start(this)

        assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web = WebView(this)
        web.setBackgroundColor(Color.BLACK)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = true
        web.addJavascriptInterface(WebAppBridge(), "NativeBridge")

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url
                if (!request.isForMainFrame) return false
                if (uri.host == "appassets.androidplatform.net") return false
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                    true
                } catch (_: Exception) {
                    true
                }
            }
        }

        web.webChromeClient = WebChromeClient()
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    inner class WebAppBridge {
        @JavascriptInterface
        fun status(): String = PlaybackService.instance?.statusJson()
            ?: JSONObject()
                .put("track", JSONObject.NULL)
                .put("queue", JSONArray())
                .put("index", 0)
                .put("state", "stopped")
                .put("paused", true)
                .put("error", "")
                .put("shuffle", false)
                .put("repeat", false)
                .put("position", 0)
                .put("duration", 0)
                .toString()

        @JavascriptInterface
        fun setQueue(json: String, index: Int) {
            runOnUiThread { PlaybackService.submitQueue(this@MainActivity, json, index) }
        }

        @JavascriptInterface
        fun control(action: String, value: String) {
            runOnUiThread { PlaybackService.instance?.control(action, value) }
        }

        @JavascriptInterface
        fun openTermux(): String {
            return try {
                val launch = packageManager.getLaunchIntentForPackage("com.termux")
                    ?: return "Termux is not installed. Install Termux first, then try again."
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
                "Opening Termux…"
            } catch (_: Exception) {
                "Couldn't open Termux. Check that it is installed."
            }
        }

        @JavascriptInterface
        fun search(query: String) {
            // Search is implemented by the shared HTML interface.
        }

        @JavascriptInterface
        fun pickLyricsFile() {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "text/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "application/octet-stream"))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivityForResult(intent, requestCodeLyrics)
            }
        }

        @JavascriptInterface
        fun pickFile() {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    )
                }
                startActivityForResult(intent, requestCodeAudio)
            }
        }

        @JavascriptInterface
        fun deleteOffline(uriValue: String) {
            val uri = runCatching { Uri.parse(uriValue) }.getOrNull() ?: return
            if (uri.scheme != "file") return
            val target = runCatching { File(uri.path ?: return).canonicalFile }.getOrNull() ?: return
            val root = runCatching { offlineDir().canonicalFile }.getOrNull() ?: return
            if (target.parentFile != root || !target.isFile) return
            target.delete()
            val prefs = getSharedPreferences("offline", MODE_PRIVATE)
            val key = prefs.all.entries.firstOrNull { it.value == target.name }?.key
            if (key != null) prefs.edit().remove(key).apply()
        }

        @JavascriptInterface
        fun clearOffline() {
            offlineDir().listFiles()?.forEach { it.delete() }
            getSharedPreferences("offline", MODE_PRIVATE).edit().clear().apply()
        }
    }

    private fun offlineDir(): File =
        File(getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir, "SpotifX").apply {
            mkdirs()
        }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        if (requestCode == requestCodeLyrics) {
            val uri = data.data ?: return
            val name = queryName(uri) ?: "Lyrics"
            val raw = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText().take(500_000)
                }
            }.getOrNull() ?: ""
            web.evaluateJavascript(
                "window.__lyricsFileLoaded && window.__lyricsFileLoaded(${JSONObject.quote(name)},${JSONObject.quote(raw)})",
                null
            )
            return
        }
        if (requestCode != requestCodeAudio) return

        val uris = mutableListOf<Uri>()
        data.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri)
        } ?: data.data?.let { uris.add(it) }

        val tracks = JSONArray()
        uris.forEach { uri ->
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                val name = queryName(uri) ?: "Audio file"
                tracks.put(
                    JSONObject()
                        .put("id", "local:$uri")
                        .put("uri", uri.toString())
                        .put("title", name)
                        .put("artist", "On this device")
                        .put("storage", "native")
                )
            } catch (_: Exception) {
                // Ignore files whose permissions cannot be persisted.
            }
        }
        web.evaluateJavascript(
            "window.__localTracks && window.__localTracks($tracks)",
            null
        )
    }

    private fun queryName(uri: Uri): String? =
        contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        web.evaluateJavascript(
            "window.__spotifxHandleBack ? window.__spotifxHandleBack() : false"
        ) { handled ->
            if (handled != "true") moveTaskToBack(true)
        }
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
