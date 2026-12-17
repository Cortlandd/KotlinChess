package com.cortland.kotlinchess.AI

import com.cortland.kotlinchess.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.collections.ArrayList

data class Move(val type: MoveType, val rating: Double) {

    sealed class MoveType {
        data class SinglePiece(val fromLocation: BoardLocation, val toLocation: BoardLocation,
                               val promotion: Piece.PieceType?): MoveType() {
            constructor(fromLocation: BoardLocation, toLocation: BoardLocation) : this(fromLocation, toLocation, null)
        }
        data class Castle(val color: Color, val side: CastleSide): MoveType()
    }

}

open class AIPlayer: Player {

    var boardRaters = ArrayList<BoardRater>()
    val configuration: AIConfiguration
    var openingMoves = ArrayList<OpeningMove>()


    constructor(color: Color, configuration: AIConfiguration) {
        this.configuration = configuration

        this.boardRaters = arrayListOf(
            BoardRaterCountPieces(configuration),
            BoardRaterCenterOwnership(configuration),
            BoardRaterBoardDominance(configuration),
            BoardRaterCenterDominance(configuration),
            BoardRaterThreatenedPieces(configuration),
            BoardRaterPawnProgression(configuration),
            BoardRaterKingSurroundingPossession(configuration),
            BoardRaterCheckMateOpportunity(configuration),
            BoardRaterCenterFourOccupation(configuration)
        )

        openingMoves = Opening.allOpeningMoves(color)

        this.color = color
    }

    override fun equals(other: Any?) =
        other is AIPlayer && color == other.color && configuration == other.configuration

    override fun hashCode() = 31 * color.hashCode() + configuration.hashCode()

    private var pendingMove: Job? = null

    fun makeMoveAsync() {
        val game = game ?: return
        if (!canTakeTurn(game) || pendingMove?.isActive == true) return

        val position = game.board.cloneBoard()
        pendingMove = CoroutineScope(Dispatchers.Main).launch {
            val move = withContext(Dispatchers.Default) { chooseMove(position, coroutineContext[Job]) }
            // Only publish the move and notify the UI if this is still the same turn.
            if (canTakeTurn(game) && position == game.board) applyMove(game, move)
        }
    }

    fun cancelMove() {
        pendingMove?.cancel()
        pendingMove = null
    }

    private fun canTakeTurn(game: Game) =
        this.game === game && game.currentPlayer === this && game.state == Game.State.InProgress

    fun makeMoveSync() {
        val game = game ?: return
        if (canTakeTurn(game)) applyMove(game, chooseMove(game.board))
    }

    private fun chooseMove(board: Board, job: Job? = null) =
        openingMove(board) ?: Search(this, job).bestMove(board)

    private fun applyMove(game: Game, move: Move) {
        val operations = when (val type = move.type) {
            is Move.MoveType.SinglePiece -> Ply(type.fromLocation, type.toLocation, type.promotion).applyTo(game.board)
            is Move.MoveType.Castle -> game.board.performCastle(color, type.side)
        }

        playerListener?.playerDidMakeMove(this, operations)
    }

    fun openingMove(board: Board): Move? {
        val matches = openingMoves.filter { it.board == board }
        if (matches.isEmpty()) return null
        val opening = matches.random()
        return Move(Move.MoveType.SinglePiece(opening.fromLocation, opening.toLocation), 0.0)
    }

    fun highestRatedMove(board: Board): Move = Search(this, null).bestMove(board)

    fun canAIMovePiece(fromLocation: BoardLocation, toLocation: BoardLocation): Boolean {

        // This is a stricter version of the canMove function, used by the AI, that returns false for errors
        return try {
            canMovePiece(fromLocation, toLocation)
        } catch (e: PieceMoveErrorException) {
            false
        }

    }

    fun ratingForBoard(board: Board): Double {
        if (board.isColorInCheckMate(color.opposite)) return Double.MAX_VALUE
        return boardRaters.sumByDouble { it.ratingFor(board, color) }
    }

    fun promotePawns(board: Board): Board {
        val location = board.getLocationsOfPromotablePawns(color).firstOrNull() ?: return board
        val pawn = board.getPiece(location)!!
        return Piece.PieceType.possiblePawnPromotionResultingTypes().map { type ->
            board.cloneBoard().apply { setPiece(pawn.byChangingType(type), location) }
        }.maxBy { ratingForBoard(it) }!!
    }
}
