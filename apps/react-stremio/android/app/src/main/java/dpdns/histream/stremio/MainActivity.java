package dpdns.histream.stremio;

import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebChromeClient;
import com.getcapacitor.BridgeWebViewClient;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

public class MainActivity extends BridgeActivity {

    private static final List<String> BLOCKED_AD_DOMAINS = Arrays.asList(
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
        "segment.io", "amplitude.com", "scorecardresearch.com", "quantserve.com"
    );

    private FrameLayout fullscreenContainer;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private boolean fullscreenActive;

    private boolean isAdUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return false;
        Uri uri = Uri.parse(rawUrl);
        String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.US) : "";
        if (host.isEmpty()) return false;
        for (String d : BLOCKED_AD_DOMAINS) {
            if (host.equals(d) || host.endsWith("." + d)) return true;
        }
        if (host.startsWith("ads.") || host.startsWith("ad.") || host.startsWith("banner.")) return true;
        if (host.contains(".ads.") || host.contains(".adserver.")) return true;
        String path = uri.getPath() != null ? uri.getPath().toLowerCase(Locale.US) : "";
        return path.contains("/ads/") || path.contains("/adserver") || path.contains("/advert") ||
            path.contains("popunder") || path.contains("prebid");
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.parseColor("#0c0b11"));
        getWindow().setNavigationBarColor(Color.parseColor("#0c0b11"));
    }

    @Override
    protected void load() {
        super.load();
        Bridge bridge = getBridge();
        if (bridge == null) return;
        WebView webView = bridge.getWebView();
        if (webView != null) {
            webView.setBackgroundColor(Color.parseColor("#0c0b11"));
            webView.addJavascriptInterface(new NativeBridge(), "SimplexNative");
            bridge.setWebViewClient(new AdBlockClient(bridge));
            webView.setWebChromeClient(new FullscreenChromeClient(bridge, webView));
        }
    }

    /** Real iframe/video fullscreen: black overlay, landscape lock, immersive bars. */
    private class FullscreenChromeClient extends BridgeWebChromeClient {
        private final WebView webView;

        FullscreenChromeClient(Bridge bridge, WebView webView) {
            super(bridge);
            this.webView = webView;
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (fullscreenActive) {
                callback.onCustomViewHidden();
                return;
            }
            fullscreenActive = true;
            fullscreenCallback = callback;
            ViewGroup decor = (ViewGroup) getWindow().getDecorView();
            FrameLayout container = new FrameLayout(MainActivity.this);
            container.setBackgroundColor(Color.BLACK);
            container.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            decor.addView(container, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            fullscreenContainer = container;
            webView.setVisibility(View.GONE);
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
            controller.hide(WindowInsetsCompat.Type.systemBars());
            controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }

        @Override
        public void onHideCustomView() {
            exitFullscreen();
        }
    }

    private void exitFullscreen() {
        if (!fullscreenActive) return;
        fullscreenActive = false;
        if (fullscreenContainer != null) {
            ViewGroup parent = (ViewGroup) fullscreenContainer.getParent();
            if (parent != null) parent.removeView(fullscreenContainer);
            fullscreenContainer = null;
        }
        Bridge bridge = getBridge();
        WebView webView = bridge != null ? bridge.getWebView() : null;
        if (webView != null) webView.setVisibility(View.VISIBLE);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
            .show(WindowInsetsCompat.Type.systemBars());
        if (fullscreenCallback != null) {
            fullscreenCallback.onCustomViewHidden();
            fullscreenCallback = null;
        }
    }

    private class AdBlockClient extends BridgeWebViewClient {
        AdBlockClient(Bridge bridge) {
            super(bridge);
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (request != null && request.getUrl() != null && isAdUrl(request.getUrl().toString())) {
                return new WebResourceResponse(
                    "text/plain", "utf-8", 200, "OK",
                    new HashMap<>(), new ByteArrayInputStream(new byte[0])
                );
            }
            return super.shouldInterceptRequest(view, request);
        }
    }

    /** Native bridge: saves recordings straight into Downloads/Simplex. */
    public class NativeBridge {
        @JavascriptInterface
        public void openUrl(String url) {
            try {
                if (url == null || !url.startsWith("http")) return;
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception ignored) {}
        }

        @JavascriptInterface
        public void saveRecordingBase64(String filename, String mime, String base64) {
            try {
                String safe = filename == null ? "recording.webm" : filename.replaceAll("[^\\w.\\-]+", "_");
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, mime != null ? mime : "video/webm");
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Simplex");
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri != null) {
                        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                            if (os != null) os.write(data);
                        }
                    }
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Simplex");
                    if (!dir.exists()) dir.mkdirs();
                    File out = new File(dir, safe);
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        fos.write(data);
                    }
                    sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(out)));
                }
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Recording saved to Downloads/Simplex", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Could not save recording", Toast.LENGTH_LONG).show());
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (fullscreenActive) {
            exitFullscreen();
            return;
        }
        Bridge bridge = getBridge();
        WebView webView = bridge != null ? bridge.getWebView() : null;
        if (webView != null) {
            // Always let the app handle Back (close player, leave a section, go Home).
            webView.evaluateJavascript("window.__stBack && window.__stBack()", null);
            return;
        }
        super.onBackPressed();
    }
}