# KotlinChess

KotlinChess is an Android chess engine and example app based on
[SwiftChess 1.1.2](https://github.com/SteveBarnegren/SwiftChess/tree/99dd6adbcd66c0c538d19a606a6470e7a6afefc1).

## Install KotlinChess 1.2

The engine supports Android 5.0 (API 21) and later. It includes the chess rules, AI,
game snapshots and piece drawables. You can use your own UI.

Add JitPack to the repositories in `settings.gradle.kts`. Keep your existing repositories.

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://jitpack.io")
            content { includeGroup("com.github.Cortlandd") }
        }
    }
}
```

In the app module's `build.gradle.kts` or `build.gradle`, add the engine dependency.

```kotlin
dependencies {
    implementation("com.github.Cortlandd:KotlinChess:1.2")
}
```

You can also download [KotlinChess-1.2-maven.zip](https://github.com/Cortlandd/KotlinChess/releases/download/1.2/KotlinChess-1.2-maven.zip)
and extract it into a folder named `kotlinchess-repo` next to `settings.gradle.kts`.
Use `maven { url = uri("kotlinchess-repo") }` in place of JitPack and keep the
same dependency. This includes the metadata Gradle needs to resolve Gson and coroutines.

## Play a move

```kotlin
import com.cortland.kotlinchess.*
import com.cortland.kotlinchess.BoardLocation.GridPosition.*
import com.cortland.kotlinchess.AI.AIConfiguration
import com.cortland.kotlinchess.AI.AIPlayer

fun startGame(): Game {
    val white = Human(Color.white)
    val black = AIPlayer(Color.black, AIConfiguration(AIConfiguration.Difficulty.medium))
    val game = Game(white, black)

    val from = BoardLocation(e2)
    val to = BoardLocation(e4)
    if (to in game.board.legalMoveLocationsForPiece(from)) {
        white.movePiece(from, to)
    }
    return game
}
```

Use `Human(Color.black)` for a two-player game. For a computer reply, call
`(game.currentPlayer as? AIPlayer)?.makeMoveAsync()` on Android's main thread.
The search runs in the background and the game sends updates on the main thread.
Call `cancelMove()` on the AI player when leaving the game.

- Set `game.gameListener` to receive moves, captures, promotions, turn changes and results.
  See the [example board](Example/src/main/java/com/cortland/kotlinchess/example/BoardView.kt).
- Handle `Player.PieceMoveErrorException` for invalid moves. To castle, call
  `white.performCastleMove(CastleSide.kingSide)` or use `CastleSide.queenSide`.
- For promotion, a listener must call the supplied callback with one of the offered pieces.
  Without a listener, the engine promotes to a queen.

## Board notation

Following [SwiftChess PR #20](https://github.com/SteveBarnegren/SwiftChess/pull/20),
`ASCIIBoard` and `board.asciiState()` use K/k for kings and N/n for knights.
Uppercase represents White. Diagrams with G/g automatically use the older SwiftChess
convention. For an old diagram containing knights but no kings, pass
`ASCIIBoard(pieces = diagram, legacyNotation = true)`.

## Save and restore

Use the extensions in `com.cortland.kotlinchess` between completed turns.
Snapshots use the SwiftChess dictionary keys, colors, piece values and difficulty levels.

```kotlin
val saved = game.toJson()
val restored = Game.fromJson(saved) ?: error("Invalid saved game")
```

The equivalent map APIs are `game.dictionaryRepresentation` and `Game.fromDictionary(map)`.
Attach a game listener after restoring to handle moves and promotion choices.

## Run the example

Use JDK 11, Android SDK platform 29 and Build Tools 29.0.2 with the included Gradle wrapper.
Set `ANDROID_HOME` or `sdk.dir` in `local.properties`. On Windows, use `gradlew.bat`.

```sh
./gradlew testDebugUnitTest :Example:assembleDebug
./gradlew :Example:installDebug
```

Choose two players, play against the computer, or watch two computers play.
Tap a piece to see its legal destinations. Tap a marked square to move. Tap the selected piece again to deselect it.
To castle, use the available castling button or move the king two squares.
When a pawn reaches the last rank, choose a queen, knight, rook or bishop.
The toolbar menu lets you restart or undo a move. Against the computer, undo
returns to your previous turn, including when the computer is still thinking.
