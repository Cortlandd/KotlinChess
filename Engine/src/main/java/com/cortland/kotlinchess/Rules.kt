package com.cortland.kotlinchess

import com.cortland.kotlinchess.Piece.PieceType.*

enum class DrawReason {
    threefoldRepetition, fiftyMoves, insufficientMaterial, fivefoldRepetition, seventyFiveMoves, agreement
}

fun Board.hasInsufficientMaterial(): Boolean {
    val pieces = squares.mapNotNull { it.piece }
    if (pieces.count { it.type == king } != 2) return false
    val others = pieces.filter { it.type != king }
    return (others.size == 1 && others.single().type == knight) ||
        (others.all { it.type == bishop } && others.map { it.location.isDarkSquare }.distinct().size <= 1)
}

internal fun Board.outcome(turn: Color, repetitions: Int, halfmoves: Int): Game.State {
    if (!isColorAbleToMove(turn)) {
        return if (isColorInCheck(turn)) Game.State.Won(turn.opposite) else Game.State.StaleMate(turn)
    }
    return when {
        hasInsufficientMaterial() -> Game.State.Draw(DrawReason.insufficientMaterial)
        halfmoves >= 150 -> Game.State.Draw(DrawReason.seventyFiveMoves)
        repetitions >= 5 -> Game.State.Draw(DrawReason.fivefoldRepetition)
        else -> Game.State.InProgress
    }
}

internal fun Piece.castleSide(to: BoardLocation): CastleSide? {
    if (type != king || location.x != 4 || location.y != to.y ||
        location.y != (if (color == Color.white) 0 else 7)) return null
    return when (to.x) {
        2 -> CastleSide.queenSide
        6 -> CastleSide.kingSide
        else -> null
    }
}

internal data class Ply(val from: BoardLocation, val to: BoardLocation, val promotion: Piece.PieceType? = null) {
    fun applyTo(board: Board): ArrayList<BoardOperation> {
        val piece = requireNotNull(board.getPiece(from))
        val side = piece.castleSide(to)
        if (side != null) return board.performCastle(piece.color, side)
        val operations = board.movePiece(from, to)
        if (promotion != null) {
            val promoted = piece.byChangingType(promotion)
            board.setPiece(promoted, to)
            operations.add(BoardOperation(BoardOperation.OperationType.transformPiece, promoted, to))
        }
        return operations
    }

    fun resultingBoard(board: Board) = board.cloneBoard().also { applyTo(it) }
}

internal fun Board.legalPlies(color: Color): List<Ply> {
    val moves = mutableListOf<Ply>()
    for (piece in getPieces(color)) {
        for (to in legalMoveLocationsForPiece(piece.location)) {
            if (piece.type == pawn && (to.y == 0 || to.y == 7)) {
                for (type in Piece.PieceType.possiblePawnPromotionResultingTypes())
                    moves.add(Ply(piece.location, to, type))
            } else moves.add(Ply(piece.location, to))
        }
    }
    return moves
}
