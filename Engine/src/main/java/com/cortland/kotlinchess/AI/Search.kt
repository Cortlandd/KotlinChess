package com.cortland.kotlinchess.AI

import com.cortland.kotlinchess.*
import com.cortland.kotlinchess.Piece.PieceType.*
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive

/** Negamax form of minimax. All scores are relative to the side to move. */
internal class Search(private val player: AIPlayer, private val job: Job?) {
    private val mate = 1000000
    private val depth = when (player.configuration.difficulty) {
        AIConfiguration.Difficulty.easy -> 1
        AIConfiguration.Difficulty.medium -> 2
        AIConfiguration.Difficulty.hard -> 3
    }

    fun bestMove(board: Board): Move {
        val side = player.color
        // Use the configured SwiftChess raters for ordering and breaking equal scores.
        val candidates = board.legalPlies(side).map { move ->
            job?.ensureActive()
            val child = move.resultingBoard(board)
            Triple(move, child, player.ratingForBoard(child))
        }.sortedByDescending { it.third }
        var best: Move? = null
        var alpha = -mate
        for ((move, child) in candidates) {
            val score = -search(child, side.opposite, depth - 1, -mate, -alpha)
            if (score <= alpha) continue
            alpha = score
            val castle = board.getPiece(move.from)!!.castleSide(move.to)
            val type = if (castle == null) Move.MoveType.SinglePiece(move.from, move.to, move.promotion)
                else Move.MoveType.Castle(side, castle)
            best = Move(type, score.toDouble())
            if (score == mate - 1) break
        }
        return checkNotNull(best) { "No legal moves" }
    }

    private fun search(board: Board, side: Color, remaining: Int, lower: Int, beta: Int): Int {
        job?.ensureActive()
        if (board.hasInsufficientMaterial()) return 0
        if (remaining == 0) {
            if (!board.isColorAbleToMove(side)) return if (board.isColorInCheck(side)) -mate + depth else 0
            return evaluate(board, side)
        }
        val moves = board.legalPlies(side)
        if (moves.isEmpty()) return if (board.isColorInCheck(side)) -mate + depth - remaining else 0
        var alpha = lower
        for (move in moves.sortedByDescending { priority(board, it) }) {
            val score = -search(move.resultingBoard(board), side.opposite, remaining - 1, -beta, -alpha)
            if (score >= beta) return score
            alpha = maxOf(alpha, score)
        }
        return alpha
    }

    private fun priority(board: Board, move: Ply): Double {
        val victim = board.getPiece(move.to)?.value ?: 0.0
        return 10 * (victim + (move.promotion?.value() ?: 0.0)) - board.getPiece(move.from)!!.value
    }

    private fun evaluate(board: Board, side: Color): Int {
        var score = 0
        for (square in board.squares) {
            val p = square.piece ?: continue
            val x = p.location.x
            val y = p.location.y
            val center = 14 - abs(2 * x - 7) - abs(2 * y - 7)
            val value = when (p.type) {
                pawn -> 100 + 5 * (if (p.color == Color.white) y else 7 - y) + center
                knight -> 320 + 3 * center
                bishop -> 330 + 2 * center
                rook -> 500
                queen -> 900 + center
                king -> -center
            }
            score += if (p.color == side) value else -value
        }
        return score
    }
}
