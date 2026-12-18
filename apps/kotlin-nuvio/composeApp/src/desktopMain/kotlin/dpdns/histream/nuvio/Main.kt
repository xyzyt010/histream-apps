package dpdns.histream.nuvio

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application

fun main() = application {
    val phonePreview = System.getenv("NUVIO_PHONE_PREVIEW") == "1"
    val w = if (phonePreview) 412.dp else 1280.dp
    val h = if (phonePreview) 892.dp else 820.dp
    Window(
        onCloseRequest = ::exitApplication,
        title = "Simplex — Nuvio v$APP_VERSION",
        state = WindowState(width = w, height = h),
    ) {
        SimplexNuvioApp()
    }
}
