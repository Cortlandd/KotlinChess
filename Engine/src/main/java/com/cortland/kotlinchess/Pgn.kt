package com.cortland.kotlinchess

private val results = listOf("1-0", "0-1", "1/2-1/2", "*")
private val tagName = Regex("[A-Za-z0-9_]+")
private val tagPair = Regex("""\[\s*([A-Za-z0-9_]+)\s+"((?:[^"\\\r\n]|\\.)*)"\s*\]""")
private val moveNumber = Regex("""^\d+\.(?:\.\.)?""")

private fun Game.result() = when (val final = state) {
    is Game.State.Won -> if (final.color == Color.white) "1-0" else "0-1"
    Game.State.InProgress -> "*"
    else -> "1/2-1/2"
}

private fun String.escapeTag() = replace("\\", "\\\\").replace("\"", "\\\"")

fun Game.toPgn(tags: Map<String, String> = emptyMap()): String {
    val start = history.first()
    val fen = "${start.board.positionKey(start.turn, false)} ${start.half} ${start.full}"
    val fields = linkedMapOf("Event" to "?", "Site" to "?", "Date" to "????.??.??",
        "Round" to "?", "White" to "?", "Black" to "?", "Result" to result())
    fields.putAll(headers)
    fields.putAll(tags)
    fields["Result"] = result()
    fields.remove("SetUp")
    fields.remove("FEN")
    if (fen != START_FEN) {
        fields["SetUp"] = "1"
        fields["FEN"] = fen
    }
    val tokens = mutableListOf<String>()
    for (i in 0 until cursor) {
        val position = history[i]
        if (position.turn == Color.white) tokens.add("${position.full}.")
        else if (i == 0) tokens.add("${position.full}...")
        tokens.add(history[i + 1].san)
    }
    tokens.add(result())
    return buildString {
        for ((name, value) in fields) {
            require(tagName.matches(name) && value.none { it == '\r' || it == '\n' })
            append("[$name \"${value.escapeTag()}\"]\n")
        }
        append('\n')
        var column = 0
        for (token in tokens) {
            if (column + token.length >= 79) {
                append('\n')
                column = 0
            }
            if (column > 0) {
                append(' ')
                column++
            }
            append(token)
            column += token.length
        }
        append('\n')
    }
}

// Scan once so that brackets, parentheses and results inside comments are never played.
private fun mainLine(text: String, tags: MutableMap<String, String>): List<String> {
    var depth = 0
    var i = 0
    val moves = mutableListOf<String>()
    while (i < text.length) {
        val c = text[i++]
        when {
            c.isWhitespace() -> Unit
            c == ';' || c == '%' -> while (i < text.length && text[i] !in "\r\n") i++
            c == '{' -> {
                i = text.indexOf('}', i) + 1
                require(i > 0) { "Unclosed PGN comment" }
            }
            c == '(' -> depth++
            c == ')' -> require(--depth >= 0)
            depth > 0 -> Unit
            c == '[' -> {
                require(moves.isEmpty())
                val match = requireNotNull(tagPair.find(text, i - 1))
                require(match.range.first == i - 1)
                val (name, value) = match.destructured
                require(name !in tags)
                tags[name] = value.replace("\\\"", "\"").replace("\\\\", "\\")
                i = match.range.last + 1
            }
            c == '$' -> {
                require(i < text.length && text[i].isDigit())
                while (i < text.length && text[i].isDigit()) i++
            }
            else -> {
                val start = i - 1
                while (i < text.length && !text[i].isWhitespace() && text[i] !in "{}();$[") i++
                val move = text.substring(start, i).replaceFirst(moveNumber, "")
                if (move.isNotEmpty() && move != "..." && move != "e.p.") moves.add(move)
            }
        }
    }
    require(depth == 0) { "Unclosed PGN variation" }
    return moves
}

/** Import one main line. Comments, annotation glyphs and side variations are skipped. */
fun Game.Companion.fromPgn(pgn: String): Game {
    val tags = mutableMapOf<String, String>()
    val tokens = mainLine(pgn, tags)
    require(tags["SetUp"] != "1" || "FEN" in tags)
    val game = tags["FEN"]?.let { fromFen(it) } ?: Game(Human(Color.white), Human(Color.black))
    game.headers.putAll(tags)
    val marker = tokens.lastOrNull()?.takeIf { it in results }
    val result = marker ?: tags["Result"]
    require(marker == null || tags["Result"] == null || marker == tags["Result"])
    require(tokens.isNotEmpty() || "FEN" in tags)
    for (token in if (marker == null) tokens else tokens.dropLast(1)) game.playSan(token)
    if (result != null && game.result() != result) {
        require(game.state == Game.State.InProgress) { "Conflicting PGN result" }
        when (result) {
            "1-0" -> game.finish(Game.State.Won(Color.white))
            "0-1" -> game.finish(Game.State.Won(Color.black))
            "1/2-1/2" -> if (!game.claimDraw()) game.finish(Game.State.Draw(DrawReason.agreement))
            else -> throw IllegalArgumentException("Invalid PGN result")
        }
    }
    return game
}
