# Phase 4 gameplay

## Running the game

Build the offline variant with `.\gradlew.bat -Ppreview test assembleDebug`. Select Level 1 and tap anywhere on the highlighted vertical arrow. The horizontal arrow can then exit. An early tap on the horizontal arrow costs one life and marks its first blocker in orange. A miss, drag or cancelled press costs nothing. Undo restores the most recently cleared arrow. Restart from Pause resets the level, remaining arrows and lives. Completing a level or losing the last life offers replay or return to Levels.

The full app and the `-Ppreview -PfilamentPreview` variant use Filament. The offline preview uses OpenGL ES. Both use the same picking, move authorization, pose generation and completion protocol. See RENDERING.md for the build matrix and separate inspection activity.

## Input and session ownership

- Gameplay.kt owns a navigation-entry GameModel and a stable BoardScene. The viewport and pointer layer share exact pixel bounds. The instruction area is excluded from the touch area. Landscape uses side controls. Touch slop and hit tolerance are separate.
- BoardPicker projects each actual triangle through the renderer's orthographic camera. X maps to screen right and positive camera up maps to decreasing screen Y. Barycentric interpolation of eye depth resolves crossing layers. Testing projected triangles is equivalent to parallel orthographic rays. Face hits take precedence over nearest-edge forgiveness. A 13 dp edge allowance rejects near-ties within 12 percent of that allowance. Removed IDs are excluded. Projection is cached and rebuilt when viewport size changes.
- Compose pointerInput accepts a single down and a matching release on the same arrow. Moving beyond Android touch slop, additional fingers, consumption, cancellation, resizing and losing lifecycle ownership cancel the press. Accessibility actions use the same selection function.
- PlayController is a main-thread, single-writer wrapper around PuzzleSession. Only PuzzleSession.select authorizes a move. Input is locked for both feedback paths. Unknown IDs, duplicate presses, stale callbacks and early completion do not mutate the engine. A blocked move emits INVALID exactly once. The three-life default comes from GameConfiguration. A blocked tap spends one life, undo never refunds lives and hints are free.
- The HUD reads remaining arrows from the session, lives from the controller and level from the navigation argument. The first Level 1 move is guided by the engine hint. It remains possible to try the blocked arrow. The hint control highlights the engine-selected exit.

## Animation and rendering

The engine remains MOVING until a terminal render submission. Each Action wraps its original Escape identity or describes blocked feedback. Elapsed time comes from Compose frame timestamps. Steps cap at 80 ms to preserve visibility after a stall. Escape duration ranges from 520 to 1100 ms based on path length. Invalid feedback lasts 340 ms. The HUD observes structural changes separately from per-frame progress.

Geometry3D records the centre of each cross-section. ArrowMotion measures cumulative distances over those samples, including rounded bends. The tail advances along that polyline, the head continues on its final tangent and spent sections collapse at the tail. Smooth easing, a small vertical lift and a late profile contraction make the exit readable. Shadows follow the changed vertices. Invalid moves use a damped lateral shake, a red rejection color and an orange blocker pulse. No particle or sound assets are required.

The game keeps individual arrow buffers instead of the inspection gallery's static material batches. GLES streams only changing vertices, reuses indices and updates colors via uniforms. LiveArrow supplies per-entity Filament position streams, shared shader code, individual material parameters and layer masks. Playback posts terminal submissions to the main thread. GLES acknowledgement follows draw submission and Filament follows endFrame. This is not a hardware scanout fence. The controller checks action identity, elapsed time and lifecycle state, then commits exactly once. Only confirmed history hides a part. Undo restores its original geometry and appearance.

## Interruption and restoration

Pause or backgrounding stops the clock and invalidates the current press. A surviving ViewModel resumes from its last fraction. An Android saved-state restoration replays committed IDs in order through the engine, restores lives and pause state, and discards uncommitted motion. Invalid replay never replaces a valid session. Restart cancels a pending escape and creates a fresh session. An old callback cannot commit its replacement. Returning to Levels ends the board session. Launching a new task starts at Levels. Permanent level progression is outside this phase.

## Validation

36 JVM tests passed, including 10 interaction tests. They cover projected shafts, bends, tips, near-ties, foreground depth, removal, cancellation, invalid input, rapid tapping, hint and tutorial behavior, undo, lives, stale completion, replay, path sampling, lifecycle interruption and every solver sequence across all 15 levels. Android checks used the same emulator at 1344 × 2992 / 480 dpi and 720 × 1280 / 320 dpi, including landscape. Tested tap, drag cancellation, blocked feedback, multiple taps, hint, undo, pause and resume, out of lives, completion, rotation during a move, background return, and restoring a background-killed task. Returning through a fresh launcher task opened Levels.

SurfaceFlinger presentation timestamps from the GLES SurfaceView during two Level 15 winding escapes at native resolution showed 44 frames at 52.5 FPS and 41 frames at 56.9 FPS. The 95th percentile intervals were 32.1 and 32.0 ms. These are short emulator samples. The static inspection benchmark from Phase 3 does not measure interactive performance. Profile the native paths on mid-range hardware before setting release targets.

Filament Kotlin compiled against the local 1.60.0 Java API verification jar. The real Android AARs for filament-android and gltfio-android were unavailable offline. Filament JNI rendering, material bindings, dynamic shadows and frame pacing need device validation. The JVM test suite and installed APK use the GLES preview configuration.

## Phase 5

Use Feedback and Cue to connect audio and user-selectable haptics. The current sink requests Android haptic feedback for press outcomes and hints, respecting device settings. Use PlayControls for hint, pause, restart and undo integrations. Persist progression only on the confirmed CLEARED event. Keep any future reward or save side effects idempotent. Preserve the existing terminal action check when adding effects. Profile the changing vertex stream and measure sustained refresh and thermals on physical devices before increasing visual complexity.
