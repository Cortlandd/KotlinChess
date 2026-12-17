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

        // Make pawn promotions
        val promotablePawnLocations = game.board.getLocationsOfPromotablePawns(color)
        if (BuildConfig.DEBUG && promotablePawnLocations.count() >= 2) {
            error("There should only be one pawn available for promotion at a time")
        }
        if (promotablePawnLocations.count() > 0) {

            val pawnLocation = promotablePawnLocations.first()

            game.gameListener?.promotedTypeForPawn(pawnLocation, this, Piece.PieceType.possiblePawnPromotionResultingTypes()) {

                val g = this.game ?: return@promotedTypeForPawn

                // Change the piece
                val newPiece = g.board.squares[pawnLocation.index].piece?.byChangingType(it)
                g.board.setPiece(newPiece!!, pawnLocation)

                // Add a transform piece operation
                val modifyOperation = BoardOperation(
                    BoardOperation.OperationType.transformPiece,
                    newPiece,
                    pawnLocation
                )
                operations.add(modifyOperation)

                // Inform the delegate that we've finished
                this.playerListener?.playerDidMakeMove(this, operations)
            }

        } else { // ... Or if no pawn promotions, end move

            // Inform the delegate that we made a move
            playerListener?.playerDidMakeMove(this, operations)
        }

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