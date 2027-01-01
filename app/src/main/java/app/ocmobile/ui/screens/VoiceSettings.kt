package app.ocmobile.ui.screens

import almost.ears.Ears
import almost.ears.Packs
import almost.ears.Words
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.Graph
import app.ocmobile.data.VoiceFiles
import app.ocmobile.ui.components.IconBtn
import app.ocmobile.ui.components.OcDialog
import app.ocmobile.ui.components.OcSwitch
import app.ocmobile.ui.components.OcTextField
import app.ocmobile.ui.components.Pill
import app.ocmobile.ui.components.SettingsRow
import app.ocmobile.ui.components.SmallButton
import app.ocmobile.ui.components.Txt
import app.ocmobile.ui.components.VoiceOffer
import app.ocmobile.ui.components.tap
import app.ocmobile.ui.theme.Ic
import app.ocmobile.ui.theme.Oc

/** In Settings, Voice: where speech is recognized, the files for it, and the dictionary. */
@Composable
fun VoiceRows() {
    val prefs = Graph.prefs
    var offer by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf(false) }
    var words by remember { mutableStateOf(false) }
    val changed = VoiceFiles.changed
    if (Ears.available) {
        val here = remember(changed) { VoiceFiles.packs.installed() }
        val on = prefs.voiceEngine != "android" && here.isNotEmpty() // i18n-ignore
        SettingsRow("Recognize on this phone", subtitle = if (on) "Your voice isn't sent anywhere, and it works offline" else "Off: Android's own recognizer listens", icon = Ic.Phone, trailing = {
            OcSwitch(on) { v -> if (!v) prefs.voiceEngine = "android" else { prefs.voiceEngine = "own"; if (VoiceFiles.here() == null) offer = true } } // i18n-ignore
        })
        if (here.isNotEmpty()) SettingsRow("Downloaded languages", subtitle = here.joinToString(", ") { Packs.title(it) }, icon = Ic.Download, chevron = true, onClick = { files = true })
    }
    SettingsRow("Dictionary", subtitle = "Names and terms, written the way you want", icon = Ic.Scroll, chevron = true, onClick = { words = true })
    if (offer) VoiceOffer({ offer = false }) { offer = false }
    if (files) OcDialog("Downloaded languages", { files = false }, dismissText = "Close") {
        Column {
            VoiceFiles.packs.installed().forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(Packs.title(p), size = 16.sp, raw = true)
                        Txt("${VoiceFiles.packs.file(p).length() / 1_000_000} MB", size = 13.sp, color = Oc.c.textDim)
                    }
                    IconBtn(Ic.Trash, { VoiceFiles.remove(p); if (VoiceFiles.packs.installed().isEmpty()) files = false }, tint = Oc.c.textDim, size = 40.dp, iconSize = 18.dp)
                }
            }
            if (VoiceFiles.here() == null && VoiceFiles.knows()) { Spacer(Modifier.height(10.dp)); SmallButton("Download the speech language", { files = false; offer = true }) }
        }
    }
    if (words) DictionaryDialog { words = false }
}

/** "heard = written": a tap on a line takes it into the fields, the same button saves it. */
@Composable
fun DictionaryDialog(onDismiss: () -> Unit) {
    val c = Oc.c
    var lines by remember { mutableStateOf(Words.lines(VoiceFiles.dictionary)) }
    var heard by remember { mutableStateOf("") }
    var write by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Int?>(null) }
    fun save(l: List<Pair<String, String>>) { lines = l; VoiceFiles.dictionary = Words.text(l) }
    OcDialog("Dictionary", onDismiss, dismissText = "Close") {
        Column {
            Txt("How a word sounds and how to write it. Several ways go through a comma, a star at the end takes any ending.", size = 14.sp, color = c.textDim, lineHeight = 20.sp)
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 300.dp)) {
                itemsIndexed(lines) { i, (h, w) ->
                    Row(Modifier.fillMaxWidth().tap(scale = 1f) { editing = i; heard = h; write = w }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(w, size = 16.sp, color = if (editing == i) c.accent else c.text, raw = true)
                            Txt(h, size = 13.sp, color = c.textDim, maxLines = 1, raw = true)
                        }
                        IconBtn(Ic.Close, { save(lines.filterIndexed { k, _ -> k != i }); editing = null }, tint = c.textDim, size = 36.dp, iconSize = 16.dp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OcTextField(heard, { heard = it }, placeholder = "How it sounds")
            Spacer(Modifier.height(8.dp))
            OcTextField(write, { write = it }, placeholder = "How to write it")
            Spacer(Modifier.height(10.dp))
            Pill(if (editing == null) "Add" else "Save", {
                val pair = heard.trim() to write.trim()
                val at = editing
                save(if (at == null) listOf(pair) + lines else lines.mapIndexed { k, l -> if (k == at) pair else l })
                heard = ""; write = ""; editing = null
            }, Modifier.fillMaxWidth(), enabled = heard.isNotBlank() && write.isNotBlank())
        }
    }
}
