package com.cortland.kotlinchess.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import com.cortland.kotlinchess.ASCIIBoard
import com.cortland.kotlinchess.Board
import com.cortland.kotlinchess.Game
import com.cortland.kotlinchess.Human
import com.cortland.kotlinchess.Piece
import com.cortland.kotlinchess.example.game.GameActivity
import org.robolectric.Robolectric
import com.cortland.kotlinchess.BoardLocation
import com.cortland.kotlinchess.BoardLocation.GridPosition.*
import com.cortland.kotlinchess.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BoardViewTest {
    private val view = BoardView(RuntimeEnvironment.getApplication(), null)

    private fun tap(x: Int, y: Int) {
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(0, 0, action, x.toFloat(), y.toFloat(), 0)
            view.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    @Test fun cancelledOrDraggedTouchDoesNotMoveAPiece() {
        view.layout(0, 0, 640, 640)
        tap(360, 520)
        for (action in listOf(MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP)) {
            val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 360f, 360f, 0)
            val end = MotionEvent.obtain(0, 0, action, 360f, 440f, 0)
            view.dispatchTouchEvent(down)
            view.dispatchTouchEvent(end)
            down.recycle()
            end.recycle()
        }
        assertEquals(e2.ordinal, view.selectedIndex)
        assertEquals(Color.white, view.game.currentPlayer.color)
    }

    @Test fun wideViewMapsTapsToTheDrawnSquares() {
        view.layout(0, 0, 1200, 640)
        tap(320, 520) // a2
        assertEquals(a2.ordinal, view.selectedIndex)
        tap(160, 360) // left margin
        assertEquals(a2.ordinal, view.selectedIndex)
        tap(320, 360) // a4
        assertNull(view.selectedIndex)
        assertNull(view.game.board.getPiece(BoardLocation(a2)))
        assertEquals(Color.white, view.game.board.getPiece(BoardLocation(a4))?.color)
        assertEquals(Color.black, view.game.currentPlayer.color)
    }
    @Test fun tallFlippedViewAndFractionalMargins() {
        view.layout(0, 0, 643, 1201)
        view.flipped = true
        tap(601, 100)
        assertNull(view.selectedIndex)
        tap(601, 400) // a2
        assertEquals(a2.ordinal, view.selectedIndex)
        tap(601, 560) // a4
        assertEquals(Color.white, view.game.board.getPiece(BoardLocation(a4))?.color)
        tap(41, 800) // h7
        tap(41, 640) // h5
        assertEquals(Color.black, view.game.board.getPiece(BoardLocation(h5))?.color)
        view.draw(Canvas(Bitmap.createBitmap(643, 1201, Bitmap.Config.ARGB_8888)))
    }

    @Test fun reselectDeselectAndRetryIllegalMoveThenCapture() {
        view.layout(0, 0, 640, 640)
        tap(360, 280) // empty
        tap(360, 120) // opponent
        assertNull(view.selectedIndex)
        tap(40, 520)
        tap(360, 520)
        assertEquals(e2.ordinal, view.selectedIndex)
        tap(360, 520)
        assertNull(view.selectedIndex)
        tap(360, 520)
        tap(360, 280) // e5 is too far
        assertEquals(e2.ordinal, view.selectedIndex)
        tap(360, 360)
        tap(280, 120)
        tap(280, 280)
        tap(360, 360)
        tap(280, 280)
        assertEquals(Color.white, view.game.board.getPiece(BoardLocation(d5))?.color)
        assertEquals(15, view.game.board.getPieces(Color.black).size)
        assertNull(view.selectedIndex)
    }

    @Test fun promotionWaitsForChoiceAndKeepsPieceIdentity() {
        val board = Board(Board.InitialState.empty)
        board.setPiece(Piece(Piece.PieceType.king, Color.white, 1), BoardLocation(e1))
        board.setPiece(Piece(Piece.PieceType.king, Color.black, 2), BoardLocation(e8))
        board.setPiece(Piece(Piece.PieceType.pawn, Color.white, 3), BoardLocation(a7))
        view.game = Game(Human(Color.white), Human(Color.black), board)
        lateinit var promote: (Piece.PieceType) -> Unit
        view.onPromotion = { location, types, choose ->
            assertEquals(BoardLocation(a8), location)
            assertEquals(4, types.size)
            promote = choose
        }
        view.tappedPiece(a7.ordinal)
        view.tappedPiece(a8.ordinal)
        assertFalse(view.isEnabled)
        assertEquals(Color.white, view.game.currentPlayer.color)
        promote(Piece.PieceType.knight)
        assertTrue(view.isEnabled)
        assertEquals(3, board.getPiece(BoardLocation(a8))?.tag)
        assertEquals(Piece.PieceType.knight, board.getPiece(BoardLocation(a8))?.type)
        assertEquals(Color.black, view.game.currentPlayer.color)
    }

    @Test fun swiftChessIssue15ResolvesNge7FromTheCorrectKnight() {
        // After 10. f4, both black knights can move to e7. The piece on g6 is a pawn.
        val board = ASCIIBoard(
            "r---k-nr" + "pb-q-pbp" + "-pnp--p-" + "--pNp---" +
            "--P--P--" + "-P-P--P-" + "PB-QP-BP" + "R---K-NR"
        ).board()
        view.game = Game(Human(Color.white), Human(Color.black), board, Color.black)
        view.layout(0, 0, 1200, 640)
        tap(800, 200) // g6
        tap(640, 120) // e7
        assertEquals(g6.ordinal, view.selectedIndex)
        assertNull(board.getPiece(BoardLocation(e7)))
        tap(800, 40) // g8
        tap(640, 120)
        assertNull(board.getPiece(BoardLocation(g8)))
        assertEquals(Piece.PieceType.knight, board.getPiece(BoardLocation(e7))?.type)
        assertEquals(Piece.PieceType.knight, board.getPiece(BoardLocation(c6))?.type)
        assertEquals(Color.white, view.game.currentPlayer.color)
    }

    @Test fun castleByTappingKingAndDestination() {
        val board = view.game.board
        board.removePiece(BoardLocation(f1))
        board.removePiece(BoardLocation(g1))
        view.tappedPiece(e1.ordinal)
        view.tappedPiece(g1.ordinal)
        assertEquals(Piece.PieceType.king, board.getPiece(BoardLocation(g1))?.type)
        assertEquals(Piece.PieceType.rook, board.getPiece(BoardLocation(f1))?.type)
        assertEquals(Color.black, view.game.currentPlayer.color)
    }

    @Test fun activityRecreationRestoresTurnAndSelection() {
        val controller = Robolectric.buildActivity(GameActivity::class.java).setup()
        val board = controller.get().findViewById<BoardView>(R.id.boardView)
        board.tappedPiece(e2.ordinal)
        board.tappedPiece(e4.ordinal)
        board.tappedPiece(b8.ordinal)
        controller.recreate()
        val restored = controller.get().findViewById<BoardView>(R.id.boardView)
        assertEquals(board.game, restored.game)
        assertEquals(b8.ordinal, restored.selectedIndex)
        restored.tappedPiece(c6.ordinal)
        assertEquals(Piece.PieceType.knight, restored.game.board.getPiece(BoardLocation(c6))?.type)
        controller.pause().stop().destroy()
    }
}
