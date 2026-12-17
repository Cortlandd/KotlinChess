package com.cortland.kotlinchess.example

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.cortland.kotlinchess.AI.AIConfiguration.Difficulty
import com.cortland.kotlinchess.Game.GameType
import com.cortland.kotlinchess.example.game.GameActivity
import kotlinx.android.synthetic.main.activity_main.*

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        startGameButton.setOnClickListener { startGame(GameType.humanVsHuman) }
        playComputer.setOnClickListener { chooseDifficulty(GameType.humanVsComputer) }
        watchComputers.setOnClickListener { chooseDifficulty(GameType.computerVsComputer) }
    }

    private fun chooseDifficulty(mode: GameType) {
        val options = arrayOf(getString(R.string.easy), getString(R.string.medium), getString(R.string.hard))
        AlertDialog.Builder(this).setTitle(R.string.difficulty)
            .setItems(options) { _, index -> startGame(mode, Difficulty.values()[index]) }
            .show()
    }

    private fun startGame(mode: GameType, difficulty: Difficulty = Difficulty.hard) {
        startActivity(Intent(this, GameActivity::class.java)
            .putExtra(GameActivity.MODE, mode)
            .putExtra(GameActivity.DIFFICULTY, difficulty))
    }
}
