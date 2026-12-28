package app.ocmobile.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.Graph
import app.ocmobile.data.Attachments
import app.ocmobile.data.I18n
import app.ocmobile.ui.theme.Ic
import app.ocmobile.ui.theme.Mo
import app.ocmobile.ui.theme.Oc
import app.ocmobile.ui.theme.coverImage
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The user's own picture behind the messages of every chat. The app keeps a small copy of its own (the original may
 * leave the gallery), and the page colour lies over it so the text reads in both themes.
 */
object ChatPicture {
    const val LEAST = 30
    const val MOST = 90
    const val STEP = 5

    private var image by mutableStateOf<ImageBitmap?>(null)
    private var name by mutableStateOf("")

    /** The picture in use once it is read from disk. */
    val shown: ImageBitmap? get() = image?.takeIf { name.isNotBlank() && name == Graph.prefs.chatBackground }

    fun cover(raw: String) = (raw.toIntOrNull() ?: 70).coerceIn(LEAST, MOST)

    private fun file(ctx: Context, name: String) = File(ctx.filesDir, File(name).name)

    suspend fun load(ctx: Context) {
        val want = Graph.prefs.chatBackground
        if (want.isBlank() || want == name) return
        val f = file(ctx, want)
        val img = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() }
        if (Graph.prefs.chatBackground != want) return
        // settings restored on another phone name a picture that isn't here
        if (img == null) { if (!f.exists()) Graph.prefs.chatBackground = ""; return }
        image = img; name = want
    }

    /** False when the phone can't read the picture; the one before it stays then. */
    suspend fun set(ctx: Context, uri: Uri): Boolean {
        val made = withContext(Dispatchers.IO) {
            runCatching {
                val small = Attachments.recompress(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() })!!
                File(ctx.filesDir, "chat_bg_${System.currentTimeMillis()}.jpg").apply { writeBytes(small) }.name
            }.getOrNull()
        } ?: return false
        val was = Graph.prefs.chatBackground
        Graph.prefs.chatBackground = made
        if (was.isNotBlank()) file(ctx, was).delete()
        load(ctx)
        return true
    }

    /** Back to the plain page: the copy goes too, and the cover returns to its usual value. */
    fun clear(ctx: Context) {
        val was = Graph.prefs.chatBackground
        Graph.prefs.chatBackground = ""; Graph.prefs.chatBgDim = "70"
        image = null; name = ""
        if (was.isNotBlank()) file(ctx, was).delete()
    }
}

/** Draws [ChatPicture] over the page, fading in when it was not read yet. */
@Composable
fun Modifier.chatPicture(): Modifier {
    if (Graph.prefs.chatBackground.isBlank()) return this
    val ctx = LocalContext.current
    LaunchedEffect(Graph.prefs.chatBackground) { ChatPicture.load(ctx) }
    val img = ChatPicture.shown
    val seen = animateFloatAsState(if (img != null) 1f else 0f, tween(Mo.SMALL, easing = Mo.Out), label = "chatPicture")
    if (img == null) return this
    val bg = Oc.c.bg
    val cover = ChatPicture.cover(Graph.prefs.chatBgDim) / 100f
    return drawBehind { coverImage(img); drawRect(bg.copy(alpha = 1f - (1f - cover) * seen.value)) }
}

/** Settings, Appearance: pick the picture, see how text reads over it, cover it more or less, take it away. */
@Composable
fun ChatPictureSettings() {
    val c = Oc.c
    val prefs = Graph.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { if (!ChatPicture.set(ctx, uri)) Graph.chats.toasts.tryEmit("This phone can't open the picture") }
    }
    val has = prefs.chatBackground.isNotBlank()
    SectionLabel("Chat background")
    SettingsGroup {
        SettingsRow(
            if (has) "Change the picture" else "Pick a picture", subtitle = if (has) null else "Behind the messages in every chat", icon = Ic.Image,
            onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
        if (has) {
            Column(Modifier.fillMaxWidth().background(c.bg).chatPicture().padding(horizontal = 18.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.align(Alignment.End).clip(Oc.round(20.dp)).background(c.userBubble).padding(horizontal = 16.dp, vertical = 10.dp)) { Txt("Can you read this?", size = 15.sp) }
                Txt("If not, dim the picture a bit more.", size = 15.sp)
                Txt("Small grey text looks like this.", size = 13.sp, color = c.textDim)
            }
            Column(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 18.dp, vertical = 12.dp)) {
                val at = ChatPicture.cover(prefs.chatBgDim)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("Dim the chat background", Modifier.weight(1f), size = 16.sp)
                    Txt("$at%", size = 14.sp, color = c.textDim)
                }
                CoverSlider(at) { if (it != at) prefs.chatBgDim = it.toString() }
            }
            SettingsRow("Remove the picture", icon = Ic.Trash, onClick = { ChatPicture.clear(ctx) })
        }
    }
}

@Composable
private fun CoverSlider(value: Int, onChange: (Int) -> Unit) {
    val c = Oc.c
    val change = androidx.compose.runtime.rememberUpdatedState(onChange)
    val span = ChatPicture.MOST - ChatPicture.LEAST
    fun snap(v: Float) = ((v / ChatPicture.STEP).roundToInt() * ChatPicture.STEP).coerceIn(ChatPicture.LEAST, ChatPicture.MOST)
    val name = I18n.t("Dim the chat background")
    Box(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), ChatPicture.LEAST.toFloat()..ChatPicture.MOST.toFloat(), span / ChatPicture.STEP - 1)
                setProgress { change.value(snap(it)); true }
            }
            .pointerInput(Unit) {
                val r = 11.dp.toPx()
                fun at(x: Float) = snap(ChatPicture.LEAST + ((x - r) / (size.width - 2 * r)).coerceIn(0f, 1f) * span)
                detectTapGestures { change.value(at(it.x)) }
            }
            .pointerInput(Unit) {
                val r = 11.dp.toPx()
                fun at(x: Float) = snap(ChatPicture.LEAST + ((x - r) / (size.width - 2 * r)).coerceIn(0f, 1f) * span)
                detectHorizontalDragGestures { ch, _ -> ch.consume(); change.value(at(ch.position.x)) }
            }
            .drawBehind {
                val r = 11.dp.toPx(); val h = 4.dp.toPx(); val y = size.height / 2
                val x = r + (size.width - 2 * r) * (value - ChatPicture.LEAST) / span
                drawRoundRect(c.border, Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h))
                drawRoundRect(c.text, Offset(0f, y - h / 2), Size(x, h), CornerRadius(h))
                drawCircle(c.text, r, Offset(x, y))
            },
    )
}
