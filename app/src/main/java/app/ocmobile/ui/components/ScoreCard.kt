package app.ocmobile.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.api.Part
import app.ocmobile.api.str
import app.ocmobile.data.I18n
import app.ocmobile.data.Team
import app.ocmobile.ui.theme.Mo
import app.ocmobile.ui.theme.Oc
import app.ocmobile.ui.theme.WhileStarted
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** A part handed to a helper: it has its place in the score, not among the ordinary steps. */
internal fun isPlayed(p: Part) = p.type == "tool" && p.raw.str("tool") == "task"

/** When a part sounded, as shares of the whole piece: 0 is the first note, 1 is now or the last one. */
internal data class Note(val from: Float, val to: Float)

/** Lays the runs out in time. One that waits for an OK hasn't started: null. */
internal fun notes(runs: List<HelperRun>, now: Long): List<Note?> {
    val begin = runs.mapNotNull { it.start }.minOrNull() ?: return runs.map { null }
    val last = maxOf(runs.maxOf { r -> if (r.start == null) 0L else r.end ?: now }, begin + 1000)
    val whole = (last - begin).toFloat()
    return runs.map { r ->
        val s = r.start ?: return@map null
        Note((s - begin) / whole, ((maxOf(r.end ?: now, s) - begin) / whole).coerceAtMost(1f))
    }
}

/** Which row each note goes to: those that sounded at the same time stand one under another, not on top of each other. */
internal fun rows(at: List<Note?>): List<Int> {
    val ends = ArrayList<Float>()
    val row = IntArray(at.size)
    at.indices.sortedBy { at[it]?.from ?: 2f }.forEach { i ->
        val n = at[i] ?: Note(1f, 1f)
        val free = ends.indexOfFirst { it <= n.from + 0.005f }
        if (free >= 0) { ends[free] = n.to; row[i] = free } else { ends.add(n.to); row[i] = ends.lastIndex }
    }
    return row.toList()
}

/** "1:24", "12:05", "1:02:10". */
internal fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s < 3600) "%d:%02d".format(java.util.Locale.US, s / 60, s % 60) else "%d:%02d:%02d".format(java.util.Locale.US, s / 3600, s / 60 % 60, s % 60)
}

/**
 * The score of a reply: a line for every helper that played in it, and on the line when it played and for how long,
 * so it is seen who worked side by side and who waited for whom. It grows while they work and stays in the chat after.
 * A tap on a line opens that helper.
 */
@Composable
fun ScoreCard(sessionId: String, parts: List<Part>, live: Boolean) {
    val c = Oc.c
    val calls = remember(parts) { parts.map { it.raw.str("callID") ?: it.id }.toSet() }
    val all = rememberHelperRuns(sessionId).filter { it.callId in calls }
    // the server stopped in the middle of it: nobody plays on
    val runs = if (live) all else all.map { if (it.status == "working") it.copy(status = "failed", end = it.end ?: it.start) else it }
    if (runs.isEmpty()) return
    val working = runs.any { it.status == "working" }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (working) WhileStarted { while (true) { now = System.currentTimeMillis(); delay(500) } }
    val begin = runs.mapNotNull { it.start }.minOrNull()
    val end = if (working) now else runs.mapNotNull { it.end }.maxOrNull()
    val at = notes(runs, now)
    val lines = runs.indices.groupBy { runs[it].agent }
    Column(Modifier.fillMaxWidth().clip(Oc.round(20.dp)).background(c.surface).border(1.dp, c.border, Oc.round(20.dp)).padding(vertical = 8.dp)) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("Orchestra", Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
            val done = runs.count { it.status == "done" }
            Txt(I18n.t("$done of ${runs.size} done") + if (begin != null && end != null) ", " + clock(end - begin) else "", size = 13.sp, color = c.textDim, maxLines = 1, raw = true)
        }
        lines.forEach { (agent, idx) ->
            key(agent) { ScoreLine(sessionId, idx.map { runs[it] }, idx.map { at[it] }) }
        }
    }
}

@Composable
private fun ScoreLine(sessionId: String, runs: List<HelperRun>, at: List<Note?>) {
    val c = Oc.c
    // what it is busy with, or did last
    val r = runs.firstOrNull { it.status == "asking" } ?: runs.lastOrNull { it.status == "working" } ?: runs.last()
    val tint = helperTint(r.agent)
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Row(
        Modifier.fillMaxWidth().onGloballyPositioned { bounds = it.boundsInRoot() }
            .tap(scale = 0.985f) { HelperView.sessionId = sessionId; HelperView.callId = r.callId; HelperView.from = bounds }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HelperGlyph(r.status, 34.dp, r.agent)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(Team.display(r.agent), size = 14.sp, weight = FontWeight.Medium, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                if (r.status == "asking") Txt("waits for your OK", Modifier.weight(1f), size = 13.sp, color = c.accent, maxLines = 1)
                else Txt(r.description, Modifier.weight(1f), size = 13.sp, color = c.textDim, maxLines = 1, raw = true)
            }
            Spacer(Modifier.height(7.dp))
            val line = c.border; val ink = c.text; val bad = c.danger
            // on paper the pale body colors are hard to see: their darker step
            val note = if (c.isDark) tint.first else tint.second
            val row = remember(at) { rows(at) }
            val count = (row.maxOrNull() ?: 0) + 1
            Canvas(Modifier.fillMaxWidth().height(8.dp * count + 3.dp * (count - 1))) {
                val h = 8.dp.toPx(); val step = h + 3.dp.toPx()
                repeat(count) { drawLine(line, Offset(0f, it * step + h / 2), Offset(size.width, it * step + h / 2), 1.dp.toPx()) }
                at.forEachIndexed { i, n ->
                    val run = runs[i]
                    val top = row[i] * step; val mid = top + h / 2
                    if (n == null) { drawCircle(ink, 3.dp.toPx(), Offset(size.width - 4.dp.toPx(), mid), style = Stroke(1.5.dp.toPx())); return@forEachIndexed }
                    val w = ((n.to - n.from) * size.width).coerceAtLeast(h)
                    val x = (n.from * size.width).coerceAtMost(size.width - w).coerceAtLeast(0f)
                    drawRoundRect(if (run.status == "failed") bad else note, Offset(x, top), Size(w, h), CornerRadius(h / 2))
                    // still playing: the end of the note is open
                    if (run.status == "working") drawCircle(ink, h / 2, Offset(x + w - h / 2, mid))
                }
            }
        }
    }
}

/**
 * The stage in Settings: the conductor, the chat's own cloud, stands in the middle and the players sit round it in an
 * arc, each joined to it by a thin line. Those switched off sit back in the dark. A tap on a player opens it.
 */
@Composable
fun OrchestraStage(players: List<Team.Member>, on: Boolean, onPlayer: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Oc.c
    val shown = players.take(STAGE)
    // turning it on brings the players in from behind the conductor
    val out by animateFloatAsState(if (on) 1f else 0f, tween(Mo.MEDIUM, easing = Mo.Out), label = "stage")
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().height(116.dp + 92.dp * out)) {
        val w = maxWidth
        val cx = w / 2; val cy = 62.dp
        val rx = minOf(w / 2 - 44.dp, 170.dp); val ry = 92.dp
        fun spot(i: Int): Pair<Dp, Dp> {
            // from left to right along the lower half of an ellipse, the conductor above the middle
            val a = if (shown.size == 1) PI / 2 else PI - (PI * (0.06 + 0.88 * i / (shown.size - 1)))
            return cx + rx * (cos(a).toFloat() * out) to cy + ry * (sin(a).toFloat() * out)
        }
        Canvas(Modifier.matchParentSize()) {
            shown.forEachIndexed { i, m ->
                val (x, y) = spot(i)
                drawLine(c.border, Offset(cx.toPx(), cy.toPx()), Offset(x.toPx(), y.toPx()), 1.dp.toPx(), alpha = if (m.on) out else out * 0.4f)
            }
        }
        shown.forEachIndexed { i, m ->
            key(m.name) {
                val (x, y) = spot(i)
                Column(
                    Modifier.offset(x - 44.dp, y - 18.dp).width(88.dp).graphicsLayer { alpha = out * if (m.on) 1f else 0.4f }
                        .tap(scale = 0.96f) { if (on) onPlayer(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HelperGlyph(if (m.on && on) "working" else "idle", 44.dp, Team.slug(m.name))
                    Spacer(Modifier.height(4.dp))
                    Txt(m.name, size = 12.sp, color = c.textDim, maxLines = 1, raw = true)
                }
            }
        }
        val eye = if (c.isDark) c.bg else INK
        Canvas(Modifier.offset(cx - 40.dp, cy - 80.dp * CH / CW / 2).size(80.dp, 80.dp * CH / CW)) {
            drawIconCloud(0f, 0f, size.width, CloudMood.Happy, 0f, 0f, eye, outline = if (c.isDark) null else INK)
        }
    }
}

/** More than this don't fit side by side with their names. */
private const val STAGE = 6
