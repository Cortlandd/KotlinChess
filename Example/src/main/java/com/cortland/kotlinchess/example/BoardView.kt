package com.cortland.kotlinchess.example

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.content.res.AppCompatResources
import com.cortland.kotlinchess.*
import com.cortland.kotlinchess.Interfaces.GameListener
import com.cortland.kotlinchess.Piece.PieceType
import com.cortland.kotlinchess.R as EngineR

class BoardView(context: Context, attrs: AttributeSet?) : View(context, attrs), GameListener {
    var game = Game(Human(Color.white), Human(Color.black)).also { it.gameListener = this }
        set(value) {
            field.gameListener = null
            field = value
            field.gameListener = this
            selectedIndex = null
            animation.cancel()
            moveOrigins.clear()
            captured = null
            invalidate()
        }
    private var destinations = emptySet<Int>()
    var selectedIndex: Int? = null
        set(value) {
            field = value
            destinations = if (value == null) emptySet() else
                game.board.legalMoveLocationsForPiece(BoardLocation(value)).map { it.index }.toSet()
            invalidate()
        }
    var flipped = false
        set(value) {
            field = value
            invalidate()
        }

    var onTurnChanged: () -> Unit = {}
    var onMoveError: (Player.PieceMoveError) -> Unit = {}
    var onPromotion: (BoardLocation, List<PieceType>, (PieceType) -> Unit) -> Unit = { _, _, choose -> choose(PieceType.queen) }

    private val size get() = minOf(width, height) / 8
    private val leftEdge get() = (width - size * 8) / 2
    private val topEdge get() = (height - size * 8) / 2
    private val paint = Paint()
    private val images = mutableMapOf<Int, Drawable>()
    private var pressedSquare: Int? = null

    // This transform is its own inverse. Use it for both drawing and touch coordinates.
    private fun column(x: Int) = if (flipped) 7 - x else x
    private fun row(y: Int) = if (flipped) y else 7 - y

    private fun squareAt(event: MotionEvent): Int? {
        val x = event.x - leftEdge
        val y = event.y - topEdge
        if (x < 0 || y < 0 || x >= size * 8 || y >= size * 8) return null
        return column(x.toInt() / size) + 8 * row(y.toInt() / size)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressedSquare = squareAt(event) ?: return false
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> pressedSquare = null
            MotionEvent.ACTION_UP -> {
                val index = pressedSquare
                pressedSquare = null
                if (index != null && index == squareAt(event)) {
                    performClick()
                    tappedPiece(index)
                }
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun tappedPiece(index: Int) {
        if (!isEnabled || game.state != Game.State.InProgress) return
        val player = game.currentPlayer as? Human ?: return
        val target = BoardLocation(index)
        if (player.occupiesSquareAt(target)) {
            selectedIndex = if (selectedIndex == index) null else index
            return
        }
        val source = BoardLocation(selectedIndex ?: return)
        if (game.board.getPiece(source)?.type == PieceType.king) {
            for (side in CastleSide.values()) {
                val castle = CastleMove(player.color, side)
                if (source == castle.kingStartLocation() && target == castle.kingEndLocation()) {
                    if (index in destinations) player.performCastleMove(side)
                    else onMoveError(Player.PieceMoveError.pieceUnableToMoveToLocation)
                    return
                }
            }
        }
        try {
            player.movePiece(source, target)
        } catch (error: Player.PieceMoveErrorException) {
            onMoveError(error.error)
        }
    }

    private val moveOrigins = mutableMapOf<Int, BoardLocation>()
    private var captured: Piece? = null
    private val animation = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 300
        addUpdateListener { invalidate() }
    }

    override fun onDraw(canvas: Canvas) {
        val square = size.toFloat()
        for (location in BoardLocation.all()) {
            paint.color = when {
                selectedIndex == location.index -> 0xffffcc66.toInt()
                location.isDarkSquare -> 0xff72918a.toInt()
                else -> 0xffebeee2.toInt()
            }
            val x = leftEdge + column(location.x) * square
            val y = topEdge + row(location.y) * square
            canvas.drawRect(x, y, x + square, y + square, paint)
            if (location.index in destinations) {
                val occupied = game.board.getPiece(location) != null
                paint.color = 0xcc16543a.toInt()
                paint.style = if (occupied) Paint.Style.STROKE else Paint.Style.FILL
                paint.strokeWidth = square * 0.07f
                val radius = square * if (occupied) 0.46f else 0.14f
                canvas.drawCircle(x + square / 2, y + square / 2, radius, paint)
                paint.style = Paint.Style.FILL
            }
        }

        val progress = if (animation.isRunning) animation.animatedFraction else 1f
        if (progress < 1f) {
            captured?.let { drawPiece(canvas, it, it.location, 1f, (255 * (1f - progress)).toInt()) }
        }
        for (entry in game.board.squares) {
            val piece = entry.piece ?: continue
            drawPiece(canvas, piece, moveOrigins[piece.location.index] ?: piece.location, progress, 255)
        }
    }

    private fun drawPiece(canvas: Canvas, piece: Piece, from: BoardLocation, progress: Float, alpha: Int) {
        val white = piece.color == Color.white
        val resource = when (piece.type) {
            PieceType.king -> if (white) EngineR.drawable.whiteking else EngineR.drawable.blackking
            PieceType.queen -> if (white) EngineR.drawable.whitequeen else EngineR.drawable.blackqueen
            PieceType.bishop -> if (white) EngineR.drawable.whitebishop else EngineR.drawable.blackbishop
            PieceType.knight -> if (white) EngineR.drawable.whiteknight else EngineR.drawable.blackknight
            PieceType.rook -> if (white) EngineR.drawable.whiterook else EngineR.drawable.blackrook
            PieceType.pawn -> if (white) EngineR.drawable.whitepawn else EngineR.drawable.blackpawn
        }
        val image = images.getOrPut(resource) { requireNotNull(AppCompatResources.getDrawable(context, resource)).mutate() }
        val x = leftEdge + (size * (column(from.x) * (1 - progress) + column(piece.location.x) * progress)).toInt()
        val y = topEdge + (size * (row(from.y) * (1 - progress) + row(piece.location.y) * progress)).toInt()
        image.setBounds(x, y, x + size, y + size)
        image.alpha = alpha
        image.draw(canvas)
    }

    override fun gameWillBeginUpdates(game: Game) {
        selectedIndex = null
        moveOrigins.clear()
        captured = null
        animation.start()
    }

    override fun gameDidChangeCurrentPlayer(game: Game) = onTurnChanged()
    override fun gameWonByPlayer(game: Game, player: Player) = onTurnChanged()
    override fun gameEndedInStaleMate(game: Game) = onTurnChanged()

    override fun promotedTypeForPawn(location: BoardLocation, player: Human,
        possiblePromotions: ArrayList<PieceType>, callback: (PieceType) -> Unit) {
        isEnabled = false
        onPromotion(location, possiblePromotions) {
            isEnabled = true
            callback(it)
        }
    }

    override fun gameDidAddPiece(game: Game) = Unit
    override fun gameDidMovePiece(game: Game, piece: Piece, toLocation: BoardLocation) {
        moveOrigins[toLocation.index] = piece.location
    }

    override fun gameDidRemovePiece(game: Game, piece: Piece, location: BoardLocation) {
        captured = piece
    }
    override fun gameDidTransformPiece(game: Game, piece: Piece, toLocation: BoardLocation) = Unit
    override fun gameDidEndUpdates(game: Game) = Unit
}
