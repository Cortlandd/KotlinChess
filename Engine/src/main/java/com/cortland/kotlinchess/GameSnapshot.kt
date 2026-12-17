package com.cortland.kotlinchess

import com.cortland.kotlinchess.AI.AIConfiguration
import com.cortland.kotlinchess.AI.AIPlayer
import com.google.gson.Gson
import com.google.gson.JsonParseException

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
        val savedState = when (val state = state) {
            Game.State.InProgress -> mapOf("type" to "inProgress")
            is Game.State.Won -> mapOf("type" to "won", "color" to state.color.savedName)
            is Game.State.StaleMate -> mapOf("type" to "stalemate", "color" to state.color.savedName)
        }
        val squares = board.squares.map { square ->
            square.piece?.let { mapOf("piece" to it.savedFields()) } ?: emptyMap()
        }
        return mapOf(
            "state" to savedState,
            "board" to mapOf("squares" to squares),
            "whitePlayerType" to if (whitePlayer is AIPlayer) "playerType_ai" else "playerType_human",
            "blackPlayerType" to if (blackPlayer is AIPlayer) "playerType_ai" else "playerType_human",
            "PlayerOne" to whitePlayer.snapshot(),
            "PlayerTwo" to blackPlayer.snapshot(),
            "currentPlayerColor" to currentPlayer.color.savedName
        )
    }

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

fun Game.Companion.fromDictionary(data: Map<*, *>): Game? {
    val state = data["state"] as? Map<*, *> ?: return null
    val restoredState = when (state["type"]) {
        "inProgress" -> Game.State.InProgress
        "won" -> Game.State.Won(state["color"].color() ?: return null)
        "stalemate" -> Game.State.StaleMate(state["color"].color() ?: return null)
        else -> return null
    }
    val turn = data["currentPlayerColor"].color() ?: return null
    val squares = (data["board"] as? Map<*, *>)?.get("squares") as? List<*> ?: return null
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
    val white = restorePlayer(data["whitePlayerType"], data["PlayerOne"], Color.white) ?: return null
    val black = restorePlayer(data["blackPlayerType"], data["PlayerTwo"], Color.black) ?: return null
    return Game(white, black, board, turn).also { it.state = restoredState }
}

fun Game.toJson(): String = Gson().toJson(dictionaryRepresentation)

fun Game.Companion.fromJson(json: String): Game? = try {
    Gson().fromJson(json, Map::class.java)?.let { fromDictionary(it) }
} catch (e: JsonParseException) {
    null
}
