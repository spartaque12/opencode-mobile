package almost.ears

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

private const val RISE = 150L
private const val STEP = 24L

private class Shown(var text: String, var sure: Boolean, var at: Long, var rises: Boolean)

/**
 * The words while they are spoken, laid out exactly as the field will show them. A new word rises into its place,
 * pale; when it is certain the ink darkens. After the last word sits a drop of ink that swells with the voice.
 */
@Composable
fun LiveText(before: String, words: List<Said>, style: TextStyle, pale: Color, level: () -> Float, listening: Boolean, motion: Boolean, modifier: Modifier = Modifier) {
    val shown = remember { ArrayList<Shown>() }
    var now by remember { mutableLongStateOf(0L) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer(cacheSize = 24)
    fun clock() = System.nanoTime() / 1_000_000
    // what changed since the last time, and when
    remember(words) {
        val t = clock()
        var fresh = 0
        words.forEachIndexed { i, w ->
            val s = shown.getOrNull(i)
            when {
                s == null -> shown.add(Shown(w.text, w.sure, t + STEP * (fresh++).coerceAtMost(6), true))
                s.text != w.text -> { s.text = w.text; s.sure = w.sure; s.at = t; s.rises = true }
                s.sure != w.sure -> { s.sure = w.sure; s.at = t; s.rises = false }
            }
        }
        while (shown.size > words.size) shown.removeAt(shown.lastIndex)
        now = t
        words.size
    }
    LaunchedEffect(words) { do { withFrameMillis { now = clock() } } while (shown.any { now - it.at < RISE }) }
    // the moving words are left out of the text itself and drawn over their places
    val moving by remember(words, motion) { derivedStateOf<Set<Int>> { if (!motion) emptySet() else words.indices.filterTo(HashSet()) { i -> shown.getOrNull(i)?.let { now - it.at < RISE } == true } } }
    val starts = IntArray(words.size)
    val text = buildAnnotatedString {
        append(before)
        words.forEachIndexed { i, w ->
            if (length > 0 && !(i == 0 && before.lastOrNull()?.isWhitespace() == true)) append(' ')
            starts[i] = length
            withStyle(SpanStyle(color = if (i in moving) Color.Transparent else if (w.sure) style.color else pale)) { append(w.text) }
        }
    }
    BasicText(
        text, modifier.drawWithContent {
            drawContent()
            val l = layout ?: return@drawWithContent
            val t = now
            val size = l.layoutInput.text.length
            for (i in moving) {
                val s = shown.getOrNull(i) ?: continue
                val at = starts.getOrNull(i) ?: continue
                if (at >= size) continue
                val k = ((t - s.at).toFloat() / RISE).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) * (1f - it) }
                val word = measurer.measure(s.text, style, softWrap = false, maxLines = 1)
                val to = if (s.sure) style.color else pale
                val y = l.getLineBaseline(l.getLineForOffset(at)) - word.firstBaseline
                if (s.rises) drawText(word, to.copy(alpha = to.alpha * k), Offset(l.getHorizontalPosition(at, true), y + (1f - k) * word.size.height * 0.35f))
                else drawText(word, lerp(pale, to, k), Offset(l.getHorizontalPosition(at, true), y))
            }
            if (listening) {
                val c = l.getCursorRect(size)
                val r = (2.4.dp.toPx() + 3.2.dp.toPx() * level().coerceIn(0f, 1f))
                drawCircle(style.color, r, Offset(c.left + 8.dp.toPx(), c.center.y + c.height * 0.06f))
            }
        },
        style = style, onTextLayout = { layout = it },
    )
}
