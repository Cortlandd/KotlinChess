package com.cortland.kotlinchess

import com.cortland.kotlinchess.Piece.PieceType.pawn

internal fun Board.checkSuffix(turn: Color) = when {
    !isColorInCheck(turn) -> ""
    isColorAbleToMove(turn) -> "+"
    else -> "#"
}

internal fun Board.sanBase(move: Ply): String {
    val (from, to, promotion) = move
    val piece = requireNotNull(getPiece(from))
    when (piece.castleSide(to)) {
        CastleSide.kingSide -> return "O-O"
        CastleSide.queenSide -> return "O-O-O"
        null -> Unit
    }
    val capture = getPiece(to) != null || (piece.type == pawn && from.x != to.x)
    val name = from.gridPosition.name
    return buildString {
        if (piece.type == pawn) {
            if (capture) append(name[0])
        } else {
            append(piece.type.symbol)
            val others = getPieces(piece.color).filter {
                it.location != from && it.type == piece.type &&
                    it.movement.canPieceMove(it.location, to, this@sanBase, true)
            }
            if (others.isNotEmpty()) {
                when {
                    others.none { it.location.x == from.x } -> append(name[0])
                    others.none { it.location.y == from.y } -> append(name[1])
                    else -> append(name)
                }
            }
        }
        if (capture) append('x')
        append(to.gridPosition.name)
        if (promotion != null) append("=${promotion.symbol}")
    }
}

/** Format a legal move without changing the game. Promotions default to a queen. */
fun Game.san(from: BoardLocation, to: BoardLocation, promotion: Piece.PieceType? = null): String {
    require(state == Game.State.InProgress)
    val move = board.legalPlies(currentPlayer.color).firstOrNull {
        it.from == from && it.to == to && (it.promotion == promotion ||
            (promotion == null && it.promotion == Piece.PieceType.queen))
    } ?: throw IllegalArgumentException("Illegal move")
    return board.sanBase(move) + move.resultingBoard(board).checkSuffix(currentPlayer.color.opposite)
}

fun Game.playSan(text: String) {
    val player = currentPlayer as? Human ?: throw IllegalArgumentException("Expected a human player")
    require(state == Game.State.InProgress && !promotionPending)
    val san = text.trim().trimEnd('!', '?').replace('0', 'O')
    val base = san.removeSuffix("+").removeSuffix("#")
    val move = board.legalPlies(player.color).singleOrNull { board.sanBase(it) == base }
        ?: throw IllegalArgumentException("Illegal or ambiguous move $text")
    if (base != san) {
        val suffix = move.resultingBoard(board).checkSuffix(player.color.opposite)
        require(san == base + suffix) { "Invalid check suffix in $text" }
    }
    player.movePiece(move.from, move.to, move.promotion)
}
