package com.multilogin.app

import android.app.AlarmManager
import android.app.AlertDialog
import android.app.DownloadManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Process
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.OutputStream

class WebActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private lateinit var addr: EditText
    private lateinit var findRow: LinearLayout
    private lateinit var findInput: EditText
    private lateinit var progress: ProgressBar
    private lateinit var mobileBtn: Button
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var accId: String = ""
    private var startUrl: String = ""
    private var mobileMode: Boolean = false
    private var bgActive: Boolean = false
    private var mutedOn: Boolean = false

    private val filePicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = fileCallback ?: return@registerForActivityResult
        fileCallback = null
        var uris: Array<Uri>? = null
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            val clip = data.clipData
            if (clip != null && clip.itemCount > 0) {
                uris = Array(clip.itemCount) { clip.getItemAt(it).uri }
            } else if (data.data != null) {
                uris = arrayOf(data.data!!)
            }
        }
        cb.onReceiveValue(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        accId = intent.getStringExtra("id").orEmpty()
        val accName = intent.getStringExtra("name").orEmpty()
        startUrl = intent.getStringExtra("url").orEmpty()
        mobileMode = intent.getBooleanExtra("mobile", false)
        bgActive = intent.getBooleanExtra("bgActive", false)
        if (accId.isBlank() || startUrl.isBlank()) {
            finish()
            return
        }

        // Folder data WebView hanya bisa diset sekali per proses. Activity ini
        // jalan di proses :web; bila proses itu masih terikat akun lain, mulai
        // ulang prosesnya lalu buka lagi akun yang diminta.
        try {
            WebView.setDataDirectorySuffix(accId)
        } catch (_: Exception) {
            restartProcess()
            return
        }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(2))
        }
        fun barButton(text: String, widthDp: Int = 42, onClick: () -> Unit): Button {
            val b = Button(this, null, android.R.attr.borderlessButtonStyle)
            b.text = text
            b.textSize = 13f
            b.setOnClickListener { onClick() }
            b.layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(42))
            bar.addView(b)
            return b
        }
        barButton("<") { if (::web.isInitialized && web.canGoBack()) web.goBack() }
        barButton(">") { if (::web.isInitialized && web.canGoForward()) web.goForward() }
        barButton("R") { if (::web.isInitialized) web.reload() }
        barButton("H") { if (::web.isInitialized) web.loadUrl(startUrl) }

        addr = EditText(this).apply {
            hint = accName.ifEmpty { "Alamat situs" }
            setSingleLine(true)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                    loadAddress(text.toString())
                    true
                } else false
            }
        }
        bar.addView(addr)
        root.addView(bar)

        val bar2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), 0, dp(4), dp(2))
        }
        fun bar2Button(text: String, onClick: () -> Unit): Button {
            val b = Button(this, null, android.R.attr.borderlessButtonStyle)
            b.text = text
            b.textSize = 11f
            b.isAllCaps = false
            b.setOnClickListener { onClick() }
            b.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38))
            bar2.addView(b)
            return b
        }
        bar2Button("Cari") { toggleFind() }
        bar2Button("Bisukan") { toggleMute() }
        bar2Button("Salin URL") { copyUrl() }
        bar2Button("Eksternal") { openExternal() }
        bar2Button("Unduhan") { showDownloads() }
        bar2Button("Screenshot") { takeScreenshot() }
        mobileBtn = bar2Button(if (mobileMode) "Desktop" else "Mobile") { toggleMobileMode() }
        root.addView(bar2)

        findRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(dp(8), dp(2), dp(8), dp(4))
        }
        findInput = EditText(this).apply {
            hint = "Cari di halaman"
            setSingleLine(true)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                    doFind()
                    true
                } else false
            }
        }
        findRow.addView(findInput)
        val findGo = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Cari"
            setOnClickListener { doFind() }
        }
        findRow.addView(findGo)
        val findClose = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Tutup"
            setOnClickListener {
                findRow.visibility = View.GONE
                if (::web.isInitialized) web.clearMatches()
            }
        }
        findRow.addView(findClose)
        root.addView(findRow)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            visibility = View.GONE
            max = 100
        }
        root.addView(progress)

        web = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        root.addView(web)
        setContentView(root)

        configureWebView()
        web.loadUrl(startUrl)
    }

    private fun loadAddress(raw: String) {
        var url = raw.trim()
        if (url.isEmpty()) return
        if (!url.startsWith("https://") && !url.startsWith("http://")) url = "https://$url"
        if (url.length <= 10) {
            Toast.makeText(this, "Alamat tidak valid.", Toast.LENGTH_SHORT).show()
            return
        }
        if (::web.isInitialized) web.loadUrl(url)
    }

    private fun currentUrl(): String =
        if (::web.isInitialized && !web.url.isNullOrBlank()) web.url!! else startUrl

    private fun toggleFind() {
        val show = findRow.visibility != View.VISIBLE
        findRow.visibility = if (show) View.VISIBLE else View.GONE
        if (show) findInput.requestFocus() else if (::web.isInitialized) web.clearMatches()
    }

    private fun doFind() {
        val q = findInput.text.toString()
        if (q.isEmpty() || !::web.isInitialized) return
        web.findAllAsync(q)
    }

    private fun toggleMute() {
        if (!::web.isInitialized) return
        mutedOn = !mutedOn
        web.evaluateJavascript(
            "document.querySelectorAll('video,audio').forEach(function(e){ e.muted = $mutedOn; });", null
        )
        Toast.makeText(this, if (mutedOn) "Suara halaman dimatikan." else "Suara halaman dinyalakan.", Toast.LENGTH_SHORT).show()
    }

    private fun copyUrl() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("URL", currentUrl()))
        Toast.makeText(this, "Alamat halaman disalin.", Toast.LENGTH_SHORT).show()
    }

    private fun openExternal() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl())))
        } catch (_: Exception) {
            Toast.makeText(this, "Tidak ada browser eksternal.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showDownloads() {
        val lines = mutableListOf<String>()
        try {
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val cursor = dm.query(DownloadManager.Query().setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL or DownloadManager.STATUS_RUNNING or DownloadManager.STATUS_PAUSED))
            cursor?.use {
                while (it.moveToNext() && lines.size < 30) {
                    val title = it.getString(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE))
                    val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val label = when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> "selesai"
                        DownloadManager.STATUS_RUNNING -> "berjalan"
                        else -> "jeda"
                    }
                    lines.add("$title — $label")
                }
            }
        } catch (_: Exception) {
        }
        val msg = if (lines.isEmpty()) "Belum ada unduhan yang tercatat di Download Manager."
        else lines.joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle("Unduhan")
            .setMessage(msg)
            .setPositiveButton("Tutup", null)
            .show()
    }

    private fun takeScreenshot() {
        if (!::web.isInitialized) return
        try {
            val bmp = Bitmap.createBitmap(web.width, web.height, Bitmap.Config.ARGB_8888)
            web.draw(Canvas(bmp))
            val name = "multilogin-${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MultiLogin")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("insert gagal")
            val out: OutputStream = contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("output tidak bisa dibuka")
            out.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            Toast.makeText(this, "Screenshot tersimpan di Pictures/MultiLogin/$name", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Screenshot gagal: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun toggleMobileMode() {
        mobileMode = !mobileMode
        // Simpan per akun supaya kunjungan berikut konsisten.
        try {
            val list = Store.load(this)
            val idx = list.indexOfFirst { it.id == accId }
            if (idx >= 0) {
                list[idx] = list[idx].copy(mobile = mobileMode)
                Store.save(this, list)
            }
        } catch (_: Exception) {
        }
        mobileBtn.text = if (mobileMode) "Desktop" else "Mobile"
        if (!::web.isInitialized) return
        web.settings.userAgentString = uaString()
        web.reload()
        Toast.makeText(
            this,
            if (mobileMode) "Mode Mobile: halaman dimuat ulang sebagai tampilan HP." else "Mode Desktop: halaman dimuat ulang sebagai tampilan PC.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun uaString(): String =
        if (mobileMode) UA_MOBILE
        else web.settings.userAgentString.replace(Regex("\\s*MultiLoginAndroid/1\\.\\d+\\s*\$"), "") + " MultiLoginAndroid/1.0"

    private fun restartProcess() {
        try {
            val relaunch = Intent(this, WebActivity::class.java).apply {
                putExtras(intent)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val pi = PendingIntent.getActivity(
                this, 0, relaunch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 400, pi)
        } catch (_: Exception) {
        }
        Process.killProcess(Process.myPid())
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun configureWebView() {
        val s: WebSettings = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        // Blokir autoplay bila disetel (default). Matikan = video boleh jalan sendiri.
        s.mediaPlaybackRequiresUserGesture = Settings.blockAutoplay(this)
        s.allowContentAccess = true
        s.allowFileAccess = true
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.userAgentString = uaString()

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (::addr.isInitialized && !addr.isFocused) url?.let { addr.setText(it) }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                // Mode hemat: jeda video yang tidak terlihat di layar.
                if (Settings.powerSaver(this@WebActivity) && !bgActive) {
                    view?.evaluateJavascript(MEDIA_PAUSE_SCRIPT, null)
                }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: WebChromeClient.FileChooserParams?
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = filePathCallback
                val intent = fileChooserParams?.createIntent()
                    ?: Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
                try {
                    filePicker.launch(intent)
                } catch (_: Exception) {
                    fileCallback = null
                    return false
                }
                return true
            }
        }
        web.setDownloadListener(DownloadListener { url, userAgent, _, mimeType, _ ->
            try {
                val req = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    addRequestHeader("User-Agent", userAgent)
                    setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        android.webkit.URLUtil.guessFileName(url, null, mimeType)
                    )
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                }
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(req)
                Toast.makeText(this@WebActivity, "Mengunduh...", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized && Settings.powerSaver(this)) {
            try { web.onResume() } catch (_: Exception) {}
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            CookieManager.getInstance().flush()
        } catch (_: Exception) {
        }
        // Mode hemat: jeda timer/render WebView saat ditinggal, kecuali akun latar.
        if (::web.isInitialized && Settings.powerSaver(this) && !bgActive) {
            try { web.onPause() } catch (_: Exception) {}
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            try {
                web.stopLoading()
                web.destroy()
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }

    companion object {
        private const val UA_MOBILE =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Mobile Safari/537.36"
        private const val MEDIA_PAUSE_SCRIPT =
            "(() => { if (window.__mlMedia) return; window.__mlMedia = 1;" +
            " setInterval(() => { try {" +
            " document.querySelectorAll('video').forEach(v => {" +
            " const r = v.getBoundingClientRect();" +
            " const vis = r.width > 0 && r.bottom > 0 && r.top < innerHeight && r.right > 0 && r.left < innerWidth;" +
            " if (!vis && !v.paused) v.pause();" +
            " }); } catch (e) {} }, 4000); })();"
    }
}
