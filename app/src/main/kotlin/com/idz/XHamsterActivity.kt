package com.idz

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import java.util.Locale

/** Displays the provider's own page/player; does not extract, decrypt, or save its protected streams. */
class XHamsterActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var pageColumn: LinearLayout
    private lateinit var webView: WebView
    private var customVideoView: View? = null
    private var customVideoCallback: WebChromeClient.CustomViewCallback? = null
    private var previousSystemUiVisibility = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AdultAccess.isGranted(this) || !DownloadPreferences.showXhamsterHomeFeed(this)) {
            Toast.makeText(this, "Enable Adult consent and xHamster Home feed in Settings first", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        buildPage()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customVideoView != null) hideCustomVideoView()
                else if (webView.canGoBack()) webView.goBack()
                else finish()
            }
        })

        if (savedInstanceState == null) {
            webView.loadUrl(XHamsterWebPolicy.HOME_URL)
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    private fun buildPage() {
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        pageColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setBackgroundColor(Color.rgb(28, 28, 30))
        }
        toolbar.addView(Button(this).apply {
            text = "Back"
            setOnClickListener { if (webView.canGoBack()) webView.goBack() else finish() }
        })
        toolbar.addView(TextView(this).apply {
            text = "xHamster · provider website"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(dp(8), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        toolbar.addView(Button(this).apply {
            text = "Reload"
            setOnClickListener { webView.reload() }
        })
        toolbar.addView(Button(this).apply {
            text = "Browser"
            setOnClickListener {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webView.url ?: XHamsterWebPolicy.HOME_URL))) }
                    .onFailure { Toast.makeText(this@XHamsterActivity, "No browser app is available", Toast.LENGTH_SHORT).show() }
            }
        })
        pageColumn.addView(toolbar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.safeBrowsingEnabled = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = XHamsterWebPolicy.client(this@XHamsterActivity)
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (customVideoView != null) {
                        callback.onCustomViewHidden()
                        return
                    }
                    customVideoView = view
                    customVideoCallback = callback
                    previousSystemUiVisibility = window.decorView.systemUiVisibility
                    window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                    pageColumn.visibility = View.GONE
                    root.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                }

                override fun onHideCustomView() {
                    hideCustomVideoView()
                }
            }
        }
        pageColumn.addView(webView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(pageColumn, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
    }

    private fun hideCustomVideoView() {
        customVideoView?.let { root.removeView(it) }
        customVideoView = null
        pageColumn.visibility = View.VISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.decorView.systemUiVisibility = previousSystemUiVisibility
        customVideoCallback?.onCustomViewHidden()
        customVideoCallback = null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::webView.isInitialized) webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (customVideoView != null) hideCustomVideoView()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

internal object XHamsterWebPolicy {
    const val HOME_URL = "https://xhamster.com/"

    private val providerDomains = setOf("xhamster.com", "xhamster.one", "xhamster.desi")

    private fun isProviderPage(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return false
        return providerDomains.any { host == it || host.endsWith(".$it") }
    }

    fun createInlineWebView(context: Context): WebView? {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull() ?: return null
        return WebView(activity).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.safeBrowsingEnabled = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = client(activity)
            webChromeClient = WebChromeClient()
            loadUrl(HOME_URL)
        }
    }

    fun client(activity: Activity): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame || isProviderPage(request.url.toString())) return false
            return runCatching {
                activity.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                true
            }.getOrDefault(true)
        }
    }
}
