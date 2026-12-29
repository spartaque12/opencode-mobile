package app.ocmobile.ui.screens

import app.ocmobile.ui.theme.screenBackdrop
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.ocmobile.Graph
import app.ocmobile.api.obj
import app.ocmobile.api.str
import app.ocmobile.data.PhoneBridge
import app.ocmobile.data.PhoneControl
import app.ocmobile.ui.Nav
import app.ocmobile.ui.openIn
import app.ocmobile.ui.openLink
import app.ocmobile.ui.components.IconBtn
import app.ocmobile.ui.components.OcSwitch
import app.ocmobile.ui.components.SectionLabel
import app.ocmobile.ui.components.SettingsGroup
import app.ocmobile.ui.components.SettingsRow
import app.ocmobile.ui.components.TopBar
import app.ocmobile.ui.components.Txt
import app.ocmobile.ui.theme.Ic
import app.ocmobile.ui.theme.Oc
import kotlinx.coroutines.launch

/** What the agent can do on the phone: the "phone" MCP server the app runs itself. */
@Composable
fun PhoneToolsScreen(nav: Nav) {
    val c = Oc.c
    val ctx = LocalContext.current
    val prefs = Graph.prefs
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var rev by remember { mutableIntStateOf(0) }
    LaunchedEffect(prefs.phoneTools, rev) {
        status = runCatching { Graph.api.mcpStatus().obj(PhoneBridge.NAME)?.str("status") }.getOrNull()
    }
    val off = prefs.phoneToolsOff.split(',').filter { it.isNotBlank() }.toSet()

    Column(Modifier.fillMaxSize().screenBackdrop("PhoneToolsScreen1")) {
        TopBar("Phone tools", left = { IconBtn(Ic.Back, { nav.pop() }) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp)) {
            Txt(
                "OpenCode runs on this phone, so it can also act on it: read or fill the clipboard, take a photo for the chat, put files into Downloads, open links and show the sites it builds.",
                Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp), size = 15.sp, color = c.textDim, lineHeight = 21.sp,
            )
            SettingsGroup {
                SettingsRow(
                    "Let OpenCode use this phone", icon = Ic.Phone,
                    subtitle = when {
                        Graph.devices.isRemote -> "Only for the server on this phone"
                        !prefs.phoneTools -> "Off"
                        status == "connected" -> "Connected, ${PhoneBridge.enabledTools().size} tools"
                        status == null -> "Starts with the server"
                        else -> "Status: $status"
                    },
                    trailing = { OcSwitch(prefs.phoneTools) { prefs.phoneTools = it; scope.launch { PhoneBridge.register(); rev++ } } },
                )
            }
            if (prefs.phoneTools) {
                if (!Graph.devices.isRemote) { PhoneFilesRow(); PhoneControlRows() }
                SectionLabel("Tools")
                SettingsGroup {
                    PhoneBridge.all.forEach { t ->
                        SettingsRow(t.title, subtitle = t.desc.substringBefore(". ").removeSuffix("."), trailing = {
                            OcSwitch(t.name !in off) { on -> prefs.phoneToolsOff = (if (on) off - t.name else off + t.name).joinToString(",") }
                        })
                    }
                }
                Txt(
                    "Try: “take a photo of the board and turn it into notes”, “save the report to Downloads”.\n\nCamera, clipboard and links work while the app is open: Android doesn't let apps do that from the background.",
                    Modifier.padding(20.dp), size = 13.sp, color = c.textDim, lineHeight = 19.sp,
                )
            }
        }
    }
}

/** Asks for the phone's files; when Android no longer shows its question, opens the app's page in settings. */
@Composable
internal fun rememberFilesAsk(done: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var at by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        // refused before anyone could read it: Android didn't show the question
        if (r.values.any { !it } && System.currentTimeMillis() - at < 400) openAppPage(ctx)
        app.ocmobile.runtime.PhoneFiles.apply(); done()
    }
    return { at = System.currentTimeMillis(); ask.launch(app.ocmobile.runtime.PhoneFiles.PERMISSIONS) }
}

internal fun openAppPage(ctx: android.content.Context) {
    ctx.openIn(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")))
}

@Composable
private fun PhoneFilesRow() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(app.ocmobile.runtime.PhoneFiles.granted()) }
    LifecycleResumeEffect(Unit) { on = app.ocmobile.runtime.PhoneFiles.granted(); app.ocmobile.runtime.PhoneFiles.apply(); onPauseOrDispose { } }
    val ask = rememberFilesAsk { on = app.ocmobile.runtime.PhoneFiles.granted() }
    SectionLabel("Files")
    SettingsGroup {
        SettingsRow("Files on this phone", subtitle = "The agent opens and changes your downloads, photos and documents right where they are", trailing = {
            // taking it back is done in Android's own settings
            OcSwitch(on) { if (it) ask() else openAppPage(ctx) }
        })
    }
}

/** Commands and the screen, through Shizuku: one row that always holds the next step of setting it up. */
@Composable
private fun PhoneControlRows() {
    val ctx = LocalContext.current
    val prefs = Graph.prefs
    val scope = rememberCoroutineScope()
    val state by PhoneControl.state.collectAsState()
    // back from Shizuku: what was done there counts at once
    LifecycleResumeEffect(Unit) { PhoneControl.check(); onPauseOrDispose { } }
    var free by remember { mutableStateOf(prefs.phoneFree) }
    var all by remember { mutableStateOf(prefs.phoneFreeAll) }
    var sure by remember { mutableStateOf<String?>(null) }
    SectionLabel("Control the phone")
    SettingsGroup {
        SettingsRow(
            "Commands and the screen",
            subtitle = when {
                state == PhoneControl.State.Missing -> "Needs the Shizuku app. Tap to get it"
                state == PhoneControl.State.Stopped -> "Shizuku is not running. Tap to open"
                state == PhoneControl.State.NotAllowed -> "Tap to allow cl0udly in Shizuku"
                prefs.phoneControl -> if (free) "On, doesn't ask each time" else "On, asks before changes"
                else -> "Off"
            },
            onClick = when (state) {
                PhoneControl.State.Missing -> ({ ctx.openLink("https://shizuku.rikka.app/download/"); Unit })
                PhoneControl.State.Stopped -> ({ ctx.packageManager.getLaunchIntentForPackage(PhoneControl.MANAGER)?.let { ctx.openIn(it) }; Unit })
                PhoneControl.State.NotAllowed -> ({ PhoneControl.askPermission() })
                PhoneControl.State.Ready -> null
            },
            chevron = state != PhoneControl.State.Ready,
            trailing = if (state != PhoneControl.State.Ready && !prefs.phoneControl) null else ({
                OcSwitch(prefs.phoneControl) { on -> prefs.phoneControl = on; if (!on) PhoneControl.stopScreen(); scope.launch { PhoneBridge.reconnect() } }
            }),
        )
        if (prefs.phoneControl) SettingsRow("Don't ask each time", subtitle = "Runs commands and uses the screen by itself until the task ends", trailing = {
            OcSwitch(free) { on -> if (on) sure = "free" else { free = false; all = false; prefs.phoneFree = false; prefs.phoneFreeAll = false; PhoneControl.stopScreen() } }
        })
        if (prefs.phoneControl && free) SettingsRow("Not even before deleting", subtitle = "Deletes, installs apps and gives permissions without a question too", trailing = {
            OcSwitch(all) { on -> if (on) sure = "all" else { all = false; prefs.phoneFreeAll = false } }
        })
    }
    sure?.let { what ->
        app.ocmobile.ui.components.OcDialog(if (what == "free") "Let it act without asking?" else "Delete without asking?", { sure = null }, "Turn on", {
            if (what == "free") { free = true; prefs.phoneFree = true } else { all = true; prefs.phoneFreeAll = true }
            sure = null
        }, danger = what == "all") {
            Txt(
                if (what == "free") "The agent will change settings and tap in other apps on its own. A web page or a message it reads could talk it into something you don't want. Stop is always in the notifications."
                else "What the agent deletes on the phone can't be brought back. If it gets something wrong, you'll only see it afterwards.",
                size = 16.sp, color = Oc.c.textDim, lineHeight = 22.sp,
            )
        }
    }
    Txt(
        "Shizuku is a free app that gives the rights of ADB, without root. With it the agent can free up space, change Android's settings, work with files in the phone's storage and tap through other apps for you. It asks before every change, unless you let it act by itself. It never taps in cl0udly, in Shizuku or in permission windows.\n\nShizuku has to be started again after the phone restarts.",
        Modifier.padding(horizontal = 20.dp).padding(top = 10.dp), size = 13.sp, color = Oc.c.textDim, lineHeight = 19.sp,
    )
}
