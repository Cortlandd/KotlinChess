package com.cortland.kotlinchess

import com.cortland.kotlinchess.BoardLocation.GridPosition.*
import com.cortland.kotlinchess.Piece.PieceType.*
import kotlin.test.*

class ReleaseRegressionTest {
    @Test fun castlingThroughTheMoveApiWorksForEveryColorAndSide() {
        for (color in Color.values()) for (side in CastleSide.values()) {
            val turn = if (color == Color.white) "w" else "b"
            val start = "r3k2r/8/8/8/8/8/8/R3K2R $turn KQkq - 0 1"
            val game = Game.fromFen(start)
            val castle = CastleMove(color, side)
            (game.currentPlayer as Human).movePiece(castle.kingStartLocation(), castle.kingEndLocation())
            assertEquals(king, game.board.getPiece(castle.kingEndLocation())?.type)
            assertEquals(rook, game.board.getPiece(castle.rookEndLocation())?.type)
            assertEquals(1, game.sanMoves.size)
            val result = game.toFen()
            assertTrue(game.undo())
            assertEquals(start, game.toFen())
            assertTrue(game.redo())
            assertEquals(result, game.toFen())
        }
    }

    @Test fun blackEnPassantExpiresAfterAnotherMoveAndReturnsOnUndo() {
        val game = Game.fromPgn("1. a3 e5 2. a4 e4 3. d4 *")
        val from = BoardLocation(e4)
        val to = BoardLocation(d3)
        assertEquals("exd3", game.san(from, to))
        game.playSan("a6")
        game.playSan("b3")
        assertFalse(to in game.board.legalMoveLocationsForPiece(from))
        assertTrue(game.undo())
        assertTrue(game.undo())
        game.playSan("exd3")
        assertNull(game.board.getPiece(BoardLocation(d4)))
        assertEquals(Color.black, game.board.getPiece(to)?.color)
        assertEquals(0, game.halfmoveClock)
        assertFalse(game.canRedo)
    }

    @Test fun promotionChoicesAndRejectedMovesAreAtomic() {
        val start = "1r2k3/P7/8/8/8/8/8/4K3 w - - 0 21"
        val game = Game.fromFen(start)
        val white = game.whitePlayer as Human
        val from = BoardLocation(a7)
        val to = BoardLocation(b8)
        assertFailsWith<IllegalArgumentException> { white.movePiece(from, to, king) }
        assertEquals(start, game.toFen())
        assertFalse(game.canUndo)
        for (type in listOf(queen, knight, bishop, rook)) {
            val san = game.san(from, to, type)
            white.movePiece(from, to, type)
            assertEquals(san, game.sanMoves.single())
            assertEquals(type, game.board.getPiece(to)?.type)
            assertEquals(game.toFen(), Game.fromPgn(game.toPgn()).toFen())
            assertTrue(game.undo())
            assertEquals(start, game.toFen())
        }
    }

    @Test fun savedRedoCannotReopenACheckmate() {
        val game = Game.fromPgn("1. f3 e5 2. g4 Qh4# 0-1")
        assertTrue(game.undo())
        val saved = game.dictionaryRepresentation
        val restored = assertNotNull(Game.fromDictionary(saved))
        assertTrue(restored.redo())
        assertEquals(Game.State.Won(Color.black), restored.state)
        val line = saved["history"] as Map<*, *>
        val corrupted = line.entries.associate { it.key to it.value }.toMutableMap()
        corrupted["end"] = mapOf("type" to "inProgress")
        assertNull(Game.fromDictionary(saved + ("history" to corrupted)))
    }

    @Test fun aSavedClaimRequiresEnoughMoves() {
        val game = Game.fromPgn("1. e4 e5 *")
        val saved = game.dictionaryRepresentation
        val line = saved["history"] as Map<*, *>
        val corrupted = line.entries.associate { it.key to it.value }.toMutableMap()
        val claim = mapOf("type" to "draw", "reason" to "fiftyMoves")
        corrupted["end"] = claim
        assertNull(Game.fromDictionary(saved + ("history" to corrupted) + ("state" to claim)))
        val valid = Game.fromFen("4k3/8/8/8/8/8/8/4K2R w - - 100 51")
        assertTrue(valid.claimDraw())
        assertEquals(valid.state, Game.fromDictionary(valid.dictionaryRepresentation)?.state)
    }

    @Test fun anAgreedDrawOrResignationSurvivesUndoAndReload() {
        for (result in listOf("0-1", "1-0", "1/2-1/2")) {
            val game = Game.fromPgn("1. e4 e5 $result")
            val expected = game.state
            assertTrue(game.undo())
            val restored = assertNotNull(Game.fromDictionary(game.dictionaryRepresentation))
            assertTrue(restored.redo())
            assertEquals(expected, restored.state)
            assertEquals(result, restored.toPgn().trim().substringAfterLast(' '))
        }
    }
}
