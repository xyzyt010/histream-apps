package dpdns.histream.nuvio

import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Embed + direct playback in a WebView.
 * - Embed servers: full JS/WebGL page exactly like the web players (their own
 *   player UI, fullscreen via our custom-view handling below).
 * - Direct addon/self-hosted URLs: WebView's media stack plays mp4/HLS.
 */
@Composable
actual fun PlatformWebPlayer(url: String, modifier: Modifier) {
    val holder = remember { PlayerHolder() }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            FrameLayout(ctx).apply {
                val webView = WebView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(-1, -1)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
                    }
                    webViewClient = WebViewClient()
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                            holder.callback = callback
                            holder.webViewRef = this@apply
                            // Iframe's own fullscreen button: rotate device to
                            // landscape + go immersive automatically.
                            val activity = hostActivity() ?: (ctx as? android.app.Activity)
                            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            activity?.window?.let { win ->
                                androidx.core.view.WindowCompat.getInsetsController(win, win.decorView).apply {
                                    hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                                    systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                }
                            }
                            removeAllViews()
                            addView(view, FrameLayout.LayoutParams(-1, -1))
                            this@apply.visibility = View.GONE
                        }
                        override fun onHideCustomView() {
                            val cb = holder.callback
                            val activity = hostActivity() ?: (ctx as? android.app.Activity)
                            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            activity?.window?.let { win ->
                                androidx.core.view.WindowCompat.getInsetsController(win, win.decorView)
                                    .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                            }
                            removeAllViews()
                            holder.webViewRef?.visibility = View.VISIBLE
                            if (childCount == 0) holder.webViewRef?.let { addView(it) }
                            cb?.onCustomViewHidden()
                            holder.callback = null
                        }
                    }
                }
                holder.webViewRef = webView
                addView(webView)
                webView.loadUrl(url)
            }
        },
        update = { frame ->
            val wv = holder.webViewRef
            if (wv != null && wv.url != url && holder.loadedUrl != url) {
                holder.loadedUrl = url
                wv.loadUrl(url)
            }
            if (wv == null) frame.findViewWithTag<WebView>("wv")?.loadUrl(url)
        },
    )
}

private class PlayerHolder {
    var webViewRef: WebView? = null
    var callback: WebChromeClient.CustomViewCallback? = null
    var loadedUrl: String? = null
}
