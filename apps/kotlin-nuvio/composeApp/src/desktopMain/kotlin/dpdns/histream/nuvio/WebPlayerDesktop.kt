package dpdns.histream.nuvio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.web.WebView
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Desktop embed/direct playback via JavaFX WebView embedded with SwingPanel.
 * Embed pages (their own JS players) run as on the web; direct mp4/HLS URLs
 * play in the WebEngine media stack where supported — the Player screen also
 * always offers “Open externally” (system browser / default player).
 */
@Composable
actual fun PlatformWebPlayer(url: String, modifier: Modifier) {
    val state = remember { PlayerState() }
    SwingPanel(modifier = modifier, factory = {
        val panel = javax.swing.JPanel(java.awt.BorderLayout())
        try {
            val jfx = JFXPanel()
            panel.add(jfx, java.awt.BorderLayout.CENTER)
            if (!state.started.getAndSet(true)) {
                Platform.runLater {
                    val webView = WebView()
                    webView.engine.load(url)
                    state.webViewRef = webView
                    jfx.scene = Scene(webView)
                }
            }
        } catch (t: Throwable) {
            // JavaFX toolkit unavailable (headless/no GTK): never crash composition.
            val label = javax.swing.JLabel("Web player unavailable here — use “Open externally” below.", javax.swing.SwingConstants.CENTER)
            label.foreground = java.awt.Color(0xCC, 0xCC, 0xCC)
            label.background = java.awt.Color.BLACK
            label.isOpaque = true
            panel.add(label, java.awt.BorderLayout.CENTER)
        }
        panel
    })
    // Reload when the server/direct URL changes while the panel stays composed.
    androidx.compose.runtime.LaunchedEffect(url) {
        val wv = state.webViewRef
        if (wv != null && wv.engine.location != url) {
            Platform.runLater { wv.engine.load(url) }
        }
    }
}

private class PlayerState {
    val started = AtomicBoolean(false)
    var webViewRef: WebView? = null
}
