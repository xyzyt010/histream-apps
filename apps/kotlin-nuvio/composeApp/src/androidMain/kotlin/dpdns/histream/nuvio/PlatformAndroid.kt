package dpdns.histream.nuvio

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Set by MainActivity before setContent. */
object AndroidStoreHost {
    lateinit var context: Context
    var activity: android.app.Activity? = null
}

fun hostActivity(): android.app.Activity? =
    AndroidStoreHost.activity ?: (AndroidStoreHost.context as? android.app.Activity)

private class AndroidStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("histream_nuvio", Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    override fun remove(key: String) { prefs.edit().remove(key).apply() }
}

actual fun createStore(): KeyValueStore = AndroidStore(AndroidStoreHost.context)

actual val initialOpen: String = ""

actual suspend fun httpRequest(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResp =
    withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "HistreamNuvio/1.0 Android")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) {
                doOutput = true
                outputStream.use { it.write(body) }
            }
        }
        try {
            val status = conn.responseCode
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            val bytes = stream?.readBytes() ?: ByteArray(0)
            val cookies = conn.headerFields["set-cookie"]?.toList() ?: emptyList()
            HttpResp(status, bytes, cookies)
        } finally {
            conn.disconnect()
        }
    }

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

actual fun urlHost(url: String): String = Uri.parse(url).host ?: ""

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}

actual fun setPlayerFullscreen(active: Boolean) {
    val activity = hostActivity() ?: return
    activity.requestedOrientation = if (active) {
        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val win = activity.window
    if (active) {
        win.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        win.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
    } else {
        win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        win.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0xFF0D0D0D.toInt()))
    }
    val controller = androidx.core.view.WindowCompat.getInsetsController(win, win.decorView)
    if (active) {
        controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    } else {
        controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }
}

actual fun openExternal(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { AndroidStoreHost.context.startActivity(intent) }
}
