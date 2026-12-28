package app.ocmobile

import app.ocmobile.data.Queue
import app.ocmobile.data.Queued
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #58: messages that wait for the task to end. */
class QueueTest {
    private val a = Queued("first", id = 1)
    private val b = Queued("second", id = 2)

    @Test fun oneAtATimeInOrder() {
        var q = Queue().add("x", a).add("x", b)
        assertEquals(listOf("x"), q.ready { true })
        assertTrue(q.ready { false }.isEmpty())
        q = q.remove("x", 1)
        assertEquals(listOf("second"), q.waiting["x"]!!.map { it.text })
        assertTrue(q.remove("x", 2).waiting.isEmpty())
    }

    @Test fun stopHoldsUntilReleased() {
        val q = Queue().add("x", a).add("y", b).hold("x").hold("nobody")
        assertEquals(setOf("x"), q.held)
        assertEquals(listOf("y"), q.ready { true })
        assertEquals(listOf("x", "y"), q.release("x").ready { true })
        // emptied by hand: the next one doesn't start out held
        assertEquals(listOf("x"), q.remove("x", 1).drop("y").add("x", b).ready { true })
    }

    @Test fun aFailedSendGoesBackToTheFront() {
        val q = Queue().add("x", b).putBack("x", a)
        assertEquals(listOf("first", "second"), q.waiting["x"]!!.map { it.text })
        assertTrue(q.ready { true }.isEmpty())
    }

    @Test fun aRestartKeepsTheWordsAndWaits() {
        val s = Queue().add("x", a).add("x", Queued("", id = 3)).add("secret", b).save { it == "secret" }
        val q = Queue.load(s)
        assertEquals(mapOf("x" to listOf("first")), q.waiting.mapValues { (_, l) -> l.map { it.text } })
        assertEquals(setOf("x"), q.held)
        assertEquals("", Queue().save { false })
        assertTrue(Queue.load("broken").waiting.isEmpty())
    }
}
