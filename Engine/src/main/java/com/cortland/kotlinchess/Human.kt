package com.cortland.kotlinchess

open class Human: Player {

    constructor(color: Color) {
        this.color = color
    }

    override fun equals(other: Any?) = other is Human && color == other.color

    override fun hashCode() = color.hashCode()

    @Throws(PieceMoveErrorException::class)
    fun movePiece(fromLocation: BoardLocation, toLocation: BoardLocation) {

        val game = this.game ?: return

        // Check that the game is in progress
        if (game.state != Game.State.InProgress) {
            throw PieceMoveError.gameIsNotInProgress.throwPlayerError()
        }

        // Check that we're the current player
        if (!(game.currentPlayer === this)) {
            throw PieceMoveError.notThisPlayersTurn.throwPlayerError()
        }

        canMovePiece(fromLocation, toLocation)

        // Move the piece
        val operations = game.board.movePiece(fromLocation, toLocation)

        val pawnLocation = game.board.getLocationsOfPromotablePawns(color).firstOrNull()
        if (pawnLocation == null) {
            playerListener?.playerDidMakeMove(this, operations)
            return
        }

        val pawn = checkNotNull(game.board.getPiece(pawnLocation))
        val options = Piece.PieceType.possiblePawnPromotionResultingTypes()
        fun promote(type: Piece.PieceType) {
            // Ignore duplicate or stale replies from an asynchronous chooser.
            if (this.game !== game || game.board.getPiece(pawnLocation) !== pawn) return
            require(type in options)
            val promoted = pawn.byChangingType(type)
            game.board.setPiece(promoted, pawnLocation)
            operations.add(BoardOperation(BoardOperation.OperationType.transformPiece, promoted, pawnLocation))
            playerListener?.playerDidMakeMove(this, operations)
        }

        val listener = game.gameListener
        if (listener == null) promote(Piece.PieceType.queen)
        else listener.promotedTypeForPawn(pawnLocation, this, options, ::promote)
    }

    public fun performCastleMove(side: CastleSide) {

        val game = this.game ?: return

        // Check that we're the current player
        if (game.state != Game.State.InProgress || game.currentPlayer !== this) {
            return
        }

        // Check that the castling move can be performed
        if (game.board.canColorCastle(color, side) == false) {
            return
        }

        // Make the move
        val operations = game.board.performCastle(color, side)

        playerListener?.playerDidMakeMove(this, operations)
    }

}