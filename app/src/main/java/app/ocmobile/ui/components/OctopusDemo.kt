package app.ocmobile.ui.components

import almost.ears.LiveText
import almost.ears.Said
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.R
import app.ocmobile.data.I18n
import app.ocmobile.ui.theme.Mo
import app.ocmobile.ui.theme.Oc
import app.ocmobile.ui.theme.rememberMotionEnabled
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** A piece of the picture: where it lies in the scene (its side is 1) and how many positions of the arm are in the file. */
private class Part(val x: Float, val y: Float, val w: Float, val h: Float, val frames: Int)

// counted by tools/ink-cover/octopus_sheets.py
private val P_BODY = Part(0.4039f, 0.0498f, 0.4664f, 0.8588f, 1)
private val P_MIC = Part(0.2789f, 0.2951f, 0.2905f, 0.3333f, 8)
private val P_PEN = Part(0.1736f, 0.4109f, 0.4074f, 0.3750f, 8)
private val P_BAT = Part(0.0822f, 0.0000f, 0.4826f, 0.4491f, 8)
private val P_SPARK = Part(0.5787f, 0.0266f, 0.4213f, 0.4641f, 8)

private val DEMO_INK = Color(0xFF141413)
private val DEMO_PALE = Color(0xFF8D8A80)
private val DEMO_PAPER = Color(0xFFF0EEE6)
private val DEMO_LINE = Color(0xFFD6D3C9)

/**
 * The octopus from the release picture shows what is new, one thing after another: it speaks into the microphone and
 * the words appear, writes a name its own way, and conducts three players who think as deep as they are told. In
 * winter it holds a sparkler. Watercolor lives on paper, so the sheet is light in the dark theme too. With motion off
 * it holds still and the last scene is shown whole.
 */
@Composable
fun OctopusDemo(modifier: Modifier = Modifier) {
    val motion = rememberMotionEnabled()
    val body = ImageBitmap.imageResource(R.drawable.octopus_body)
    val mic = ImageBitmap.imageResource(R.drawable.octopus_mic)
    val pen = ImageBitmap.imageResource(R.drawable.octopus_pen)
    val bat = ImageBitmap.imageResource(R.drawable.octopus_bat)
    val spark = ImageBitmap.imageResource(R.drawable.octopus_spark)
    var scene by remember { mutableIntStateOf(0) }
    var frame by remember { mutableIntStateOf(0) }
    var words by remember { mutableStateOf<List<Said>>(emptyList()) }
    var fixed by remember { mutableStateOf(false) }
    var level by remember { mutableIntStateOf(1) }
    val sheet = remember { Animatable(1f) }
    val say = I18n.t("Make the home screen calmer and show me")
    LaunchedEffect(motion) {
        if (!motion) { words = say.split(' ').map { Said(it, true) }; return@LaunchedEffect }
        // ten positions a second, as if every one was painted
        while (true) withFrameMillis { frame = (it / 100).toInt() }
    }
    LaunchedEffect(motion, say) {
        if (!motion) return@LaunchedEffect
        val all = say.split(' ').filter { it.isNotEmpty() }
        while (true) {
            scene = 0; words = emptyList(); sheet.animateTo(1f, tween(Mo.MEDIUM, easing = Mo.Out))
            delay(500)
            for (i in all.indices) { words = all.take(i + 1).mapIndexed { k, w -> Said(w, k < i - 1) }; delay(210) }
            words = all.map { Said(it, true) }
            delay(1700); sheet.animateTo(0f, tween(Mo.SMALL, easing = Mo.Out))
            scene = 1; fixed = false; sheet.animateTo(1f, tween(Mo.MEDIUM, easing = Mo.Out))
            delay(1100); fixed = true
            delay(2100); sheet.animateTo(0f, tween(Mo.SMALL, easing = Mo.Out))
            scene = 2; level = 1; sheet.animateTo(1f, tween(Mo.MEDIUM, easing = Mo.Out))
            for (l in listOf(1, 2, 3)) { level = l; delay(1000) }
            delay(900); sheet.animateTo(0f, tween(Mo.SMALL, easing = Mo.Out))
        }
    }
    val sparkling = Winter.season
    BoxWithConstraints(modifier.fillMaxWidth().clip(Oc.round(28.dp)).background(DEMO_PAPER)) {
        val all = maxWidth
        val side = minOf(all * 0.86f, 320.dp)
        // the words go under the picture, where no arm crosses them
        Box(Modifier.fillMaxWidth().height(side + 92.dp)) {
            Canvas(Modifier.size(side).offset(x = (all - side) * 0.35f, y = 12.dp)) {
                val f = if (motion) frame else 0
                if (sparkling) piece(spark, P_SPARK, f)
                // the working arm moves, the others wait; each starts from the same place, so nothing jumps
                piece(body, P_BODY, 0)
                piece(bat, P_BAT, if (scene == 2) f else 0)
                piece(pen, P_PEN, if (scene == 1) f else 0)
                piece(mic, P_MIC, if (scene == 0) f else 0)
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp).offset(y = side + 14.dp).graphicsLayer { alpha = sheet.value; translationY = (1f - sheet.value) * 8.dp.toPx() }) {
                val big = TextStyle(color = DEMO_INK, fontSize = 19.sp, lineHeight = 25.sp, fontFamily = Oc.body, fontWeight = FontWeight.Medium)
                when (scene) {
                    0 -> LiveText("", words, big, DEMO_PALE, { if (motion) abs(sin(frame * 0.9f)) else 0f }, motion && words.size < say.count { it == ' ' } + 1, motion)
                    1 -> NameScene(fixed)
                    else -> LevelScene(level, motion)
                }
            }
        }
    }
}

private fun DrawScope.piece(img: ImageBitmap, p: Part, frame: Int) {
    val cols = if (p.frames == 1) 1 else 4
    val w = img.width / cols; val h = img.height / ((p.frames + cols - 1) / cols)
    val i = Math.floorMod(frame, p.frames)
    drawImage(
        img, IntOffset(i % cols * w, i / cols * h), IntSize(w, h),
        IntOffset((p.x * size.width).roundToInt(), (p.y * size.height).roundToInt()), IntSize((p.w * size.width).roundToInt(), (p.h * size.height).roundToInt()),
    )
}

/** The name as it was heard is crossed out by the pencil, and the right one comes up. */
@Composable
private fun NameScene(fixed: Boolean) {
    val line by animateFloatAsState(if (fixed) 1f else 0f, tween(Mo.MEDIUM, easing = Mo.Out), label = "strike")
    val up by animateFloatAsState(if (fixed) 1f else 0f, tween(Mo.MEDIUM, delayMillis = 180, easing = Mo.Out), label = "name")
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box {
            Txt("cloudly", size = 24.sp, color = androidx.compose.ui.graphics.lerp(DEMO_INK, DEMO_PALE, line), raw = true)
            Canvas(Modifier.matchParentSize()) { if (line > 0f) drawLine(DEMO_INK, Offset(0f, size.height * 0.56f), Offset(size.width * line, size.height * 0.52f), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round) }
        }
        Txt("cl0udly", Modifier.padding(start = 18.dp).graphicsLayer { alpha = up; translationY = (1f - up) * 8.dp.toPx() }, size = 30.sp, weight = FontWeight.Bold, color = DEMO_INK, raw = true)
    }
}

/** Three players; the bars under each fill up as the level goes from Low to High. */
@Composable
private fun LevelScene(level: Int, motion: Boolean) = androidx.compose.foundation.layout.Column {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
        listOf("Scout", "Builder", "Checker").forEachIndexed { i, name ->
            androidx.compose.foundation.layout.Column {
                Txt(name, size = 15.sp, color = DEMO_INK, weight = FontWeight.Medium, maxLines = 1)
                val full by animateFloatAsState(if (motion) level.toFloat() else 2f, tween(Mo.MEDIUM, delayMillis = i * 60, easing = Mo.Out), label = "deep")
                Canvas(Modifier.padding(top = 6.dp).width(76.dp).height(8.dp)) {
                    val gap = 4.dp.toPx(); val w = (size.width - gap * 2) / 3; val h = 6.dp.toPx()
                    repeat(3) { k ->
                        drawRoundRect(DEMO_LINE, Offset(k * (w + gap), 0f), Size(w, h), CornerRadius(h / 2))
                        val a = (full - k).coerceIn(0f, 1f)
                        if (a > 0f) drawRoundRect(DEMO_INK, Offset(k * (w + gap), 0f), Size((w * a).coerceAtLeast(h), h), CornerRadius(h / 2))
                    }
                }
            }
        }
    }
    Txt(listOf("Low", "Medium", "High")[(if (motion) level else 2) - 1], Modifier.padding(top = 8.dp), size = 15.sp, color = DEMO_PALE, maxLines = 1)
}
