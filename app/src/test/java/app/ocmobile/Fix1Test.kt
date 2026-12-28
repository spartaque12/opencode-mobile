package app.ocmobile

import app.ocmobile.api.str
import app.ocmobile.data.Attachments
import app.ocmobile.data.Updater
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Fix1Test {
    @Test fun `a fix is newer than its beta and older than the next one`() {
        assertTrue(Updater.compare("v0.0.5-beta-1.1", "0.0.5 beta-1") > 0)
        assertEquals(0, Updater.compare("v0.0.5-beta-1.1", "0.0.5 beta-1 fix-1"))
        assertTrue(Updater.compare("v0.0.5-beta-1-fix-2", "0.0.5 beta-1 fix-1") > 0)
        assertTrue(Updater.compare("v0.0.5-beta-2", "0.0.5 beta-1 fix-1") > 0)
        assertTrue(Updater.compare("v0.0.5", "0.0.5 beta-1 fix-1") > 0)
        assertTrue(Updater.compare("v0.0.4-beta-6", "0.0.5 beta-1 fix-1") < 0)
    }

    private fun file(url: String) = buildJsonObject { put("type", "file"); put("mime", "application/zip"); put("filename", "a.zip"); put("url", url) }

    @Test fun `a link only the phone can open never goes to the server`() {
        val out = Attachments.sendable(file("content://media/1"))
        assertEquals("text", out.str("type"))
        assertTrue("a.zip" in out.str("text").orEmpty())
        for (ok in listOf("data:image/png;base64,AA", "https://x.y/a.png", "http://x.y/a.png")) assertEquals(file(ok), Attachments.sendable(file(ok)))
    }
}
