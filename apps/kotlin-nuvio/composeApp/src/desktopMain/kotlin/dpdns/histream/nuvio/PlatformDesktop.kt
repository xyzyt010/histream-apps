package dpdns.histream.nuvio

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Properties

private class FileStore : KeyValueStore {
    private val dir = File(System.getProperty("user.home"), ".histream-nuvio").apply { mkdirs() }
    private val file = File(dir, "settings.properties")
    private val props = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }
    @Synchronized override fun get(key: String): String? = props.getProperty(key)
    @Synchronized override fun put(key: String, value: String) {
        props.setProperty(key, value); save()
    }
    @Synchronized override fun remove(key: String) {
        props.remove(key); save()
    }
    private fun save() { file.outputStream().use { props.store(it, "histream-nuvio") } }
}

actual fun createStore(): KeyValueStore = FileStore()

actual val initialOpen: String = System.getenv("NUVIO_OPEN") ?: ""

actual suspend fun httpRequest(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResp =
    withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "HistreamNuvio/1.0 Desktop")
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
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

actual fun urlHost(url: String): String = runCatching { URI(url).host ?: "" }.getOrDefault("")

@androidx.compose.runtime.Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop uses window controls / Esc; nothing to intercept.
}

actual fun setPlayerFullscreen(active: Boolean) {
    // Desktop: the player surface already fills the window in fullscreen mode.
}

actual fun openExternal(url: String) {
    runCatching {
        if (java.awt.Desktop.isDesktopSupported()) java.awt.Desktop.getDesktop().browse(URI(url))
    }
}
