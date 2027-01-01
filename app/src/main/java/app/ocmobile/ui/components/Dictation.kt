package app.ocmobile.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import almost.ears.InkOrb
import almost.ears.OrbMood
import almost.ears.Said
import app.ocmobile.Graph
import app.ocmobile.data.Speech
import app.ocmobile.ui.theme.Ic
import app.ocmobile.ui.theme.Mo
import app.ocmobile.ui.theme.Oc
import kotlinx.coroutines.delay

/**
 * Dictation right into the input, like in Claude: a recording bar, and the text appears as you speak. Speech is
 * recognized on the phone itself by tinyasr ([Mic]) when its language file is there, else by Android's recognizer,
 * which stops by itself after a pause, so it is restarted until the user taps "done" or "send".
 */
class Dictation(private val ctx: Context) {
    var active by mutableStateOf(false)
        private set
    /** The microphone is closed and the last words are being written. */
    var settling by mutableStateOf(false)
        private set
    /** What was said so far, names written the user's way. */
    var words by mutableStateOf<List<Said>>(emptyList())
        private set
    /** Android's recognizer: what it is sure of and the current chunk. */
    private var done = ""
    private var partial = ""
    /** tinyasr: said before the language was switched. */
    private var before: List<Said> = emptyList()
    private var own = false
    private var names = almost.ears.Words("")
    val levels = mutableStateListOf<Float>().apply { repeat(BARS) { add(0f) } }
    var startedAt by mutableLongStateOf(0L)
        private set
    private var rec: SpeechRecognizer? = null
    private val mic = Mic(
        onWords = { w -> words = before + w }, onLevel = { push(it) },
        onError = { Graph.chats.toasts.tryEmit(it); stop() },
    )
    private var lastPush = 0L
    /** When the last level came in, for the bars to glide between steps. */
    var pushedAt = 0L
        private set

    fun level() = if (settling) 0f else levels.lastOrNull() ?: 0f

    fun start() {
        if (active) return
        own = app.ocmobile.data.VoiceFiles.ready()
        if (!own && !SpeechRecognizer.isRecognitionAvailable(ctx)) { Graph.chats.toasts.tryEmit("No speech recognizer on this device"); return }
        names = app.ocmobile.data.VoiceFiles.words()
        done = ""; partial = ""; before = emptyList(); words = emptyList(); settling = false; active = true; startedAt = System.currentTimeMillis()
        for (i in levels.indices) levels[i] = 0f
        if (own) { mic.start(Speech.tag()); return }
        rec = SpeechRecognizer.createSpeechRecognizer(ctx).also { it.setRecognitionListener(listener) }
        listen()
    }

    private fun listen() { if (active) runCatching { rec?.startListening(Speech.recognizerIntent()) } }

    /** Android's words in the same shape as ours. */
    private fun heard() {
        fun split(s: String, sure: Boolean) = s.split(Regex("\\s+")).filter { it.isNotEmpty() }.map { Said(it, sure) }
        words = names.fix(split(done, true) + split(partial, false))
    }

    /** Russian ↔ English on the fly: what was said so far stays, the recognizer starts over in the other one. */
    fun switchLang() {
        if (settling) return
        val was = Graph.prefs.speechLang
        Graph.prefs.speechLang = if (Speech.tag().startsWith("en")) Speech.auto().takeIf { !it.startsWith("en") } ?: "ru-RU" else "en-US"
        if (own) {
            if (!app.ocmobile.data.VoiceFiles.ready()) {
                Graph.prefs.speechLang = was
                Graph.chats.toasts.tryEmit("Download this language first: Settings, Voice")
                return
            }
            before = words.map { it.copy(sure = true) }
            mic.start(Speech.tag())
            return
        }
        if (partial.isNotBlank()) { done = listOf(done, partial).filter { it.isNotBlank() }.joinToString(" "); partial = "" }
        runCatching { rec?.cancel() }
        listen()
    }

    /** Stop and hand over everything recognized. tinyasr needs a moment for the last words. */
    fun finish(onText: (String) -> Unit) {
        if (!active || settling) return
        if (own) {
            settling = true
            val said = before.joinToString(" ") { it.text }
            mic.finish { t -> active = false; settling = false; onText(listOf(said, t).filter { it.isNotBlank() }.joinToString(" ")) }
            return
        }
        val t = words.joinToString(" ") { it.text }
        stop()
        onText(t)
    }

    fun stop() {
        active = false; settling = false
        mic.stop()
        rec?.let { runCatching { it.cancel(); it.destroy() } }
        rec = null
    }

    private fun push(v: Float) {
        val now = System.currentTimeMillis()
        if (now - lastPush < 55) { levels[levels.lastIndex] = maxOf(levels.last(), v); return }
        lastPush = now
        levels.removeAt(0); levels.add(v)
        pushedAt = now
    }

    private var retried = 0

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { push(((rmsdB + 2f) / 12f).coerceIn(0.04f, 1f)) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            if (!active) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> listen()
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { Graph.chats.toasts.tryEmit("Microphone access is needed"); stop() }
                // the recognizer tripping over its own restart: start again once, quietly
                SpeechRecognizer.ERROR_CLIENT -> if (retried++ < 1) listen() else stop()
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, 11 ->
                    { Graph.chats.toasts.tryEmit("Dictation needs the internet right now"); stop() }
                12, 13 -> { Graph.chats.toasts.tryEmit("Dictation in this language isn't available on this phone"); stop() }
                else -> { Graph.chats.toasts.tryEmit("Dictation stopped. Try again"); stop() }
            }
        }
        override fun onResults(results: Bundle?) {
            retried = 0
            val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (t.isNotBlank()) done = listOf(done, t).filter { it.isNotBlank() }.joinToString(" ")
            partial = ""
            heard()
            listen()
        }
        override fun onPartialResults(partialResults: Bundle?) {
            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { partial = it; heard() }
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    companion object { const val BARS = 36 }
}

@Composable
fun rememberDictation(): Pair<Dictation, () -> Unit> {
    val ctx = LocalContext.current
    val d = remember { Dictation(ctx) }
    var offer by remember { mutableStateOf(false) }
    val files = app.ocmobile.data.VoiceFiles
    fun go() {
        // the first tap on the mic offers the phone's own recognition; after "Android's" it is never asked again
        if (Graph.prefs.voiceEngine != "android" && files.knows() && files.here() == null) offer = true // i18n-ignore
        else d.start()
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) go() else Graph.chats.toasts.tryEmit("Microphone access is needed to dictate")
    }
    DisposableEffect(Unit) { onDispose { d.stop() } }
    if (offer) VoiceOffer({ offer = false }) { offer = false; d.start() }
    val start = {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) go()
        else perm.launch(Manifest.permission.RECORD_AUDIO)
    }
    return d to start
}

/** Recognition on the phone: what it is, how big the file is, and the system's own as the other way. */
@Composable
fun VoiceOffer(onDismiss: () -> Unit, onReady: () -> Unit) {
    val c = Oc.c
    val files = app.ocmobile.data.VoiceFiles
    val pack = remember { files.best() } ?: return
    val system = remember { SpeechRecognizer.isRecognitionAvailable(Graph.app) }
    val busy = files.getting
    OcDialog(
        "Dictation right on your phone", { if (busy != null) files.stop(); onDismiss() },
        dismissText = if (busy != null) "Stop" else "Not now",
    ) {
        Column {
            Txt("Your speech becomes text on the phone itself. It is never sent anywhere and works without the internet.", size = 15.sp, color = c.textDim, lineHeight = 21.sp)
            Spacer(Modifier.height(12.dp))
            Txt(almost.ears.Packs.title(pack), size = 15.sp, raw = true)
            Spacer(Modifier.height(16.dp))
            if (busy != null) {
                val p by androidx.compose.animation.core.animateFloatAsState(files.progress, androidx.compose.animation.core.tween(Mo.MEDIUM, easing = Mo.Out), label = "voiceGet")
                Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                    drawRoundRect(c.surfaceHigh, size = size, cornerRadius = CornerRadius(size.height / 2))
                    drawRoundRect(c.text, size = Size(size.width * p.coerceAtLeast(0.02f), size.height), cornerRadius = CornerRadius(size.height / 2))
                }
                Spacer(Modifier.height(8.dp))
                Txt("${(files.progress * 100).toInt()}%", size = 13.sp, color = c.textDim, raw = true)
            } else {
                Pill("Download, ${pack.mb} MB", { files.get(pack) { ok -> if (ok) onReady() } }, Modifier.fillMaxWidth())
                if (system) {
                    Spacer(Modifier.height(8.dp))
                    SmallButton("Use Android's instead", { Graph.prefs.voiceEngine = "android"; onReady() }) // i18n-ignore
                }
            }
        }
    }
}

/** Points to a picture, in two bitmaps by turns: the one on the screen is never written to. */
class OrbBitmaps {
    private val two = arrayOfNulls<android.graphics.Bitmap>(2)
    private var at = 0
    fun image(px: IntArray, side: Int): androidx.compose.ui.graphics.ImageBitmap {
        at = 1 - at
        val b = two[at]?.takeIf { it.width == side } ?: android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ARGB_8888).also { two[at] = it }
        b.setPixels(px, 0, side, 0, 0, side, side)
        return b.asImageBitmap()
    }
}

/** Recording bar: cancel, the ink with the voice around it, time, "insert" and "send". */
@Composable
fun DictationBar(d: Dictation, onCancel: () -> Unit, onDone: () -> Unit, onSend: () -> Unit) {
    val c = Oc.c
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(d.active) { while (d.active) { now = System.currentTimeMillis(); delay(250) } }
    val secs = ((now - d.startedAt) / 1000).coerceAtLeast(0)
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ic.Close, onCancel, size = 40.dp, bg = c.surfaceHigh, tint = c.textDim)
        Spacer(Modifier.width(12.dp))
        val bar = c.text
        val motion = app.ocmobile.ui.theme.rememberMotionEnabled()
        // the ball of ink listens, and the voice runs out of it to both sides, lower and paler on its way
        val grow = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(Unit) { grow.animateTo(1f, androidx.compose.animation.core.tween(Mo.SCREEN, easing = Mo.Out)) }
        // the last words are being written: the waves go back into the ball
        val out by androidx.compose.animation.core.animateFloatAsState(if (d.settling) 0f else 1f, androidx.compose.animation.core.tween(Mo.MEDIUM, easing = Mo.Out), label = "waves")
        val shown = remember { FloatArray(d.levels.size) }
        var frame by remember { mutableLongStateOf(0L) }
        LaunchedEffect(d.active) {
            var seen = d.pushedAt
            while (d.active) androidx.compose.runtime.withFrameMillis {
                // a new level came in: the bars moved one step outwards, so do the eased heights
                if (d.pushedAt != seen) { seen = d.pushedAt; System.arraycopy(shown, 0, shown, 1, shown.size - 1) }
                for (i in shown.indices) shown[i] += ((d.levels.getOrElse(d.levels.lastIndex - i) { 0f }) - shown[i]) * 0.35f
                frame = System.currentTimeMillis()
            }
        }
        Box(Modifier.weight(1f).height(46.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                val t = frame
                val w = 2.5.dp.toPx(); val step = 6.dp.toPx()
                val from = 27.dp.toPx()
                val room = size.width / 2 - from
                if (room <= step) return@Canvas
                val glide = if (motion) ((t - d.pushedAt).coerceIn(0L, 55L) / 55f - 1f) * step else 0f
                var i = 0
                while (i < shown.size) {
                    val at = i * step + glide
                    if (at > room) break
                    val far = (at / room).coerceIn(0f, 1f)
                    val breath = 0.07f + 0.05f * ((kotlin.math.sin(t / 260.0 - i * 0.5).toFloat() + 1f) / 2f)
                    val v = maxOf(shown[i], breath) * (1f - 0.55f * far) * (grow.value * 1.5f - far * 0.5f).coerceIn(0f, 1f) * out
                    val h = (size.height * v).coerceAtLeast(w * out)
                    // they come out of the ball and melt at the far end instead of popping
                    val a = (1f - far) * (at / step + 1f).coerceIn(0f, 1f) * out
                    for (side in intArrayOf(-1, 1)) {
                        val x = size.width / 2 + side * (from + at) - w / 2
                        drawRoundRect(bar.copy(alpha = a), Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
                    }
                    i++
                }
            }
            val pics = remember { OrbBitmaps() }
            InkOrb(
                if (d.settling) OrbMood.Thinking else OrbMood.Listening, { d.level() },
                Modifier.size(46.dp).graphicsLayer { scaleX = grow.value; scaleY = grow.value }, c.isDark, motion, grid = 40, image = pics::image,
            )
        }
        Spacer(Modifier.width(10.dp))
        // the language being listened for; a tap switches it
        Box(Modifier.clip(Oc.pill).background(c.surfaceHigh).tap(onClick = { d.switchLang() }).padding(horizontal = 9.dp, vertical = 5.dp)) {
            Txt(Speech.tag().take(2).uppercase(), size = 12.sp, color = c.text, family = Oc.mono)
        }
        Spacer(Modifier.width(8.dp))
        Txt("%d:%02d".format(secs / 60, secs % 60), size = 14.sp, color = c.textDim, family = Oc.mono)
        Spacer(Modifier.width(10.dp))
        IconBtn(Ic.Check, onDone, size = 40.dp, bg = c.surfaceHigh)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(40.dp).clip(Oc.pill).background(c.text).tap(onClick = onSend), contentAlignment = Alignment.Center) {
            Ico(Ic.ArrowUp, tint = c.bg, size = 20.dp)
        }
    }
}
