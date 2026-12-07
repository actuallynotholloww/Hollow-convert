package com.hollowshote.htmlviewer

import androidx.activity.ComponentActivity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import androidx.webkit.WebViewAssetLoader
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var status: TextView
    private var projectRoot: DocumentFile? = null
    private var loader: WebViewAssetLoader? = null

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            projectRoot = DocumentFile.fromTreeUri(this, uri)
            status.text = "Folder selected. Choose the HTML entry file."
            pickFile.launch(arrayOf("text/html", "application/xhtml+xml"))
        }
    }
    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val root = projectRoot
            if (root != null) {
                val name = queryName(uri) ?: "index.html"
                loadProject(name)
            } else loadStandalone(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        setupWebView()
        val incoming = intent?.data
        if (incoming != null && intent.action == Intent.ACTION_VIEW) loadStandalone(incoming)
        else status.text = "Open an HTML file or choose a project folder."
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(6, 3, 6, 3); setBackgroundColor(0xFFF3F4F6.toInt()) }
        val title = TextView(this).apply { text = "HTML Viewer"; textSize = 18f; setTextColor(0xFF202124.toInt()); setPadding(8,0,4,0) }
        val file = Button(this).apply { text = "File"; setOnClickListener { projectRoot = null; pickFile.launch(arrayOf("text/html","application/xhtml+xml")) } }
        val folder = Button(this).apply { text = "Folder"; setOnClickListener { pickFolder.launch(null) } }
        bar.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); bar.addView(file); bar.addView(folder)
        status = TextView(this).apply { textSize = 11f; setTextColor(Color.DKGRAY); setPadding(10,5,10,5); setBackgroundColor(0xFFF3F4F6.toInt()) }
        web = WebView(this)
        root.addView(bar); root.addView(status); root.addView(web, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
    }

    @Suppress("SetJavaScriptEnabled")
    private fun setupWebView() {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                status.text = "JS ${m.messageLevel()}: ${m.message()} (line ${m.lineNumber()})"
                return true
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? =
                request?.url?.let { loader?.shouldInterceptRequest(it) }
            override fun onPageFinished(view: WebView?, url: String?) { status.text = url?.substringAfterLast("/") ?: "Ready" }
            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) status.text = "Load error: ${error?.description}"
            }
        }
    }

    private fun loadProject(path: String) {
        val root = projectRoot ?: return
        val safe = normalize(path)
        loader = WebViewAssetLoader.Builder().setDomain("appassets.androidplatform.net")
            .addPathHandler("/project/", ProjectHandler(root, contentResolver)).build()
        web.loadUrl("https://appassets.androidplatform.net/project/" + safe.split("/").joinToString("/") { Uri.encode(it) })
    }

    private fun loadStandalone(uri: Uri) {
        projectRoot = null; loader = null
        try {
            val html = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("Cannot read document")
            val base = uri.toString().substringBeforeLast('/', "") + "/"
            web.loadDataWithBaseURL(base, html, "text/html", "UTF-8", null)
            status.text = "JavaScript enabled · standalone HTML"
        } catch (e: Exception) { status.text = "Open failed: ${e.message}" }
    }

    private fun queryName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }
    private fun normalize(s: String): String {
        val parts = ArrayDeque<String>()
        s.replace('\\','/').split('/').forEach { when(it) { "", "." -> Unit; ".." -> if(parts.isNotEmpty()) parts.removeLast(); else -> parts.addLast(it) } }
        return parts.joinToString("/")
    }
    override fun onBackPressed() { if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed() }

    private class ProjectHandler(private val root: DocumentFile, private val resolver: android.content.ContentResolver) : WebViewAssetLoader.PathHandler {
        override fun handle(path: String): WebResourceResponse? {
            val segments = path.replace('\\','/').split('/').filter { it.isNotBlank() && it != "." }
            if (segments.any { it == ".." }) return null
            var file = root
            for (part in segments) file = file.findFile(part) ?: return null
            if (!file.isFile) return null
            val stream = try { resolver.openInputStream(file.uri) } catch (_: Exception) { null } ?: return null
            val ext = (file.name ?: path).substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mime = when(ext) {
                "html","htm" -> "text/html"; "js","mjs" -> "text/javascript"; "css" -> "text/css"
                "json","map" -> "application/json"; "svg" -> "image/svg+xml"; "wasm" -> "application/wasm"
                "png" -> "image/png"; "jpg","jpeg" -> "image/jpeg"; "gif" -> "image/gif"; "webp" -> "image/webp"
                "woff" -> "font/woff"; "woff2" -> "font/woff2"; "ttf" -> "font/ttf"; "otf" -> "font/otf"
                "mp3" -> "audio/mpeg"; "wav" -> "audio/wav"; "mp4" -> "video/mp4"; "webm" -> "video/webm"
                "txt" -> "text/plain"; else -> "application/octet-stream"
            }
            return WebResourceResponse(mime, null, stream)
        }
    }
}