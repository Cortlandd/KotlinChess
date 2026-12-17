package com.cortland.kotlinchess.example

import android.content.Intent
import android.os.Looper
import android.view.View
import androidx.appcompat.widget.Toolbar
import com.cortland.kotlinchess.AI.AIConfiguration.Difficulty
import androidx.appcompat.app.AlertDialog
import com.cortland.kotlinchess.BoardLocation
import com.cortland.kotlinchess.BoardLocation.GridPosition.*
import com.cortland.kotlinchess.Color
import com.cortland.kotlinchess.Game
import com.cortland.kotlinchess.DrawReason
import com.cortland.kotlinchess.playSan
import com.cortland.kotlinchess.Piece
import com.cortland.kotlinchess.example.game.GameActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@LooperMode(LooperMode.Mode.PAUSED)
class GameActivityTest {
    private val main get() = shadowOf(Looper.getMainLooper())

    private fun start(mode: Game.GameType) = Robolectric.buildActivity(GameActivity::class.java,
        Intent(RuntimeEnvironment.getApplication(), GameActivity::class.java)
            .putExtra(GameActivity.MODE, mode)).setup()

    private fun waitForTurn(game: Game, color: Color) {
        main.idleFor(1, TimeUnit.SECONDS)
        repeat(200) {
            main.idle()
            if (game.currentPlayer.color == color) return
            Thread.sleep(10)
        }
        fail("Computer did not finish its turn")
    }

    private fun checkSmallScreen() {
        val menu = Robolectric.buildActivity(MainActivity::class.java).setup()
        val buttons = listOf(R.id.startGameButton, R.id.playComputer, R.id.watchComputers)
            .map { menu.get().findViewById<android.widget.Button>(it) }
        for (button in buttons) {
            assertTrue(button.isShown)
            assertTrue(button.width > 0)
            assertTrue(button.top >= 0 && button.bottom <= (button.parent as View).height)
            assertTrue(button.layout.height <= button.height)
            for (line in 0 until button.lineCount) assertEquals(0, button.layout.getEllipsisCount(line))
        }
        menu.pause().stop().destroy()
        val controller = start(Game.GameType.humanVsHuman)
        val activity = controller.get()
        val view = activity.findViewById<BoardView>(R.id.boardView)
        assertTrue(view.width > 0 && view.height > 0)
        assertEquals(activity.getString(R.string.white_turn), activity.title)
        for (position in listOf(e2, e4, e7, e5, g1, f3, b8, c6, f1, c4, g8, f6)) {
            view.tappedPiece(position.ordinal)
        }
        main.idle()
        val castle = activity.findViewById<View>(R.id.castleKing)
        assertTrue(castle.isShown)
        castle.performClick()
        assertEquals(Piece.PieceType.king, view.game.board.getPiece(BoardLocation(g1))?.type)
        assertEquals(activity.getString(R.string.black_turn), activity.title)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "en-w320dp-h480dp-mdpi") fun smallEnglishScreen() = checkSmallScreen()
    @Test @Config(qualifiers = "es-w320dp-h480dp-mdpi") fun smallSpanishScreen() = checkSmallScreen()
    @Test @Config(qualifiers = "fr-w320dp-h480dp-mdpi") fun smallFrenchScreen() = checkSmallScreen()

    @Test fun drawClaimUndoAndRedoAfterRotation() {
        val controller = start(Game.GameType.humanVsHuman)
        val game = controller.get().findViewById<BoardView>(R.id.boardView).game
        repeat(2) {
            listOf("Nf3", "Nf6", "Ng1", "Ng8").forEach { game.playSan(it) }
        }
        main.idle()
        val toolbar = controller.get().findViewById<Toolbar>(R.id.toolbar)
        assertTrue(toolbar.menu.findItem(R.id.claim_draw).isVisible)
        assertTrue(toolbar.menu.performIdentifierAction(R.id.claim_draw, 0))
        assertEquals(Game.State.Draw(DrawReason.threefoldRepetition), game.state)
        ShadowDialog.getLatestDialog().dismiss()
        main.idle()
        assertTrue(toolbar.menu.performIdentifierAction(R.id.undo, 0))
        controller.recreate()
        main.idle()
        val restored = controller.get().findViewById<BoardView>(R.id.boardView).game
        assertEquals(Game.State.InProgress, restored.state)
        assertTrue(controller.get().findViewById<Toolbar>(R.id.toolbar).menu.performIdentifierAction(R.id.redo, 0))
        assertEquals(Game.State.Draw(DrawReason.threefoldRepetition), restored.state)
        controller.pause().stop().destroy()
    }

    @Test fun chooseComputerDifficultyFromMenu() {
        val menu = Robolectric.buildActivity(MainActivity::class.java).setup()
        menu.get().findViewById<View>(R.id.playComputer).performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.listView.performItemClick(null, 1, 1)
        main.idle()
        val intent = shadowOf(menu.get()).nextStartedActivity
        assertEquals(Difficulty.medium, intent.getSerializableExtra(GameActivity.DIFFICULTY))
        menu.pause().stop().destroy()
    }

    @Test fun undoCancelsComputerAndRestartClearsHistory() {
        val controller = start(Game.GameType.humanVsComputer)
        val activity = controller.get()
        val board = activity.findViewById<BoardView>(R.id.boardView)
        val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
        val initial = board.game.board.cloneBoard()
        board.tappedPiece(e2.ordinal)
        board.tappedPiece(e4.ordinal)
        main.idleFor(100, TimeUnit.MILLISECONDS)
        assertTrue(toolbar.menu.performIdentifierAction(R.id.undo, 0))
        main.idleFor(2, TimeUnit.SECONDS)
        assertEquals(initial, board.game.board)
        assertEquals(Color.white, board.game.currentPlayer.color)
        board.tappedPiece(d2.ordinal)
        board.tappedPiece(d4.ordinal)
        waitForTurn(board.game, Color.white)
        assertTrue(toolbar.menu.performIdentifierAction(R.id.restart, 0))
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        main.idleFor(1, TimeUnit.SECONDS)
        assertEquals(initial, board.game.board)
        assertFalse(toolbar.menu.findItem(R.id.undo).isEnabled)
        controller.pause().stop().destroy()
    }

    @Test fun undoAfterComputerReplyReturnsToLastHumanDecision() {
        val controller = start(Game.GameType.humanVsComputer)
        val activity = controller.get()
        val board = activity.findViewById<BoardView>(R.id.boardView)
        val initial = board.game.board.cloneBoard()
        board.tappedPiece(e2.ordinal)
        board.tappedPiece(e4.ordinal)
        waitForTurn(board.game, Color.white)
        val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
        assertTrue(toolbar.menu.performIdentifierAction(R.id.undo, 0))
        assertEquals(initial, board.game.board)
        assertEquals(Color.white, board.game.currentPlayer.color)
        controller.pause().stop().destroy()
    }

    @Test fun humanMoveTriggersOneComputerReply() {
        val controller = start(Game.GameType.humanVsComputer)
        val view = controller.get().findViewById<BoardView>(R.id.boardView)
        view.tappedPiece(e2.ordinal)
        view.tappedPiece(e4.ordinal)
        assertEquals(Color.black, view.game.currentPlayer.color)
        assertEquals(View.VISIBLE, controller.get().findViewById<View>(R.id.thinking).visibility)
        waitForTurn(view.game, Color.white)
        assertEquals(1, view.game.board.getPieces(Color.black).count { it.hasMoved })
        assertEquals(View.GONE, controller.get().findViewById<View>(R.id.thinking).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun computerMatchStartsAutomaticallyAndStopsInBackground() {
        val controller = start(Game.GameType.computerVsComputer)
        val view = controller.get().findViewById<BoardView>(R.id.boardView)
        waitForTurn(view.game, Color.black)
        controller.pause().stop()
        main.idleFor(2, TimeUnit.SECONDS)
        assertEquals(Color.black, view.game.currentPlayer.color)
        controller.restart().start().resume()
        waitForTurn(view.game, Color.white)
        controller.pause().stop().destroy()
    }

    @Test fun pendingPromotionSurvivesRecreation() {
        val controller = start(Game.GameType.humanVsHuman)
        val view = controller.get().findViewById<BoardView>(R.id.boardView)
        for (position in listOf(a2, a4, h7, h5, a4, a5, h5, h4, a5, a6, h4, h3,
            a6, b7, h3, g2, b7, a8)) {
            view.tappedPiece(position.ordinal)
        }
        assertFalse(view.isEnabled)
        controller.recreate()
        val restored = controller.get().findViewById<BoardView>(R.id.boardView)
        assertFalse(restored.isEnabled)
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.listView.performItemClick(null, 1, 1)
        main.idle()
        assertEquals(Piece.PieceType.knight, restored.game.board.getPiece(BoardLocation(a8))?.type)
        assertEquals(Color.black, restored.game.currentPlayer.color)
        assertTrue(restored.isEnabled)
        controller.pause().stop().destroy()
    }
}
