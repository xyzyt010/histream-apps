package dpdns.histream.nuvio

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream
import java.util.Locale

/** In-depth ad/tracker blocking for the WebView (embeds, anime, encdec, self-hosted). */
object AdBlock {
    private val BLOCKED_DOMAINS = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagservices.com",
        "adservice.google.com", "ads.google.com", "adnxs.com", "adsrvr.org", "rubiconproject.com",
        "pubmatic.com", "openx.net", "criteo.com", "criteo.net", "taboola.com", "outbrain.com",
        "mgid.com", "revcontent.com", "popads.net", "popcash.net", "propellerads.com",
        "propellerclick.com", "onetag-sys.com", "adsterra.com", "exoclick.com", "exosrv.com",
        "juicyads.com", "trafficjunky.net", "clickadu.com", "hilltopads.net", "monetag.com",
        "monetag.in", "adcash.com", "adskeeper.com", "adskeeper.co.uk", "a-ads.com",
        "bidvertiser.com", "clickaine.com", "clicksor.com", "displaycontentnetwork.com",
        "evadav.com", "galaksion.com", "kadam.net", "media.net", "popunder.ru", "popmyads.com",
        "revenuehits.com", "adfoc.us", "adf.ly", "shorte.st", "linkbucks.com", "yllix.com",
        "google-analytics.com", "googletagmanager.com", "hotjar.com", "mixpanel.com",
        "segment.io", "amplitude.com", "scorecardresearch.com", "quantserve.com",
        "adcolony.com", "applovin.com", "chartboost.com", "unityads.unity3d.com",
        "vungle.com", "inmobi.com", "startapp.com", "mopub.com", "tapjoy.com",
    )

    fun isBlocked(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        if (BLOCKED_DOMAINS.any { host == it || host.endsWith(".$it") }) return true
        if (host.startsWith("ads.") || host.startsWith("ad.") || host.startsWith("banner.")) return true
        if (host.contains(".ads.") || host.contains(".adserver.")) return true
        val path = uri.path?.lowercase(Locale.US) ?: ""
        return path.contains("/ads/") || path.contains("/adserver") || path.contains("/advert") ||
            path.contains("popunder") || path.contains("prebid")
    }

    const val INJECT_JS = """(function(){
try {
  if (!document.getElementById('simplex-black-bg')) {
    var st = document.createElement('style');
    st.id = 'simplex-black-bg';
    st.textContent = 'html,body{background:#000 !important;}';
    (document.head || document.documentElement).appendChild(st);
  }
} catch (e) {}
try { window.open = function(){ return null; }; } catch (e) {}
try {
  document.addEventListener('click', function(e){
    var a = e.target && e.target.closest ? e.target.closest('a[target="_blank"]') : null;
    if (!a) return;
    var href = (a.getAttribute('href') || '').toLowerCase();
    if (/pop|advert|promo|offer|click|redirect|sponsor|track/.test(href)) {
      e.preventDefault(); e.stopPropagation();
    }
  }, true);
} catch (e) {}
setInterval(function(){
  try {
    document.querySelectorAll('.adsbygoogle,[id^="google_ads"],[id*="popunder"],[class*="popunder"],[class*="ad-overlay"],[class*="ad_overlay"],[id*="ad-overlay"]').forEach(function(el){ el.remove(); });
  } catch (e) {}
}, 1200);
})();"""
}

/**
 * Embed + direct playback in a WebView.
 * - Black background everywhere (page + WebView) so fullscreen/letterboxing is black.
 * - Iframe's own fullscreen rotates the device to landscape + immersive automatically,
 *   and restores on exit without recreating the WebView.
 * - Ad/tracker requests are blocked, popups disabled, ad scripts/overlays neutralised.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PlatformWebPlayer(url: String, modifier: Modifier) {
    val holder = remember { PlayerHolder() }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            FrameLayout(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                val container = this
                val webView = WebView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(-1, -1)
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = false
                        builtInZoomControls = false
                        displayZoomControls = false
                        userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                            if (AdBlock.isBlocked(request.url?.toString())) {
                                return WebResourceResponse("text/plain", "utf-8", 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), ByteArrayInputStream(ByteArray(0)))
                            }
                            return super.shouldInterceptRequest(view, request)
                        }
                        override fun onPageStarted(view: WebView?, u: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, u, favicon)
                            view?.evaluateJavascript(AdBlock.INJECT_JS, null)
                        }
                        override fun onPageFinished(view: WebView?, u: String?) {
                            super.onPageFinished(view, u)
                            view?.evaluateJavascript(AdBlock.INJECT_JS, null)
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                            return false // block popups
                        }
                        override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                            holder.callback = callback
                            holder.webViewRef = this@apply
                            val activity = hostActivity()
                            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            activity?.window?.let { win ->
                                androidx.core.view.WindowCompat.getInsetsController(win, win.decorView).apply {
                                    hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                                    systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                }
                            }
                            container.removeAllViews()
                            container.addView(view, FrameLayout.LayoutParams(-1, -1))
                            this@apply.visibility = View.GONE
                        }
                        override fun onHideCustomView() {
                            val cb = holder.callback
                            val activity = hostActivity()
                            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            activity?.window?.let { win ->
                                androidx.core.view.WindowCompat.getInsetsController(win, win.decorView)
                                    .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                            }
                            container.removeAllViews()
                            val wv = holder.webViewRef ?: this@apply
                            wv.visibility = View.VISIBLE
                            if (wv.parent == null) container.addView(wv, FrameLayout.LayoutParams(-1, -1))
                            cb?.onCustomViewHidden()
                            holder.callback = null
                        }
                    }
                }
                holder.webViewRef = webView
                holder.loadedUrl = url
                addView(webView)
                webView.loadUrl(url)
            }
        },
        update = { frame ->
            val wv = holder.webViewRef
            if (wv != null && holder.loadedUrl != url) {
                holder.loadedUrl = url
                wv.loadUrl(url)
            }
        },
    )
}

private class PlayerHolder {
    var webViewRef: WebView? = null
    var callback: WebChromeClient.CustomViewCallback? = null
    var loadedUrl: String? = null
}
