package app.ocmobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.Graph
import app.ocmobile.data.BUSY_SEND
import app.ocmobile.data.I18n
import app.ocmobile.data.Queued
import app.ocmobile.ui.theme.Ic
import app.ocmobile.ui.theme.Mo
import app.ocmobile.ui.theme.Oc

/** Something is typed while the agent works: does it go in now, wait, or replace what runs (#58). The choice stays. */
@Composable
fun BusySendChoice(shown: Boolean) = AnimatedVisibility(
    shown,
    enter = fadeIn(tween(Mo.SMALL, easing = Mo.Out)) + expandVertically(tween(Mo.SMALL, easing = Mo.Out)),
    exit = fadeOut(tween(Mo.TAP, easing = Mo.Out)) + shrinkVertically(tween(Mo.SMALL, easing = Mo.Out)),
) {
    Segmented(BUSY_SEND, Graph.prefs.busySend, { Graph.prefs.busySend = it }, Modifier.padding(horizontal = 12.dp).fillMaxWidth(), height = 36.dp)
}

/** The messages that wait for the task to end. A tap takes one back into the input, the cross drops it. */
@Composable
fun QueueCard(id: String, onEdit: (Queued) -> Unit) {
    val q by Graph.chats.queue.collectAsState()
    val list = q.waiting[id] ?: return
    val held = id in q.held
    val c = Oc.c
    val shape = Oc.round(20.dp)
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape).padding(vertical = 4.dp)) {
        list.forEachIndexed { i, m ->
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).tap { onEdit(m) }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico(Ic.Clock, tint = c.textDim, size = 16.dp)
                Spacer(Modifier.width(10.dp))
                Txt(m.text.ifBlank { m.atts.joinToString(", ") { it.name } }.replace('\n', ' '), Modifier.weight(1f), size = 14.sp, maxLines = 1, raw = true)
                if (held && i == 0) { Spacer(Modifier.width(8.dp)); SmallButton("Send now", { Graph.chats.releaseQueue(id) }) }
                IconBtn(Ic.Close, { Graph.chats.unqueue(id, m) }, size = 40.dp, iconSize = 14.dp, contentDescription = I18n.t("Remove"))
            }
        }
    }
}
