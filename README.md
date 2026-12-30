# ArrowFlow 3D

An offline Android puzzle game built with Kotlin and Jetpack Compose. Each board is a maze of winding arrows. Find a clear exit, send an arrow off the screen, and use the space it leaves to free the next one.

| Home | Puzzle board | Rewards |
| :---: | :---: | :---: |
| <img src="milestones/phase18home.png" alt="Home screen with chapter progress and level selection" width="230"> | <img src="milestones/woven29.png" alt="Level 29 with winding arrow paths" width="230"> | <img src="milestones/weekly18.png" alt="Weekly missions and reward progress" width="230"> |

## How to play

1. Start a Classic level and follow an arrowhead in a straight line toward the edge of the board.
2. If another path crosses that line, clear the blocking arrow first. Tap anywhere on a free arrow to send it out.
3. Clear the board before you lose all three hearts. A blocked move costs one heart unless a shield protects you. Retrying starts you with three fresh hearts.

Pinch to zoom on dense boards. Use **Ruler** to see exit lanes, **Hint** to highlight a safe move, or **Undo** to bring back the last cleared path.

## What to explore

- **Classic** has 100 levels per chapter. Clear Level 100 to unlock the next chapter.
- **Zen** gives you unlimited lives. **Time Attack** adds a countdown. **Survival** carries your remaining hearts into the next puzzle.
- **Daily** offers 10 puzzles with different objectives. Open **Daily → Seasonal events** for three monthly puzzles and a weekend perfect-run challenge. Events follow UTC.
- **Rewards** tracks daily gifts, weekly missions and achievements. Spend earned coins on hints, erasers, shields and revives.
- **Settings** lets you adjust graphics, sound effects, haptic feedback and motion independently.

### Special arrows in Classic

| First level | Mechanic | How it works |
| ---: | --- | --- |
| 15 | Lock and key | Clear the solid gold arrow to unlock the ringed one. |
| 25 | Ice | Clear both cyan neighbours to thaw the frozen arrow. |
| 35 | Double exit | Tap the end you want to use. Each direction has its own exit lane. |
| 50 | Linked pair | Both violet arrows need clear exits. They leave together. |
| 65 | Rotation | The pink arrow can reverse on alternate moves when its opposite exit is clear. |
| 80 | Portal | The orange arrow jumps past blockers through paired rings. |
| 100 | Master puzzles | Several mechanics appear on the same board. |

## Optional rewarded ads

Players can watch an ad for a hint or for one heart after losing a Classic puzzle. Free retries remain available offline. Debug builds use Google sample ads. See [AdMob setup and testing](ADMOB.md).

## Run the app

Use Android Studio with **JDK 21**, Android SDK Platform **36**, and Build Tools **36.0.0**. The game runs on Android **8.0 (API 26)** or newer. The Gradle wrapper is included. The first sync needs internet access to download dependencies.

```sh
git clone https://github.com/Harshil0207/ArrowFlow-3d.git
cd ArrowFlow-3d
```

Open the cloned folder in Android Studio, let Gradle sync, select an emulator or a connected Android phone, and run the **app** configuration. No backend, account or release signing key is required for the debug build.

For a command-line build, set `ANDROID_HOME` to your Android SDK directory or configure `sdk.dir` in an untracked `local.properties` file. Run these commands from the project root.

| Task | Windows PowerShell | macOS or Linux |
| --- | --- | --- |
| Build a debug APK | `.\gradlew.bat :app:assembleDebug` | `./gradlew :app:assembleDebug` |
| Install on a connected device | `.\gradlew.bat :app:installDebug` | `./gradlew :app:installDebug` |
| Run unit tests | `.\gradlew.bat :app:testDebugUnitTest` | `./gradlew :app:testDebugUnitTest` |
| Run tests, lint, release build and coverage | `.\gradlew.bat -Pcoverage :app:qaHost` | `./gradlew -Pcoverage :app:qaHost` |
| Run device tests | `.\gradlew.bat -Pqa :app:qaDevice` | `./gradlew -Pqa :app:qaDevice` |

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. Device tests use the separate `dev.arrowflow.qa` package to keep test data away from your game progress. Run the regular debug build again after QA if you want the playable APK at that path.

## Where to find the code

Start with [MainActivity.kt](app/src/main/java/dev/arrowflow/app/MainActivity.kt) for navigation. During gameplay, [PlayController](app/src/main/java/dev/arrowflow/feature/PlayController.kt) passes a selection to [PuzzleSession](app/src/main/java/dev/arrowflow/engine/PuzzleSession.kt). The session checks blockers, and a successful escape is committed after the renderer presents the final animation frame.

| Folder | Responsibility |
| --- | --- |
| [domain](app/src/main/java/dev/arrowflow/domain) | Level definitions, attempts, rewards, missions and event calendars |
| [engine](app/src/main/java/dev/arrowflow/engine) | Collision checks, dependency graphs, solver and puzzle generation |
| [feature](app/src/main/java/dev/arrowflow/feature) | Compose screens, gameplay state, controls and feedback |
| [input](app/src/main/java/dev/arrowflow/input) and [renderer](app/src/main/java/dev/arrowflow/renderer) | Touch selection, board drawing and escape animations |
| [data](app/src/main/java/dev/arrowflow/data) | Campaign loading, local progress and preferences |
| [Unit tests](app/src/test) and [device tests](app/src/qaTest) | Game rules, persistence, navigation and UI checks |

See the [Android QA workflow](.github/workflows/android-qa.yml) for the automated build and emulator configuration. Keep signing credentials, local SDK paths and generated APKs out of Git.
