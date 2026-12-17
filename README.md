# Exploded

A spatial workbench by **Christopher Guerrero** for PICO.

Take apart a jet engine, follow a load across the Golden Gate Bridge, inspect a running PC, solo a bass line, and check a paper's claim against the music you just heard. All five experiences run offline in a native PICO spatial app.

![Turbofan in the PICO emulator](docs/views/jet_engine.png)

## New in 2.5

The [workbench guide](docs/ADDONS.md) covers all ten additions. Start with **Tools → Create model** to pull apart your own files, or try **Learn → Guided repair** to diagnose and reassemble a curated model.

## Watch it work

Open **Jet engine → Parts → Inside** beside **Concentric shafts**. Choose **Rolling bearing → Go deeper**. Press **Assemble** while it runs. The inner race drives the ball cage while the outer ring stays still. Use **Pause** to examine a contact point. Touch **1×** for quarter speed and **0.25×** to return to normal speed.

| Exploded | Assembled |
| --- | --- |
| [![Separated bearing components](docs/views/bearing.png)](docs/views/bearing.png) | [![Bearing in operation](docs/views/bearing_closed.png)](docs/views/bearing_closed.png) |
| [![Fan blades, attachment and disk](docs/views/fan_open.png)](docs/views/fan_open.png) | [![Fan rotor](docs/views/fan_closed.png)](docs/views/fan_closed.png) |

On the bridge, seat the [main cable inside its clamp](docs/views/clamp.png). For the computer, look at the [processor](docs/views/processor.png), [heat sink](docs/views/package.png) and [logic gate](docs/views/gate.png). The teal dots show an illustrative path for air, load, heat or signal transfer. In a static section they guide your eye across the interfaces.

Song detail views start quietly unless music is already running. **Run** plays just that stem. The cursor follows the sixteenth-note clock. Short waveform plots magnify the signal for inspection. The paper uses a slower scan to compare aligned counts, sets and histograms. Reduced motion starts the detail views paused.

## Explore with your hands

In **Explore**, pinch a visible piece and release to open it. Keep pinching components in each new 3D view. At the end of a path the side panel describes the selected element. For example, pinch the **fan**, then the **blade section**, then **camber**.

| Gesture | Result |
| --- | --- |
| Pinch and pull | Detach the piece. Release away from the translucent copy to leave it there. |
| Twist while holding | Rotate the piece independently. With a controller or gaze pointer, pause for half a second before dragging to turn it in place. |
| Bring the piece to its translucent copy | Release when **Release to snap** appears. The piece aligns with the assembled position and resumes its motion. |
| Hold a loose piece still for about a second and release | Snap it home from anywhere. |
| Hold a seated piece still for about a second and release | Go up one level. At the top, select the part for inspection. |
| Drag an empty area of the grid | Turn the assembly. Detail views also support tilt. |

A parent view remembers its pieces while you explore inside them. **Assemble**, **Explode** or the spread slider reapplies the layout at that level. **Reset** clears manual placements and restores the view. **Isolate** centers one piece for turning and zooming. **Show all** restores its neighbors.

**Parts → Inside** and **Go deeper** remain available. Lab, diagnosis, walkthroughs, comparison, tabletop, rebuild challenges and the Tools pull mode retain their dedicated controls. The **Inside** button in Lab opens the current station.

| Subject | Example path | Deepest diagram |
| --- | --- | ---: |
| Jet engine | [Fan → Blade section → Camber](docs/views/depth_blade.png) | 3 |
| Golden Gate Bridge | [Main cables → Parallel strand](docs/views/depth_cable.png) → [Galvanized wire → Zinc coating → Sacrificial action](docs/views/depth_zinc.png) | 4 |
| Computer | [Processor → Execution core → Binary adder → Logic gate → PMOS pull-up → Gate electrode](docs/views/depth_transistor.png) | 5 |
| Song | [Bass line → Harmonic stack → Sine oscillator → Phase](docs/views/depth_bass.png) | 3 |
| Research paper | [Results → Upper tail → Occupied slots → Count starts → Track records → Bass](docs/views/depth_counts.png) | 5 |

All 38 primary components have at least two levels of diagrams. The paths are finite and share mechanisms such as bearings and logic gates. The diagrams emphasize how parts interact. Shapes and dimensions are schematic. The music and paper diagrams use the original score. Use Lab to experiment with edits.

## Experiment in Lab

Choose one of the five subjects in **Explore**, then select **Lab** beside Settings. Lab parameters and edits stay in memory while you switch subjects. **Exit lab** returns to the original exhibit. Restarting the app resets the experiments.

| Experiment | First thing to try |
| --- | --- |
| [Engine test stand](docs/views/lab_engine.png) | Change throttle, bypass ratio and compressor efficiency. Follow both streams. Select **Isolate** and **Next station** for a [close-up of the blade rows](docs/views/lab_rotor.png). Drag vertically to tilt an isolated part. |
| [Moving load](docs/views/lab_bridge.png) | Place the truck at the center, then on the right. Increase its load and compare the two vertical reactions. |
| [Frame profiler](docs/views/lab_computer.png) | Switch from 1440p to 4K. Use **Find bottleneck**, then change the memory channels or asset budget. Isolate the [motherboard](docs/views/lab_board.png) to examine its traces. |
| [Stereo sequencer](docs/views/lab_song.png) | Tap the 64 spatial pads to change the rhythm during playback. Pick a row, set level and pan, or listen to it solo. |
| [Rhythm replication](docs/views/lab_study.png) | Analyze the score you edited. Exclude a track, shift the bass or inspect any bin of the exact distribution over 4,096 alignments. |

The [lab guide](docs/LABS.md) explains what the instruments measure and how to reproduce the experiments.

## Try the five views

Choose a subject in **Explore**. Drag the slider between **Assemble** and **Explode**, then pinch a piece in space or open **Parts**. Click a subject below for a capture from the emulator.

| Subject | Pieces | Try this |
| --- | ---: | --- |
| [Turbofan jet engine](docs/views/jet_engine.png) | 10 | Start **Run** to see the rotors turn. In **Diagnose**, test the concentric shafts and repair the drive. |
| [Golden Gate Bridge](docs/views/golden_gate.png) | 9 | **Assemble** the span. Follow the [load path](docs/views/path.png) from the wheels through the deck, suspenders and main cables to the foundations and anchorages. |
| [Desktop computer](docs/views/computer.png) | 9 | Separate the case, locate memory and graphics, and use **Run** to watch the cooling system. |
| [Song](docs/views/song.png) | 4 | Play *Afterglow*. Choose **Tracks** and solo the bass, then return to **Full mix**. The moving line follows the playback position. |
| [Research paper](docs/views/paper.png) | 6 | Open **Read study** and follow *The space between notes* from its question through its results. Compare the counts to the song grid. |

*Afterglow* is an original four-bar loop at 96 BPM. Its four tracks have 19 note starts per bar, but some start together. Only 13 of 16 time slots have a new note. Sustained sound can still be audible in the other three. The paper is an original teaching example based on that score. The exhibits use built-in content and do not import external models, recordings or PDFs.

**Tools → More models** opens the rest of the original mechanical collection. There are 24 models in total.

## Build and launch

Tested with JDK 21, Android SDK Platform 36, Build Tools 36.0.0, an arm64 PICO emulator on API 36 and the PICO Spatial SDK 6.2.8. Set `ANDROID_HOME` or put `sdk.dir=/path/to/Android/sdk` in a local `local.properties`. Put platform-tools on your PATH. Start the PICO emulator and select it with `ANDROID_SERIAL` if multiple devices are connected.

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.lennie.exploded/.platform.LaunchActivity
```

The first build downloads dependencies. No account or API key is needed to run the exhibits. The optional generation service in [proxy](proxy) stays disconnected when the proxy URL is empty. See [.env.example](.env.example) for build settings. Keep provider keys on the server.

## Verify the build

With Python 3, Node.js 24 and npm installed, run the following from the project root. The first command also assembles the test APK. The last six commands use PICO CLI. Run the add-on check on an offline build because it exercises the instructor. The hand check requires the default PICO 6.3 emulator window with the debug APK. Set ANDROID_SERIAL to the intended emulator when more than one device is connected. Start each on **Explore** with the jet selected and the app freshly launched.

```sh
scripts/check.sh
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.lennie.exploded.test/androidx.test.runner.AndroidJUnitRunner
scripts/workbench-smoke.sh
scripts/lab-smoke.sh
scripts/depth-smoke.sh
scripts/motion-smoke.sh
scripts/hands-smoke.sh
scripts/addons-smoke.sh
```

See the [rebuild audit](docs/AUDIT.md) for results, known limits and the scope of the original prototype.

## Source guide

- [HandAssembly.kt](domain/src/main/kotlin/com/lennie/exploded/domain/HandAssembly.kt) handles grip ownership, orientation and seating. [PartGestures.kt](app/src/main/java/com/lennie/exploded/ui/PartGestures.kt) receives spatial pointer events from PICO.

- [app](app/src/main/java/com/lennie/exploded) contains the spatial scene, Compose panels, state, Room persistence and audio playback.
- [domain](domain/src/main/kotlin/com/lennie/exploded/domain) contains the mesh builders, score and synthesizer, fault scenarios and scene validation.
- [Anatomy.kt](domain/src/main/kotlin/com/lennie/exploded/domain/Anatomy.kt), ComputerSections.kt and ScoreSections.kt define the five component trees. [DetailMeshes.kt](domain/src/main/kotlin/com/lennie/exploded/domain/DetailMeshes.kt) constructs the local frame, mesh bounds and moving guides. Propulsion.kt, BridgeSections.kt, Electronics.kt and SignalDrawings.kt define the assemblies and plots.
- [scripts/exhibits.py](scripts/exhibits.py) and [scripts/gen_curated.py](scripts/gen_curated.py) define the bundled content. Run `python3 scripts/gen_curated.py` to regenerate the curated directory after editing its sources.
- [schema](schema) contains the shared scene format and validation fixtures.

## Credits and licensing

Exploded was created by Christopher Guerrero. The original prototype credits Claude. OpenAI Codex (GPT-6) assisted with this rebuild, including implementation, test development and emulator verification. The corrected MIT attribution appears in [LICENSE-MIT](LICENSE-MIT). The rebuild uses the repository's [Apache 2.0 license](LICENSE). Third-party dependencies retain their own licenses.
