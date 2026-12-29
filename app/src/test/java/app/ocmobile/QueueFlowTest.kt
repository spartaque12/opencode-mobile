package app.ocmobile

import androidx.test.core.app.ApplicationProvider
import app.ocmobile.api.EventHub
import app.ocmobile.api.OcJson
import app.ocmobile.api.OpenCodeApi
import app.ocmobile.data.Catalog
import app.ocmobile.data.ChatHub
import app.ocmobile.data.Devices
import app.ocmobile.data.Prefs
import app.ocmobile.runtime.RuntimeController
import app.ocmobile.runtime.RuntimePaths
import app.ocmobile.runtime.RuntimeState
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Collections
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Issue #58 end to end: what the server gets, and when, against a small server that answers the way OpenCode does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class QueueFlowTest {
    private lateinit var server: HttpServer
    /** What reached the server, in order: "abort" and the texts of messages. */
    private val got: MutableList<String> = Collections.synchronizedList(ArrayList())
    /** The model each message went to. */
    private val models: MutableList<String> = Collections.synchronizedList(ArrayList())
    @Volatile private var busy = false

    @Before fun wire() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = java.util.concurrent.Executors.newCachedThreadPool()
            createContext("/") { x ->
                val body = x.requestBody.readBytes().decodeToString(); val p = x.requestURI.path
                val r = when {
                    p == "/session/status" -> if (busy) """{"ses_q":{"type":"busy"}}""" else "{}"
                    p.endsWith("/abort") -> { got += "abort"; busy = false; emit("session.idle"); "true" }
                    p.endsWith("/prompt_async") -> {
                        got += Regex("\"text\":\"([^\"]*)\"").find(body)!!.groupValues[1]
                        models += Regex("\"modelID\":\"([^\"]*)\"").find(body)?.groupValues?.get(1).orEmpty()
                        busy = true; emit("session.status", ""","status":{"type":"busy"}"""); ""
                    }
                    p.endsWith("/message") || p == "/session" || p == "/project" || p == "/command" || p == "/agent" -> "[]"
                    else -> "{}"
                }.toByteArray()
                x.responseHeaders.add("Content-Type", "application/json")
                x.sendResponseHeaders(200, r.size.toLong().let { if (it == 0L) -1 else it }); x.responseBody.use { it.write(r) }
            }
            start()
        }
        val a = ApplicationProvider.getApplicationContext<android.app.Application>()
        Graph.app = a
        a.applicationInfo.nativeLibraryDir = a.filesDir.absolutePath
        Graph.prefs = Prefs(a).apply { serverPort = server.address.port.toString(); providerId = "groq"; modelId = "m"; queuedTexts = ""; memoryEnabled = false }
        Graph.paths = RuntimePaths(a)
        Graph.devices = Devices(Graph.prefs)
        Graph.api = OpenCodeApi(Graph.prefs)
        Graph.runtime = RuntimeController(a, Graph.paths, Graph.prefs, Graph.api).apply { state.value = RuntimeState.Running("1.19.6") }
        Graph.events = EventHub(Graph.api, Graph.runtime)
        Graph.chats = ChatHub(Graph.api, Graph.events, Graph.prefs)
        Graph.catalog = Catalog(Graph.api, Graph.prefs, Graph.events)
        Graph.usage = app.ocmobile.data.UsageTracker(a, Graph.api, Graph.prefs, Graph.events)
        Graph.chats.start()
        runBlocking { delay(300) }
        emit("session.created", ""","info":{"id":"ses_q","title":"t","directory":"/root/x","time":{"created":1,"updated":1}}""")
        runBlocking { delay(200) }
    }

    @After fun stop() { server.stop(0) }

    private fun emit(type: String, more: String = "") = runBlocking {
        Graph.events.events.emit(EventHub.Event("/root/x", type, OcJson.parseToJsonElement("""{"sessionID":"ses_q"$more}""") as JsonObject))
    }
    private fun until(ms: Long, ok: () -> Boolean) = runBlocking { withTimeoutOrNull(ms) { while (!ok()) { org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); delay(50) }; true } == true }
    private fun startTask() { runBlocking { Graph.chats.send(Graph.app, "ses_q", "task", emptyList()) }; assertTrue(until(5_000) { Graph.chats.statuses.value["ses_q"] == "busy" }) }
    private fun endTask() { busy = false; emit("session.idle") }

    @Test fun waitsForTheEndThenGoesOneByOne() {
        startTask()
        Graph.chats.enqueue("ses_q", "one", emptyList()); Graph.chats.enqueue("ses_q", "two", emptyList())
        until(4_000) { got.size > 1 }
        assertEquals(listOf("task"), got.toList())
        endTask()
        assertTrue(until(10_000) { got.size == 2 })
        until(4_000) { got.size > 2 }
        assertEquals(listOf("task", "one"), got.toList())
        endTask()
        assertTrue(until(10_000) { got.size == 3 })
        assertEquals("two", got.last())
        assertEquals("", Graph.prefs.queuedTexts)
    }

    @Test fun stopKeepsItWaitingUntilSendNow() {
        startTask()
        Graph.chats.enqueue("ses_q", "later", emptyList())
        runBlocking { Graph.chats.stop("ses_q") }
        until(11_000) { "later" in got }
        assertEquals(listOf("task", "abort"), got.toList())
        Graph.chats.releaseQueue("ses_q")
        assertTrue(until(10_000) { got.lastOrNull() == "later" })
    }

    @Test fun insteadStopsFirstThenSends() {
        startTask()
        runBlocking { Graph.chats.sendInstead(Graph.app, "ses_q", "other way", emptyList()) }
        assertEquals(listOf("task", "abort", "other way"), got.toList())
    }

    /** A free model's limit ran out, and the one taken instead is closed for the country: the third has to answer. */
    @Test fun aModelClosedForTheCountryIsPassedOver() {
        fun free(vararg ids: String) = ids.associateWith { app.ocmobile.api.ModelInfo(id = it, name = it) }
        Graph.catalog.providers.value = listOf(app.ocmobile.api.ProviderInfo("opencode", models = free("a-free", "b-free", "c-free")))
        Graph.prefs.providerId = "opencode"; Graph.prefs.modelId = "a-free"
        startTask()
        emit("session.status", ""","status":{"type":"retry","attempt":1,"message":"Free usage exceeded"}""")
        assertTrue("$models", until(15_000) { models.size == 2 })
        busy = false
        emit("session.error", ""","error":{"name":"APIError","data":{"message":"This model is not available in your country"}}""")
        emit("session.idle")
        assertTrue("$models", until(15_000) { models.size == 3 })
        assertEquals(listOf("a-free", "b-free", "c-free"), models.toList())
        assertEquals(listOf("task", "task", "task"), got.filter { it != "abort" })
        assertEquals("c-free", Graph.prefs.modelId)
        assertTrue("opencode/b-free" in app.ocmobile.data.Limits.refused)
        assertEquals("a-free", app.ocmobile.data.Limits.nextFree()?.second)
    }
}
