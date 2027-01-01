package app.ocmobile.ui.screens

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import app.ocmobile.ui.components.tap
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.Graph
import app.ocmobile.data.Team
import app.ocmobile.ui.Nav
import app.ocmobile.ui.components.IconBtn
import app.ocmobile.ui.components.OcDialog
import app.ocmobile.ui.components.OcTextField
import app.ocmobile.ui.components.PickHeader
import app.ocmobile.ui.components.PickRow
import app.ocmobile.ui.components.PickSearch
import app.ocmobile.ui.components.PickerFrame
import app.ocmobile.ui.components.SectionLabel
import app.ocmobile.ui.components.Segmented
import app.ocmobile.ui.components.SettingsGroup
import app.ocmobile.ui.components.SettingsRow
import app.ocmobile.ui.components.OcSwitch
import app.ocmobile.ui.components.TopBar
import app.ocmobile.ui.components.Txt
import app.ocmobile.ui.theme.Ic
import app.ocmobile.ui.theme.Oc
import app.ocmobile.ui.theme.screenBackdrop
import kotlinx.coroutines.launch

/** Minutes one command may run; "0" is no limit of ours. */
/** Who draws when the agent makes a picture. A key costs money, so it is chosen here by hand. */
val PICTURES = listOf("free" to "Free", "google" to "Google", "openai" to "OpenAI", "openrouter" to "OpenRouter", "off" to "Off") // i18n-ignore

val COMMAND_LIMITS = listOf("2" to "2 min", "10" to "10 min", "30" to "30 min", "0" to "No limit")

/**
 * "Team": off, your own team (name, role and model for each) or automatic
 * (a set of models and a cap, the main agent decides the rest). Changes go straight into the OpenCode config.
 */
@Composable
fun TeamScreen(nav: Nav) {
    val c = Oc.c
    val prefs = Graph.prefs
    Column(Modifier.fillMaxSize().screenBackdrop("Team")) {
        TopBar("Orchestra", left = { IconBtn(Ic.Back, { nav.pop() }) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp)) {
            TeamPanel(addNow = Team.addRequested.also { Team.addRequested = false })
            SectionLabel("Working style")
            SettingsGroup {
                var brief by remember { mutableStateOf(prefs.brainStyle) }
                SettingsRow("Brief, and checks every step", subtitle = "Shorter replies and fewer tokens; re-reads its edits and runs the checks before handing work back.", trailing = {
                    OcSwitch(brief) { brief = it; prefs.brainStyle = it; app.ocmobile.data.Brain.writeSettings() }
                })
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                var prune by remember { mutableStateOf(prefs.brainPrune) }
                Txt("Long tool output is cut to its beginning and end; the whole text goes to a file it reads in parts.", Modifier.padding(start = 4.dp, bottom = 8.dp), size = 13.sp, color = c.textDim, lineHeight = 18.sp)
                Segmented(listOf("0" to "Keep", "8000" to "8k", "12000" to "12k", "20000" to "20k"), prune, { prune = it; prefs.brainPrune = it; app.ocmobile.data.Brain.writeSettings() })
                var minutes by remember { mutableStateOf(prefs.commandMinutes) }
                Txt("Time limit for one command. A command that hangs is stopped and the agent goes on.", Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp), size = 13.sp, color = c.textDim, lineHeight = 18.sp)
                Segmented(COMMAND_LIMITS, minutes, { minutes = it; prefs.commandMinutes = it; app.ocmobile.data.Brain.writeSettings() })
            }
            SectionLabel("Pictures")
            var who by remember { mutableStateOf(prefs.pictures) }
            // five names don't fit one line in other languages
            SettingsGroup {
                PICTURES.forEach { (id, name) ->
                    SettingsRow(name, onClick = { who = id; prefs.pictures = id; app.ocmobile.data.Brain.writeSettings() },
                        trailing = if (who == id) ({ app.ocmobile.ui.components.Ico(app.ocmobile.ui.theme.Ic.Check, tint = c.text, size = 20.dp) }) else null)
                }
            }
            Txt(
                when (who) {
                    "free" -> "Pollinations draws them, without an account and one at a time. It gets the description of the picture."
                    "off" -> "The agent doesn't make pictures."
                    else -> "Drawn with your key from Providers. Each picture costs money there."
                },
                Modifier.padding(horizontal = 20.dp).padding(top = 10.dp), size = 13.sp, color = c.textDim, lineHeight = 18.sp,
            )
        }
    }
}

/**
 * The orchestra: solo or together, the stage with its players, and each player as a card with its role and model,
 * switched on or off right there. Used in the model picker (a page like More models) and on the Orchestra screen.
 * [onAll] adds a row to the full screen.
 */
@Composable
fun TeamPanel(addNow: Boolean = false, onAll: (() -> Unit)? = null, onCreated: (() -> Unit)? = null) {
    val c = Oc.c
    val prefs = Graph.prefs
    val scope = rememberCoroutineScope()
    // the agent may have changed its helpers in the team file since
    remember { Team.readFile(); 0 }
    var mode by remember { mutableStateOf(prefs.teamMode) }
    var members by remember { mutableStateOf(Team.members) }
    var pool by remember { mutableStateOf(Team.pool) }
    var max by remember { mutableStateOf(prefs.teamMax) }
    var freely by remember { mutableStateOf(prefs.teamFreely) }
    var thinking by remember { mutableStateOf(prefs.teamThinking) }
    var levels by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(if (addNow) -1 else null) }      // helper index; -1 means new
    var poolPicker by remember { mutableStateOf(false) }
    fun save() = scope.launch { Team.sync(force = true) }
    fun play(m: String) { Team.play(m); mode = m; members = Team.members; save() }
    val on = mode != "off"

    Column(Modifier.padding(horizontal = 16.dp)) {
        // before it was ever turned on the stage shows who would play
        if (mode != "auto") app.ocmobile.ui.components.OrchestraStage(members, on, { editing = it })
        Segmented(listOf("off" to "Solo", "on" to "Orchestra"), if (on) "on" else "off", { play(if (it == "off") "off" else "manual") })
        Txt(
            when (mode) {
                "manual" -> "cl0udly conducts: it splits a big task, the players work side by side, then the work is checked and put together. Small tasks it does alone."
                "auto" -> "cl0udly conducts and picks a model for each part itself, a stronger one for the hard parts. Small tasks it does alone."
                else -> "One agent does everything, step after step."
            },
            Modifier.padding(top = 10.dp, start = 4.dp, bottom = 6.dp), size = 14.sp, color = c.textDim, lineHeight = 20.sp,
        )
        androidx.compose.animation.AnimatedVisibility(mode == "manual") {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                members.forEachIndexed { i, m ->
                    androidx.compose.runtime.key(m.name) {
                        val pop = remember { androidx.compose.animation.core.Animatable(if (Team.justAdded == m.name) 0f else 1f) }
                        LaunchedEffect(Unit) { pop.animateTo(1f, androidx.compose.animation.core.tween(app.ocmobile.ui.theme.Mo.MEDIUM, easing = app.ocmobile.ui.theme.Mo.Out)) }
                        Box(Modifier.graphicsLayer { scaleX = 0.6f + 0.4f * pop.value; scaleY = 0.6f + 0.4f * pop.value; alpha = pop.value.coerceIn(0f, 1f) }) {
                            MemberCard(m, { editing = i }) { v -> members = members.map { if (it == m) it.copy(on = v) else it }; Team.members = members; save() }
                        }
                    }
                }
                AddCard("Add a player") { editing = -1 }
            }
        }
        androidx.compose.animation.AnimatedVisibility(mode == "auto") {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                Txt("At most", Modifier.padding(start = 4.dp), size = 13.sp, color = c.textDim)
                Segmented(listOf("1" to "1", "2" to "2", "3" to "3", "4" to "4", "5" to "5"), max, { max = it; prefs.teamMax = it })
                Txt("Models it can pick", Modifier.padding(start = 4.dp, top = 6.dp), size = 13.sp, color = c.textDim)
                pool.forEach { ref ->
                    val (p, m) = ref.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                    var always by remember(ref) { mutableStateOf(ref in Team.always) }
                    Card {
                        Avatar(modelName(p, m))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Txt(modelName(p, m), size = 16.sp, maxLines = 1)
                            Txt(app.ocmobile.data.I18n.t(Team.cost(ref)) + app.ocmobile.data.I18n.t(if (always || freely) ", starts without asking you" else ", asks you before it starts"), size = 13.sp, color = c.textDim, maxLines = 2)
                        }
                        if (!freely) OcSwitch(always) { always = it; Team.setAlways(ref, it); Graph.chats.forgetRules() }
                        IconBtn(Ic.Close, { pool = pool - ref; Team.pool = pool; save() }, tint = c.textDim, size = 36.dp, iconSize = 17.dp)
                    }
                }
                AddCard("Add a model") { poolPicker = true }
            }
        }
        androidx.compose.animation.AnimatedVisibility(on) {
            Column(Modifier.padding(top = 14.dp).clip(Oc.round(20.dp)).border(1.dp, c.border, Oc.round(20.dp))) {
                SettingsRow("Pick models itself", subtitle = "Instead of your players: the conductor decides how many it needs and on which model", trailing = {
                    OcSwitch(mode == "auto") { play(if (it) "auto" else "manual") }
                })
                SettingsRow("How deep the players think", subtitle = if (thinking.isBlank()) "Auto: each model decides itself" else app.ocmobile.data.Levels.title(thinking), chevron = true, onClick = { levels = true })
                SettingsRow("Start without asking", subtitle = "Players on another model begin at once. Paid models spend your money", trailing = {
                    OcSwitch(freely) { freely = it; prefs.teamFreely = it; Graph.chats.forgetRules() }
                })
            }
        }
        if (onAll != null) {
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.layout.Box(Modifier.clip(Oc.round(20.dp)).background(c.surface).border(1.dp, c.border, Oc.round(20.dp))) {
                SettingsRow("All orchestra settings", icon = Ic.Sliders, chevron = true, onClick = onAll)
            }
        }
    }

    if (levels) OcDialog("How deep the players think", { levels = false }, dismissText = "Close") {
        Column {
            Txt("Deeper takes longer and spends more tokens. A model without the chosen level takes its closest one.", size = 14.sp, color = c.textDim, lineHeight = 20.sp)
            Spacer(Modifier.height(8.dp))
            app.ocmobile.data.Levels.FOR_PLAYERS.forEach { (id, _) ->
                val lv = app.ocmobile.data.Levels.of(id)
                app.ocmobile.ui.components.ChoiceRow(
                    if (id.isBlank()) "Auto" else lv.title, thinking == id,
                    { thinking = id; prefs.teamThinking = id; save(); levels = false }, subtitle = if (id.isBlank()) "Each model decides itself" else lv.sub,
                )
            }
        }
    }
    editing?.let { i ->
        val old = members.getOrNull(i)
        MemberDialog(old, onDelete = if (old != null) ({ members = members - old; Team.members = members; save(); editing = null }) else null, onDismiss = { editing = null }) { m ->
            members = if (old == null) members + m else members.map { if (it == old) m else it }
            // adding someone means wanting a team: switch it on
            Team.members = members
            if (mode != "manual") { mode = "manual"; prefs.teamMode = "manual" }
            save(); editing = null
            // a new one: its card pops in here, and its cloud flies into the row above the input
            if (old == null) { Team.justAdded = m.name; onCreated?.invoke() }
        }
    }
    if (poolPicker) ModelPicker({ poolPicker = false }) { p, m ->
        val ref = "$p/$m"
        if (ref !in pool) { pool = pool + ref; Team.pool = pool; save() }
        poolPicker = false
    }
}

@Composable
private fun Card(onClick: (() -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val c = Oc.c
    Row(
        Modifier.fillMaxWidth().clip(Oc.round(20.dp)).background(c.surface).border(1.dp, c.border, Oc.round(20.dp))
            .then(if (onClick != null) Modifier.tap(scale = 0.98f, onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, content = content,
    )
}

/** The helper's first letter in a circle, tinted by its name, so each one is easy to tell apart. */
@Composable
private fun Avatar(name: String, dim: Boolean = false) {
    val hue = (name.hashCode() and 0xffff) % 360
    val tint = androidx.compose.ui.graphics.Color.hsv(hue.toFloat(), 0.45f, 0.85f)
    androidx.compose.foundation.layout.Box(
        Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(tint.copy(alpha = if (dim) 0.12f else 0.22f)),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { Txt(name.trim().take(1).uppercase().ifBlank { "?" }, size = 17.sp, color = if (dim) Oc.c.textDim else tint, weight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
}

@Composable
private fun MemberCard(m: Team.Member, onEdit: () -> Unit, onToggle: (Boolean) -> Unit) {
    val c = Oc.c
    Card(onEdit) {
        // its own little cloud, the same one that waits above the input
        androidx.compose.foundation.layout.Box(Modifier.size(40.dp).graphicsLayer { alpha = if (m.on) 1f else 0.4f }, contentAlignment = androidx.compose.ui.Alignment.Center) {
            app.ocmobile.ui.components.HelperGlyph(if (m.on) "working" else "idle", 34.dp, Team.slug(m.name))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Txt(m.name, size = 16.sp, maxLines = 1, color = if (m.on) c.text else c.textDim)
            Txt(m.role, size = 13.sp, color = c.textDim, maxLines = 2, lineHeight = 17.sp)
            Txt(app.ocmobile.data.I18n.t(modelName(m.provider, m.model)) + if (m.edits) "" else ", " + app.ocmobile.data.I18n.t("doesn't edit files"), size = 12.sp, color = c.accent.copy(alpha = if (m.on) 1f else 0.5f), maxLines = 1, modifier = Modifier.padding(top = 3.dp))
        }
        OcSwitch(m.on, onToggle)
    }
}

@Composable
private fun AddCard(label: String, onClick: () -> Unit) {
    val c = Oc.c
    Row(
        Modifier.fillMaxWidth().clip(Oc.round(20.dp)).border(1.dp, c.border, Oc.round(20.dp)).tap(scale = 0.98f, onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        app.ocmobile.ui.components.Ico(Ic.Plus, tint = c.accent, size = 20.dp)
        Spacer(Modifier.size(10.dp))
        Txt(label, size = 16.sp, color = c.accent)
    }
}

private fun modelName(p: String, m: String): String =
    if (m.isBlank()) "chat model" else Graph.catalog.model(p, m)?.name?.ifBlank { null } ?: m

@Composable
internal fun MemberDialog(old: Team.Member?, onDelete: (() -> Unit)?, onDismiss: () -> Unit, onSave: (Team.Member) -> Unit) {
    val c = Oc.c
    var name by remember { mutableStateOf(old?.name ?: "") }
    var role by remember { mutableStateOf(old?.role ?: "") }
    var provider by remember { mutableStateOf(old?.provider ?: "") }
    var model by remember { mutableStateOf(old?.model ?: "") }
    var edits by remember { mutableStateOf(old?.edits ?: true) }
    var picking by remember { mutableStateOf(false) }
    OcDialog(if (old == null) "New player" else old.name, onDismiss, confirmText = if (old == null) "Create" else "Save", onConfirm = {
        if (name.isNotBlank() && role.isNotBlank()) onSave(Team.Member(name.trim(), role.trim(), provider, model, old?.on ?: true, edits))
    }) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            OcTextField(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "Name, e.g. Reviewer")
            Spacer(Modifier.height(10.dp))
            OcTextField(role, { role = it }, Modifier.fillMaxWidth(), placeholder = "What it does", singleLine = false, minLines = 2)
            Spacer(Modifier.height(6.dp))
            SettingsRow("Model", subtitle = modelName(provider, model), icon = Ic.Cpu, chevron = true, onClick = { picking = true })
            SettingsRow("Can edit files", trailing = { OcSwitch(edits) { edits = it } })
            if (onDelete != null) SettingsRow("Remove", icon = Ic.Trash, titleColor = c.danger, onClick = onDelete)
        }
    }
    if (picking) ModelPicker({ picking = false }, allowChatModel = true) { p, m -> provider = p; model = m; picking = false }
}

/** Pick a model from the connected providers; [allowChatModel] adds a "same as in chat" item. */
@Composable
internal fun ModelPicker(onDismiss: () -> Unit, allowChatModel: Boolean = false, onPick: (String, String) -> Unit) {
    val providers by Graph.catalog.providers.collectAsState()
    var query by remember { mutableStateOf("") }
    PickerFrame("Choose a model", onDismiss, skipHalf = false) {
        PickSearch(query, { query = it }, "Search models")
        LazyColumn(Modifier.heightIn(max = 520.dp).padding(bottom = 8.dp)) {
            if (allowChatModel) item { PickRow("Same as the chat", { onPick("", "") }) }
            providers.forEach { p ->
                val ms = p.models.values.filter { query.isBlank() || it.name.contains(query, true) || it.id.contains(query, true) }.sortedBy { it.name }
                if (ms.isNotEmpty()) {
                    item(key = "h-${p.id}") { PickHeader(p.name.ifBlank { p.id }) }
                    items(ms, key = { p.id + "/" + it.id }) { m -> PickRow(m.name.ifBlank { m.id }, { onPick(p.id, m.id) }) }
                }
            }
        }
    }
}
