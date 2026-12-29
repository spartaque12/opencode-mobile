package app.ocmobile.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.data.Chess
import app.ocmobile.ui.components.CloudMood
import app.ocmobile.ui.components.INK
import app.ocmobile.ui.components.Txt
import app.ocmobile.ui.components.drawIconCloud
import app.ocmobile.ui.components.tap
import app.ocmobile.ui.theme.Oc

/** The games in the mascot's room: id, name and one line on what you do. */
internal val GAME_CARDS = listOf(
    Triple("chess", "Chess", "Play against cl0udly or an AI model"),
    Triple("pong", "Ping-pong", "Rally the ball against the cloud"),
    Triple("rain", "Rain catch", "Catch the drops, dodge the lightning"),
    Triple("snake", "Cloud snake", "Eat drops and grow"),
    Triple("fly", "Flying cloud", "Tap to fly between the towers"),
    Triple("connect4", "Connect four", "Four in a row against the cloud"),
)

/** A game's card: a small flat picture of the game on top, its name and what you do under it. */
@Composable
internal fun GameCard(id: String, name: String, what: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Oc.c
    Column(modifier.clip(Oc.round(16.dp)).background(c.surface).border(1.dp, c.border, Oc.round(16.dp)).tap(scale = 0.97f, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(if (id == "chess") 92.dp else 80.dp).background(c.surfaceHigh)) {
            val ink = c.text; val dim = c.textDim; val accent = c.accent; val surface = c.surface; val dark = c.isDark
            Canvas(Modifier.fillMaxSize()) { drawGamePreview(id, ink, dim, accent, surface, dark) }
        }
        // room for two lines of text, so cards side by side end level
        Column(Modifier.height(66.dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Txt(name, size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
            Txt(what, size = 12.sp, color = c.textDim, lineHeight = 16.sp, maxLines = 2)
        }
    }
}

internal fun DrawScope.drawGamePreview(id: String, ink: Color, dim: Color, accent: Color, surface: Color, dark: Boolean) {
    val w = size.width; val h = size.height
    val u = 1.dp.toPx()
    when (id) {
        // two paddles, the ball between them, a dashed net
        "pong" -> {
            var x = 0f
            while (x < w) { drawLine(dim.copy(alpha = 0.35f), Offset(x, h / 2), Offset(x + 6 * u, h / 2), 1.5f * u); x += 12 * u }
            drawRoundRect(ink, Offset(w * 0.3f, h * 0.2f), Size(w * 0.2f, 5 * u), CornerRadius(3 * u))
            drawRoundRect(ink, Offset(w * 0.5f, h * 0.78f - 5 * u), Size(w * 0.2f, 5 * u), CornerRadius(3 * u))
            drawCircle(accent, 5 * u, Offset(w * 0.6f, h * 0.42f))
        }
        // rain falling into a bucket
        "rain" -> {
            val drop = Color(0xFF5B9BD5)
            for (i in 0 until 5) {
                val x = w * (0.2f + i * 0.15f); val y = h * (0.18f + (i % 3) * 0.14f)
                drawCircle(drop, 3.5f * u, Offset(x, y))
                drawRect(drop, Offset(x - 1.2f * u, y - 9 * u), Size(2.4f * u, 7 * u))
            }
            val bucket = Path().apply {
                moveTo(w * 0.36f, h * 0.68f); lineTo(w * 0.64f, h * 0.68f)
                lineTo(w * 0.59f, h * 0.9f); lineTo(w * 0.41f, h * 0.9f); close()
            }
            drawPath(bucket, accent)
        }
        // a little snake turning toward a drop
        "snake" -> {
            val cell = h * 0.16f
            val body = listOf(1 to 3, 2 to 3, 3 to 3, 3 to 2, 3 to 1, 4 to 1)
            body.forEachIndexed { index, part ->
                drawRoundRect(
                    if (index == body.lastIndex) accent else Color(0xFF9F9DF2),
                    Offset(w / 2 + (part.first - 3) * cell, h / 2 + (part.second - 2) * cell),
                    Size(cell * 0.86f, cell * 0.86f), CornerRadius(cell * 0.3f),
                )
            }
            drawCircle(Color(0xFF5B9BD5), cell * 0.3f, Offset(w / 2 + cell * 2.4f, h / 2 - cell * 0.6f))
        }
        // the cloud between two towers
        "fly" -> {
            drawRoundRect(dim.copy(alpha = 0.45f), Offset(w * 0.68f, 0f), Size(w * 0.16f, h * 0.34f), CornerRadius(4 * u))
            drawRoundRect(dim.copy(alpha = 0.45f), Offset(w * 0.68f, h * 0.66f), Size(w * 0.16f, h * 0.34f), CornerRadius(4 * u))
            val cw = w * 0.34f
            drawIconCloud(w * 0.16f, h / 2 - cw * 428f / 748f / 2, cw, CloudMood.Happy, 0.02f, 0f, if (dark) surface else INK, outline = if (dark) null else INK)
        }
        // four discs in a row, the winning diagonal
        "connect4" -> {
            val cell = h * 0.2f
            for (r in 0 until 4) for (f in 0 until 4) {
                val color = when {
                    r + f == 3 -> accent
                    (r * 4 + f) % 5 == 0 -> Color(0xFF9F9DF2)
                    else -> dim.copy(alpha = 0.25f)
                }
                drawCircle(color, cell * 0.38f, Offset(w / 2 + (f - 1.5f) * cell, h / 2 + (r - 1.5f) * cell))
            }
        }
        // a corner of the board with a knight and a pawn on it
        "chess" -> {
            val sq = h * 0.36f
            val light = lerp(surface, accent, 0.14f); val darkSq = lerp(surface, accent, 0.42f)
            val x0 = w / 2 - sq * 2; val y0 = h / 2 - sq
            for (r in 0 until 2) for (f in 0 until 4) drawRect(if ((r + f) % 2 == 0) light else darkSq, Offset(x0 + f * sq, y0 + r * sq), Size(sq, sq))
            drawPiece(Chess.KNIGHT, Offset(x0 + sq, y0 + sq), sq)
            drawPiece(Chess.PAWN or Chess.BLACK, Offset(x0 + 2 * sq, y0), sq)
        }
    }
}
