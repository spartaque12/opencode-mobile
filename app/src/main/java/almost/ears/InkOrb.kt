package almost.ears

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/** Listening: the ink moves with the voice. Thinking: it settles and stands almost still. */
enum class OrbMood { Listening, Thinking, Speaking }

/**
 * Ink moving through paper inside a circle, the sign of al0ud (its src/orb.rs, the same math). The ink is soft, so a
 * small grid of points is counted and stretched; the circle itself is drawn sharp. Nothing glows.
 * [image] turns ARGB points into a picture, [level] is the voice from 0 to 1.
 */
@Composable
fun InkOrb(
    mood: OrbMood, level: () -> Float, modifier: Modifier, dark: Boolean, motion: Boolean,
    grid: Int = 48, image: (IntArray, Int) -> ImageBitmap,
) {
    val ink = remember { Ink() }
    val now by rememberUpdatedState(mood)
    val lv by rememberUpdatedState(level)
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    var swell by remember { mutableStateOf(1f) }
    LaunchedEffect(dark, motion, grid) {
        val px = IntArray(grid * grid)
        var last = -1L
        while (true) {
            val t = withFrameMillis { it }
            // thirty pictures a second are enough for ink, and leave the rest to the text
            if (last >= 0 && t - last < 30) continue
            val dt = if (last < 0) 0f else ((t - last) / 1000f).coerceAtMost(0.1f)
            last = t
            ink.step(dt, lv().coerceIn(0f, 1f), now, motion)
            withContext(Dispatchers.Default) { ink.draw(px, grid, dark) }
            picture = image(px, grid)
            swell = ink.size()
            // with motion off it moves only when the state changes
            if (!motion) kotlinx.coroutines.delay(120)
        }
    }
    Canvas(modifier) {
        val p = picture ?: return@Canvas
        // at its loudest it just fits
        val r = this.size.minDimension / 2f / 1.14f * swell
        val k = r * 2 / grid
        withTransform({ translate(center.x - r, center.y - r); scale(k, k, Offset.Zero) }) {
            drawCircle(ShaderBrush(ImageShader(p)), radius = grid / 2f, center = Offset(grid / 2f, grid / 2f))
        }
    }
}

private class Ink {
    private var phase = 0f
    private var level = 0f
    private var rest = 0f
    private var beat = 0f

    fun step(dt: Float, to: Float, mood: OrbMood, motion: Boolean) {
        beat += dt
        // it reads aloud: a rhythm of its own, two slow waves
        val want = when (mood) {
            OrbMood.Listening -> to
            OrbMood.Thinking -> 0f
            OrbMood.Speaking -> 0.3f + 0.22f * (sin(beat * 7.1f) + sin(beat * 4.3f)) / 2f
        }
        val slow = if (want > level) 0.026f else 0.09f
        level = want + (level - want) * exp(-dt / slow)
        rest += ((if (mood == OrbMood.Thinking) 1f else 0f) - rest) * (1f - exp(-dt / 0.05f))
        // the phase adds up, so a change of speed never jumps
        if (motion) phase += dt * (1f + 1.65f * voice()) * (1f - 0.94f * rest)
    }

    private fun voice() = level * (1f - rest)
    fun size() = 1f + 0.14f * voice() - 0.14f * rest

    fun draw(out: IntArray, side: Int, dark: Boolean) {
        val t = phase * 0.24f
        val lift = 0.31f * voice() - 0.36f * rest
        val dx = -0.43f * t; val dy = 0.29f * t
        val ex = 0.17f + 0.24f * sin(t); val ey = 0.13f + 0.14f * cos(1.3f * t)
        val turn = 2.65f + 0.65f * sin(1.2f * t)
        val fy = 0.27f + 0.16f * sin(t)
        for (row in 0 until side) for (col in 0 until side) {
            val x = (col + 0.5f) / side * 2 - 1
            val y = 1 - (row + 0.5f) / side * 2
            // a little past the edge: the sharp circle is cut out of it later
            if (x * x + y * y > 1.12f) { out[row * side + col] = 0xFF000000.toInt() or PAPER; continue }
            val qy = y - lift
            // two slow eddies fold the flow
            var ax = x - ex; var ay = qy - ey
            var a = turn * exp(-3.7f * (ax * ax + ay * ay))
            var s = sin(a); var c = cos(a)
            var vx = ex + c * ax - s * ay; var vy = ey + s * ax + c * ay
            ax = vx + 0.51f; ay = vy - fy
            a = -1.9f * exp(-5f * (ax * ax + ay * ay)); s = sin(a); c = cos(a)
            vx = -0.51f + c * ax - s * ay; vy = fy + s * ax + c * ay
            vx = mix(vx, x, 0.76f * rest); vy = mix(vy, qy, 0.76f * rest)
            val wx = cloud(2.1f * vx + dx, 2.1f * vy + dy)
            val wy = cloud(2.4f * vx - dx + 7f, 2.4f * vy - dy + 7f)
            vx += 0.26f * wx; vy += 0.26f * wy
            val folds = cloud(4.3f * vx + wx + dx, 4.3f * vy + wy + dy) + 0.36f * cloud(8.7f * vx - dx, 8.7f * vy - dy)
            val bank = 0.16f + 0.18f * sin(3.4f * vx + t) + 0.11f * cos(5.2f * vx - 0.7f * t)
            val h = vy - mix(bank, 0.14f - 0.23f * x * x, rest) - (0.16f * folds + 0.21f * wy) * (1f - 0.7f * rest)
            val mist = cloud(1.65f * x + 0.26f * t + 0.45f * wx, 1.65f * qy + 3f + 0.45f * wy)
            val back = smooth(-0.64f, 0.52f, qy - 0.19f + 0.61f * mist + 0.24f * sin(3f * x - t))
            val tone = (0.045f + 0.31f * back + 0.29f * smooth(-0.33f, 0.32f, h) + 0.21f * smooth(-0.045f, 0.055f, h + 0.045f) +
                0.18f * smooth(-0.21f, 0.17f, h - 0.19f - 0.12f * folds) + 0.14f * mist + 0.065f * folds).coerceIn(0f, 1f)
            out[row * side + col] = wash(if (dark) 1f - tone * 0.78f else tone * 0.83f)
        }
    }

    private companion object {
        const val PAPER = 0xF0EEE6
        /** From ink to paper: the color, and where it blends in. */
        val WASH = arrayOf(
            floatArrayOf(61f, 61f, 58f, 0f, 0.24f), floatArrayOf(94f, 93f, 88f, 0.20f, 0.42f), floatArrayOf(184f, 181f, 171f, 0.36f, 0.67f),
            floatArrayOf(227f, 218f, 204f, 0.62f, 0.85f), floatArrayOf(240f, 238f, 230f, 0.81f, 1f),
        )

        fun wash(x: Float): Int {
            var r = 20f; var g = 20f; var b = 19f
            for (w in WASH) { val t = smooth(w[3], w[4], x); r = mix(r, w[0], t); g = mix(g, w[1], t); b = mix(b, w[2], t) }
            return (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
        }

        fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
        fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
        fun fract(v: Float) = v - floor(v)
        fun hash(x: Float, y: Float): Float {
            var a = fract(x * 0.1031f); var b = fract(y * 0.1030f); var c = fract(x * 0.0973f)
            val d = a * (b + 33.33f) + b * (c + 33.33f) + c * (a + 33.33f)
            a += d; b += d; c += d
            return fract((a + b) * c)
        }
        fun cloud(x: Float, y: Float): Float {
            val i = floor(x); val j = floor(y)
            val u = smooth(0f, 1f, x - i); val v = smooth(0f, 1f, y - j)
            return mix(mix(hash(i, j), hash(i + 1, j), u), mix(hash(i, j + 1), hash(i + 1, j + 1), u), v) - 0.5f
        }
    }
}
