package app.ocmobile.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.ocmobile.Graph
import app.ocmobile.data.AppControl
import app.ocmobile.data.Prefs
import app.ocmobile.ui.components.ChatPicture
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The picture behind the chat: our own small copy, one at a time, gone with the setting. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class ChatPictureTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication()
    private fun copies() = app.filesDir.listFiles { f -> f.name.startsWith("chat_bg_") }!!.toList()
    private fun source(w: Int, h: Int): Uri = File(app.cacheDir, "in$w.jpg").also { f ->
        f.outputStream().use { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }.let(Uri::fromFile)

    @Before fun start() { Graph.app = app; Graph.prefs = Prefs(app); ChatPicture.clear(app) }
    @After fun end() = ChatPicture.clear(app)

    @Test fun keepsOneSmallCopy() = runBlocking {
        assertTrue(ChatPicture.set(app, source(4000, 3000)))
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(copies().single().path, o)
        assertEquals(2048, o.outWidth)
        assertNotNull(ChatPicture.shown)
        Thread.sleep(5)
        assertTrue(ChatPicture.set(app, source(900, 1600)))
        assertEquals(Graph.prefs.chatBackground, copies().single().name)
    }

    @Test fun survivesARestart() = runBlocking {
        ChatPicture.set(app, source(900, 1600))
        val name = Graph.prefs.chatBackground
        Graph.prefs = Prefs(app)
        assertEquals(name, Graph.prefs.chatBackground)
        assertEquals(1, copies().size)
    }

    @Test fun removingClearsTheFile() = runBlocking {
        ChatPicture.set(app, source(900, 1600)); Graph.prefs.chatBgDim = "40"
        ChatPicture.clear(app)
        assertTrue(copies().isEmpty()); assertNull(ChatPicture.shown)
        assertEquals("", Graph.prefs.chatBackground); assertEquals("70", Graph.prefs.chatBgDim)
    }

    @Test fun notAPictureKeepsTheOneBefore() = runBlocking {
        ChatPicture.set(app, source(900, 1600)); val was = Graph.prefs.chatBackground
        val bad = File(app.cacheDir, "bad.jpg").apply { writeText("no") }
        assertFalse(ChatPicture.set(app, Uri.fromFile(bad)))
        assertEquals(was, Graph.prefs.chatBackground); assertNotNull(ChatPicture.shown)
    }

    @Test fun aMissingFileIsForgotten() = runBlocking {
        Graph.prefs.chatBackground = "chat_bg_1.jpg"
        ChatPicture.load(app)
        assertEquals("", Graph.prefs.chatBackground)
    }

    @Test fun theAgentCanDimIt() {
        val s = AppControl.setting("chat_background_dim")!!
        assertEquals("70", s.get()); s.set("85"); assertEquals(85, ChatPicture.cover(Graph.prefs.chatBgDim))
    }
}
