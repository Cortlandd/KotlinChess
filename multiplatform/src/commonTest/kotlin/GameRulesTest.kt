package com.cortland.kotlinchess

import com.cortland.kotlinchess.BoardLocation.GridPosition.*
import com.cortland.kotlinchess.Piece.PieceType.*
import com.cortland.kotlinchess.AI.AIConfiguration
import com.cortland.kotlinchess.AI.AIPlayer
import kotlin.test.*

class GameRulesTest {
    private fun newGame() = Game(Human(Color.white), Human(Color.black))
    private fun Game.cycle() = listOf("Nf3", "Nf6", "Ng1", "Ng8").forEach { playSan(it) }

    @Test fun bothSidesCanCastleThroughTheMoveApi() {
        val game = Game.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val white = game.currentPlayer as Human
        assertTrue(white.canMovePiece(BoardLocation(e1), BoardLocation(g1)))
        white.movePiece(BoardLocation(e1), BoardLocation(g1))
        (game.currentPlayer as Human).movePiece(BoardLocation(e8), BoardLocation(c8))
        assertEquals("2kr3r/8/8/8/8/8/8/R4RK1 w - - 2 2", game.toFen())
        assertEquals(listOf("O-O", "O-O-O"), game.sanMoves)
        assertTrue(game.undo())
        assertTrue(game.toFen().contains(" b kq "))
        assertTrue(game.redo())
        assertEquals(game.toFen(), Game.fromPgn(game.toPgn()).toFen())
    }

    @Test fun cannotCastleAcrossAttackOrWithoutRights() {
        for (fen in listOf("4kr2/8/8/8/8/8/8/4K2R w K - 0 1", "4k3/8/8/8/8/8/8/4K2R w - - 0 1")) {
            val game = Game.fromFen(fen)
            assertFailsWith<Player.PieceMoveErrorException> {
                (game.currentPlayer as Human).movePiece(BoardLocation(e1), BoardLocation(g1))
            }
            assertEquals(fen, game.toFen())
        }
    }

    @Test fun enPassantAndRedoSurviveSaving() {
        val game = Game.fromPgn("1.e4 a6 2.e5 d5 3.exd6 *")
        val end = game.toFen()
        assertNull(game.board.getPiece(BoardLocation(d5)))
        assertTrue(game.undo())
        assertTrue(game.toFen().endsWith(" w KQkq d6 0 3"))
        val restored = assertNotNull(Game.fromDictionary(game.dictionaryRepresentation))
        assertTrue(restored.redo())
        assertEquals(end, restored.toFen())
        assertTrue(restored.undo())
        restored.playSan("d4")
        assertFalse(restored.canRedo)
    }

    @Test fun repetitionOnlyCountsLegalEnPassant() {
        val pinned = Game.fromFen("4r1k1/8/8/3pP3/8/8/8/4K3 w - d6 0 2")
        assertTrue(pinned.toFen().contains(" d6 "))
        assertTrue(pinned.board.positionKey(Color.white).endsWith(" -"))
        val legal = Game.fromFen("6k1/8/8/3pP3/8/8/8/4K3 w - d6 0 2")
        assertTrue(legal.board.positionKey(Color.white).endsWith(" d6"))
    }

    @Test fun losingRookRightsChangesThePosition() {
        val game = Game.fromFen("4k2r/8/8/8/8/8/8/4K2R w Kk - 0 1")
        listOf("Rh2", "Rh7", "Rh1", "Rh8").forEach { game.playSan(it) }
        assertEquals(1, game.repetitionCount)
    }

    @Test fun threefoldClaimSurvivesSaveAndUndo() {
        val game = newGame()
        repeat(2) { game.cycle() }
        val saved = assertNotNull(Game.fromDictionary(game.dictionaryRepresentation))
        assertEquals(3, saved.repetitionCount)
        assertTrue(saved.claimDraw())
        assertEquals(Game.State.Draw(DrawReason.threefoldRepetition), saved.state)
        assertTrue(saved.undo())
        assertFalse(saved.claimDraw())
        assertTrue(saved.redo())
        assertTrue(saved.state is Game.State.Draw)
    }

    @Test fun automaticDrawsAndMatePrecedence() {
        val game = newGame()
        repeat(4) { game.cycle() }
        assertEquals(Game.State.Draw(DrawReason.fivefoldRepetition), game.state)
        val quiet = Game.fromFen("4k3/8/8/8/8/8/8/R3K3 w - - 149 92")
        quiet.playSan("Ra2")
        assertEquals(Game.State.Draw(DrawReason.seventyFiveMoves), quiet.state)
        val mate = Game.fromFen("7k/8/5KQ1/8/8/8/8/8 w - - 149 92")
        mate.playSan("Qg7#")
        assertEquals(Game.State.Won(Color.white), mate.state)
    }

    @Test fun fiftyMoveClaimAndClockReset() {
        val game = Game.fromFen("4k3/8/8/8/8/8/p7/R3K3 w - - 99 51")
        assertFalse(game.claimDraw())
        game.playSan("Rb1")
        assertTrue(game.claimDraw())
        assertEquals(Game.State.Draw(DrawReason.fiftyMoves), game.state)
        game.undo()
        game.playSan("Rxa2")
        assertEquals(0, game.halfmoveClock)
        assertFalse(game.claimDraw())
    }

    @Test fun insufficientMaterialDoesNotIncludeTwoKnightsOrOppositeBishops() {
        for (rank in listOf("4K3", "1N2K3", "2B1K3", "B1B1K3")) {
            assertEquals(Game.State.Draw(DrawReason.insufficientMaterial),
                Game.fromFen("4k3/8/8/8/8/8/8/$rank w - - 0 1").state)
        }
        for (rank in listOf("NN2K3", "BB2K3")) {
            assertEquals(Game.State.InProgress, Game.fromFen("4k3/8/8/8/8/8/8/$rank w - - 0 1").state)
        }
    }

    @Test fun rejectInvalidFenAndAmbiguousOrFalseSan() {
        for (fen in listOf("bad", "8/8/8/8/8/8/8/8 w - - 0 1", "4k3/8/8/8/8/8/8/4K3 w K - 0 1",
            "4k3/8/8/8/8/8/8/4K3 w - e6 0 1")) {
            assertFailsWith<IllegalArgumentException> { Game.fromFen(fen) }
        }
        val game = Game.fromFen("4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1")
        assertFailsWith<IllegalArgumentException> { game.playSan("Nd2") }
        assertFailsWith<IllegalArgumentException> { game.playSan("Nbd2#") }
        assertEquals("Nbd2", game.san(BoardLocation(b1), BoardLocation(d2)))
        game.playSan("Nfd2")
        assertEquals(knight, game.board.getPiece(BoardLocation(b1))?.type)
    }

    @Test fun pgnMainLineIgnoresAnnotationsAndRoundTripsMate() {
        val game = Game.fromPgn("""[Event "Test"]
            1. e4! {hi} e5 (1...e6 (1...c5)) 2.Bc4 Nc6 $1
            3. Qh5 Nf6 ; test
            4.Qxf7# 1-0""")
        assertEquals("Test", game.pgnHeaders["Event"])
        assertEquals(Game.State.Won(Color.white), game.state)
        assertEquals("Qxf7#", game.sanMoves.last())
        assertEquals(game.toPgn(), Game.fromPgn(game.toPgn()).toPgn())
        assertFailsWith<IllegalArgumentException> { Game.fromPgn("1.e4 (1.d4") }
        assertFailsWith<IllegalArgumentException> { Game.fromPgn("1.e4 1-0 1...e5") }
    }

    @Test fun searchFindsMateAndAvoidsADefendedPawn() {
        fun computer() = AIPlayer(Color.white, AIConfiguration(AIConfiguration.Difficulty.medium))
        val mate = Game.fromFen("7k/8/5KQ1/8/8/8/8/8 w - - 0 1", computer())
        (mate.currentPlayer as AIPlayer).makeMoveSync()
        assertEquals(Game.State.Won(Color.white), mate.state)
        val game = Game.fromFen("3rk3/3p4/8/8/8/8/8/3QK3 w - - 0 1", computer())
        (game.currentPlayer as AIPlayer).makeMoveSync()
        assertEquals(pawn, game.board.getPiece(BoardLocation(d7))?.type)
    }

    @Test fun blackStartsWithUnderpromotion() {
        val game = Game.fromFen("4k3/8/8/8/8/8/1p6/4K3 b - - 1 17")
        game.playSan("b1=N")
        assertTrue(game.toPgn().contains("17... b1=N 1/2-1/2"))
        assertEquals(game.toFen(), Game.fromPgn(game.toPgn()).toFen())
        assertTrue(game.undo())
        game.playSan("b1=Q+")
        assertEquals(queen, game.board.getPiece(BoardLocation(b1))?.type)
    }
}
