package app.ocmobile

import androidx.test.core.app.ApplicationProvider
import app.ocmobile.api.EventHub
import app.ocmobile.api.OcJson
import app.ocmobile.api.OpenCodeApi
import app.ocmobile.data.Catalog
import app.ocmobile.data.ChatHub
import app.ocmobile.data.CustomProviders
import app.ocmobile.data.Devices
import app.ocmobile.data.Prefs
import app.ocmobile.runtime.RuntimeController
import app.ocmobile.runtime.RuntimePaths
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Collections
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Taking a provider off, against a small server that answers the way OpenCode 1.19.6 does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DisconnectTest {
    private lateinit var server: HttpServer
    private val keys: MutableSet<String> = Collections.synchronizedSet(linkedSetOf("groq", "mistral"))
    @Volatile private var off = listOf<String>()
    @Volatile private var refuse = false

    @Before fun wire() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { x ->
            val path = x.requestURI.path
            val body = x.requestBody.readBytes().decodeToString()
            var code = 200
            val cfg = { """{"disabled_providers":[${off.joinToString(",") { "\"$it\"" }}]}""" }
            val answer = when {
                path == "/config/providers" -> """{"providers":[${keys.filter { it !in off }.joinToString(",") { """{"id":"$it","name":"$it","models":{"m-$it":{"id":"m-$it","name":"m"}}}""" }}],"default":{}}"""
                path == "/config" -> cfg()
                path == "/global/config" && x.requestMethod == "PATCH" ->
                    if (refuse) { code = 500; """{"message":"disk full"}""" }
                    else { off = ((OcJson.parseToJsonElement(body) as JsonObject)["disabled_providers"] as JsonArray).map { it.jsonPrimitive.content }; cfg() }
                path == "/global/config" -> cfg()
                path.startsWith("/auth/") -> { keys.remove(path.substringAfterLast('/')); "true" }
                path == "/global/dispose" -> "true"
                else -> "[]"
            }.toByteArray()
            x.responseHeaders.add("content-type", "application/json")
            x.sendResponseHeaders(code, answer.size.toLong()); x.responseBody.use { it.write(answer) }
        }
        server.executor = java.util.concurrent.Executors.newCachedThreadPool()
        server.start()
        val a = ApplicationProvider.getApplicationContext<android.app.Application>()
        Graph.app = a
        a.applicationInfo.nativeLibraryDir = a.filesDir.absolutePath
        Graph.prefs = Prefs(a).apply { serverPort = server.address.port.toString(); autoStartServer = false; providerId = "groq"; modelId = "m-groq" }
        Graph.paths = RuntimePaths(a)
        Graph.devices = Devices(Graph.prefs)
        Graph.api = OpenCodeApi(Graph.prefs)
        Graph.runtime = RuntimeController(a, Graph.paths, Graph.prefs, Graph.api)
        Graph.events = EventHub(Graph.api, Graph.runtime)
        Graph.chats = ChatHub(Graph.api, Graph.events, Graph.prefs)
        Graph.catalog = Catalog(Graph.api, Graph.prefs, Graph.events)
    }

    @After fun stop() = server.stop(0)

    private fun listed() = Graph.catalog.providers.value.map { it.id }

    @Test fun `every provider goes, the last one too, and stays gone`() = runBlocking {
        Graph.catalog.refresh()
        assertEquals(listOf("groq", "mistral"), listed())
        Graph.catalog.disconnect("groq")
        assertEquals(listOf("mistral"), listed())
        assertEquals("mistral", Graph.prefs.providerId)
        Graph.catalog.disconnect("mistral")
        assertTrue(listed().isEmpty())
        assertFalse(Graph.prefs.hasModel)
        Graph.catalog.refresh()
        assertTrue(listed().isEmpty())
        assertEquals(listOf("groq", "mistral"), off)
        assertTrue(keys.isEmpty())
        // and it can be added again
        assertEquals(setOf("groq", "mistral"), CustomProviders.off().map { it.first }.toSet())
        keys.add("groq"); CustomProviders.enable("groq"); Graph.catalog.refresh()
        assertEquals(listOf("groq"), listed())
    }

    @Test fun `when the server refuses, it is told and the provider is still listed`() = runBlocking {
        Graph.catalog.refresh()
        refuse = true
        val e = runCatching { Graph.catalog.disconnect("groq") }.exceptionOrNull()
        assertTrue(e?.message.orEmpty(), "disk full" in e?.message.orEmpty())
        assertTrue("groq" in listed())
    }
}
