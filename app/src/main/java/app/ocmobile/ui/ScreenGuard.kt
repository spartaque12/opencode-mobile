package app.ocmobile.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import app.ocmobile.Graph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Some phones' graphics chips lose the app's picture: letters come out of pieces of other letters and huge
 * triangles cross every screen until the app is closed. The app can't see that by itself, so it looks: what is
 * really on the screen is laid next to the same screen drawn by the processor. Twice far apart, and from then
 * until the next start the processor draws the app: slower to animate, but readable, and the agent keeps working.
 */
object ScreenGuard {
    private const val SCALE = 8
    private const val FAR = 60
    /** This much of the picture wrong is no moving list or fading card. */
    internal const val BROKEN = 0.22f
    @Volatile var plain = false; private set

    /** Runs as long as the activity is on the screen. [bg]: the colour every screen of ours has at its sides. */
    suspend fun watch(a: Activity, bg: () -> Int) {
        delay(2_500)
        var bad = 0
        while (!plain) {
            val broken = runCatching { look(a, bg()) }.getOrDefault(false)
            bad = if (broken) bad + 1 else 0
            if (bad >= 2) { heal(a); return }
            delay(if (bad > 0) 900 else 20_000)
        }
    }

    private suspend fun look(a: Activity, bg: Int): Boolean {
        val content = a.findViewById<View>(android.R.id.content) ?: return false
        // a dialog, the keyboard's own window or a page that draws itself can't be compared
        if (!a.hasWindowFocus() || content.width < 100 || content.height < 100 || drawsItself(content)) return false
        val seen = onScreen(a, content) ?: return false
        // cheap look first: only a picture with the wrong colours down its sides is worth drawing again
        if (sides(seen, bg) < 0.25f) return false
        val meant = Bitmap.createBitmap(seen.width, seen.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(meant)
        c.drawColor(bg)
        c.scale(seen.width / content.width.toFloat(), seen.height / content.height.toFloat())
        content.draw(c)
        return differ(pixels(seen), pixels(meant)) > BROKEN
    }

    private suspend fun onScreen(a: Activity, v: View): Bitmap? {
        val at = IntArray(2).also { v.getLocationInWindow(it) }
        val b = Bitmap.createBitmap(v.width / SCALE, v.height / SCALE, Bitmap.Config.ARGB_8888)
        val done = CompletableDeferred<Boolean>()
        PixelCopy.request(a.window, Rect(at[0], at[1], at[0] + v.width, at[1] + v.height), b, { done.complete(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
        return if (withTimeoutOrNull(1_000) { done.await() } == true) b else null
    }

    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    private fun far(p: Int, q: Int) = maxOf(abs((p shr 16 and 255) - (q shr 16 and 255)), abs((p shr 8 and 255) - (q shr 8 and 255)), abs((p and 255) - (q and 255))) > FAR

    /** How much of the outermost columns isn't the background. */
    private fun sides(b: Bitmap, bg: Int): Float {
        var n = 0
        for (y in 0 until b.height) { if (far(b.getPixel(0, y), bg)) n++; if (far(b.getPixel(b.width - 1, y), bg)) n++ }
        return n / (b.height * 2f)
    }

    /** The share of the pixels that are clearly another colour, 0..1. */
    internal fun differ(a: IntArray, b: IntArray): Float = if (a.isEmpty() || a.size != b.size) 0f else a.indices.count { far(a[it], b[it]) } / a.size.toFloat()

    private fun drawsItself(v: View): Boolean = v is WebView || v is SurfaceView || v is TextureView ||
        (v is ViewGroup && (0 until v.childCount).any { drawsItself(v.getChildAt(it)) })

    /** From now on the processor draws; the screen, its state and the server stay as they are. */
    internal fun heal(a: Activity) {
        plain = true
        if (Graph.isPrefsReady()) runCatching { Graph.runtime.logLine("Screen: the graphics chip broke the picture, the processor draws from now on (${Build.MANUFACTURER} ${Build.MODEL})") } // i18n-ignore
        apply(a)
    }

    /** For a window made after that, too. */
    fun apply(a: Activity) {
        if (!plain) return
        a.findViewById<View>(android.R.id.content)?.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        // a sheet or a menu is a window of its own: it takes the focus as it opens
        if (Build.VERSION.SDK_INT >= 29) a.window.decorView.viewTreeObserver.addOnWindowFocusChangeListener { focused ->
            if (!focused) android.view.inspector.WindowInspector.getGlobalWindowViews().forEach {
                if (it !== a.window.decorView && it.layerType != View.LAYER_TYPE_SOFTWARE && !drawsItself(it)) it.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            }
        }
    }
}
