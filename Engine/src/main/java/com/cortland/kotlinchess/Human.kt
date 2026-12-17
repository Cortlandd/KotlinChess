package com.cortland.kotlinchess

open class Human: Player {

    constructor(color: Color) {
        this.color = color
    }

    override fun equals(other: Any?) = other is Human && color == other.color

    override fun hashCode() = color.hashCode()

    @Throws(PieceMoveErrorException::class)
    fun movePiece(fromLocation: BoardLocation, toLocation: BoardLocation) {

        movePiece(fromLocation, toLocation, null)
    }

    @Throws(PieceMoveErrorException::class)
    fun movePiece(fromLocation: BoardLocation, toLocation: BoardLocation, promotion: Piece.PieceType?) {
        val game = this.game ?: return
        if (game.state != Game.State.InProgress || game.promotionPending) {
            throw PieceMoveError.gameIsNotInProgress.throwPlayerError()
        }
        if (game.currentPlayer !== this) throw PieceMoveError.notThisPlayersTurn.throwPlayerError()
        canMovePiece(fromLocation, toLocation)

        val piece = checkNotNull(game.board.getPiece(fromLocation))
        val promotes = piece.type == Piece.PieceType.pawn && (toLocation.y == 0 || toLocation.y == 7)
        val choices = Piece.PieceType.possiblePawnPromotionResultingTypes()
        require(promotion == null || (promotes && promotion in choices))
        val listener = game.gameListener
        val board = game.board
        fun finish(type: Piece.PieceType?) {
            val operations = Ply(fromLocation, toLocation, type).applyTo(board)
            playerListener?.playerDidMakeMove(this, operations)
        }
        if (!promotes || promotion != null || listener == null) {
            finish(if (promotes) promotion ?: Piece.PieceType.queen else null)
            return
        }

        // A promotion is one atomic move, including when the UI chooses asynchronously.
        game.promotionPending = true
        listener.promotedTypeForPawn(toLocation, this, choices) { type ->
            if (this.game === game && game.board === board && game.promotionPending &&
                board.getPiece(fromLocation) === piece) {
                require(type in choices)
                game.promotionPending = false
                finish(type)
            }
        }
    }

    fun performCastleMove(side: CastleSide) {
        val game = game ?: return
        if (game.state != Game.State.InProgress || game.currentPlayer !== this ||
            game.promotionPending || !game.board.canColorCastle(color, side)) return
        val castle = CastleMove(color, side)
        movePiece(castle.kingStartLocation(), castle.kingEndLocation())
    }
}
