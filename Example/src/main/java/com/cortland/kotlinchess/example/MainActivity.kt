package com.cortland.kotlinchess.example

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.cortland.kotlinchess.Game.GameType
import com.cortland.kotlinchess.example.game.GameActivity
import kotlinx.android.synthetic.main.activity_main.*

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        startGameButton.setOnClickListener { startGame(GameType.humanVsHuman) }
        playComputer.setOnClickListener { startGame(GameType.humanVsComputer) }
        watchComputers.setOnClickListener { startGame(GameType.computerVsComputer) }
    }

    private fun startGame(mode: GameType) {
        startActivity(Intent(this, GameActivity::class.java).putExtra(GameActivity.MODE, mode))
    }
}
