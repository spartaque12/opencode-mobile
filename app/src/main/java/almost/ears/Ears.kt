package almost.ears

import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Speech to text on the device with tinyasr. One thread loads the language file and runs everything; the file leaves
 * the memory a minute after the last word. Shared by the phone and the computer, which bring the microphone.
 */
object Ears {
    const val RATE = 16_000
    private val line = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "ears").apply { isDaemon = true } }
    private var models = 0L
    private var loaded = ""
    private var rest: ScheduledFuture<*>? = null
    @Volatile private var ready: Boolean? = null

    /** How the library gets in: differs between the phone and the computer. */
    @Volatile var library: () -> Unit = { System.loadLibrary("ears") }

    /** False where there is no build of it, on 32-bit phones for one: then the system's recognizer stays. */
    val available: Boolean get() = ready ?: synchronized(this) { ready ?: runCatching { library() }.isSuccess.also { ready = it } }

    private fun models(path: String, vad: String): Long {
        rest?.cancel(false)
        if (loaded != path || models == 0L) {
            drop()
            // the big cores of a phone are two to four, and the screen needs one
            models = Native.load(path, vad, if (Runtime.getRuntime().availableProcessors() >= 4) 2 else 1)
            loaded = if (models != 0L) path else ""
        }
        return models
    }

    private fun drop() { if (models != 0L) Native.free(models); models = 0L; loaded = "" }

    /**
     * One recording. Callbacks come on the ears' own thread. [onWords] gets everything said so far; [onPause] how
     * likely the sentence is over (0 to 1) when the voice stops.
     */
    class Ear(
        packs: Packs, pack: Pack, private val lang: String, private val words: Words,
        private val onWords: (List<Said>) -> Unit, private val onPause: (Float) -> Unit, private val onError: (String) -> Unit,
    ) {
        private val path = packs.file(pack).path
        private val vad = packs.vad.path
        private var session = 0L
        private var handle = 0L
        @Volatile private var dead = false
        /** Written for good, then the last words as heard (a name may still come together out of them), then the open ones. */
        private val kept = ArrayList<Said>()
        private val sure = ArrayList<String>()
        private var open = listOf<String>()
        /** The beginning of the recording, for another try in the file's other languages. */
        private val start = ArrayList<FloatArray>()
        private var startSize = 0

        init {
            line.execute {
                if (dead) return@execute
                handle = models(path, vad)
                if (handle != 0L) session = Native.open(handle, lang)
                if (session == 0L) { dead = true; onError(String(Native.why())) }
            }
        }

        /** [pcm] is mono, 16 kHz, -1 to 1; the array is not touched after. */
        fun hear(pcm: FloatArray) {
            if (dead) return
            line.execute {
                if (dead || session == 0L) return@execute
                if (startSize < RATE * 20) { start.add(pcm); startSize += pcm.size }
                take(Native.push(session, pcm, pcm.size))
            }
        }

        /** What was said in the end. The microphone is closed by now. */
        fun finish(done: (String) -> Unit) = line.execute {
            if (!dead && session != 0L) {
                take(Native.finish(session))
                close()
                // speech in another language often comes out as nothing at all
                if (all().isEmpty() && handle != 0L) for (l in String(Native.langs(handle)).lines().filter { it.isNotBlank() && it != lang }) {
                    session = Native.open(handle, l)
                    if (session == 0L) continue
                    start.forEach { take(Native.push(session, it, it.size)) }
                    take(Native.finish(session))
                    close()
                    if (all().isNotEmpty()) break
                }
            }
            dead = true
            done(all().joinToString(" ") { it.text })
        }

        fun cancel() { dead = true; line.execute { close() } }

        private fun close() {
            if (session != 0L) Native.close(session)
            session = 0L
            rest?.cancel(false)
            rest = line.schedule({ drop() }, 60, TimeUnit.SECONDS)
        }

        private fun all(): List<Said> = kept + words.fix(sure.map { Said(it, true) } + open.map { Said(it, false) })

        private fun take(raw: ByteArray?) {
            val text = raw?.let { String(it) } ?: return
            var heard = false
            var pause: Float? = null
            for (l in text.lines()) {
                val rest = l.drop(1)
                when (l.firstOrNull()) {
                    'C' -> { add(sure, rest); open = emptyList(); heard = true }
                    'R' -> { kept.clear(); sure.clear(); add(sure, rest); open = emptyList(); heard = true }
                    'P' -> { open = ArrayList<String>().also { add(it, rest) }; heard = true }
                    'E' -> pause = rest.toFloatOrNull()
                }
            }
            // a long recording: what is far behind is settled, only the end goes through the dictionary again
            if (sure.size > 60) {
                val n = sure.size - 10
                kept.addAll(words.fix(sure.subList(0, n).map { Said(it, true) }))
                repeat(n) { sure.removeAt(0) }
            }
            if (heard && !dead) onWords(all())
            if (!dead) pause?.let(onPause)
        }

        private fun add(to: MutableList<String>, line: String) {
            if (line.isEmpty()) return
            for (w in line.split('\u001f')) {
                if (w.startsWith('\u001e') && to.isNotEmpty()) to[to.lastIndex] = to.last() + w.drop(1)
                else w.trimStart('\u001e').takeIf { it.isNotEmpty() }?.let { to.add(it) }
            }
        }
    }
}
