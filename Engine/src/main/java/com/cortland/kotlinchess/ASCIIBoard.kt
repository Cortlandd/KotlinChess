package com.cortland.kotlinchess

import com.cortland.kotlinchess.Piece.PieceType.*
import com.cortland.kotlinchess.Color.*
import kotlin.math.min
import kotlin.jvm.JvmOverloads

fun transformASCIIBoardInput(input: String): String {

    val boardArt = input.filterNot { it.isWhitespace() }
    require(boardArt.length == 64) { "ASCII boards need exactly 64 squares" }

    var transformedArt = StringBuilder()

    for (y in (0..7).reversed()) {
        for (x in (0..7)) {
            val index =  y*8 + x
            transformedArt.append(boardArt[index])
        }
    }

    return transformedArt.toString()
}

data class ASCIIBoard @JvmOverloads constructor(
    var pieces: String = "",
    var colors: String = "",
    // Before SwiftChess PR 20, G was a king and K was a knight.
    val legacyNotation: Boolean = pieces.contains('G', ignoreCase = true)
) {
    var artString = transformASCIIBoardInput(pieces.ifEmpty { colors })
    var stringContainsColors = pieces.isEmpty()

    fun board(): Board {
        val board = Board(Board.InitialState.empty)
        for ((index, symbol) in artString.withIndex()) {
            val character = if (stringContainsColors) {
                when (symbol) {
                    'B' -> 'p'
                    'W' -> 'P'
                    else -> symbol
                }
            } else symbol
            piece(character)?.let { board.setPiece(it, BoardLocation(index)) }
        }
        return board
    }

    fun piece(character: Char): Piece? {
        val type = when (character.toUpperCase()) {
            'R' -> rook
            'N' -> knight
            'B' -> bishop
            'Q' -> queen
            'K' -> if (legacyNotation) knight else king
            'G' -> if (legacyNotation) king else return null
            'P' -> pawn
            else -> return null
        }
        return Piece(type, if (character.isUpperCase()) white else black)
    }

    fun indexOfCharacter(character: Char) = artString.indexOf(character)

    fun locationOfCharacter(character: Char): BoardLocation {

        val index = indexOfCharacter(character)
        return BoardLocation(index)
    }

    fun indexesWithCharacter(character: Char): ArrayList<Int> {

        var indexes = ArrayList<Int>()

        (0..63).forEach {
            val aCharacter = artString[it]

            if (character == aCharacter) {
                indexes.add(it)
            }
        }

        return indexes
    }

    fun locationsWithCharacter(character: Char): ArrayList<BoardLocation> {

        val indexes = indexesWithCharacter(character)

        var locations = ArrayList<BoardLocation>()

        indexes.forEach {
            val location = BoardLocation(it)
            locations.add(location)
        }

        return locations
    }

    fun String.distance(lhs : CharSequence, rhs : CharSequence) : Int {
        if(lhs == rhs) { return 0 }
        if(lhs.isEmpty()) { return rhs.length }
        if(rhs.isEmpty()) { return lhs.length }

        val lhsLength = lhs.length + 1
        val rhsLength = rhs.length + 1

        var cost = Array(lhsLength) { it }
        var newCost = Array(lhsLength) { 0 }

        for (i in 1..rhsLength-1) {
            newCost[0] = i

            for (j in 1..lhsLength-1) {
                val match = if(lhs[j - 1] == rhs[i - 1]) 0 else 1

                val costReplace = cost[j - 1] + match
                val costInsert = cost[j] + 1
                val costDelete = newCost[j - 1] + 1

                newCost[j] = min(min(costInsert, costDelete), costReplace)
            }

            val swap = cost
            cost = newCost
            newCost = swap
        }

        return cost[lhsLength - 1]
    }

}