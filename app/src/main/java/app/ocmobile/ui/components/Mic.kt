package app.ocmobile.ui.components

import almost.ears.Ears
import almost.ears.Said
import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import app.ocmobile.data.VoiceFiles
import kotlin.concurrent.thread
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * The microphone with tinyasr behind it. All callbacks come on the main thread. [onPause] says how likely the
 * sentence is over (0 to 1) when the voice stops. Ask for the permission before [start].
 */
class Mic(
    private val onWords: (List<Said>) -> Unit, private val onLevel: (Float) -> Unit,
    private val onPause: (Float) -> Unit = {}, private val onError: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var ear: Ears.Ear? = null
    @Volatile private var run = 0

    @SuppressLint("MissingPermission")
    fun start(tag: String) {
        stop()
        val pack = VoiceFiles.here(tag) ?: return onError("This language isn't downloaded yet")
        val mine = ++run
        fun post(f: () -> Unit) = main.post { if (run == mine) f() }
        val e = Ears.Ear(VoiceFiles.packs, pack, VoiceFiles.code(tag), VoiceFiles.words(), { w -> post { onWords(w) } }, { p -> post { onPause(p) } }) { why ->
            android.util.Log.w("ears", why)
            // a file that doesn't open is broken: it goes, and the next tap offers to get it again
            VoiceFiles.remove(pack)
            post { stop(); onError("The voice file is damaged. Download it again") }
        }
        ear = e
        thread(name = "mic", isDaemon = true) {
            val step = Ears.RATE / 20
            val least = AudioRecord.getMinBufferSize(Ears.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = runCatching {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, Ears.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(least, Ears.RATE))
                    .also { it.startRecording() }
            }.getOrNull()
            if (rec == null || rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { rec?.release() }
                post { stop(); onError("Couldn't open the microphone. Another app may be using it") }
                return@thread
            }
            val buf = ShortArray(step)
            var floor = -60.0
            try {
                while (ear === e) {
                    val n = rec.read(buf, 0, step)
                    if (n <= 0) break
                    val x = FloatArray(n) { buf[it] / 32768f }
                    e.hear(x)
                    // above the room's own hum, as on the computer
                    val db = 20 * log10(sqrt(x.sumOf { (it * it).toDouble() } / n).coerceAtLeast(1e-5))
                    floor = minOf(db, floor + 0.05).coerceAtLeast(-70.0)
                    val lv = ((db - floor - 8) / 30).toFloat().coerceIn(0f, 1f)
                    post { onLevel(lv) }
                }
            } finally { runCatching { rec.stop() }; rec.release() }
        }
    }

    /** Closes the microphone and gives what was said in the end. */
    fun finish(done: (String) -> Unit) {
        val e = ear ?: return done("")
        val mine = run
        ear = null
        e.finish { t -> main.post { if (run == mine) { run++; done(t) } } }
    }

    fun stop() { run++; ear?.cancel(); ear = null }
}
