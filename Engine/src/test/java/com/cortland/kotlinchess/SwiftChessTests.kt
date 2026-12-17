package com.cortland.kotlinchess

import com.cortland.kotlinchess.AI.AIConfiguration
import com.cortland.kotlinchess.AI.AIPlayer
import com.cortland.kotlinchess.AI.Move
import com.cortland.kotlinchess.BoardLocation.GridPosition
import com.cortland.kotlinchess.BoardLocation.GridPosition.*
import com.cortland.kotlinchess.Color.*
import com.cortland.kotlinchess.Piece.PieceType.*
import org.junit.Assert.*
import org.junit.Test

class SwiftChessTests {
    private fun Game.play(from: GridPosition, to: GridPosition) {
        (currentPlayer as Human).movePiece(BoardLocation(from), BoardLocation(to))
    }

    private fun computer(color: Color) = AIPlayer(color, AIConfiguration(AIConfiguration.Difficulty.hard))

    @Test fun promotionWithoutAListenerCompletesTheTurn() {
        val board = Board(Board.InitialState.empty)
        board.setPiece(Piece(king, white), BoardLocation(e1))
        board.setPiece(Piece(king, black), BoardLocation(e8))
        board.setPiece(Piece(pawn, white, 9), BoardLocation(a7))
        val game = Game(Human(white), Human(black), board)
        game.play(a7, a8)
        assertEquals(queen, board.getPiece(BoardLocation(a8))?.type)
        assertEquals(9, board.getPiece(BoardLocation(a8))?.tag)
        assertSame(game.blackPlayer, game.currentPlayer)
    }

    @Test fun standardNotationRoundTripsAndOldDiagramsStillLoad() {
        val start = Board(Board.InitialState.newGame)
        val diagram = start.asciiState()
        assertEquals("rnbqkbnr", diagram.lines().first())
        assertEquals("RNBQKBNR", diagram.lines().last())
        assertEquals(diagram, ASCIIBoard(diagram).board().asciiState())
        val legacy = diagram.replace('K', 'G').replace('k', 'g').replace('N', 'K').replace('n', 'k')
        assertEquals(diagram, ASCIIBoard(legacy).board().asciiState())
        val single = "K" + "-".repeat(63)
        assertEquals(king, ASCIIBoard(single).board().getPiece(BoardLocation(a8))?.type)
        assertEquals(knight, ASCIIBoard(single, legacyNotation = true).board().getPiece(BoardLocation(a8))?.type)
    }

    @Test fun legalDestinationsExcludePinnedMovesAndIncludeCastling() {
        val board = Board(Board.InitialState.empty)
        board.setPiece(Piece(king, white), BoardLocation(e1))
        board.setPiece(Piece(rook, white), BoardLocation(h1))
        board.setPiece(Piece(knight, white), BoardLocation(e2))
        board.setPiece(Piece(rook, black), BoardLocation(e8))
        val before = board.cloneBoard()
        assertTrue(board.legalMoveLocationsForPiece(BoardLocation(e2)).isEmpty())
        assertTrue(BoardLocation(g1) in board.legalMoveLocationsForPiece(BoardLocation(e1)))
        assertEquals(before, board)
        board.setPiece(Piece(rook, black), BoardLocation(f8))
        assertFalse(BoardLocation(g1) in board.legalMoveLocationsForPiece(BoardLocation(e1)))
    }

    @Test fun gridPositionsAndPlayerEqualityMatchSwiftChess() {
        for (square in GridPosition.values()) assertEquals(square, BoardLocation(square).gridPosition)
        for (difficulty in AIConfiguration.Difficulty.values()) {
            val game = Game(Human(white), AIPlayer(black, AIConfiguration(difficulty)))
            val restored = Game.fromJson(game.toJson())!!
            assertEquals(game, restored)
            assertNotSame(game.currentPlayer, restored.currentPlayer)
            assertSame(restored.whitePlayer, restored.currentPlayer)
            assertEquals(difficulty, (restored.blackPlayer as AIPlayer).configuration.difficulty)
        }
    }

    @Test fun slidingPiecesAndKnightsReachOnlyTheirOwnSquares() {
        for (type in listOf(rook, bishop, queen, knight)) {
            for (source in BoardLocation.all()) {
                val board = Board(Board.InitialState.empty)
                board.setPiece(Piece(type, white), source)
                val destinations = board.possibleMoveLocationsForPiece(source).toSet()
                for (target in BoardLocation.all()) {
                    val dx = kotlin.math.abs(target.x - source.x)
                    val dy = kotlin.math.abs(target.y - source.y)
                    val straight = dx == 0 || dy == 0
                    val diagonal = dx == dy
                    val allowed = source != target && when (type) {
                        rook -> straight
                        bishop -> diagonal
                        queen -> straight || diagonal
                        knight -> dx * dy == 2
                        else -> false
                    }
                    assertEquals("$type from $source to $target", allowed, target in destinations)
                }
            }
        }
    }

    @Test fun openingPositionsAreIndependentAndMatchOnlyTheRightTurn() {
        for (opening in Opening.allOpenings()) {
            val game = Game(Human(white), Human(black))
            for ((from, to) in opening.moveLocations()) {
                val moves = opening.moves(game.currentPlayer.color)
                val match = moves.single { it.board == game.board }
                assertEquals(from, match.fromLocation)
                assertEquals(to, match.toLocation)
                (game.currentPlayer as Human).movePiece(from, to)
                assertNotEquals(match.board, game.board)
            }
        }
    }

    @Test fun moveOperationsKeepTheOriginalPieceForAnimation() {
        val board = Board(Board.InitialState.newGame)
        val operation = board.movePiece(BoardLocation(e2), BoardLocation(e4)).single()
        assertEquals(BoardLocation(e2), operation.piece.location)
        assertFalse(operation.piece.hasMoved)
        assertEquals(BoardLocation(e4), operation.location)
        assertEquals(operation.piece.tag, board.getPiece(BoardLocation(e4))?.tag)
        assertTrue(board.getPiece(BoardLocation(e4))!!.hasMoved)
    }

    @Test fun initialPositionMoveCounts() {
        fun count(board: Board, color: Color, depth: Int): Int {
            if (depth == 0) return 1
            var nodes = 0
            for (source in board.getLocationsOfColor(color)) {
                for (target in board.possibleMoveLocationsForPiece(source)) {
                    val child = board.cloneBoard()
                    child.movePiece(source, target)
                    if (!child.isColorInCheck(color)) nodes += count(child, color.opposite, depth - 1)
                }
            }
            return nodes
        }
        val board = Board(Board.InitialState.newGame)
        assertEquals(listOf(20, 400, 8902), (1..3).map { count(board, white, it) })
        assertEquals(Board(Board.InitialState.newGame), board)
    }

    @Test fun castlingProbesLeaveBoardUntouchedAndMoveBothPiecesOnce() {
        for (color in Color.values()) for (side in CastleSide.values()) {
            val move = CastleMove(color, side)
            val board = Board(Board.InitialState.empty)
            board.setPiece(Piece(king, color.opposite), BoardLocation(if (color == white) e8 else e1))
            board.setPiece(Piece(king, color), move.kingStartLocation())
            board.setPiece(Piece(rook, color), move.rookStartLocation())
            val game = Game(Human(white), Human(black), board, color)
            val before = board.cloneBoard()
            assertTrue(board.canColorCastle(color, side))
            assertEquals(before, board)
            (game.currentPlayer as Human).performCastleMove(side)
            assertEquals(king, board.getPiece(move.kingEndLocation())?.type)
            assertEquals(rook, board.getPiece(move.rookEndLocation())?.type)
            assertNull(board.getPiece(move.kingStartLocation()))
            assertNull(board.getPiece(move.rookStartLocation()))
            assertEquals(color.opposite, game.currentPlayer.color)
        }
    }

    @Test fun cannotCastleIntoOrThroughCheck() {
        for (attacker in listOf(e8, f8, g8)) {
            val board = Board(Board.InitialState.empty)
            board.setPiece(Piece(king, white), BoardLocation(e1))
            board.setPiece(Piece(rook, white), BoardLocation(h1))
            board.setPiece(Piece(rook, black), BoardLocation(attacker))
            val before = board.cloneBoard()
            assertFalse(board.canColorCastle(white, CastleSide.kingSide))
            assertEquals(before, board)
        }
    }

    @Test fun enPassantSurvivesRoundTripForExactlyOneTurn() {
        val game = Game(Human(white), Human(black))
        game.play(e2, e4)
        game.play(a7, a6)
        game.play(e4, e5)
        game.play(d7, d5)
        val restored = Game.fromJson(game.toJson())!!
        assertEquals(game, restored)
        restored.play(e5, d6)
        assertNull(restored.board.getPiece(BoardLocation(d5)))
        assertEquals(white, restored.board.getPiece(BoardLocation(d6))?.color)
        game.play(a2, a3)
        game.play(a6, a5)
        assertFalse(BoardLocation(d6) in game.board.possibleMoveLocationsForPiece(BoardLocation(e5)))
    }

    @Test fun checkmateAndStalemateAreDistinctAndPersist() {
        val game = Game(Human(white), Human(black))
        game.play(f2, f3)
        game.play(e7, e5)
        game.play(g2, g4)
        game.play(d8, h4)
        assertEquals(Game.State.Won(black), game.state)
        assertEquals(game, Game.fromJson(game.toJson()))

        val board = Board(Board.InitialState.empty)
        board.setPiece(Piece(king, black), BoardLocation(a8))
        board.setPiece(Piece(king, white), BoardLocation(c6))
        board.setPiece(Piece(queen, white), BoardLocation(b5))
        val drawn = Game(Human(white), Human(black), board)
        drawn.play(b5, b6)
        assertEquals(Game.State.StaleMate(black), drawn.state)
        assertEquals(drawn, Game.fromDictionary(drawn.dictionaryRepresentation))
    }

    @Test fun swiftDictionaryUsesPlayerKeysColorsAndNumericTypes() {
        val squares = MutableList<Map<String, Any>>(64) { emptyMap() }
        squares[4] = mapOf("piece" to mapOf("color" to "White", "type" to 5, "tag" to 1,
            "location" to mapOf("index" to 4), "hasMoved" to true, "canBeTakenByEnPassant" to false))
        squares[60] = mapOf("piece" to mapOf("color" to "Black", "type" to 5, "tag" to 2,
            "location" to mapOf("index" to 60), "hasMoved" to false, "canBeTakenByEnPassant" to false))
        val snapshot = mapOf(
            "whitePlayerType" to "playerType_human", "PlayerOne" to mapOf("color" to "White"),
            "blackPlayerType" to "playerType_ai",
            "PlayerTwo" to mapOf("color" to "Black", "configuration" to mapOf("difficulty" to 2)),
            "currentPlayerColor" to "Black", "state" to mapOf("type" to "inProgress"),
            "board" to mapOf("squares" to squares)
        )
        val game = Game.fromDictionary(snapshot)!!
        assertEquals(Game.GameType.humanVsComputer, game.gameType())
        assertEquals(AIConfiguration.Difficulty.hard, (game.currentPlayer as AIPlayer).configuration.difficulty)
        assertEquals(king, game.board.getPiece(BoardLocation(e1))!!.type)
        assertEquals(snapshot, game.dictionaryRepresentation)
        assertNull(Game.fromDictionary(snapshot - "board"))
        assertNull(Game.fromJson("invalid"))
    }

    @Test fun computersAlternateWithoutChangingTheBoardDuringSearch() {
        val game = Game(computer(white), computer(black))
        assertEquals(Game.GameType.computerVsComputer, game.gameType())
        repeat(8) {
            val active = game.currentPlayer as AIPlayer
            val before = game.board.cloneBoard()
            val move = active.openingMove(game.board) ?: active.highestRatedMove(game.board)
            assertEquals(before, game.board)
            val type = move.type
            if (type is Move.MoveType.SinglePiece) {
                assertTrue(active.canAIMovePiece(type.fromLocation, type.toLocation))
            }
            active.makeMoveSync()
            assertNotEquals(before, game.board)
            assertEquals(active.color.opposite, game.currentPlayer.color)
            assertFalse(game.board.isColorInCheck(active.color))
        }
    }

    // Positions from SwiftChess 1.1.2 AIBehaviourTests.
    @Test fun blackDoesNotGiveAwayTheBishop() {
        val board = ASCIIBoard("r-b-qb-r" + "ppk--ppp" + "-----n--" + "--------" +
            "--pQP---" + "--------" + "PPK--PPP" + "RNB--BNR").board()
        val game = Game(computer(white), computer(black), board, black)
        (game.currentPlayer as AIPlayer).makeMoveSync()
        assertNotEquals(bishop, game.board.getPiece(BoardLocation(c5))?.type)
    }

    @Test fun blackTakesTheQueenWithAPawn() {
        val positions = listOf(
            ("kp------" + "pp------" + "----p---" + "-----Q--" +
                "----B---" + "--------" + "PP------" + "KP------") to f5,
            ("------pk" + "---b--pp" + "----q---" + "-BpnPp--" +
                "---PQ---" + "--------" + "PP------" + "KP------") to e4
        )
        for ((position, target) in positions) {
            val game = Game(computer(white), computer(black), ASCIIBoard(position).board(), black)
            (game.currentPlayer as AIPlayer).makeMoveSync()
            assertEquals(pawn, game.board.getPiece(BoardLocation(target))?.type)
        }
    }
}
