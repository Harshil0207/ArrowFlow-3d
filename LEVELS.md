See [Difficulty curve](DIFFICULTY.md) for current levels, scores and validation.

See [Free paths](FREEPATH.md) for current campaign revisions. This Phase 5 guide describes the original catalogue.

# ArrowFlow 3D · Phase 5

## Campaign

Edit app/src/main/resources/arrowflow/campaign.af. Each pipe-delimited line gives a stable slot, a title, the pitch in board units and rows separated by slashes. A dot reserves an empty tile. Trailing spaces are unnecessary. The longest row sets the width. The first slot reuses the existing two-arrow tutorial. The other 99 diagrams are individually set by hand. No random generator runs when a player opens a level.

Layout in data/Campaign.kt expands each symbol into an ordered integer path. In each group the four symbols mean right, down, left and up, respectively.

| Symbols | Path |
| --- | --- |
| rdlu | Straight |
| RDLU | Elbow |
| eswn | Hook |
| ESWN | Step |
| >v<^ | Switchback |
| 6248 | Coil |
| abcf | Corner |
| ABCF | Six bends |
| JKMT | Bridge across two tiles at pitch 5. Leave the tail tile empty. |

Use the graph to plan bottlenecks. For instance, Level 9 has a shared central gate, Level 69 has one initial move and Level 100 opens at arrow 6 and links opposing vertical channels. Paths share reusable shapes. Difficulty is based on the entire arrangement. The campaign uses a single layer for unambiguous touch targets.

Campaign reads the index once, checks ordered IDs, expands levels on demand, validates them with ArrowEngine.inspect and retains the 24 most recently used definitions. LevelRepository.find and byId return null for unknown keys. The route loads on Dispatchers.IO. Invalid data fails before a board reaches GameModel. The same GameLevel feeds PlayController, SceneAdapter, touch picking and the existing renderer.

## Interchange

The levels directory holds the 100 expanded, portable UTF-8 AF1 snapshots and campaign-report.tsv. Use LevelCodec.encode and decode to exchange a LevelDefinition. Example from flow-1.af1 follows.

```
AF1|flow-1|1|First exit|BEGINNER|CLEAR_ALL|
10,6,1
2,1
1|RIGHT|0,3,0;2,3,0
2|UP|5,5,0;5,1,0
```

The header contains version, ID, positive number, title, assigned difficulty, objective and optional signed Long seed. Titles exclude pipes and control characters. Dimensions are width, height and depth. Line three gives a full sequence of arrow IDs. The remaining rows give an ID, direction and ordered tail-to-tip xyz triples. Coordinates start at zero and increase right, down and toward FRONT. Only resting arrows belong in a definition. The codec checks every supplied solution against the dependency graph, allowing alternative legal orders.

## Validation and scoring

ArrowEngine already checks collisions, intersections, escape rays and cycles. LevelAnalysis uses that same graph and solver order. A waiting arrow has depth one plus the greatest depth of its blockers. A free arrow has depth one. Removing arrows only deletes constraints. Every solution therefore has exactly N moves. LevelRules limits count, depth, path length, bends, initial choices and the minimum number blocked. Defaults reject boards with no dependencies.

For N arrows, M minimum moves, D longest dependency chain, E directed blocker edges, C initial choices, T total turns and L total Manhattan length, the heuristic score is

```
1.2 N + 0.8 M + 1.6 D + 10 E / max(1, N(N-1)) + 5 (1-C/N) + 0.23 T + 0.025 L
```

| Campaign | Group | Score lower bound for automatic estimate | Mean score |
| --- | --- | ---: | ---: |
| 1–10 | Beginner | 0 | 17.8 |
| 11–20 | Easy | 20 | 25.6 |
| 21–35 | Normal | 30 | 36.4 |
| 36–50 | Intermediate | 44 | 53.9 |
| 51–70 | Hard | 62 | 76.7 |
| 71–90 | Expert | 90 | 116.9 |
| 91–100 | Master | 150 | 182.3 |

The assigned bands follow the campaign slots. Estimates disagree on 14 boards. Use the report for playtesting and calibration. These weights have no human timing data behind them.

## Seeded authoring

```kotlin
val spec = GenerationSpec(seed = 42L, width = 20, height = 26,
    count = 12, length = 3..10, turns = 0..3, depth = 3..12)
val study = SeededGenerator.generate(spec)
val export = study?.let(LevelCodec::encode)
```

Run off the UI thread. The generator apportions exact direction quotas by largest remainder, shuffles with java.util.Random and traces paths backward from candidate tips. Each new segment turns onto a perpendicular axis. For each arrow it considers up to 120 trials, ranking up to five valid candidates by depth, blockers and initial choices. It checks partial graphs, then applies all final rules and the solver. Invalid parameters throw. Exhausted search returns null and never publishes an unchecked board. Generation is bounded to 256 arrows and is intended for offline authoring. Full graph checks per candidate make large dense searches expensive. Preserve the full spec and generator revision for regeneration or save AF1 for an exact snapshot. Generated IDs include seed, number and a geometry-derived UUID.

## Progress and Phase 6

CampaignProgress uses one best record per cleared slot in a contiguous prefix. The next slot is the prefix length plus one, capped at 100. Replay never reduces progress. Fewer mistakes wins, followed by fewer hints and fewer undos. GameModel keeps attempt counters in SavedStateHandle and resets them on restart. After the last confirmed escape, FlowModel writes through CampaignStore in the activity ViewModel scope. Preferences DataStore serializes concurrent updates to campaign / records_v1. A repeated clear is safe. The previous Room interface and theme store remain separate. There is no import of old fixture progress.

The grid highlights and scrolls to the latest unlock on launch. Earlier levels are replayable. Next replaces the current board route, while Back returns to Levels. A cold launch resumes at the unlocked slot, without automatically playing it. In-flight moves are never persisted as clears. Keep slots stable across updates. Before extending the campaign beyond 100, update the catalog count, progress cap and grouping together. New objectives need a new validation and scoring policy. Generated studies should use separate progression keys.

## Debugging and verification

The debug-only InspectionActivity supports the following commands for the preview APK. For full debug use dev.arrowflow as the package before the slash.

```
adb shell am start -n dev.arrowflow.preview/dev.arrowflow.renderer.InspectionActivity --ei campaign 100
adb shell am start -n dev.arrowflow.preview/dev.arrowflow.renderer.InspectionActivity --el seed 42
```

Previous and Next highlight the selected step on the original board. The list gives initial blockers and the solution sequence. Debug inspection never awards progress.

Run the following from PowerShell. Copy exports only after tests pass.

```powershell
.\gradlew.bat -Ppreview test assembleDebug
Copy-Item app/build/verified/*.af1 levels/
Copy-Item app/build/campaign-report.tsv levels/
```

The preview build passed all 44 JVM tests. CampaignTest checks distinct boards, cache lookup, codec round trips, solver agreement and all 1,954 committed escapes. AuthoringTest covers ten repeatable seeds, weighted directions, dimensions, invalid solutions, impossible constraints and the difficulty curve. ProgressTest reopens a real temporary DataStore and exercises concurrent replay, bests and the final cap. A 256-arrow chain with 32,640 blocker edges took 14.39 ms median for seven host JVM validations in one run. This measures graph analysis, excluding rendering and generation.

Emulator checks covered the selector, Level 1 completion, Next, a cold restart and inspection of campaign and generated boards. The preview uses GLES. The Filament Kotlin path compiled against the local Java API only. Offline builds lack the KSP and Hilt plugins and native Filament packages. Verify the full build and device performance before release.
