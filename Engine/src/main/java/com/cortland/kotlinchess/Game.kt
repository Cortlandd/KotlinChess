package com.cortland.kotlinchess

import com.cortland.kotlinchess.AI.AIPlayer
import com.cortland.kotlinchess.Interfaces.GameListener
import com.cortland.kotlinchess.Interfaces.PlayerListener

class Game: PlayerListener {
    companion object {}

    sealed class State {
        object InProgress: State()
        data class StaleMate(val color: Color): State()
        data class Won(val color: Color): State()
        data class Draw(val reason: DrawReason): State()

    }

    enum class GameType {
        humanVsHuman,
        humanVsComputer,
        computerVsComputer
    }

    var board: Board
        internal set
    var whitePlayer: Player
    var blackPlayer: Player
    var currentPlayer: Player
        internal set
    var state: State = State.InProgress
        internal set
    var gameListener: GameListener? = null

    fun gameType(): GameType {
        return when {
            whitePlayer is Human && blackPlayer is Human -> GameType.humanVsHuman
            whitePlayer is AIPlayer && blackPlayer is AIPlayer -> GameType.computerVsComputer
            else -> GameType.humanVsComputer
        }
    }

    constructor(firstPlayer: Player, secondPlayer: Player, board: Board = Board(Board.InitialState.newGame), colorToMove: Color = Color.white) {

        this.board = board

        // Assign to correct colors
        if (firstPlayer.color == secondPlayer.color) {
            throw Exception("Both players cannot have the same color")
        }

        this.whitePlayer = if (firstPlayer.color == Color.white) firstPlayer else secondPlayer
        this.blackPlayer = if (firstPlayer.color == Color.black) firstPlayer else secondPlayer

        // Setup Players
        this.whitePlayer.playerListener = this
        this.blackPlayer.playerListener = this
        this.whitePlayer.game = this
        this.blackPlayer.game = this
        this.currentPlayer = if (colorToMove == Color.white) this.whitePlayer else this.blackPlayer
        resetHistory(0, 1)
    }

    internal data class Position(
        val board: Board, val turn: Color, val half: Int, val full: Int,
        val key: String, val san: String, var state: State
    )

    internal val history = mutableListOf<Position>()
    internal var cursor = 0
    internal var promotionPending = false
    internal val headers = mutableMapOf<String, String>()
    val pgnHeaders: Map<String, String> get() = headers.toMap()
    val halfmoveClock get() = history[cursor].half
    val fullmoveNumber get() = history[cursor].full
    val sanMoves get() = history.take(cursor + 1).drop(1).map { it.san }
    val canUndo get() = cursor > 0 && !promotionPending
    val canRedo get() = cursor < history.lastIndex && !promotionPending
    val repetitionCount get() = (0..cursor).count { history[it].key == history[cursor].key }

    internal fun resetHistory(half: Int, full: Int, saved: State? = null) {
        val turn = currentPlayer.color
        state = saved ?: board.outcome(turn, 1, half)
        history.clear()
        cursor = 0
        history.add(Position(board.cloneBoard(), turn, half, full, board.positionKey(turn), "", state))
    }

    val claimableDraws: Set<DrawReason>
        get() {
            if (state != State.InProgress || promotionPending) return emptySet()
            val reasons = mutableSetOf<DrawReason>()
            if (halfmoveClock >= 100) reasons.add(DrawReason.fiftyMoves)
            if (repetitionCount >= 3) reasons.add(DrawReason.threefoldRepetition)
            return reasons
        }

    fun claimDraw(): Boolean {
        val reason = claimableDraws.firstOrNull() ?: return false
        history.subList(cursor + 1, history.size).clear()
        finish(State.Draw(reason))
        gameListener?.gameEndedInDraw(this, reason)
        return true
    }

    internal fun finish(result: State) {
        state = result
        history[cursor].state = result
    }

    fun undo(): Boolean = canUndo && restore(cursor - 1)
    fun redo(): Boolean = canRedo && restore(cursor + 1)

    private fun restore(index: Int): Boolean {
        (currentPlayer as? AIPlayer)?.cancelMove()
        cursor = index
        val position = history[index]
        board = position.board.cloneBoard()
        currentPlayer = if (position.turn == Color.white) whitePlayer else blackPlayer
        state = position.state
        gameListener?.gameDidRestorePosition(this)
        return true
    }

    override fun playerDidMakeMove(player: Player, boardOperations: ArrayList<BoardOperation>) {
        check(player === currentPlayer && state == State.InProgress)
        val first = boardOperations.first()
        val promotion = boardOperations.firstOrNull { it.type == BoardOperation.OperationType.transformPiece }
        val ply = Ply(first.piece.location, first.location, promotion?.piece?.type)
        val reset = first.piece.type == Piece.PieceType.pawn ||
            boardOperations.any { it.type == BoardOperation.OperationType.removePiece }
        val half = if (reset) 0 else halfmoveClock + 1
        val full = fullmoveNumber + if (player.color == Color.black) 1 else 0
        val turn = player.color.opposite
        val key = board.positionKey(turn)
        history.subList(cursor + 1, history.size).clear()
        val repetitions = 1 + history.count { it.key == key }
        state = board.outcome(turn, repetitions, half)
        val san = history[cursor].board.sanBase(ply) + board.checkSuffix(turn)
        history.add(Position(board.cloneBoard(), turn, half, full, key, san, state))
        cursor++
        currentPlayer = if (turn == Color.white) whitePlayer else blackPlayer

        gameListener?.gameWillBeginUpdates(this)
        processBoardOperations(boardOperations)
        gameListener?.gameDidEndUpdates(this)
        when (val result = state) {
            is State.Won -> gameListener?.gameWonByPlayer(this, player)
            is State.StaleMate -> gameListener?.gameEndedInStaleMate(this)
            is State.Draw -> gameListener?.gameEndedInDraw(this, result.reason)
            State.InProgress -> gameListener?.gameDidChangeCurrentPlayer(this)
        }
    }

    fun processBoardOperations(boardOperations: ArrayList<BoardOperation>) {

        for (boardOperation in boardOperations) {
            when(boardOperation.type) {
                BoardOperation.OperationType.movePiece -> this.gameListener?.gameDidMovePiece(this, boardOperation.piece, boardOperation.location)
                BoardOperation.OperationType.removePiece -> this.gameListener?.gameDidRemovePiece(this, boardOperation.piece, boardOperation.location)
                BoardOperation.OperationType.transformPiece -> this.gameListener?.gameDidTransformPiece(this, boardOperation.piece, boardOperation.location)
            }

        }
    }

    override fun equals(other: Any?) =
        other is Game && whitePlayer == other.whitePlayer && blackPlayer == other.blackPlayer &&
            currentPlayer == other.currentPlayer && board == other.board && state == other.state

    override fun hashCode() = listOf(whitePlayer, blackPlayer, currentPlayer, board, state).hashCode()
}
