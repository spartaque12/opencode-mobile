package app.ocmobile.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.ocmobile.Graph
import app.ocmobile.api.EventHub
import app.ocmobile.api.MessageInfo
import app.ocmobile.api.OcJson
import app.ocmobile.api.OpenCodeApi
import app.ocmobile.api.Part
import app.ocmobile.api.TimeInfo
import app.ocmobile.data.Catalog
import app.ocmobile.data.ChatHub
import app.ocmobile.data.ChatMessage
import app.ocmobile.data.Devices
import app.ocmobile.data.I18n
import app.ocmobile.data.PhoneControl
import app.ocmobile.data.Prefs
import app.ocmobile.data.Team
import app.ocmobile.data.UsageTracker
import app.ocmobile.runtime.RuntimeController
import app.ocmobile.runtime.RuntimePaths
import app.ocmobile.ui.components.HelperRun
import app.ocmobile.ui.components.Note
import app.ocmobile.ui.components.ScoreCard
import app.ocmobile.ui.components.clock
import app.ocmobile.ui.components.notes
import app.ocmobile.ui.screens.CloudSnake
import app.ocmobile.ui.screens.ConnectFour
import app.ocmobile.ui.screens.FlyingCloud
import app.ocmobile.ui.screens.MascotRoom
import app.ocmobile.ui.screens.MemberDialog
import app.ocmobile.ui.screens.PhoneToolsScreen
import app.ocmobile.ui.screens.RainCatch
import app.ocmobile.ui.screens.TeamScreen
import app.ocmobile.ui.theme.Oc
import app.ocmobile.ui.theme.OcTheme
import java.io.File
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val REAL_TIME = setOf("voice-dark", "voice-light", "whats-new", "whats-new-light")

/** The orchestra: its rules, its score, and its screens as pictures (app/build/shots). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "ru-w360dp-h800dp-xxhdpi")
class OrchestraTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun back() { I18n.lang = "system"; PhoneControl.state.value = PhoneControl.State.Missing }

    private fun wire(mode: String = "dark") {
        val a = compose.activity.application
        Graph.app = a
        a.applicationInfo.nativeLibraryDir = a.filesDir.absolutePath
        Graph.prefs = Prefs(a).apply { colorMode = mode; modelId = "deepseek-v4.1-flash"; providerId = "opencode"; language = "ru"; teamMode = "off"; teamMembers = "[]"; teamLocked = ""; teamPool = ""; teamFreely = false; teamFileLast = "" }
        I18n.lang = "ru"
        Graph.paths = RuntimePaths(a)
        Graph.devices = Devices(Graph.prefs)
        Graph.api = OpenCodeApi(Graph.prefs)
        Graph.runtime = RuntimeController(a, Graph.paths, Graph.prefs, Graph.api)
        Graph.events = EventHub(Graph.api, Graph.runtime)
        Graph.chats = ChatHub(Graph.api, Graph.events, Graph.prefs)
        Graph.catalog = Catalog(Graph.api, Graph.prefs, Graph.events)
        Graph.usage = UsageTracker(a, Graph.api, Graph.prefs, Graph.events)
    }

    private fun show(name: String, mode: String = "dark", before: () -> Unit = {}, content: @Composable () -> Unit) {
        wire(mode); before()
        compose.mainClock.autoAdvance = false
        compose.setContent { OcTheme { Box(Modifier.fillMaxSize().background(Oc.c.bg)) { content() } } }
        // in steps: the spoken words go by the real clock, and a window opens only after the first frame
        repeat(30) { compose.mainClock.advanceTimeBy(50); if (name in REAL_TIME) Thread.sleep(25) }
        val dir = File("build/shots").apply { mkdirs() }
        val root = compose.onAllNodes(isRoot()).let { all -> all[all.fetchSemanticsNodes().lastIndex] }
        File(dir, "$name.png").outputStream().use { root.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aReadyLineUpTheFirstTime() {
        wire()
        Team.play("manual")
        assertEquals(3, Team.members.size)
        assertEquals("on the chat's model nobody is asked about", 3, Team.own().size)
        val note = Team.instruction()!!
        assertTrue(note.contains("You conduct an orchestra") && note.contains("todowrite"))
        // the user's own line-up is never replaced
        Team.members = Team.members.take(1); Team.play("off"); Team.play("manual")
        assertEquals(1, Team.members.size)
    }

    @Test fun namesInAnyScriptStayApart() { assertFalse(Team.slug("侦察员") == Team.slug("工匠")); assertEquals("team-code-reviewer", Team.slug("Code Reviewer!")) }

    private fun run(id: String, status: String, start: Long?, end: Long?) = HelperRun(id, "team-a", "d", "", status, null, null, start, end)

    @Test fun theScoreInTime() {
        val n = notes(listOf(run("a", "done", 1_000, 6_000), run("b", "working", 6_000, null), run("c", "asking", null, null)), 11_000)
        assertEquals(0f, n[0]!!.from, 0.001f); assertEquals(0.5f, n[0]!!.to, 0.001f)
        assertEquals(0.5f, n[1]!!.from, 0.001f); assertEquals(1f, n[1]!!.to, 0.001f)
        assertNull(n[2])
        assertEquals("side by side: two rows; after one another: the same row", listOf(0, 1, 0), app.ocmobile.ui.components.rows(listOf(Note(0f, 0.3f), Note(0.1f, 0.4f), Note(0.4f, 1f))))
        assertEquals("1:24", clock(84_000)); assertEquals("1:02:10", clock(3_730_000))
    }

    /** #63: whatever is pasted into a player's role, "Save" stays on the screen. */
    @Test fun longRoleKeepsItsButton() {
        show("player-long-role") { MemberDialog(Team.Member("Проверяющий", "Проверь каждую страницу и напиши, что не так. ".repeat(80)), {}, {}, {}) }
        val b = compose.onNodeWithText("Сохранить").getUnclippedBoundsInRoot()
        assertTrue("Save ends at ${b.bottom}", b.bottom <= 800.dp && b.bottom - b.top > 5.dp)
    }

    private fun score(live: Boolean): List<Part> {
        val t = System.currentTimeMillis() - 84_000
        fun part(i: Int, agent: String, what: String, from: Long, to: Long?) = Part(OcJson.parseToJsonElement(
            """{"id":"p$i","type":"tool","tool":"task","callID":"c$i","state":{"status":"${if (to == null) "running" else "completed"}","input":{"subagent_type":"$agent","description":"$what","prompt":"x"},"time":{"start":${t + from}${if (to == null) "" else ",\"end\":${t + to}"}}}}""") as JsonObject)
        Team.play("manual")
        val (a, b, c) = Team.members.map { Team.slug(it.name) }
        val l = listOf(part(1, a, "Найти, где считаются цены", 0, 21_000), part(2, a, "Посмотреть, как у других", 2_000, 30_000), part(3, b, "Собрать страницу меню", 31_000, 66_000),
            part(4, c, "Проверить на узком экране", 66_000, if (live) null else 84_000))
        Graph.chats.chat("ses_1").messages.add(ChatMessage("msg_2", MessageInfo(id = "msg_2", sessionID = "ses_1", role = "assistant", time = TimeInfo(created = t))).also { it.parts.addAll(l) })
        return l
    }
    @Composable private fun Score(live: Boolean) { val l = androidx.compose.runtime.remember { score(live) }; Box(Modifier.padding(16.dp)) { ScoreCard("ses_1", l, live) } }
    @Test fun scoreDark() = show("score-dark") { Score(true) }
    @Test fun scoreLight() = show("score-light", "light") { Score(false) }

    /** A helper left in OpenCode's config by an older lineup was called; the last rule that matches decides. */
    @Test fun onlyTodaysPlayersCanBeCalled() {
        wire(); Team.play("manual")
        val rules = Graph.chats.permissionRules("auto")!!.map { it as kotlinx.serialization.json.JsonObject }
        fun of(agent: String) = rules.last { r ->
            fun v(k: String) = (r[k] as kotlinx.serialization.json.JsonPrimitive).content
            v("permission") in setOf("*", "task") && Regex(v("pattern").split("*").joinToString(".*") { Regex.escape(it) }).matches(agent)
        }.let { (it["action"] as kotlinx.serialization.json.JsonPrimitive).content }
        assertEquals("deny", of("team-deepseek-v4-1-flash-free"))
        assertTrue(Team.names().isNotEmpty())
        Team.names().forEach { assertEquals("allow", of(it)) }
        assertFalse(of("explore") == "deny")
    }

    @Test fun orchestraOff() = show("orchestra-off") { TeamScreen(Nav()) }
    @Test fun orchestraDark() = show("orchestra-dark", before = { Team.play("manual") }) { TeamScreen(Nav()) }
    @Test fun orchestraLight() = show("orchestra-light", "light", { Team.play("manual") }) { TeamScreen(Nav()) }
    @Test fun orchestraAuto() = show("orchestra-auto", before = { Team.play("auto") }) { TeamScreen(Nav()) }
    @Test fun phoneTools() = show("phone-tools", before = { Graph.prefs.phoneControl = true; Graph.prefs.phoneFree = true }) { PhoneToolsScreen(Nav()) }

    @Test fun room() = show("game-room") { MascotRoom(Nav()) }
    @Test fun rain() = show("game-rain") { RainCatch() }
    @Test fun snake() = show("game-snake") { CloudSnake() }
    @Test fun fly() = show("game-fly", "light") { FlyingCloud() }
    @Test fun four() = show("game-four", "light") { ConnectFour() }

    private fun said(text: String, sure: Int) = text.split(' ').mapIndexed { i, w -> almost.ears.Said(w, i < sure) }
    @Composable private fun Spoken(dark: Boolean) = androidx.compose.foundation.layout.Column(Modifier.padding(20.dp)) {
        almost.ears.LiveText("", said("Сделай экран спокойнее и покажи мне, что вышло", 5), androidx.compose.ui.text.TextStyle(color = Oc.c.text, fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp), fontFamily = Oc.body), Oc.c.textDim, { 0.5f }, true, true, Modifier)
        androidx.compose.foundation.layout.Row {
            almost.ears.OrbMood.entries.forEach { m ->
                val pics = androidx.compose.runtime.remember { app.ocmobile.ui.components.OrbBitmaps() }
                almost.ears.InkOrb(m, { 0.6f }, Modifier.padding(top = 30.dp, end = 12.dp).size(90.dp), dark, true, grid = 60, image = pics::image)
            }
        }
    }
    @Test fun voiceDark() = show("voice-dark") { Spoken(true) }
    @Test fun voiceLight() = show("voice-light", "light") { Spoken(false) }
    @Test fun dictationBar() = show("dictation-bar") {
        val d = androidx.compose.runtime.remember { app.ocmobile.ui.components.Dictation(Graph.app) }
        d.levels.indices.forEach { d.levels[it] = ((it * 37) % 90) / 100f }
        androidx.compose.foundation.layout.Column(Modifier.padding(top = 80.dp)) { app.ocmobile.ui.components.DictationBar(d, {}, {}, {}) }
    }
    @Test fun whatsNew() = show("whats-new") { Box(Modifier.padding(16.dp)) { app.ocmobile.ui.components.OctopusDemo() } }
    @Test fun whatsNewLight() = show("whats-new-light", "light") { Box(Modifier.padding(16.dp)) { app.ocmobile.ui.components.OctopusDemo() } }
}
