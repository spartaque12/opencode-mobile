package app.ocmobile.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h800dp-320dpi")
class ScreenGuardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun `text moved by a line is not a broken picture, triangles are`() {
        val w = 90; val h = 200
        val fine = IntArray(w * h) { if (it / w % 6 == 0 && it % w in 8..60) -1 else 0xFF000000.toInt() }
        val moved = IntArray(w * h) { if (it / w % 6 == 2 && it % w in 8..60) -1 else 0xFF000000.toInt() }
        // the white wedge from the video: the left half, narrowing down the screen
        val wedge = fine.copyOf().also { for (y in 10 until 180) for (x in 0 until y * 80 / 180) it[y * w + x] = -1 }
        assertEquals(0f, ScreenGuard.differ(fine, fine), 0f)
        assertTrue(ScreenGuard.differ(fine, moved) < ScreenGuard.BROKEN)
        assertTrue(ScreenGuard.differ(fine, wedge) > ScreenGuard.BROKEN)
    }

    /** A processor-drawn screen must keep changing: an old picture kept for good would be worse than the glitch. */
    @Test fun `after healing the screen still follows its state`() {
        val on = mutableStateOf(false)
        compose.setContent { Box(Modifier.fillMaxSize().background(Color.Black)) { Box(Modifier.size(80.dp).graphicsLayer { alpha = if (on.value) 1f else 0f }.background(Color.Red)) } }
        val content = compose.activity.findViewById<View>(android.R.id.content)
        fun pixel(): Int {
            var p = 0
            compose.runOnIdle { val b = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888); content.draw(Canvas(b)); p = b.getPixel(40, 40) }
            return p
        }
        compose.runOnIdle { ScreenGuard.heal(compose.activity) }
        assertTrue(ScreenGuard.plain)
        assertEquals(View.LAYER_TYPE_SOFTWARE, content.layerType)
        assertEquals(0xFF000000.toInt(), pixel())
        compose.runOnIdle { on.value = true }
        assertEquals(0xFFFF0000.toInt(), pixel())
        // the layer's own kept picture, the one that goes to the screen
        compose.runOnIdle { @Suppress("DEPRECATION") content.buildDrawingCache(true) }
        @Suppress("DEPRECATION") val kept = content.getDrawingCache(true)
        if (kept != null) assertEquals(0xFFFF0000.toInt(), kept.getPixel(40, 40))
    }
}
