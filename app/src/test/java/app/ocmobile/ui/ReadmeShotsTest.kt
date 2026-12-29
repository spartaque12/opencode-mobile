package app.ocmobile.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import app.ocmobile.Graph
import app.ocmobile.api.EventHub
import app.ocmobile.api.MessageInfo
import app.ocmobile.api.OcJson
import app.ocmobile.api.OpenCodeApi
import app.ocmobile.api.ModelInfo
import app.ocmobile.api.Part
import app.ocmobile.api.ProviderInfo
import app.ocmobile.api.Session
import app.ocmobile.api.TimeInfo
import app.ocmobile.data.Catalog
import app.ocmobile.data.ChatHub
import app.ocmobile.data.ChatMessage
import app.ocmobile.data.ChessEntry
import app.ocmobile.data.ChessGame
import app.ocmobile.data.Devices
import app.ocmobile.data.I18n
import app.ocmobile.data.PhoneControl
import app.ocmobile.data.Prefs
import app.ocmobile.data.Team
import app.ocmobile.data.UsageTracker
import app.ocmobile.runtime.RuntimeController
import app.ocmobile.runtime.RuntimePaths
import app.ocmobile.runtime.RuntimeState
import app.ocmobile.ui.components.PageShots
import app.ocmobile.ui.screens.AlmostDrawer
import app.ocmobile.ui.screens.ChatScreen
import app.ocmobile.ui.screens.ChessScreen
import app.ocmobile.ui.screens.HomeScreen
import app.ocmobile.ui.screens.PhoneToolsScreen
import app.ocmobile.ui.screens.TeamScreen
import app.ocmobile.ui.theme.Oc
import app.ocmobile.ui.theme.OcTheme
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The README's screenshots: English, made-up chats. They go to app/build/shots/readme, tools/readme_shots.py puts them into docs/readme. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "en-w411dp-h840dp-xxhdpi")
class ReadmeShotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun back() { I18n.lang = "system"; PhoneControl.state.value = PhoneControl.State.Missing }

    private val hour = 3_600_000L
    private val now = System.currentTimeMillis()

    private fun wire() {
        val a = compose.activity.application
        Graph.app = a
        a.applicationInfo.nativeLibraryDir = a.filesDir.absolutePath
        Graph.prefs = Prefs(a).apply { colorMode = "dark"; modelId = "deepseek-v4.1-flash"; providerId = "opencode"; opencodeVersion = "1.19.6"; language = "en"; teamMode = "off"; teamMembers = "[]"; teamLocked = ""; teamPool = ""; teamFileLast = ""; winter = false; accessBannerHidden = true }
        I18n.lang = "en"
        Graph.paths = RuntimePaths(a)
        Graph.devices = Devices(Graph.prefs)
        Graph.api = OpenCodeApi(Graph.prefs)
        Graph.runtime = RuntimeController(a, Graph.paths, Graph.prefs, Graph.api).apply { state.value = RuntimeState.Starting /* no server here, and a starting one is not an error */ }
        Graph.events = EventHub(Graph.api, Graph.runtime)
        Graph.chats = ChatHub(Graph.api, Graph.events, Graph.prefs)
        Graph.catalog = Catalog(Graph.api, Graph.prefs, Graph.events)
        Graph.catalog.providers.value = listOf(ProviderInfo("opencode", "OpenCode Zen", models = mapOf("deepseek-v4.1-flash" to ModelInfo("deepseek-v4.1-flash", "DeepSeek V4.1 Flash", "opencode"))))
        Graph.usage = UsageTracker(a, Graph.api, Graph.prefs, Graph.events)
    }

    private fun shot(name: String, before: () -> Unit = {}, then: () -> Unit = {}, content: @Composable () -> Unit) {
        wire(); before()
        compose.mainClock.autoAdvance = false
        compose.setContent { OcTheme { Box(Modifier.fillMaxSize().background(Oc.c.bg)) { content() } } }
        compose.mainClock.advanceTimeBy(3_000)
        then()
        repeat(4) { Thread.sleep(150); compose.mainClock.advanceTimeBy(200) }
        for (bad in listOf("Failed to connect", "127.0.0.1", "Starting OpenCode")) assertEquals("$name shows $bad", 0, compose.onAllNodesWithText(bad, substring = true).fetchSemanticsNodes().size)
        val dir = File("build/shots/readme").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun sessions(vararg titles: String) {
        val l = titles.mapIndexed { i, t -> Session(id = "ses_${i + 1}", title = t, directory = "/root/chats", time = TimeInfo(created = now - i * 7 * hour, updated = now - i * 7 * hour)) }
        val f = ChatHub::class.java.getDeclaredField("all").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(Graph.chats) as MutableStateFlow<Map<String, Session>>).value = l.associateBy { it.id }
        Graph.chats.sessions.value = l
    }

    private fun q(t: String) = JsonPrimitive(t).toString()
    private fun part(json: String) = Part(OcJson.parseToJsonElement(json) as JsonObject)
    private fun text(id: String, t: String) = part("""{"id":"$id","type":"text","text":${q(t)}}""")
    private fun say(id: String, role: String, vararg parts: Part) {
        val c = Graph.chats.chat("ses_1")
        c.messages.add(ChatMessage(id, MessageInfo(id = id, sessionID = "ses_1", role = role, modelID = "deepseek-v4.1-flash", time = TimeInfo(created = now - 90_000, completed = now))).also { it.parts.addAll(parts) })
        c.loading = false
    }

    private fun plot() {
        sessions("Throwing a ball")
        say("m1", "user", text("u", "I throw a ball up at 14 m/s from a 1.5 m height. When does it land?"))
        say("m2", "assistant", text("a", "It lands after **2.96 s**. The height is\n\n```plot\ntitle: Height of the ball, m\nx: 0..3.2\ny: 0..13\ny = -4.9*x^2 + 14*x + 1.5\npoints: (1.43, 11.5) (2.96, 0)\n```\n\nThe top point is 11.5 m, 1.43 s after the throw. Air resistance is left out."))
    }

    private fun orchestra() {
        sessions("A site for the coffee shop")
        Team.play("manual")
        val (a, b, c) = Team.members.map { Team.slug(it.name) }
        val t = now - 90_000
        fun play(i: Int, who: String, what: String, from: Long, to: Long) = part("""{"id":"p$i","type":"tool","tool":"task","callID":"c$i","state":{"status":"completed","input":{"subagent_type":"$who","description":"$what","prompt":"x"},"time":{"start":${t + from},"end":${t + to}}}}""")
        say("m1", "user", text("u", "Make a site for a small coffee shop: menu, map, opening hours"))
        say("m2", "assistant", text("a0", "Two parts can go at once, so I split the work."),
            play(1, a, "Look at the logo and colors", 0, 21_000), play(2, a, "Collect the menu and prices", 2_000, 30_000), play(3, b, "Build the menu page", 31_000, 66_000), play(4, b, "Map and opening hours", 33_000, 58_000), play(5, c, "Check it on a narrow screen", 66_000, 84_000),
            text("a1", "The site is ready in `coffee/index.html`.\n\n- The menu takes prices from one file\n- The map opens in your maps app\n- Checked at 360 and 411 dp"))
    }

    private fun game() {
        sessions("Snake")
        val f = Graph.paths.host("/root/chats/snake.html").apply { parentFile!!.mkdirs(); writeText("<title>Snake</title><canvas></canvas><script>addEventListener('keydown',go);requestAnimationFrame(go)</script>") }
        val b = Bitmap.createBitmap(720, 1000, Bitmap.Config.ARGB_8888); val k = android.graphics.Canvas(b); val p = android.graphics.Paint()
        k.drawColor(0xFF10261A.toInt()); p.color = 0xFF6FCF7C.toInt(); for (i in 0..6) k.drawRect(120f + i * 44, 240f, 160f + i * 44, 280f, p)
        p.color = 0xFFE5604D.toInt(); k.drawRect(560f, 340f, 600f, 380f, p)
        val shots = PageShots::class.java.getDeclaredField("shots").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (shots.get(PageShots) as MutableMap<String, ImageBitmap>)[Integer.toHexString(f.path.hashCode()) + "-" + f.lastModified()] = b.asImageBitmap()
        say("m1", "user", text("u", "Make a snake game"))
        say("m2", "assistant", part("""{"id":"w","type":"tool","tool":"write","callID":"w","state":{"status":"completed","input":{"filePath":"/root/chats/snake.html","content":"x"},"output":"ok","time":{"start":1,"end":2}}}"""),
            text("t", "Done. The snake gets faster with every apple.\n\n```next\nAdd sounds\nKeep the best score\n```"))
    }

    @Test fun home() = shot("home") { HomeScreen(Nav(), {}) }
    @Test fun chatPlot() = shot("chat-plot", ::plot) { ChatScreen("ses_1", Nav(), {}) }
    @Test fun chatOrchestra() = shot("chat-orchestra", ::orchestra) { ChatScreen("ses_1", Nav(), {}) }
    @Test fun orchestraPage() = shot("orchestra", { Team.play("manual") }) { TeamScreen(Nav()) }
    @Test fun chatGame() = shot("chat-game", ::game) { ChatScreen("ses_1", Nav(), {}) }
    @Test fun phone() = shot("phone", { Graph.prefs.phoneControl = true; Graph.prefs.phoneTools = true }, { PhoneControl.state.value = PhoneControl.State.Ready }) { PhoneToolsScreen(Nav()) }
    @Test fun menu() = shot("menu", { sessions("A site for the coffee shop", "Throwing a ball", "Snake", "Plan for the exam week", "Rename photos by date", "Bot for the class chat", "Why the build fails") }) { AlmostDrawer(Nav(), true) {} }
    /** A game in the middle of the opening, your move. */
    private fun chess() {
        ChessGame.load(); ChessGame.talkOn(true)
        val moves = "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d4 e5d4 c3d4 c5b4 b1c3 f6e4 e1g1 e4c3 b2c3 b4c3".split(" ")
        val e = ChessEntry("readme", false, "engine", 3, moves, null, "", now, now)
        ChessGame::class.java.getDeclaredMethod("show", ChessEntry::class.java).apply { isAccessible = true }.invoke(ChessGame, e)
        val line = ChessGame::class.java.getDeclaredField("line\$delegate").apply { isAccessible = true }.get(ChessGame)
        @Suppress("UNCHECKED_CAST") (line as MutableState<String>).value = "Your knight was brave. Was."
    }
    @Test fun chessGame() = shot("chess", ::chess) { ChessScreen() }
}
