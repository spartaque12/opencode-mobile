package app.ocmobile.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ocmobile.Graph
import app.ocmobile.data.I18n
import app.ocmobile.ui.components.CH
import app.ocmobile.ui.components.CW
import app.ocmobile.ui.components.CloudMood
import app.ocmobile.ui.components.CloudTalk
import app.ocmobile.ui.components.INK
import app.ocmobile.ui.components.Txt
import app.ocmobile.ui.components.drawIconCloud
import app.ocmobile.ui.components.rememberHaptic
import app.ocmobile.ui.components.tap
import app.ocmobile.ui.theme.Oc
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

/** The room the score takes above a game. */
private val HUD = 68.dp
private val GAME_LILAC = Color(0xFF9F9DF2)
private val GAME_GOLD = Color(0xFFF2C14E)
private val GAME_DROP = Color(0xFF5B9BD5)

/** The rules of the grid games, kept apart from the drawing so they can be tested. */
internal object MiniGameLogic {
    /** One snake step: the new body, or null when it runs into a wall or itself. [food] grows it. */
    fun snakeStep(body: List<Pair<Int, Int>>, dir: Pair<Int, Int>, food: Pair<Int, Int>, cols: Int, rows: Int): List<Pair<Int, Int>>? {
        val head = (body.first().first + dir.first) to (body.first().second + dir.second)
        if (head.first !in 0 until cols || head.second !in 0 until rows) return null
        val grown = listOf(head) + body
        val next = if (head == food) grown else grown.dropLast(1)
        return if (head in next.drop(1)) null else next
    }

    /** Connect four: 7 columns, 6 rows, row 0 at the top. The row a disc lands in, or -1 when full. */
    fun connectRow(board: List<Int>, col: Int): Int {
        for (row in 5 downTo 0) if (board[row * 7 + col] == 0) return row
        return -1
    }

    /** The four winning cells of [player], or an empty list. */
    fun connectWin(board: List<Int>, player: Int): List<Int> {
        val dirs = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
        for (row in 0 until 6) for (col in 0 until 7) {
            if (board[row * 7 + col] != player) continue
            for ((dc, dr) in dirs) {
                val cells = (0 until 4).map { (row + dr * it) * 7 + (col + dc * it) }
                val inside = (0 until 4).all { col + dc * it in 0 until 7 && row + dr * it in 0 until 6 }
                if (inside && cells.all { board[it] == player }) return cells
            }
        }
        return emptyList()
    }

    /** The cloud's move: win when it can, block when it must, else the column that builds the most. */
    fun connectBestMove(board: List<Int>, player: Int): Int {
        val open = (0 until 7).filter { connectRow(board, it) >= 0 }
        if (open.isEmpty()) return -1
        fun after(col: Int, who: Int): List<Int> {
            val next = board.toMutableList()
            next[connectRow(board, col) * 7 + col] = who
            return next
        }
        open.firstOrNull { connectWin(after(it, player), player).isNotEmpty() }?.let { return it }
        val rival = if (player == 1) 2 else 1
        open.firstOrNull { connectWin(after(it, rival), rival).isNotEmpty() }?.let { return it }
        fun score(col: Int): Int {
            val next = after(col, player)
            var points = 3 - abs(col - 3) // the middle columns take part in more fours
            val dirs = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
            for (row in 0 until 6) for (c in 0 until 7) for ((dc, dr) in dirs) {
                val cells = (0 until 4).map { (row + dr * it) to (c + dc * it) }
                if (cells.any { it.first !in 0 until 6 || it.second !in 0 until 7 }) continue
                val values = cells.map { next[it.first * 7 + it.second] }
                if (values.none { it == rival }) points += when (values.count { it == player }) {
                    3 -> 50; 2 -> 10; 1 -> 1; else -> 0
                }
            }
            // a move that lets the rival win right on top of it is a bad one
            val reply = connectRow(next, col)
            if (reply >= 0) {
                val theirs = next.toMutableList(); theirs[reply * 7 + col] = rival
                if (connectWin(theirs, rival).isNotEmpty()) points -= 80
            }
            return points
        }
        return open.maxByOrNull { score(it) } ?: open.first()
    }
}

/** Score on the left, best on the right, and a line in the middle when the game waits. */
@Composable
private fun GameHud(score: Int, best: String, center: String?) {
    val c = Oc.c
    Box(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Column(Modifier.align(Alignment.TopStart)) {
            Txt("Score", size = 12.sp, color = c.textDim)
            Txt("$score", size = 28.sp, weight = FontWeight.SemiBold)
        }
        Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
            Txt("Best", size = 12.sp, color = c.textDim)
            Txt(best, size = 28.sp, color = c.textDim, weight = FontWeight.SemiBold)
        }
        if (center != null) Txt(center, Modifier.align(androidx.compose.ui.BiasAlignment(0f, 0.3f)), size = 17.sp, color = c.textDim, weight = FontWeight.Medium)
    }
}

private fun saveBest(current: String, score: Int, save: (String) -> Unit) {
    if (score > (current.toIntOrNull() ?: 0)) save(score.toString())
}

private data class RainDrop(var x: Float, var y: Float, var speed: Float, val kind: Int) // 0 drop, 1 gold, 2 lightning

/**
 * Rain catch: the cloud drifts along the top and rains; drag the bucket to catch the drops.
 * A gold drop is worth five, a lightning bolt costs three. One minute a round.
 */
@Composable
internal fun RainCatch() {
    val c = Oc.c
    val haptic = rememberHaptic()
    val d = LocalDensity.current
    var w by remember { mutableFloatStateOf(0f) }
    var h by remember { mutableFloatStateOf(0f) }
    var bucket by remember { mutableFloatStateOf(0.5f) }
    var score by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(60) }
    var playing by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    // the tap that came a moment too late must not start a new round over the result
    var ended by remember { mutableStateOf(0L) }
    var mood by remember { mutableStateOf(CloudMood.Idle) }
    var tick by remember { mutableIntStateOf(0) }
    val drops = remember { mutableListOf<RainDrop>() }
    val bucketW = with(d) { 76.dp.toPx() }
    val bucketH = with(d) { 34.dp.toPx() }
    val bottomGap = with(d) { 56.dp.toPx() }

    fun start() {
        drops.clear(); score = 0; left = 60; over = false; playing = true; mood = CloudMood.Happy
    }

    LaunchedEffect(w, h, playing) {
        if (w == 0f || !playing) return@LaunchedEffect
        var last = 0L
        var spawnIn = 0f
        var elapsed = 0f
        while (playing) {
            val t = withFrameNanos { it }
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(0.033f)
            last = t
            elapsed += dt
            left = (60 - elapsed.toInt()).coerceAtLeast(0)
            if (elapsed >= 60f) {
                playing = false; over = true; ended = System.currentTimeMillis(); mood = CloudMood.Surprised
                saveBest(Graph.prefs.rainBest, score) { Graph.prefs.rainBest = it }
                break
            }
            spawnIn -= dt
            if (spawnIn <= 0f) {
                spawnIn = 0.42f - (elapsed / 60f) * 0.18f
                val roll = Math.random()
                val kind = when { roll < 0.08 -> 1; roll < 0.2 -> 2; else -> 0 }
                drops += RainDrop(
                    x = (0.06f + Math.random().toFloat() * 0.88f) * w,
                    y = with(d) { HUD.toPx() } + w * 0.3f * CH / CW,
                    speed = h * (0.34f + Math.random().toFloat() * 0.22f + elapsed / 60f * 0.16f),
                    kind = kind,
                )
            }
            val bucketTop = h - bottomGap - bucketH
            val bucketX = bucket * w
            val caught = drops.filter { it.y >= bucketTop && it.y <= bucketTop + bucketH && abs(it.x - bucketX) < bucketW / 2 }
            caught.forEach { drop ->
                when (drop.kind) {
                    1 -> { score += 5; mood = CloudMood.Love }
                    2 -> { score = (score - 3).coerceAtLeast(0); mood = CloudMood.Angry; haptic() }
                    else -> { score += 1; mood = CloudMood.Happy }
                }
            }
            drops.removeAll(caught)
            drops.forEach { it.y += it.speed * dt }
            drops.removeAll { it.y > h }
            tick++
        }
    }
    LaunchedEffect(mood) { if (mood != CloudMood.Idle) { delay(700); if (playing) mood = CloudMood.Idle } }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged { w = it.width.toFloat(); h = it.height.toFloat() }.pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    if (!playing) { if (System.currentTimeMillis() - ended > 500) start(); return@awaitEachGesture }
                    bucket = (first.position.x / size.width).coerceIn(0.1f, 0.9f)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val change = ev.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        bucket = (change.position.x / size.width).coerceIn(0.1f, 0.9f)
                    }
                }
            },
        ) {
            if (w == 0f) return@Canvas
            tick // redraw every frame while it rains
            // the cloud drifts along the top, raining as it goes
            val cw = size.width * 0.3f
            val cloudX = size.width * (0.5f + 0.3f * sin(System.currentTimeMillis() / 2600.0).toFloat())
            drawIconCloud(
                cloudX - cw / 2, HUD.toPx(), cw, mood, 0f, 0f,
                if (c.isDark) c.bg else INK, eyeDy = 0.05f, outline = if (c.isDark) null else INK,
            )
            // the drops: blue rain, gold worth five, a lightning bolt to dodge
            drops.forEach { drop ->
                when (drop.kind) {
                    1 -> drawCircle(GAME_GOLD, 8.dp.toPx(), Offset(drop.x, drop.y))
                    2 -> {
                        val bolt = Path().apply {
                            moveTo(drop.x + 3.dp.toPx(), drop.y - 14.dp.toPx())
                            lineTo(drop.x - 6.dp.toPx(), drop.y + 2.dp.toPx())
                            lineTo(drop.x - 1.dp.toPx(), drop.y + 2.dp.toPx())
                            lineTo(drop.x - 3.dp.toPx(), drop.y + 14.dp.toPx())
                            lineTo(drop.x + 6.dp.toPx(), drop.y - 2.dp.toPx())
                            lineTo(drop.x + 1.dp.toPx(), drop.y - 2.dp.toPx())
                            close()
                        }
                        drawPath(bolt, GAME_GOLD)
                    }
                    else -> {
                        drawCircle(GAME_DROP, 5.dp.toPx(), Offset(drop.x, drop.y))
                        drawRect(GAME_DROP, Offset(drop.x - 2.dp.toPx(), drop.y - 12.dp.toPx()), Size(4.dp.toPx(), 10.dp.toPx()))
                    }
                }
            }
            // the bucket
            val bucketTop = size.height - bottomGap - bucketH
            val bucketX = bucket * size.width
            val bucketPath = Path().apply {
                moveTo(bucketX - bucketW / 2, bucketTop)
                lineTo(bucketX + bucketW / 2, bucketTop)
                lineTo(bucketX + bucketW * 0.38f, bucketTop + bucketH)
                lineTo(bucketX - bucketW * 0.38f, bucketTop + bucketH)
                close()
            }
            drawPath(bucketPath, c.accent)
            drawRect(c.text, Offset(bucketX - bucketW / 2, bucketTop - 4.dp.toPx()), Size(bucketW, 5.dp.toPx()))
        }
        GameHud(score, Graph.prefs.rainBest, when {
            over -> I18n.t("Game over") + ". " + I18n.t("Tap to start")
            !playing -> I18n.t("Drag the bucket")
            else -> null
        })
        if (playing) Txt("${left}s", Modifier.align(Alignment.TopCenter).padding(top = 18.dp), size = 17.sp, color = c.textDim, weight = FontWeight.SemiBold)
    }
}

/**
 * Cloud snake: swipe to steer, eat the drops and grow. Walls and your own tail end the round.
 */
@Composable
internal fun CloudSnake() {
    val c = Oc.c
    val density = LocalDensity.current
    val haptic = rememberHaptic()
    val cols = 17
    var rows by remember { mutableIntStateOf(24) }
    var body by remember { mutableStateOf(listOf(8 to 12, 8 to 13, 8 to 14)) }
    var dir by remember { mutableStateOf(0 to -1) }
    var pending by remember { mutableStateOf(0 to -1) }
    var food by remember { mutableStateOf(8 to 6) }
    var playing by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    // the tap that came a moment too late must not start a new round over the result
    var ended by remember { mutableStateOf(0L) }
    val score = (body.size - 3).coerceAtLeast(0)

    fun placeFood(on: List<Pair<Int, Int>>): Pair<Int, Int> {
        while (true) {
            val cell = (Math.random() * cols).toInt() to (Math.random() * rows).toInt()
            if (cell !in on) return cell
        }
    }
    fun start() {
        body = listOf(8 to rows / 2, 8 to rows / 2 + 1, 8 to rows / 2 + 2)
        dir = 0 to -1; pending = dir
        food = placeFood(body)
        over = false; playing = true
    }

    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        while (playing) {
            delay((170 - (body.size - 3) * 3).coerceAtLeast(85).toLong())
            if (!playing) break
            dir = pending
            val next = MiniGameLogic.snakeStep(body, dir, food, cols, rows)
            if (next == null) {
                playing = false; over = true; ended = System.currentTimeMillis(); haptic()
                // counted here: the score above is the one from when the round began
                saveBest(Graph.prefs.snakeBest, body.size - 3) { Graph.prefs.snakeBest = it }
                break
            }
            if (next.first() == food) food = placeFood(next)
            body = next
        }
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged {
                val cell = it.width.toFloat() / cols
                rows = ((it.height - with(density) { HUD.toPx() }) / cell).toInt().coerceIn(14, 34)
            }.pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    if (!playing) { if (System.currentTimeMillis() - ended > 500) start(); return@awaitEachGesture }
                    var from = first.position
                    while (true) {
                        val ev = awaitPointerEvent()
                        val change = ev.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        val dx = change.position.x - from.x
                        val dy = change.position.y - from.y
                        if (abs(dx) > 36f || abs(dy) > 36f) {
                            val wanted = if (abs(dx) > abs(dy)) (if (dx > 0) 1 else -1) to 0 else 0 to (if (dy > 0) 1 else -1)
                            // no turning back into your own neck
                            if (wanted.first != -dir.first || wanted.second != -dir.second) pending = wanted
                            from = change.position
                        }
                    }
                }
            },
        ) {
            val cell = size.width / cols
            val top = HUD.toPx() + (size.height - HUD.toPx() - cell * rows).coerceAtLeast(0f) / 2
            // a quiet board, then the drop to eat
            drawRoundRect(c.surfaceHigh, Offset(0f, top), Size(size.width, cell * rows), CornerRadius(12.dp.toPx()))
            drawCircle(GAME_DROP, cell * 0.32f, Offset((food.first + 0.5f) * cell, top + (food.second + 0.5f) * cell))
            body.forEachIndexed { index, part ->
                val inset = if (index == 0) cell * 0.06f else cell * 0.12f
                drawRoundRect(
                    if (index == 0) c.accent else GAME_LILAC,
                    Offset(part.first * cell + inset, top + part.second * cell + inset),
                    Size(cell - inset * 2, cell - inset * 2),
                    CornerRadius(cell * 0.3f),
                )
            }
            // eyes on the head, looking where it goes
            val head = body.first()
            val hx = (head.first + 0.5f) * cell; val hy = top + (head.second + 0.5f) * cell
            val ex = dir.first * cell * 0.14f; val ey = dir.second * cell * 0.14f
            drawCircle(c.bg, cell * 0.09f, Offset(hx - cell * 0.16f + ex, hy - cell * 0.08f + ey))
            drawCircle(c.bg, cell * 0.09f, Offset(hx + cell * 0.16f + ex, hy - cell * 0.08f + ey))
        }
        GameHud(score, Graph.prefs.snakeBest, when {
            over -> I18n.t("Game over") + ". " + I18n.t("Tap to start")
            !playing -> I18n.t("Swipe to steer")
            else -> null
        })
    }
}

/**
 * Flying cloud: tap to flap, slip between the towers. Every tower passed is a point,
 * and the sky gets quicker as you go.
 */
@Composable
internal fun FlyingCloud() {
    val c = Oc.c
    val haptic = rememberHaptic()
    val d = LocalDensity.current
    var w by remember { mutableFloatStateOf(0f) }
    var h by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0.45f) }       // cloud center, as a share of the height
    var vy by remember { mutableFloatStateOf(0f) }
    var score by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    // the tap that came a moment too late must not start a new round over the result
    var ended by remember { mutableStateOf(0L) }
    var mood by remember { mutableStateOf(CloudMood.Idle) }
    var tick by remember { mutableIntStateOf(0) }
    // towers: x as a share of the width, gap center as a share of the height, counted or not
    val towers = remember { mutableListOf<Triple<Float, Float, Boolean>>() }
    val cloudW = with(d) { 74.dp.toPx() }
    val gapShare = 0.3f

    fun start() {
        towers.clear()
        towers += Triple(1.25f, 0.42f, false)
        towers += Triple(1.95f, 0.58f, false)
        y = 0.45f; vy = 0f; score = 0; over = false; playing = true; mood = CloudMood.Happy
    }
    fun flap() { vy = -0.62f; mood = CloudMood.Surprised }

    LaunchedEffect(w, h, playing) {
        if (w == 0f || !playing) return@LaunchedEffect
        var last = 0L
        while (playing) {
            val t = withFrameNanos { it }
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(0.033f)
            last = t
            vy += 1.55f * dt
            y += vy * dt
            val speed = 0.34f + score * 0.012f
            for (i in towers.indices) {
                val tower = towers[i]
                towers[i] = tower.copy(first = tower.first - speed * dt)
            }
            if (towers.first().first < -0.25f) {
                towers.removeAt(0)
                towers += Triple(towers.last().first + 0.7f, 0.28f + Math.random().toFloat() * 0.44f, false)
            }
            val cloudX = 0.3f
            val cloudR = (cloudW / 2) / h * 0.72f
            var dead = y < cloudR || y > 1f - cloudR
            for (i in towers.indices) {
                val tower = towers[i]
                val towerHalf = with(d) { 34.dp.toPx() } / w // as wide as it is drawn, 68 dp
                if (!tower.third && tower.first + towerHalf < cloudX) {
                    towers[i] = tower.copy(third = true); score++
                }
                if (abs(tower.first - cloudX) < towerHalf + (cloudW / 2) / w * 0.72f &&
                    (y - cloudR < tower.second - gapShare / 2 || y + cloudR > tower.second + gapShare / 2)
                ) dead = true
            }
            if (dead) {
                playing = false; over = true; ended = System.currentTimeMillis(); mood = CloudMood.Dizzy; haptic()
                saveBest(Graph.prefs.flyBest, score) { Graph.prefs.flyBest = it }
                break
            }
            tick++
        }
    }
    LaunchedEffect(mood) { if (mood != CloudMood.Idle) { delay(600); if (playing) mood = CloudMood.Idle } }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged { w = it.width.toFloat(); h = it.height.toFloat() }.pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (playing) flap() else if (System.currentTimeMillis() - ended > 500) { start(); flap() }
                    while (true) {
                        val ev = awaitPointerEvent()
                        val change = ev.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                    }
                }
            },
        ) {
            if (w == 0f) return@Canvas
            tick // redraw every frame while it flies
            // the towers, with a soft cap where the gap begins
            towers.forEach { tower ->
                val towerW = 68.dp.toPx()
                val x = tower.first * size.width - towerW / 2
                val gapTop = (tower.second - gapShare / 2) * size.height
                val gapBottom = (tower.second + gapShare / 2) * size.height
                drawRoundRect(c.surfaceHigh, Offset(x, -12.dp.toPx()), Size(towerW, gapTop + 12.dp.toPx()), CornerRadius(10.dp.toPx()))
                drawRoundRect(c.surfaceHigh, Offset(x, gapBottom), Size(towerW, size.height - gapBottom + 12.dp.toPx()), CornerRadius(10.dp.toPx()))
                drawRect(c.border, Offset(x, gapTop - 6.dp.toPx()), Size(towerW, 6.dp.toPx()))
                drawRect(c.border, Offset(x, gapBottom), Size(towerW, 6.dp.toPx()))
            }
            val cloudH = cloudW * CH / CW
            drawIconCloud(
                size.width * 0.3f - cloudW / 2, y * size.height - cloudH / 2, cloudW, mood, 0.02f, 0f,
                if (c.isDark) c.bg else INK, outline = if (c.isDark) null else INK,
            )
        }
        GameHud(score, Graph.prefs.flyBest, when {
            over -> I18n.t("Game over") + ". " + I18n.t("Tap to start")
            !playing -> I18n.t("Tap to flap")
            else -> null
        })
    }
}

/**
 * Connect four against the cloud: tap a column to drop your disc. The cloud wins when it can,
 * blocks when it must, and otherwise builds toward the middle.
 */
@Composable
internal fun ConnectFour() {
    val c = Oc.c
    val haptic = rememberHaptic()
    var board by remember { mutableStateOf(List(42) { 0 }) }
    var turn by remember { mutableIntStateOf(1) } // 1 you, 2 the cloud, 0 finished
    var line by remember { mutableStateOf("Your turn") }
    var mood by remember { mutableStateOf(CloudMood.Idle) }
    val winLine = remember(board) {
        MiniGameLogic.connectWin(board, 1).ifEmpty { MiniGameLogic.connectWin(board, 2) }
    }

    fun finish(next: List<Int>) {
        board = next
        when {
            MiniGameLogic.connectWin(next, 1).isNotEmpty() -> {
                turn = 0; line = "You won"; mood = CloudMood.Angry; haptic()
                Graph.prefs.connectWins = ((Graph.prefs.connectWins.toIntOrNull() ?: 0) + 1).toString()
            }
            MiniGameLogic.connectWin(next, 2).isNotEmpty() -> {
                turn = 0; line = CloudTalk.won.random(); mood = CloudMood.Happy
            }
            next.none { it == 0 } -> { turn = 0; line = "Draw"; mood = CloudMood.Surprised }
            else -> { val nextTurn = if (turn == 1) 2 else 1; turn = nextTurn; line = if (nextTurn == 1) "Your turn" else line }
        }
    }
    fun drop(col: Int, who: Int) {
        val row = MiniGameLogic.connectRow(board, col)
        if (row < 0) return
        val next = board.toMutableList()
        next[row * 7 + col] = who
        finish(next)
    }
    fun restart() {
        board = List(42) { 0 }; turn = 1; line = "Your turn"; mood = CloudMood.Idle
    }

    // the cloud takes its turn after a short think
    LaunchedEffect(turn, board) {
        if (turn != 2) return@LaunchedEffect
        delay(420)
        val col = MiniGameLogic.connectBestMove(board, 2)
        if (col >= 0) drop(col, 2)
    }
    LaunchedEffect(mood) { if (mood != CloudMood.Idle) { delay(1100); mood = CloudMood.Idle } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(line, size = 17.sp, weight = FontWeight.Medium)
                Txt(I18n.t("Wins") + " " + Graph.prefs.connectWins, size = 12.sp, color = c.textDim, raw = true)
            }
            Box(
                Modifier.clip(Oc.round(12.dp)).border(1.dp, c.border, Oc.round(12.dp)).tap { restart() }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) { Txt("Again", size = 14.sp) }
        }
        Spacer(Modifier.height(16.dp))
        Canvas(
            Modifier.fillMaxWidth().weight(1f).pointerInput(turn) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    if (turn == 0) { restart(); return@awaitEachGesture }
                    if (turn == 1) {
                        // the board is narrower than the screen when it is held on its side
                        val cell = minOf(size.width / 7f, size.height / 6f)
                        val at = (first.position.x - (size.width - cell * 7) / 2) / cell
                        if (at >= 0f && at < 7f) drop(at.toInt(), 1)
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        val change = ev.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                    }
                }
            },
        ) {
            val cell = minOf(size.width / 7, size.height / 6)
            val x0 = (size.width - cell * 7) / 2
            val y0 = (size.height - cell * 6) / 2
            drawRoundRect(c.surfaceHigh, Offset(x0 - 8.dp.toPx(), y0 - 8.dp.toPx()), Size(cell * 7 + 16.dp.toPx(), cell * 6 + 16.dp.toPx()), CornerRadius(18.dp.toPx()))
            for (row in 0 until 6) for (col in 0 until 7) {
                val center = Offset(x0 + (col + 0.5f) * cell, y0 + (row + 0.5f) * cell)
                val value = board[row * 7 + col]
                val color = when (value) {
                    1 -> c.accent
                    2 -> GAME_LILAC
                    else -> c.bg
                }
                drawCircle(color, cell * 0.4f, center)
                if (row * 7 + col in winLine) {
                    drawCircle(c.text, cell * 0.46f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
                }
            }
        }
        // the cloud watches from under the board
        Box(Modifier.fillMaxWidth().height(92.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val cw = 120.dp.toPx()
                drawIconCloud(
                    size.width / 2 - cw / 2, 6.dp.toPx(), cw, mood, 0f, 0f,
                    if (c.isDark) c.bg else INK, outline = if (c.isDark) null else INK,
                )
            }
        }
    }
}
