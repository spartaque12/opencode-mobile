package app.ocmobile

import app.ocmobile.api.MessageInfo
import app.ocmobile.api.MessageWithParts
import app.ocmobile.api.Part
import app.ocmobile.data.unanswered
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test

/** The same text sent again must take the first copy away, and only when nothing came of it. */
class SendTwiceTest {
    private fun part(type: String, text: String) = Part(buildJsonObject { put("id", "p$text"); put("type", type); put("text", text) })
    private fun msg(id: String, role: String, vararg p: Part) = MessageWithParts(MessageInfo(id = id, sessionID = "s", role = role), p.toList())

    @Test fun `a message nobody answered goes`() =
        assertEquals(listOf("3"), unanswered(listOf(msg("1", "user", part("text", "hi")), msg("2", "assistant", part("text", "hey")), msg("3", "user", part("text", "go "), part("text", "time"))), "go"))

    @Test fun `with its empty reply`() =
        assertEquals(listOf("2", "1"), unanswered(listOf(msg("1", "user", part("text", "go")), msg("2", "assistant", part("step-start", ""))), "go"))

    @Test fun `work already done stays`() {
        assertEquals(emptyList<String>(), unanswered(listOf(msg("1", "user", part("text", "go")), msg("2", "assistant", part("tool", ""))), "go"))
        assertEquals(emptyList<String>(), unanswered(listOf(msg("1", "user", part("text", "go")), msg("2", "assistant", part("text", "ok"))), "go"))
    }

    @Test fun `another message stays`() =
        assertEquals(emptyList<String>(), unanswered(listOf(msg("1", "user", part("text", "other"))), "go"))
}
