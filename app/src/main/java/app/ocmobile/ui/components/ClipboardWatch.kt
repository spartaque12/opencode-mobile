package app.ocmobile.ui.components

import android.content.ClipboardManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay

/**
 * Gives [found] what is on the clipboard each time the person comes back to this screen. Android 10 and later show the
 * clipboard only to the window that has the focus, and that comes after onResume: read there, it was always empty (#50).
 */
@Composable
fun OnClipboard(found: (String) -> Unit) {
    val ctx = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val now by rememberUpdatedState(found)
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        // some phones hand it over a moment after the focus
        for (wait in listOf(0L, 300L, 900L)) {
            delay(wait)
            val text = runCatching { ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull()
            if (!text.isNullOrBlank()) { now(text); return@LaunchedEffect }
        }
    }
}
