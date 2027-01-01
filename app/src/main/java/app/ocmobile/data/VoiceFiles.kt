package app.ocmobile.data

import almost.ears.Ears
import almost.ears.Pack
import almost.ears.Packs
import almost.ears.Words
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ocmobile.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The phone's own ears: speech turned into text by tinyasr right here, nothing is sent anywhere. Which language files
 * are on the phone, getting one, and the dictionary of names.
 */
object VoiceFiles {
    val packs by lazy { Packs(File(Graph.app.filesDir, "voice")) }

    /** The file being downloaded and how far it is, or null. */
    var getting by mutableStateOf<Pack?>(null)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    /** Goes up when a file comes or goes, for the screens that list them. */
    var changed by mutableIntStateOf(0)
        private set
    private var job: Job? = null
    @Volatile private var halt = false

    fun code(tag: String = Speech.tag()) = Packs.code(tag)
    /** tinyasr can do this language on this phone. */
    fun knows(tag: String = Speech.tag()) = code(tag) in Packs.codes && Ears.available
    fun here(tag: String = Speech.tag()): Pack? = packs.find(code(tag))
    fun best(tag: String = Speech.tag()): Pack? = packs.best(code(tag), Packs.code(Speech.auto()).let { if (it == code(tag)) "en" else it })

    /** The phone's own recognition is on and has its file. */
    fun ready(tag: String = Speech.tag()) = Graph.prefs.voiceEngine != "android" && knows(tag) && here(tag) != null // i18n-ignore

    fun get(pack: Pack, done: (Boolean) -> Unit = {}) {
        if (getting != null) return
        getting = pack; progress = 0f; halt = false
        job = Graph.scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { packs.get(pack, { progress = it }, { halt }) } }
            getting = null; changed++
            if (r.isSuccess) Graph.prefs.voiceEngine = "own" // i18n-ignore
            else if (!halt) Graph.chats.toasts.tryEmit("The download stopped. Try again, it goes on from the same place")
            done(r.isSuccess)
        }
    }

    fun stop() { halt = true }
    fun remove(pack: Pack) { packs.remove(pack); changed++ }

    /** The dictionary as text; the first time it is ours. */
    var dictionary: String
        get() = Graph.prefs.voiceWords.ifEmpty { Words.FIRST }
        set(v) { Graph.prefs.voiceWords = v.ifEmpty { "#" } }
    fun words() = Words(dictionary)
}
