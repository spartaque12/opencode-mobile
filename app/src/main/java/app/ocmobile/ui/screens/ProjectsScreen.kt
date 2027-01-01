package app.ocmobile.ui.screens

import app.ocmobile.ui.theme.screenBackdrop
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.Graph
import app.ocmobile.ui.Nav
import app.ocmobile.ui.components.ChoiceRow
import app.ocmobile.ui.components.EmptyState
import app.ocmobile.ui.components.IconBtn
import app.ocmobile.ui.components.OcDialog
import app.ocmobile.ui.components.OcSheet
import app.ocmobile.ui.components.OcTextField
import app.ocmobile.ui.components.Pill
import app.ocmobile.ui.components.SettingsGroup
import app.ocmobile.ui.components.SettingsRow
import app.ocmobile.ui.components.TopBar
import app.ocmobile.ui.components.Txt
import app.ocmobile.ui.theme.Ic
import app.ocmobile.ui.theme.Oc
import java.io.File

const val WORK_ROOT = "/root/work"

/** Project directories: everything in /root/work, plus directories that already have sessions. */
fun knownProjects(): List<Pair<String, Int>> {
    val counts = Graph.chats.sessions.value.groupingBy { it.directory }.eachCount()
    // A remote device has no phone directories: take only what's known from sessions.
    if (Graph.devices.isRemote) return (counts.keys + listOf(Graph.prefs.currentDir)).filter { it.isNotBlank() }.distinct().map { it to (counts[it] ?: 0) }
    val onDisk = Graph.paths.host(WORK_ROOT).listFiles { f -> f.isDirectory && !f.name.startsWith(".") }?.map { "$WORK_ROOT/${it.name}" }.orEmpty()
    return (listOf(WORK_ROOT) + onDisk + counts.keys).distinct().map { it to (counts[it] ?: 0) }
}

private fun validName(n: String) = n.isNotBlank() && n.all { it.isLetterOrDigit() || it in "-_. " } && !n.startsWith(".")

@Composable
fun ProjectsScreen(nav: Nav, onMenu: () -> Unit) {
    val c = Oc.c
    val sessions by Graph.chats.sessions.collectAsState()
    var newProject by remember { mutableStateOf(false) }
    val projects = remember(sessions, newProject) { knownProjects() }
    Box(Modifier.fillMaxSize().screenBackdrop("ProjectsScreen1")) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Projects", left = { app.ocmobile.ui.components.MenuBtn(onMenu) })
            if (projects.isEmpty()) EmptyState(Ic.Folder, "No projects yet", "Projects you create show up here.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 120.dp)) {
                item {
                    SettingsGroup {
                        projects.forEach { (dir, n) ->
                            SettingsRow(
                                title = dir.removePrefix("/root/").ifBlank { "/" }, subtitle = "$n session${if (n == 1) "" else "s"}", icon = Ic.Folder,
                                trailing = { if (Graph.prefs.currentDir == dir) Txt("Active", size = 14.sp, color = c.link) },
                                onClick = { Graph.prefs.currentDir = dir; nav.root(app.ocmobile.ui.Route.Home) },
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp)) { Pill("New project", { newProject = true }, icon = Ic.Plus) }
    }
    if (newProject) NewProjectDialog { newProject = false }
}

@Composable
fun NewProjectDialog(onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    OcDialog("New project", onDone, "Create", {
        if (!validName(name)) { error = "Use letters, digits, space, - _ ."; return@OcDialog }
        val dir = "$WORK_ROOT/${name.trim()}"
        File(Graph.paths.rootfs, dir.trimStart('/')).mkdirs()
        Graph.prefs.currentDir = dir
        onDone()
    }) {
        Column {
            OcTextField(name, { name = it; error = null }, placeholder = "Folder name")
            error?.let { Txt(it, size = 14.sp, color = Oc.c.danger, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
}

/** Pick the working directory right from the home screen. */
@Composable
fun ProjectPicker(onDismiss: () -> Unit) {
    var create by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf(false) }
    val projects = remember(create) { knownProjects() }
    OcSheet(onDismiss, "Project", skipHalf = false) {
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            items(projects) { (dir, n) ->
                ChoiceRow(dir.removePrefix("/root/").ifBlank { "/" }, Graph.prefs.currentDir == dir, { Graph.prefs.currentDir = dir; onDismiss() }, icon = Ic.Folder, subtitle = "$n sessions")
            }
            item { ChoiceRow("New project…", false, { create = true }, icon = Ic.Plus) }
            if (!Graph.devices.isRemote) item { ChoiceRow("A folder on this phone…", false, { phone = true }, icon = Ic.Phone, subtitle = "The agent works right in it") }
        }
    }
    if (create) NewProjectDialog { create = false; onDismiss() }
    if (phone) PhoneFolderDialog({ phone = false }) { dir -> Graph.prefs.currentDir = dir; phone = false; onDismiss() }
}

/** Any folder of the phone's own storage, for the agent to work in (#71). Without the permission it says where to give it. */
@Composable
private fun PhoneFolderDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val c = Oc.c
    val files = app.ocmobile.runtime.PhoneFiles
    var at by remember { mutableStateOf("/sdcard") }
    if (!files.joined) return OcDialog(
        "A folder on this phone", onDismiss, "Open settings", { onDismiss(); Graph.chats.openRequest.value = "route:phone" }, dismissText = "Not now",
    ) { Txt("First let the agent into your files: Settings, Phone tools, Files on this phone.", size = 15.sp, color = c.textDim, lineHeight = 21.sp) }
    val inside = remember(at) { files.folders(at) }
    OcDialog("A folder on this phone", onDismiss, "Work here", { onPick(at) }) {
        Column {
            Txt(if (at == "/sdcard") "Internal storage" else at.removePrefix("/sdcard/"), size = 15.sp, color = c.textDim, raw = at != "/sdcard")
            LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 360.dp)) {
                if (at != "/sdcard") item { FolderLine(Ic.Back, "Up", false) { at = at.substringBeforeLast('/') } }
                items(inside) { n -> FolderLine(Ic.Folder, n, true) { at = "$at/$n" } }
                if (inside.isEmpty()) item { Txt("No folders inside", Modifier.padding(vertical = 12.dp), size = 15.sp, color = c.textDim) }
            }
            Txt("The files here have no second copy. The agent asks before it deletes or overwrites them.", Modifier.padding(top = 10.dp), size = 13.sp, color = c.textDim, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun FolderLine(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, raw: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically,
) {
    app.ocmobile.ui.components.Ico(icon, tint = Oc.c.textDim, size = 20.dp)
    Spacer(Modifier.width(14.dp))
    Txt(name, size = 17.sp, maxLines = 1, raw = raw)
}
