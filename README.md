# KotlinChess

KotlinChess is a chess engine for Android, Kotlin/JVM and Kotlin/JS with an Android example app based on
[SwiftChess 1.1.2](https://github.com/SteveBarnegren/SwiftChess/tree/99dd6adbcd66c0c538d19a606a6470e7a6afefc1).

## Install KotlinChess 1.3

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
    implementation("com.github.Cortlandd:KotlinChess:1.3")
}
```

You can also download [KotlinChess-1.3-maven.zip](https://github.com/Cortlandd/KotlinChess/releases/download/1.3/KotlinChess-1.3-maven.zip)
and extract it into a folder named `kotlinchess-repo` next to `settings.gradle.kts`.
Use `maven { url = uri("kotlinchess-repo") }` in place of JitPack and keep the
same dependency. This includes the metadata Gradle needs to resolve Gson and coroutines.

## KotlinChess 1.3

### Moves, history and notation

```kotlin
import com.cortland.kotlinchess.*
import com.cortland.kotlinchess.BoardLocation.GridPosition.*

fun replay(): String {
    val game = Game.fromPgn("1. e4 e5 2. Nf3 Nc6 3. Bc4 Nf6 *")
    val white = game.currentPlayer as Human
    white.movePiece(BoardLocation(e1), BoardLocation(g1))
    check(game.sanMoves.last() == "O-O")
    game.undo()
    game.redo()
    val position = Game.fromFen(game.toFen())
    check(position.toFen() == game.toFen())
    game.playSan("Bc5")
    return game.toPgn(mapOf("Event" to "Example"))
}
```

- Castling and en passant both use `movePiece`. The original `performCastleMove` still works.
  Pass a third argument such as `Piece.PieceType.knight` to choose a promotion directly.
- `game.san(from, to)` previews a legal move. `game.playSan("Nf3")` plays a move for the
  current human player. Illegal or ambiguous notation throws `IllegalArgumentException`.
- FEN stores one position, including turn, castling rights, en passant target and clocks.
  `Game.fromFen(fen, white, black)` accepts custom players. PGN imports one game with
  human players and retains tags and the main line. Comments, annotations and variations
  are skipped. PGN export includes SetUp and FEN for custom starts.
- `undo()` and `redo()` return whether they moved one ply. Moving after undo clears redo.
  Refresh your view in `gameDidRestorePosition`. Snapshots now include the move history,
  redo branch and clocks. Older SwiftChess snapshots start a new history at the saved position.
- Handle `Game.State.Draw` in exhaustive state checks and `gameEndedInDraw` in a listener.
  `currentPlayer` is the side to move even for terminal positions. Read the winner from
  `Game.State.Won`. Recompile clients when updating from 1.2.

### Draws and computer play

Check `game.claimableDraws` after a move and call `game.claimDraw()` for a threefold
repetition or 50 moves by both sides without a pawn move or capture. Claims apply to
the current position. Fivefold repetition and 75 moves are automatic, with checkmate
taking precedence. The engine also detects bare kings, one bishop or knight against
a king, and bishops confined to a single square color. See the
[FIDE draw rules](https://handbook.fide.com/chapter/E012023).

After the opening book, easy, medium and hard search one, two and three plies respectively.
The engine uses minimax with alpha-beta pruning and the SwiftChess board raters for
move ordering. On Android use `makeMoveAsync()` to keep the UI responsive.

### Kotlin Multiplatform

Download [KotlinChess-1.3-kmp.zip](https://github.com/Cortlandd/KotlinChess/releases/download/1.3/KotlinChess-1.3-kmp.zip)
and extract it into a folder named `kotlinchess-repo` next to `settings.gradle.kts`.
Add `maven { url = uri("kotlinchess-repo") }` alongside Maven Central and use
`implementation("com.github.Cortlandd:kotlinchess-core:1.3")` in `commonMain.dependencies`.

The separate [multiplatform build](multiplatform/build.gradle.kts) shares the Android
engine source and tests with Kotlin/JVM and Kotlin/JS IR. Use JDK 17, Gradle 8.10.2
and Node 22 with npm on your PATH.

```sh
gradle -p multiplatform allTests publishToMavenLocal
```

For local builds, use `mavenLocal()` with the same dependency. Board drawables are Android resources.
Gson JSON helpers are available on Android and JVM. Dictionary snapshots, SAN, FEN
and PGN work on all three targets. For a plain JVM without a Main dispatcher, use
`makeMoveSync()` on a worker thread.

### Release workflow

[GitHub Actions](.github/workflows/build.yml) tests pushes and pull requests and
packages local Maven repositories for Android and Kotlin Multiplatform. To release,
maintainers update `version.txt`, commit the changes and push a numeric tag matching
that file. After both jobs pass, the workflow publishes a GitHub release with the
Android library, sources, Maven archives and SHA-256 checksums.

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
In 1.3 the toolbar menu lets you restart, undo, redo or claim an available draw.
Against the computer, undo
returns to your previous turn, including when the computer is still thinking.
