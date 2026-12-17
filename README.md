# KotlinChess

[![License](https://img.shields.io/cocoapods/l/SwiftChess.svg?style=flat)](http://github.com/Cortlandd/KotlinChess)

KotlinChess is an Android chess engine and example app based on
[SwiftChess 1.1.2](https://github.com/SteveBarnegren/SwiftChess/tree/99dd6adbcd66c0c538d19a606a6470e7a6afefc1).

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

## Installation
```kotlin
allprojects {
  repositories {
    maven { url 'https://jitpack.io' }
  }
}
```

```kotlin
dependencies {
  implementation 'com.github.Cortlandd:KotlinChess:1.1'
}
```
