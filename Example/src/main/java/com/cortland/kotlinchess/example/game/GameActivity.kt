package com.cortland.kotlinchess.example.game

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.cortland.kotlinchess.*
import com.cortland.kotlinchess.AI.AIConfiguration
import com.cortland.kotlinchess.AI.AIPlayer
import com.cortland.kotlinchess.Game.GameType
import com.cortland.kotlinchess.Piece.PieceType
import com.cortland.kotlinchess.example.R
import kotlinx.android.synthetic.main.content_game.*

class GameActivity : AppCompatActivity() {
    companion object {
        const val MODE = "mode"
        const val DIFFICULTY = "difficulty"
        private const val GAME = "game"
        private const val SELECTION = "selection"
        private const val PROMOTION = "promotion"
    }

    private val game get() = boardView.game
    private val takeTurn = Runnable { (game.currentPlayer as? AIPlayer)?.makeMoveAsync() }
    private var promotionTarget: Int? = null
    private lateinit var turnStart: String
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)
        setSupportActionBar(findViewById(R.id.toolbar))
        val mode = intent.getSerializableExtra(MODE) as? GameType ?: GameType.humanVsHuman
        boardView.game = savedInstanceState?.getString(GAME)?.let { Game.fromJson(it) } ?: newGame(mode)
        boardView.selectedIndex = savedInstanceState?.getInt(SELECTION, -1)?.takeIf { it >= 0 }
        boardView.onTurnChanged = {
            updateTurn()
            scheduleComputer()
        }
        boardView.onMoveError = { error ->
            val message = when (error) {
                Player.PieceMoveError.cannotMoveInToCheck -> R.string.into_check
                Player.PieceMoveError.playerMustMoveOutOfCheck -> R.string.escape_check
                else -> R.string.illegal_move
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
        boardView.onPromotion = { location, options, choose ->
            promotionTarget = location.index
            val labels = options.map {
                getString(when (it) {
                    PieceType.queen -> R.string.queen
                    PieceType.knight -> R.string.knight
                    PieceType.bishop -> R.string.bishop
                    PieceType.rook -> R.string.rook
                    else -> error("Invalid promotion")
                })
            }
            dialog = AlertDialog.Builder(this).setTitle(R.string.promote)
                .setCancelable(false).setItems(labels.toTypedArray()) { _, index ->
                    promotionTarget = null
                    dialog = null
                    choose(options[index])
                }.show()
        }
        castleKing.setOnClickListener { castle(CastleSide.kingSide) }
        castleQueen.setOnClickListener { castle(CastleSide.queenSide) }
        updateTurn()
        savedInstanceState?.getInt(PROMOTION, -1)?.takeIf { it >= 0 }?.let { boardView.tappedPiece(it) }
    }

    private fun newGame(mode: GameType): Game {
        val level = intent.getSerializableExtra(DIFFICULTY) as? AIConfiguration.Difficulty
            ?: AIConfiguration.Difficulty.hard
        fun computer(color: Color) = AIPlayer(color, AIConfiguration(level))
        val white = if (mode == GameType.computerVsComputer) computer(Color.white) else Human(Color.white)
        val black = if (mode == GameType.humanVsHuman) Human(Color.black) else computer(Color.black)
        return Game(white, black)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.game, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val interactive = game.gameType() != GameType.computerVsComputer
        menu.findItem(R.id.undo).isEnabled = interactive && game.canUndo
        menu.findItem(R.id.redo).isEnabled = interactive && game.canRedo
        menu.findItem(R.id.claim_draw).isVisible = game.currentPlayer is Human && game.claimableDraws.isNotEmpty()
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.undo -> navigateHistory(false)
            R.id.redo -> navigateHistory(true)
            R.id.claim_draw -> game.claimDraw()
            R.id.restart -> {
                stopComputer()
                dialog = AlertDialog.Builder(this).setMessage(R.string.confirm_restart)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.restart) { _, _ ->
                        replaceGame(newGame(game.gameType()))
                    }
                    .setOnDismissListener { if (!isFinishing && !isDestroyed) scheduleComputer() }
                    .show()
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun navigateHistory(forward: Boolean) {
        stopComputer()
        // In a computer game step over the reply to the next human decision.
        do {
            val changed = if (forward) game.redo() else game.undo()
            if (!changed) break
        } while (game.currentPlayer is AIPlayer && game.state == Game.State.InProgress)
        updateTurn()
        scheduleComputer()
    }

    private fun replaceGame(replacement: Game) {
        stopComputer()
        boardView.game = replacement
        updateTurn()
        scheduleComputer()
    }

    private fun castle(side: CastleSide) {
        (game.currentPlayer as? Human)?.performCastleMove(side)
    }

    private fun updateTurn() {
        // Save a completed position. If the activity rotates during promotion, replay the tap.
        turnStart = game.toJson()
        val player = game.currentPlayer
        invalidateOptionsMenu()
        val playing = game.state == Game.State.InProgress
        fun visibility(side: CastleSide) =
            if (playing && player is Human && game.board.canColorCastle(player.color, side))
                View.VISIBLE else View.GONE

        castleQueen.visibility = visibility(CastleSide.queenSide)
        castleKing.visibility = visibility(CastleSide.kingSide)
        thinking.visibility = if (playing && player is AIPlayer) View.VISIBLE else View.GONE
        val message = when (val state = game.state) {
            is Game.State.Won -> if (state.color == Color.white) R.string.white_wins else R.string.black_wins
            is Game.State.Draw -> when (state.reason) {
                DrawReason.insufficientMaterial -> R.string.draw_material
                DrawReason.threefoldRepetition, DrawReason.fivefoldRepetition -> R.string.draw_repetition
                DrawReason.fiftyMoves, DrawReason.seventyFiveMoves -> R.string.draw_moves
                DrawReason.agreement -> R.string.draw_agreement
            }
            is Game.State.StaleMate -> R.string.stalemate
            Game.State.InProgress -> {
                val check = game.board.isColorInCheck(player.color)
                if (player.color == Color.white) {
                    if (check) R.string.white_check else R.string.white_turn
                } else {
                    if (check) R.string.black_check else R.string.black_turn
                }
            }
        }
        setTitle(message)
        if (!playing) {
            dialog = AlertDialog.Builder(this).setMessage(message)
                .setPositiveButton(android.R.string.ok, null).show()
        }
    }

    private fun scheduleComputer() {
        boardView.removeCallbacks(takeTurn)
        if (dialog?.isShowing == true) return
        if (game.state == Game.State.InProgress && game.currentPlayer is AIPlayer) {
            boardView.postDelayed(takeTurn, 1000)
        }
    }

    override fun onStart() {
        super.onStart()
        scheduleComputer()
    }

    private fun stopComputer() {
        boardView.removeCallbacks(takeTurn)
        (game.currentPlayer as? AIPlayer)?.cancelMove()
    }

    override fun onStop() {
        stopComputer()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(GAME, turnStart)
        outState.putInt(SELECTION, boardView.selectedIndex ?: -1)
        outState.putInt(PROMOTION, promotionTarget ?: -1)
    }

    override fun onDestroy() {
        dialog?.setOnDismissListener(null)
        dialog?.dismiss()
        super.onDestroy()
    }
}
