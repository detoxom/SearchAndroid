package com.searchbrowser.android.engine

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.searchbrowser.android.model.extractHost

interface WebViewCallbacks {
    fun onPageStarted(tabId: String, url: String)
    fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onProgressChanged(tabId: String, progress: Int)
    fun onTitleChanged(tabId: String, title: String)
    fun onAdBlocked(tabId: String)
    fun onElementZapped(tabId: String, host: String, selector: String)
    fun isAdBlockEnabledForHost(host: String): Boolean
    fun getHiddenSelectorsForHost(host: String): List<String>
    fun onCustomViewShow(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onCustomViewHide()
    fun onOpenNewTab(url: String)
}

class WebViewPool(
    private val context: Context,
    private val callbacks: WebViewCallbacks
) {
    private val pool = LinkedHashMap<String, WebView>()

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(
        tabId: String,
        isPrivate: Boolean,
        desktopMode: Boolean,
        darkWebPages: Boolean
    ): WebView {
        pool[tabId]?.let { existing ->
            applyDynamicSettings(existing, desktopMode, darkWebPages)
            return existing
        }

        val webView = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = !isPrivate
            settings.databaseEnabled = !isPrivate
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.setSupportMultipleWindows(false)
            settings.cacheMode = if (isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT

            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onElementZapped(host: String, selector: String) {
                        post { callbacks.onElementZapped(tabId, host, selector) }
                    }
                },
                "SearchAndroidBridge"
            )

            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                runCatching {
                    val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                    val request = DownloadManager.Request(Uri.parse(url)).apply {
                        setMimeType(mimeType)
                        addRequestHeader("User-Agent", userAgent)
                        setTitle(fileName)
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    dm.enqueue(request)
                    Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Unable to start download", Toast.LENGTH_SHORT).show()
                }
            }

            webViewClient = object : WebViewClient() {
                @Volatile
                private var currentPageHost: String = ""

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val uri = request.url
                    val scheme = uri.scheme?.lowercase() ?: return false
                    if (scheme == "http" || scheme == "https" || scheme == "about") {
                        return false
                    }
                    return runCatching {
                        val intent = if (scheme == "intent") {
                            Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                        } else {
                            Intent(Intent.ACTION_VIEW, uri)
                        }
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                        true
                    }.getOrDefault(true)
                }

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    if (request.isForMainFrame) {
                        currentPageHost = request.url.host?.lowercase() ?: ""
                        return null
                    }
                    val pageHost = currentPageHost
                    if (!callbacks.isAdBlockEnabledForHost(pageHost)) return null

                    if (AdBlocker.shouldBlock(request.url.toString(), pageHost)) {
                        view.post { callbacks.onAdBlocked(tabId) }
                        return AdBlocker.emptyResponse()
                    }
                    return null
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    currentPageHost = extractHost(url)
                    callbacks.onPageStarted(tabId, url)
                    applyZapperCss(view, currentPageHost)
                }

                override fun onPageCommitVisible(view: WebView, url: String) {
                    applyZapperCss(view, extractHost(url))
                }

                override fun onPageFinished(view: WebView, url: String) {
                    val host = extractHost(url)
                    currentPageHost = host
                    applyZapperCss(view, host)
                    callbacks.onPageFinished(
                        tabId = tabId,
                        url = url,
                        title = view.title.orEmpty(),
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward()
                    )
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    callbacks.onProgressChanged(tabId, newProgress)
                }

                override fun onReceivedTitle(view: WebView, title: String?) {
                    if (!title.isNullOrBlank()) {
                        callbacks.onTitleChanged(tabId, title)
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view != null && callback != null) {
                        callbacks.onCustomViewShow(view, callback)
                    }
                }

                override fun onHideCustomView() {
                    callbacks.onCustomViewHide()
                }
            }
        }

        applyDynamicSettings(webView, desktopMode, darkWebPages)
        pool[tabId] = webView
        return webView
    }

    private fun applyZapperCss(webView: WebView, host: String) {
        if (host.isBlank()) return
        val selectors = callbacks.getHiddenSelectorsForHost(host)
        if (selectors.isNotEmpty()) {
            webView.evaluateJavascript(WebScripts.buildHideCssScript(selectors), null)
        }
    }

    fun applyDynamicSettings(webView: WebView, desktopMode: Boolean, darkWebPages: Boolean) {
        val defaultUa = WebSettings.getDefaultUserAgent(context)
        val targetUa = if (desktopMode) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        } else {
            defaultUa
        }
        if (webView.settings.userAgentString != targetUa) {
            webView.settings.userAgentString = targetUa
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, darkWebPages)
        }
    }

    fun get(tabId: String): WebView? = pool[tabId]

    fun destroyTab(tabId: String, isPrivate: Boolean) {
        val wv = pool.remove(tabId) ?: return
        wv.stopLoading()
        wv.loadUrl("about:blank")
        wv.clearHistory()
        if (isPrivate) {
            wv.clearCache(true)
            wv.clearFormData()
        }
        wv.removeAllViews()
        wv.destroy()
    }

    fun destroyAll() {
        pool.values.forEach { wv ->
            wv.stopLoading()
            wv.removeAllViews()
            wv.destroy()
        }
        pool.clear()
    }
}
