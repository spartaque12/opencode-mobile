package app.ocmobile.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.ocmobile.Graph
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The orchestra: the main agent conducts, its helpers play. Helpers are OpenCode subagents (the agent section of the config, mode = subagent);
 * the main agent hands them parts of the task with the task tool, and they work in parallel in child sessions.
 *  - manual: the user sets the lineup: name, role and model of each;
 *  - auto: the user gives a set of models and a cap, the main agent decides how many helpers
 *    to start and on which model (none for a simple task).
 * All helpers are named team-… so they can be found and removed from the config.
 */
object Team {
    @Serializable
    data class Member(val name: String, val role: String, val provider: String = "", val model: String = "", val on: Boolean = true, /** false: it reads and checks, OpenCode refuses its edits */ val edits: Boolean = true)

    /** Who plays when the user turns the orchestra on for the first time: on the chat's own model, so nothing has to be set up. */
    fun firstPlayers(): List<Member> = listOf(
        Member(I18n.t("Scout"), I18n.t("Reads the code and the web, finds what matters and reports it"), edits = false),
        Member(I18n.t("Builder"), I18n.t("Makes the change: writes and edits the files")),
        Member(I18n.t("Checker"), I18n.t("Checks the work, runs it and the tests, lists what is wrong"), edits = false),
    )

    /** "off", "manual" (the user's players) or "auto" (it picks the models); the first time there is a line-up ready. */
    fun play(mode: String) {
        if (mode == "manual" && members.isEmpty()) members = firstPlayers()
        prefs.teamMode = mode
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs get() = Graph.prefs

    val mode: String get() = prefs.teamMode

    /** "Add sub-agent" from the + sheet: the Sub-agents screen opens with the new-helper form. */
    var addRequested = false

    /** A helper just created: its cloud flies into the row above the input once. */
    var justAdded by androidx.compose.runtime.mutableStateOf<String?>(null)
    val on: Boolean get() = mode != "off"

    var members: List<Member>
        get() = runCatching { json.decodeFromString<List<Member>>(prefs.teamMembers) }.getOrDefault(emptyList())
        set(v) { prefs.teamMembers = json.encodeToString(v) }

    /** Models for auto mode: provider/model; empty means the current model. */
    var pool: List<String>
        get() = prefs.teamPool.split(',').map { it.trim() }.filter { it.contains('/') }
        set(v) { prefs.teamPool = v.joinToString(",") }

    val max: Int get() = prefs.teamMax.toIntOrNull()?.coerceIn(1, 6) ?: 3

    /** Helpers that work without asking first ("Always" in Team or on the OK card), as provider/model. */
    val always: Set<String> get() = prefs.teamAlways.lines().filter { it.isNotBlank() }.toSet()
    fun setAlways(ref: String, on: Boolean) { prefs.teamAlways = (if (on) always + ref else always - ref).joinToString("\n") }

    /** Players on the chat's own model: the user picked it already, there is nothing to ask about. */
    fun own(): List<String> = when (mode) {
        "manual" -> members.filter { it.on && (it.provider.isBlank() || it.model.isBlank()) }.map { slug(it.name) }
        "auto" -> if (pool.isEmpty()) agents().keys.toList() else emptyList()
        else -> emptyList()
    }

    /** The helper name that runs on [ref], if one does. */
    fun helperFor(ref: String): String? = when (mode) {
        "manual" -> members.firstOrNull { "${it.provider}/${it.model}" == ref }?.let { slug(it.name) }
        "auto" -> slug(label(ref)).takeIf { ref in pool.ifEmpty { listOf("${prefs.providerId}/${prefs.modelId}") } }
        else -> null
    }

    /** The model a helper runs on, as provider/model, from its config entry. */
    fun refOf(agent: String): String? = when (mode) {
        "manual" -> members.firstOrNull { slug(it.name) == agent }?.let { m -> if (m.provider.isNotBlank() && m.model.isNotBlank()) "${m.provider}/${m.model}" else null }
        "auto" -> pool.ifEmpty { listOf("${prefs.providerId}/${prefs.modelId}") }.firstOrNull { slug(label(it)) == agent }
        else -> null
    }

    /** A helper's name for people: the member's name, or its model. */
    fun display(agent: String?): String = when {
        agent.isNullOrBlank() -> "Helper"
        agent == "general" -> "General helper"
        agent == "explore" -> "Explorer"
        else -> members.firstOrNull { slug(it.name) == agent }?.name ?: refOf(agent)?.let(::label) ?: agent.removePrefix("team-")
    }

    /** Who a helper is, in one line: people saw "Explorer" over a cloud and asked who that was. */
    fun role(agent: String?): String = when {
        agent == "explore" -> "OpenCode's own helper: the main agent sends it to search the code and read files, then it reports back"
        agent == "general" -> "OpenCode's own helper: the main agent hands it a part of the task"
        members.any { slug(it.name) == agent } -> "A helper from your team"
        else -> "A helper the main agent started for part of the task"
    }

    /** What a model costs: free, part of a subscription, or the price per million tokens. */
    fun cost(ref: String?): String {
        if (ref == null) return "chat model"
        val (p, m) = ref.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val c = Graph.catalog.model(p, m)?.cost
        fun num(k: String) = (c?.get(k) as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
        val inp = num("input"); val out = num("output")
        fun f(d: Double) = if (d >= 10) String.format(java.util.Locale.US, "%.0f", d) else String.format(java.util.Locale.US, "%.2f", d).trimEnd('0').trimEnd('.')
        return when {
            // without a key Pollinations now refuses anything over 16,000 characters, less than OpenCode's own prompt
            p == "pollinations" -> "needs a Pollinations key"
            m.endsWith("-free") -> "free"
            p == "opencode-go" -> "subscription: OpenCode Go"
            p == "github-copilot" || p == "copilot-chat" -> "subscription: GitHub Copilot"
            inp == 0.0 && out == 0.0 -> "free"
            else -> "paid: \$${f(inp)} in, \$${f(out)} out per 1M tokens"
        }
    }

    /** What is left of the subscription, as the main agent sees it. */
    private fun budget(): String? {
        val s = Graph.usage.snapshot.value
        val w = listOf(s.fiveHour, s.week, s.month).filter { it.limit > 0 }
        if (w.isEmpty()) return null
        val official = w.all { it.official }
        return "Subscription spent so far (${if (official) "from opencode.ai" else "counted by the app"}): " + w.joinToString("; ") { // i18n-ignore
            if (it.official) "${it.label} ${it.percent.toInt()}%"
            else "${it.label} \$${String.format(java.util.Locale.US, "%.2f", it.used)} of \$${String.format(java.util.Locale.US, "%.0f", it.limit)}"
        } + ". When a window is nearly used up, prefer free helpers."
    }

    fun slug(name: String) = "team-" + name.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').ifBlank { "helper" }

    private fun label(ref: String): String {
        val (p, m) = ref.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        return Graph.catalog.model(p, m)?.name?.ifBlank { null } ?: m
    }

    /** The names of today's lineup: only these may be called (ChatHub.permissionRules). */
    fun names(): Set<String> = agents().keys

    /**
     * The model and how deep it thinks. OpenCode takes an agent's level only together with its own model, so a player on
     * the chat's model gets that model by name. Auto writes an empty level: the config is merged, an old one would stay.
     */
    private fun kotlinx.serialization.json.JsonObjectBuilder.mind(ref: String?) {
        val want = prefs.teamThinking
        if (want.isNotBlank()) prefs.teamPinned = true
        val model = ref ?: "${prefs.providerId}/${prefs.modelId}".takeIf { prefs.teamPinned && prefs.modelId.isNotBlank() }
        if (model != null) put("model", model)
        if (!prefs.teamPinned || model == null) return
        val (p, m) = model.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        put("variant", if (want.isBlank()) "" else Levels.nearest(Levels.ordered(Graph.catalog.model(p, m)), want))
    }

    /** Helpers that should be in the config now: name → agent description. */
    private fun agents(): Map<String, JsonObject> = when (mode) {
        "manual" -> members.filter { it.on }.associate { m ->
            val slug = slug(m.name)
            val locked = prefs.teamLocked.lines()
            if (!m.edits && slug !in locked) prefs.teamLocked = (locked + slug).filter { it.isNotBlank() }.joinToString("\n")
            slug to buildJsonObject {
                put("mode", "subagent")
                // turned off before and on again: the config is merged, the old "disable" would stay
                put("disable", false)
                put("description", "${m.name}: ${m.role}".take(300))
                mind(if (m.provider.isNotBlank() && m.model.isNotBlank()) "${m.provider}/${m.model}" else null)
                put("prompt", "You are ${m.name}, a member of a small team led by the main agent. Your role: ${m.role}. " + // i18n-ignore
                    "Do only the part you were given, do it well, and finish with a short report of what you did and what you found." + // i18n-ignore
                    (if (m.edits) "" else " You read and check; you don't change files, not through commands either. Say what should change and where.")) // i18n-ignore
                // the config is merged, so a ban once written has to be taken back in words
                if (!m.edits || slug in locked) put("permission", buildJsonObject { put("edit", if (m.edits) "allow" else "deny") })
            }
        }
        "auto" -> pool.ifEmpty { listOf("${prefs.providerId}/${prefs.modelId}") }.associate { ref ->
            slug(label(ref)) to buildJsonObject {
                put("mode", "subagent")
                put("disable", false)
                put("description", "General helper on ${label(ref)}. Give it a self-contained part of the task.") // i18n-ignore
                mind(ref)
                put("prompt", "You are a helper in a team led by the main agent. Do exactly the part you were given and finish with a short report.") // i18n-ignore
            }
        }
        else -> emptyMap()
    }

    /**
     * Writes the helpers to the shared OpenCode config and disables old team-… ones. Called when the mode or lineup changes
     * and before sending, if the team is on.
     */
    @Volatile private var synced: String? = null

    suspend fun sync(force: Boolean = false) {
        readFile()
        writeFile()
        val want = agents()
        // the same lineup is already written: leave the config alone, OpenCode rereads it on every edit
        val key = want.toString()
        if (!force && key == synced) return
        // the config may already hold this lineup (from before the app restarted): writing it again makes OpenCode
        // reload, and that cut the replies running in the other chats ("All fibers interrupted")
        if (!force && sameOnDisk(want)) { synced = key; return }
        val have = runCatching { Graph.api.agents().map { it.name }.filter { it.startsWith("team-") } }.getOrDefault(emptyList()) + onDisk().keys
        val patch = buildJsonObject {
            put("agent", buildJsonObject {
                want.forEach { (k, v) -> put(k, v) }
                (have - want.keys).forEach { put(it, buildJsonObject { put("disable", true) }) }
            })
        }
        // shared config: chats and projects live in different folders, helpers are needed in all of them
        // another chat is answering: a reload would cut it off, the lineup goes in with the next message
        if (!force && Graph.chats.statuses.value.isNotEmpty()) return
        if (runCatching { Graph.api.patchGlobalConfig(patch) }.isSuccess) synced = key
    }

    /** The team-… helpers left on in the global config file. */
    private fun onDisk(): Map<String, JsonElement> = if (Graph.devices.isRemote) emptyMap() else runCatching {
        ((Json.parseToJsonElement(Graph.paths.host("/root/.config/opencode/opencode.jsonc").readText()) as JsonObject)["agent"] as JsonObject)
            .filterKeys { it.startsWith("team-") }.filterValues { (it as? JsonObject)?.get("disable")?.toString() != "true" }
    }.getOrDefault(emptyMap())

    /** The global config file already has exactly these helpers, and no other team-… one left on. */
    private fun sameOnDisk(want: Map<String, JsonObject>): Boolean {
        if (Graph.devices.isRemote) return false
        val live = onDisk()
        return live.keys == want.keys && want.all { (k, v) -> (live[k] as? JsonObject)?.let { have -> v.all { (f, x) -> have[f] == x } } == true }
    }

    // ---------- the team file: the main agent can change its helpers itself ----------

    /** Where the agent sees the lineup (inside the environment) and where the app reads it back. */
    const val FILE = "/root/.config/opencode/cl0udly-team.json"
    private val file get() = Graph.paths.host(FILE)
    private val pretty = Json { prettyPrint = true; encodeDefaults = true }

    @Serializable
    private data class Lineup(val mode: String, val max: Int, val members: List<FileMember>, val pool: List<String>, val thinking: String = "")
    @Serializable
    private data class FileMember(val name: String, val role: String, val model: String = "", val on: Boolean = true, val edits: Boolean = true)

    private fun lineupText() = pretty.encodeToString(Lineup(
        mode, max,
        members.map { FileMember(it.name, it.role, if (it.model.isBlank()) "" else "${it.provider}/${it.model}", it.on, it.edits) },
        pool, prefs.teamThinking,
    ))

    /** The agent edited the file since the app last wrote it: take its lineup. */
    fun readFile() {
        if (Graph.devices.isRemote) return
        val text = runCatching { file.readText() }.getOrNull() ?: return
        if (text == prefs.teamFileLast) return
        runCatching {
            val l = json.decodeFromString<Lineup>(text)
            if (l.mode in setOf("off", "manual", "auto")) prefs.teamMode = l.mode
            prefs.teamMax = l.max.coerceIn(1, 6).toString()
            members = l.members.filter { it.name.isNotBlank() }.map { m ->
                val (p, id) = m.model.split('/', limit = 2).let { if (it.size == 2) it[0] to it[1] else "" to "" }
                Member(m.name.trim(), m.role.trim(), p, id, m.on, m.edits)
            }
            pool = l.pool.filter { it.contains('/') }
            if (Levels.FOR_PLAYERS.any { it.first == l.thinking }) prefs.teamThinking = l.thinking
        }
    }

    fun writeFile() {
        if (Graph.devices.isRemote) return
        val text = lineupText()
        if (text == prefs.teamFileLast && file.exists()) return
        runCatching { file.parentFile?.mkdirs(); file.writeText(text); prefs.teamFileLast = text }
    }

    /** How the agent changes its helpers: one short line, so it costs almost nothing. */
    private fun manage(): String? = if (Graph.devices.isRemote) null else
        "You can manage your helper subagents yourself: edit $FILE (mode off|manual|auto; members: name, role, model \"provider/model\" or empty for the chat's model, on true|false, edits false for one that only reads; " +
            "pool: models for auto; max; thinking \"\"|low|medium|high|max: how deep the helpers think, empty lets each model decide). Add, rename, switch off or change a helper's model there; it applies from the next message. Tell the user what you changed."

    // people saw the main agent hand a helper the whole chat (even its archive) instead of saying what to do
    private const val BRIEF = "Brief each helper in your own words: the goal, the files or places involved, what done looks like and " + // i18n-ignore
        "what to report back. Never paste the conversation, attach the chat archive or past-chat exports to a helper." // i18n-ignore

    /** How to conduct: what waits for what, who may touch which file, and a check at the end. */
    private const val CONDUCT = "How to conduct:\n" + // i18n-ignore
        "1. A small task you do yourself, without helpers.\n" + // i18n-ignore
        "2. Otherwise write your plan with todowrite first: the parts, who takes each one, and which part waits for which.\n" + // i18n-ignore
        "3. Start all parts that don't wait for anything together: several task calls in one message. Start the next ones when their results are in, and put those results into the brief.\n" + // i18n-ignore
        "4. Two helpers never change the same file at the same time.\n" + // i18n-ignore
        "5. When something was built, have it checked: by a helper whose role is checking, else by yourself. Send what is wrong back once with the exact problem, then finish it yourself.\n" + // i18n-ignore
        "6. You put it together and answer the user. Give each task call a short plain description: the user sees it on the screen." // i18n-ignore

    /** Note to the main agent attached to every message: how to use the team and how to change it. */
    fun instruction(): String? {
        val list = agents()
        if (list.isEmpty() || !on) return manage()
        val names = list.entries.joinToString("\n") { (k, v) -> "- $k — " + ((v["description"] as? JsonPrimitive)?.content ?: "") + " (" + cost(refOf(k)) + ")" } +
            (if (prefs.teamFreely) "" else "\nThe user may be asked before a helper on another model starts.") + // i18n-ignore
            "\nPrefer free and subscription helpers; paid ones spend the user's money." +
            (budget()?.let { "\n$it" } ?: "")
        return listOfNotNull(when (mode) {
            "manual" -> "You conduct an orchestra: you split the task, these subagents play their parts through the task tool, and you combine the results.\n$names" // i18n-ignore
            else -> "You conduct an orchestra of up to $max helpers at once, called through the task tool. " + // i18n-ignore
                "Pick a stronger model for hard parts and a faster one for simple parts. Helpers:\n$names" // i18n-ignore
        }, CONDUCT, BRIEF, manage()).joinToString("\n\n")
    }
}
