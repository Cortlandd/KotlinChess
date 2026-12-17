package com.cortland.kotlinchess

import com.cortland.kotlinchess.Piece.PieceType.*

internal const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
internal val Piece.PieceType.symbol get() = "PRNBQK"[ordinal]

private val rights = mapOf(
    'K' to CastleMove(Color.white, CastleSide.kingSide),
    'Q' to CastleMove(Color.white, CastleSide.queenSide),
    'k' to CastleMove(Color.black, CastleSide.kingSide),
    'q' to CastleMove(Color.black, CastleSide.queenSide)
)

private fun Board.castlingPieces(letter: Char): List<Piece>? {
    val move = rights[letter] ?: return null
    val kingPiece = getPiece(move.kingStartLocation()) ?: return null
    val rookPiece = getPiece(move.rookStartLocation()) ?: return null
    val color = if (letter.isUpperCase()) Color.white else Color.black
    if (kingPiece.color != color || rookPiece.color != color ||
        kingPiece.type != king || rookPiece.type != rook) return null
    return listOf(kingPiece, rookPiece)
}

private fun Board.placement() = (7 downTo 0).joinToString("/") { y ->
    buildString {
        var empty = 0
        for (x in 0..7) {
            val piece = getPiece(BoardLocation(x, y))
            if (piece == null) {
                empty++
                continue
            }
            if (empty > 0) append(empty)
            empty = 0
            val letter = piece.type.symbol
            append(if (piece.color == Color.white) letter else letter.toLowerCase())
        }
        if (empty > 0) append(empty)
    }
}

// FEN records every double push. Repetition only counts a legal en passant opportunity.
internal fun Board.positionKey(turn: Color, repetition: Boolean = true): String {
    val side = if (turn == Color.white) "w" else "b"
    val castles = rights.keys.filter { letter ->
        castlingPieces(letter)?.all { !it.hasMoved } == true
    }.joinToString("").ifEmpty { "-" }
    val pawnAt = getPieces(turn.opposite).firstOrNull { it.canBeTakenByEnPassant }?.location
    val target = pawnAt?.let { BoardLocation(it.x, if (turn == Color.white) 5 else 2) }
    val ep = if (target != null && (!repetition || getPieces(turn).any {
            it.type == pawn && it.location.x != target.x &&
                it.movement.canPieceMove(it.location, target, this, true)
        })) target.gridPosition.name else "-"
    return "${placement()} $side $castles $ep"
}

fun Game.toFen() = "${board.positionKey(currentPlayer.color, false)} $halfmoveClock $fullmoveNumber"

/** Read a six-field FEN. Reject invalid positions before attaching either player. */
fun Game.Companion.fromFen(fen: String, white: Player = Human(Color.white),
                           black: Player = Human(Color.black)): Game {
    val fields = fen.trim().split(Regex("\\s+"))
    require(fields.size == 6 && fields[1] in listOf("w", "b"))
    val turn = if (fields[1] == "w") Color.white else Color.black
    val board = Board(Board.InitialState.empty)
    val ranks = fields[0].split('/')
    require(ranks.size == 8)
    ranks.forEachIndexed { row, rank ->
        var file = 0
        var digit = false
        for (c in rank) {
            if (c in '1'..'8') {
                require(!digit)
                file += c - '0'
                digit = true
                continue
            }
            digit = false
            require(file < 8 && c in "prnbqkPRNBQK")
            val type = Piece.PieceType.values().first { it.symbol == c.toUpperCase() }
            require(type != pawn || row in 1..6)
            val color = if (c.isUpperCase()) Color.white else Color.black
            val square = BoardLocation(file++, 7 - row)
            val piece = Piece(type, color, square.index + 1)
            piece.hasMoved = type == king || type == rook ||
                (type == pawn && square.y != if (color == Color.white) 1 else 6)
            board.setPiece(piece, square)
        }
        require(file == 8)
    }
    for (color in Color.values()) require(board.getPieces(color).count { it.type == king } == 1)
    require(!board.isColorInCheck(turn.opposite))
    if (fields[2] != "-") {
        require(fields[2].toSet().size == fields[2].length)
        for (c in fields[2]) requireNotNull(board.castlingPieces(c)).forEach { it.hasMoved = false }
    }
    val half = fields[4].toInt()
    val full = fields[5].toInt()
    require(half >= 0 && full in 1 until Int.MAX_VALUE)
    if (fields[3] != "-") {
        val target = BoardLocation(BoardLocation.GridPosition.valueOf(fields[3]))
        val dy = if (turn == Color.white) 1 else -1
        require(target.y == (if (turn == Color.white) 5 else 2) && half == 0)
        require(board.getPiece(target) == null && board.getPiece(BoardLocation(target.x, target.y + dy)) == null)
        val pushed = requireNotNull(board.getPiece(BoardLocation(target.x, target.y - dy)))
        require(pushed.type == pawn && pushed.color == turn.opposite)
        pushed.canBeTakenByEnPassant = true
    }
    return Game(white, black, board, turn).apply { resetHistory(half, full) }
}
