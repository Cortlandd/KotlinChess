package com.cortland.kotlinchess

import com.cortland.kotlinchess.AI.AIConfiguration
import com.cortland.kotlinchess.AI.AIPlayer
import org.junit.Assert.*
import org.junit.Test

class HistoryTests {
    @Test fun kiwipeteIncludesCastlingAndDiscoveredChecks() {
        // Perft reference position 2, https://www.chessprogramming.org/Perft_Results
        val game = Game.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        fun count(board: Board, color: Color, depth: Int): Int {
            val moves = board.legalPlies(color)
            if (depth == 1) return moves.size
            return moves.sumBy { count(it.resultingBoard(board), color.opposite, depth - 1) }
        }
        assertEquals(48, count(game.board, Color.white, 1))
        assertEquals(2039, count(game.board, Color.white, 2))
        assertEquals(97862, count(game.board, Color.white, 3))
    }

    @Test fun jsonPreservesComputerReplyAndRedoWithoutRunningSearchAgain() {
        val game = Game(Human(Color.white), AIPlayer(Color.black, AIConfiguration(AIConfiguration.Difficulty.medium)))
        game.playSan("e4")
        (game.currentPlayer as AIPlayer).makeMoveSync()
        val result = game.toPgn()
        game.undo()
        val saved = requireNotNull(Game.fromJson(game.toJson()))
        assertTrue(saved.currentPlayer is AIPlayer)
        assertTrue(saved.redo())
        assertEquals(result, saved.toPgn())
        assertTrue(saved.undo())
        assertTrue(saved.undo())
        assertEquals(START_FEN, saved.toFen())
    }

    @Test fun jsonRetainsInitialFenAndCustomTags() {
        val game = Game.fromPgn("""[Event "A test"]
            [SetUp "1"]
            [FEN "4k3/8/8/8/8/8/p7/4K3 b - - 30 24"]
            24... a1=R+ *""")
        val saved = requireNotNull(Game.fromJson(game.toJson()))
        assertEquals(game.toPgn(), saved.toPgn())
        assertTrue(saved.undo())
        assertEquals(30, saved.halfmoveClock)
        assertEquals(24, saved.fullmoveNumber)
    }
}
