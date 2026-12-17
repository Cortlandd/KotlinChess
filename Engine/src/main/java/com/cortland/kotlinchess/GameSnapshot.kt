package com.cortland.kotlinchess

import com.cortland.kotlinchess.AI.AIConfiguration
import com.cortland.kotlinchess.AI.AIPlayer

// SwiftChess 1.1.2 uses capitalized colors and zero-based piece and difficulty values.
private val Color.savedName get() = stringWithCapital()

private fun Player.snapshot(): Map<String, Any> {
    val player = mutableMapOf<String, Any>("color" to color.savedName)
    if (this is AIPlayer) {
        player["configuration"] = mapOf("difficulty" to configuration.difficulty.ordinal)
    }
    return player
}

private fun Piece.savedFields() = mapOf(
    "type" to type.ordinal,
    "color" to color.savedName,
    "tag" to tag,
    "hasMoved" to hasMoved,
    "canBeTakenByEnPassant" to canBeTakenByEnPassant,
    "location" to mapOf("index" to location.index)
)

/** A JSON-compatible snapshot between turns, using SwiftChess's dictionary keys. */
val Game.dictionaryRepresentation: Map<String, Any>
    get() {
        val data = mutableMapOf<String, Any>(
            "state" to state.savedFields(),
            "board" to board.savedFields(),
            "whitePlayerType" to if (whitePlayer is AIPlayer) "playerType_ai" else "playerType_human",
            "blackPlayerType" to if (blackPlayer is AIPlayer) "playerType_ai" else "playerType_human",
            "PlayerOne" to whitePlayer.snapshot(),
            "PlayerTwo" to blackPlayer.snapshot(),
            "currentPlayerColor" to currentPlayer.color.savedName
        )
        val start = history.first()
        if (history.size > 1 || start.half != 0 || start.full != 1 || headers.isNotEmpty()) {
            data["history"] = mapOf(
                "start" to start.board.savedFields(), "turn" to start.turn.savedName,
                "half" to start.half, "full" to start.full, "cursor" to cursor,
                "moves" to history.drop(1).map { it.san }, "headers" to headers.toMap(),
                "end" to history.last().state.savedFields()
            )
        }
        return data
    }

private fun Game.State.savedFields() = when (this) {
    Game.State.InProgress -> mapOf("type" to "inProgress")
    is Game.State.Won -> mapOf("type" to "won", "color" to color.savedName)
    is Game.State.StaleMate -> mapOf("type" to "stalemate", "color" to color.savedName)
    is Game.State.Draw -> mapOf("type" to "draw", "reason" to reason.name)
}

private fun Board.savedFields() = mapOf("squares" to squares.map { square ->
    square.piece?.let { mapOf("piece" to it.savedFields()) } ?: emptyMap()
})

private fun Any?.color() = Color.values().firstOrNull { it.savedName == this }

// Gson decodes untyped JSON numbers as doubles.
private fun Any?.integer(): Int? {
    val number = this as? Number ?: return null
    return number.toInt().takeIf { it.toDouble() == number.toDouble() }
}

private fun restorePlayer(type: Any?, data: Any?, color: Color): Player? {
    val player = data as? Map<*, *> ?: return null
    if (player["color"].color() != color) return null
    return when (type) {
        "playerType_human" -> Human(color)
        "playerType_ai" -> {
            val config = player["configuration"] as? Map<*, *> ?: return null
            val index = config["difficulty"].integer() ?: return null
            val difficulty = AIConfiguration.Difficulty.values().getOrNull(index) ?: return null
            AIPlayer(color, AIConfiguration(difficulty))
        }
        else -> null
    }
}

private fun restoreState(value: Any?): Game.State? {
    val state = value as? Map<*, *> ?: return null
    return when (state["type"]) {
        "inProgress" -> Game.State.InProgress
        "won" -> Game.State.Won(state["color"].color() ?: return null)
        "stalemate" -> Game.State.StaleMate(state["color"].color() ?: return null)
        "draw" -> Game.State.Draw(DrawReason.values().firstOrNull { it.name == state["reason"] } ?: return null)
        else -> null
    }
}

private fun restoreBoard(value: Any?): Board? {
    val squares = (value as? Map<*, *>)?.get("squares") as? List<*> ?: return null
    if (squares.size != 64) return null
    val board = Board(Board.InitialState.empty)
    for ((index, entry) in squares.withIndex()) {
        val square = entry as? Map<*, *> ?: return null
        if ("piece" !in square) continue
        val piece = square["piece"] as? Map<*, *> ?: return null
        val location = piece["location"] as? Map<*, *> ?: return null
        if (location["index"].integer() != index) return null
        val type = Piece.PieceType.values().getOrNull(piece["type"].integer() ?: return null) ?: return null
        val color = piece["color"].color() ?: return null
        val tag = if ("tag" in piece) piece["tag"].integer() ?: return null else 0
        val restored = Piece(type, color, tag)
        restored.hasMoved = piece["hasMoved"] as? Boolean ?: return null
        restored.canBeTakenByEnPassant = piece["canBeTakenByEnPassant"] as? Boolean ?: return null
        board.setPiece(restored, BoardLocation(index))
    }
    return board
}

fun Game.Companion.fromDictionary(data: Map<*, *>): Game? {
    val turn = data["currentPlayerColor"].color() ?: return null
    val restoredState = restoreState(data["state"]) ?: return null
    val board = restoreBoard(data["board"]) ?: return null
    val white = restorePlayer(data["whitePlayerType"], data["PlayerOne"], Color.white) ?: return null
    val black = restorePlayer(data["blackPlayerType"], data["PlayerTwo"], Color.black) ?: return null
    val game = Game(white, black, board, turn)
    if ("history" !in data) return game.apply { resetHistory(0, 1, restoredState) }

    // Replay once on load with human players, preserving tags, clocks and the redo branch.
    val line = data["history"] as? Map<*, *> ?: return null
    val start = restoreBoard(line["start"]) ?: return null
    val first = line["turn"].color() ?: return null
    val half = line["half"].integer() ?: return null
    val full = line["full"].integer() ?: return null
    val index = line["cursor"].integer() ?: return null
    val moves = line["moves"] as? List<*> ?: return null
    if (index !in 0..moves.size || half < 0 || full < 1) return null
    val replay = Game(Human(Color.white), Human(Color.black), start, first)
    replay.resetHistory(half, full)
    try {
        for (move in moves) replay.playSan(move as? String ?: return null)
    } catch (error: IllegalArgumentException) {
        return null
    }
    val position = replay.history[index]
    if (position.board != board || position.turn != turn) return null
    // A saved result may add a resignation, agreement or valid claim to an
    // unfinished line. It must never override a result forced by the moves.
    val end = restoreState(line["end"]) ?: return null
    if (end != replay.state) {
        if (replay.state != Game.State.InProgress) return null
        when (end) {
            is Game.State.Won -> Unit
            is Game.State.Draw -> if (end.reason != DrawReason.agreement &&
                end.reason !in replay.claimableDraws) return null
            else -> return null
        }
        replay.finish(end)
    }
    if (index == moves.size && restoredState != position.state) return null
    if (index < moves.size && restoredState != Game.State.InProgress) return null
    game.history.clear()
    game.history.addAll(replay.history)
    game.cursor = index
    game.finish(restoredState)
    for ((name, value) in line["headers"] as? Map<*, *> ?: return null) {
        game.headers[name as? String ?: return null] = value as? String ?: return null
    }
    return game
}
