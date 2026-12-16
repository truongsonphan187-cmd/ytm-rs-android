package dev.son.ytmmobile

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import android.webkit.*
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.view.*

class MusicWebActivity : ComponentActivity() {
    private lateinit var browser: WebView
    private lateinit var message: TextView
    private lateinit var send: Button
    private var navigation = 0

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(17,18,24))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val area = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(area.left,area.top,area.right,area.bottom)
            insets
        }
        val bar = LinearLayout(this)
        fun action(label: String, block: () -> Unit) = Button(this).apply {
            isAllCaps = false
            text = label
            textSize = 13f
            setOnClickListener { block() }
            bar.addView(this,LinearLayout.LayoutParams(0,-2,1f))
        }
        action("Đóng") { finish() }
        action("Trang chủ") { browser.loadUrl(MusicPage.HOME) }
        action("Đăng nhập") { browser.loadUrl(MusicPage.SIGN_IN) }
        root.addView(bar)
        message = TextView(this).apply { setPadding(20,8,20,12); setTextColor(Color.WHITE) }
        root.addView(message)
        browser = WebView(this)
        root.addView(browser,LinearLayout.LayoutParams(-1,0,1f))
        send = Button(this).apply {
            setText(R.string.import_songs)
            isAllCaps = false
            isEnabled = false
            setOnClickListener { capture() }
        }
        root.addView(send)
        setContentView(root)
        browser.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser,false)
        browser.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame || MusicPage.host(request.url.toString()) != null) return false
                message.setText(R.string.outside_music)
                return true
            }
            override fun onPageStarted(view: WebView, url: String?, icon: android.graphics.Bitmap?) {
                navigation++
                send.isEnabled = false
                send.setText(R.string.import_songs)
                val host = MusicPage.host(url)
                if (host == null) view.stopLoading()
                message.text = host ?: getString(R.string.page_error)
            }
            override fun onPageFinished(view: WebView, url: String?) {
                if (url != view.url) return
                send.isEnabled = MusicPage.host(url) == "music.youtube.com"
            }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) message.setText(R.string.page_error)
            }
        }
        onBackPressedDispatcher.addCallback(this) {
            if (browser.canGoBack()) browser.goBack() else finish()
        }
        browser.loadUrl(if (intent.getBooleanExtra("login",false)) MusicPage.SIGN_IN
            else MusicPage.radioUrl(intent.getStringExtra("seed")))
    }

    private fun capture(previous: String? = null, attempt: Int = 0) {
        if (MusicPage.host(browser.url) != "music.youtube.com") return
        send.isEnabled = false
        send.setText(R.string.reading_songs)
        val turn = navigation
        val page = browser.url
        browser.evaluateJavascript(MusicPage.READ) { raw ->
            if (isFinishing || isDestroyed || navigation != turn) return@evaluateJavascript
            if (browser.url != page) {
                resetButton()
                return@evaluateJavascript
            }
            val count = MusicPage.songs(raw.orEmpty()).size
            if ((count == 0 || previous != raw) && attempt < 8) {
                browser.postDelayed({
                    if (!isFinishing && !isDestroyed && turn == navigation) {
                        if (browser.url == page) capture(raw,attempt+1) else resetButton()
                    }
                },600)
            } else if (count == 0) {
                message.setText(R.string.no_songs)
                resetButton()
            } else {
                setResult(Activity.RESULT_OK, Intent().putExtra("songs",raw))
                finish()
            }
        }
    }

    private fun resetButton() {
        send.setText(R.string.import_songs)
        send.isEnabled = MusicPage.host(browser.url) == "music.youtube.com"
    }

    override fun onPause() {
        browser.onPause()
        super.onPause()
    }
    override fun onResume() {
        super.onResume()
        browser.onResume()
    }
    override fun onDestroy() {
        browser.stopLoading()
        (browser.parent as? LinearLayout)?.removeView(browser)
        browser.destroy()
        super.onDestroy()
    }
}
