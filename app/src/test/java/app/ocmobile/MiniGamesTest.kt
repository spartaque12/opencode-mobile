package app.ocmobile

import app.ocmobile.ui.screens.MiniGameLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The grid rules behind cloud snake and connect four. */
class MiniGamesTest {
    @Test fun snakeMovesAndGrows() {
        val body = listOf(8 to 12, 8 to 13, 8 to 14)
        assertEquals(listOf(8 to 11, 8 to 12, 8 to 13), MiniGameLogic.snakeStep(body, 0 to -1, 8 to 6, 17, 24))
        assertEquals(4, MiniGameLogic.snakeStep(body, 0 to -1, 8 to 11, 17, 24)?.size)
    }

    @Test fun snakeDiesOnWallsAndItself() {
        assertNull(MiniGameLogic.snakeStep(listOf(0 to 5, 1 to 5, 2 to 5), -1 to 0, 8 to 6, 17, 24))
        val loop = listOf(5 to 5, 5 to 6, 6 to 6, 6 to 5, 6 to 4)
        assertNull(MiniGameLogic.snakeStep(loop, 1 to 0, 8 to 6, 17, 24))
    }

    @Test fun connectFourDropsAndWins() {
        val board = MutableList(42) { 0 }
        assertEquals(5, MiniGameLogic.connectRow(board, 3))
        // four across the bottom row
        for (col in 0 until 4) board[5 * 7 + col] = 1
        assertEquals(4, MiniGameLogic.connectWin(board, 1).size)
        assertTrue(MiniGameLogic.connectWin(board, 2).isEmpty())
        // a full column takes no more discs
        for (row in 0 until 6) board[row * 7 + 6] = 2
        assertEquals(-1, MiniGameLogic.connectRow(board, 6))
    }

    @Test fun cloudTakesTheWinAndBlocks() {
        // the cloud (2) can finish four across the bottom
        val winning = MutableList(42) { 0 }
        for (col in 0 until 3) winning[5 * 7 + col] = 2
        assertEquals(3, MiniGameLogic.connectBestMove(winning, 2))
        // the player (1) threatens four; the cloud has to block the open end
        val danger = MutableList(42) { 0 }
        for (col in 1 until 4) danger[5 * 7 + col] = 1
        danger[5 * 7 + 0] = 2
        assertEquals(4, MiniGameLogic.connectBestMove(danger, 2))
    }
}
