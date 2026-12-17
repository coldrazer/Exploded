# Exploded audit

## Version 2.5.1 • Integrated workbench

Reviewed 17 December 2026. The audit covered the [ten additions](ADDONS.md) from `de046da` through `8b59bea`, their interaction with existing controls, the optional Worker and the packaged Android app. Version code 9 keeps the existing application ID and supports an in-place upgrade from 2.5.0.

### Standards

The review found six issues. The highest priority was keeping personal imports out of Android backups.

| Area | Resolution |
| --- | --- |
| Local file privacy | Exclude internal and external import folders in legacy backup, cloud backup and device transfer. Check the compiled policies in both APKs. Existing backups are unchanged. |
| Canceled gestures | Ignore canceled releases and unknown part IDs before dispatch. A canceled pointer no longer selects a Studio clip or counts as an Academy miss. |
| Frame accuracy | Step through integer indices. The previous float accumulation displayed the wrong index at step 44. Verify every frame in both directions, including wraparound. |
| Picker lifetime | Accept only the current request, invalidate it on navigation or replacement and remove invalid picker copies. |
| Playback lifetime | Use a single song playback decision for the dock and player. Stop solo playback, fault audio, narration and Studio previews on backgrounding. Release the manual transport when leaving its controls. |
| Lens sample count | Render 48 samples for the one-millisecond reference at 48 kHz. |

### Spec

The [workbench guide](ADDONS.md) review identified eight issues. The local file and frame accuracy issues above also affected the stated behavior.

| User action | Resolution |
| --- | --- |
| Return from a detail and ask Instructor | Retain the last opened component. Constrain text to the Worker contract and use offline notes on a failed request. |
| Ask Instructor to show the paper in motion | Start the paper's visual sequence. The paper has no mechanical driver. |
| Scrub the bridge, jet or song | Cover the truck's full return trip and both complete spool cycles. Match the song cursor to a 96 BPM bar. |
| Measure a detailed component | Accumulate local bounds from the same mesh vertices the renderer uploads. Account for offset centers in clearance calculations. Mark coincident centers explicitly. |
| Unseat a repaired part before answering | Require reseating before an award. The 60-second test uses a monotonic clock. The deadline and the millisecond before it are tested separately. |
| Audition a WAV interval | Play only the selected PCM frames, eliminating asynchronous seek and stop races. The waveform and preview use the same frame boundaries. |

The import review also corrected triangle winding under mirrored glTF parents, enforced declared buffer bounds, rejected incomplete PCM frames and bounded PDF preview concatenation.

### Verification

[Integration tests](../app/src/test/java/com/lennie/exploded/state/IntegrationAuditTest.kt) exercise switching tools on all five subjects. Six test cases were first run against the unpatched logic and failed. All passed after correction. The [import tests](../app/src/test/java/com/lennie/exploded/state/ImportTest.kt) cover embedded glTF, GLB, transformed meshes, malformed data, WAV samples, paper roles and local lists.

The [quality checks](../scripts/check.sh) passed, including fixture regeneration, offline evaluation, Kotlin style, TypeScript, Android lint, compilation and source checks. The app tests also passed on the release variant. Both lint reports were clean. npm audit reported zero known vulnerabilities in the installed Worker dependency tree. Gradle emitted an Android SDK metadata version warning.

Both arm64 APKs passed ZIP integrity checks. The debug APK passed v2 signature verification and matched the installed package by SHA-256 (`d142ac7074fcfc8b5ab3b736a95636895a86f3bbfe5d7a8e7bfacf01a6eb8708`). The release APK is unsigned. The packaged manifests retained the original app-scoped receiver, network and network-state permissions. Cleartext traffic remains disabled.

| Suite | Passed |
| --- | ---: |
| Domain JVM | 216 |
| App JVM | 113 |
| Worker | 149 |
| Android instrumentation | 14 |
| Total, counting each app test once | 492 |

The [Studio instrumentation tests](../app/src/androidTest/java/com/lennie/exploded/data/StudioDeviceTest.kt) exercise backup policies, transparent photo pixels and PDF text extraction. On the emulator, the default PICO font embedded null character mappings for some letters in the generated test PDF. A second PDF reader confirmed the incomplete text. The fixture now uses a searchable monospace font and includes a page without text. PDFs need a usable text layer for heading detection.

### PICO emulator

The PICO 6.3.2 emulator on Android API 36 ran [motion and deep navigation](../scripts/motion-smoke.sh), [all five labs](../scripts/lab-smoke.sh) and [workbench repair](../scripts/workbench-smoke.sh) in one app process. The first baseline attempt lost the Go deeper control. The complete 2.5.1 run passed all 131 actions with zero part failures at renderer checkpoints. Across 87 memory samples, Android reported proportional set size between 143.2 and 168.6 MiB.

On fresh launches, the [gesture walkthrough](../scripts/hands-smoke.sh) verified opening two levels, moving up, pulling, turning and snapping. The new [add-on walkthrough](../scripts/addons-smoke.sh) passed 42 actions and captured 11 checkpoints, covering all ten additions without replacing a saved tray or earning a badge. A separate Studio pass rejected a malformed GLB and opened a two-part GLB and eight-window WAV. Both rendered with zero failed parts. The automation exercises semantic actions and simulated inputs. It cannot establish physical tracking quality.

### Remaining limits

Physical headset reach, dual-hand accuracy, audio quality, frame timing and thermal behavior need hardware validation. Instructor was verified offline and with a fake provider. Live Worker, speech recognition, TTS, release signing and distribution were outside this run. The field diagrams and failure models are educational approximations. Imported PDFs have no OCR and photo relief represents brightness.

## Version 2.4.0 • Direct manipulation

Reviewed 17 December 2026 against the 2.3.0 checkpoint `bbbae15`. The review covered input routing, positioning, nested navigation, animation, model loading, recovery, persistence, package contents, build configuration and the optional Worker. The five exhibits run offline.

### Findings resolved

| Area | Observed risk | Change and verification |
| --- | --- | --- |
| Picking | A box spanning the bridge towers could capture a pinch through the gap. | Use mesh collision for open bridge spans, the jet housing and the computer cover. Simple shapes remain on small parts to make targeting easier. |
| Movement | The narrowest dimension of the volume scaled horizontal pointer movement incorrectly. | Measure the view width, then invert the rig’s rotation and scale. Check yaw, tilt and wrist rotation together. |
| Reassembly | A round trip ending at exactly zero displacement could leave a piece loose. | Remember whether the hand moved at any point. Check direct depth, projected ray distance and the stationary recovery gesture. |
| Animation | A separated part could keep moving with its mechanism, or a guide could remain behind. | Hold the displayed pose, anchor guides to the resulting position, fit to the authored layout and resume the current motion phase on snap. |
| Gesture conflicts | A second pointer, delayed release or mode change could affect another part. | Bind each pointer at press, reject duplicate ownership, cancel stale grips and check the active scene before navigating. Keep dedicated interactions in guided activities. |
| Resources | Creating an exact collider left an unused fallback shape. | Close unused and partially built shapes. Ghosts share meshes, have no collider and are destroyed with the model. |
| Installation identity | Android backup rules did not separate the optional Worker's install token from portable preferences. | Move the token into excluded private preferences. Check migration, replacement and removal on Android. Older backups are unchanged. |

### Automated checks

[HandsTest](../app/src/test/java/com/lennie/exploded/state/HandsTest.kt) traverses 5 roots plus 295 detail scenes. It simulates a pull, release, return and pinch on each of 923 selectable components, including 628 terminal elements. It also checks conflicting hands, cancellation, stale events, invalid tracking samples, reduced motion, wrist transforms and snapping during playback. This traversal exercises the state and geometry code. It does not measure real tracking accuracy.

[The quality gates](../scripts/check.sh) cover regenerated assets and fixtures, the offline evaluation self-test, TypeScript, Kotlin style, lint, JVM and Worker tests, and source checks. Both Android variants compiled and lint reported no issues. The build tools emitted an SDK metadata version warning. The release dependency graph resolved, and npm audit reported zero known vulnerabilities in the local Worker dependency tree. This was a local review without live provider calls or a production penetration test.

The debug and unsigned release APKs passed ZIP integrity checks. The packages target API 35 on arm64. Their manifests request network access, network state and an app-scoped receiver permission. Cleartext traffic is disabled. The gesture handler uses spatial events and debug logs record component IDs and actions without hand coordinates. Neither package contained a signing keystore, private key file or environment file.

### Emulator checks

The checks passed 462 tests in total. There were 216 domain tests, 86 Android app JVM tests, 149 Worker tests and 11 Android instrumentation tests, including the preferences upgrade. The debug APK matched the installed package by SHA-256 and passed APK Signature Scheme v2 verification.

```text
6a2a7662f69a277d19add0bea97b763962bde63feecfefd1c230ca6947c6939a  Exploded-2.4.0-debug.apk
```

On the PICO 6.3.2 arm64 emulator running API 36, the 2.4.0 regression run covered the following workflows in one app process.

| Walkthrough | Successful actions | Captures |
| --- | ---: | ---: |
| [Mechanisms, assembly, deep navigation, isolation and zoom](../scripts/motion-smoke.sh) | 56 | 20 |
| [Five interactive labs](../scripts/lab-smoke.sh) | 45 | 7 |
| [Assembly, load path, music, study and repair](../scripts/workbench-smoke.sh) | 30 | 5 |

PICO CLI reported three UI snapshot failures. Each step succeeded on retry. The renderer reported zero failed parts at the checkpoints. The process survived the 131 actions with no observed crash or ANR. Across 88 Android memory samples, proportional set size ranged from 140.8 to 169.4 MiB. Android's frame statistics reported no frames for this spatial renderer, so there is no headset frame-rate estimate.

The extended run started before the final resource cleanup, guide anchoring and preference migration changes. After those changes, the final signed debug build passed the [spatial pointer walkthrough](../scripts/hands-smoke.sh). A controller ray opened the fan and blade section, returned one level and detached, turned and seated the blades. A separate simulated eye-hand pinch opened the fan. Dragging the blades to their projected seat also triggered a snap. The final build then reloaded all five subjects and returned to the jet engine with zero reported part failures. The script explicitly selects the input AVD because PICO CLI can default to a different running emulator than adb.

### Remaining limits

Physical headset testing is still needed for near-hand reach, wrist orientation, tracking loss, simultaneous two-hand use, sustained frame timing and thermal behavior. Large assemblies can obscure small internal pieces. Move an outer piece aside or orbit the grid before picking an internal target. Free placement is bounded and has no physical collision solver. Snapping aligns a part to its authored seat. The review used a local debug signature and an offline build. Live Worker operation, release signing and distribution remain unverified.

## Version 2.0.0 • Rebuild

Reviewed 17 December 2026. The starting point was the local 1.1.0 prototype. The GitHub repository contained a README and license. The rebuild retains the scene format, validators, persistence, mechanical library and optional generation service. It replaces the main spatial workspace and changes how models load, render and respond to selection.

## Findings and changes

| Finding | Change | Evidence |
| --- | --- | --- |
| Launching the original jet blocked input. The emulator reported an ANR and 599 skipped frames. Its main thread was in native cone creation. | Batch repeated geometry into meshes, defer unused label geometry and yield between uploads. | Time from first app log to jet load was 14.16 s in the baseline run. Two subsequent runs logged 1.80 s and 0.85 s. These are single emulator observations with different cache states. |
| Switching to the LLM during development raised a closed-material exception. | Keep shared materials alive across scene changes and clear obsolete mesh references on disposal. | The smoke run visited all five scenes and returned to the engine without restarting the process. |
| A slow previous load or quiz could overwrite the newly selected subject. | Cancel obsolete work and scope state updates to the active selection. | JVM regression tests cover switching and stale results. |
| The prototype put onboarding in front of the model and exposed unavailable online actions. | Open directly on five choices, keep the model in view and gate generation controls on configuration. | [Explore view](views/jet_engine.png) captured with no proxy configured. |
| Checks regenerated tracked files in place. The shipping script removed the installed package and defaulted to publishing. | Compare generated content in a temporary directory, install updates in place and require an explicit publish flag. | Local checks completed. The release and publishing path was not exercised. |
| The supplied wrapper JAR differed from the standard Gradle 8.13 wrapper. | Use the official wrapper and pin the distribution checksum in the wrapper properties. | The wrapper built the app and test APKs. The difference alone does not establish tampering. |

## Verification

| Check | Result |
| --- | --- |
| Domain JVM tests | 206 passed |
| App JVM tests | 76 passed |
| Worker tests | 148 passed |
| Instrumented database tests on PICO | 10 passed, including the updated count and featured library checks |
| Other checks | Kotlin style, Android lint, generated content comparison, TypeScript typecheck, offline evaluation self-test and debug APK signature passed |
| Spatial smoke test | 35 parts across five subjects, zero failed part loads. Exercised assembly, token tracing, computer motion, bass solo, full mix, study navigation and jet diagnosis. |

The [smoke script](../scripts/workbench-smoke.sh) checks semantic click responses, renderer logs and process continuity. The [captures](views) are spatial screenshots from the emulator. Playback was checked through Android audio state and the moving sequencer. Sound quality, hand targeting and comfort still need a physical headset pass.

## Boundaries

- The debug APK is for evaluation. Release signing, distribution and hackathon submission were outside this run.
- The optional Worker was tested locally. Before deploying, check provider model availability, pricing and quota enforcement. Its key-value counters can lag under concurrent requests. No live provider call was needed for these five scenes.
- The PC and engine are instructional diagrams. The fault diagnosis is a simulation. The paper is a worked example of counting note starts in the bundled score, with no claim of peer review.

## Version 2.1 lab verification

The [lab guide](LABS.md) covers the five new experiments. The additional automated tests exercise both spool work balances across 1,024 control combinations, out-of-range cycle behavior, frame bottlenecks, causal attention, temperature, stereo gains, dense and silent patterns, the exact phase distribution, station mapping and shared score state. A failing engine test exposed a case where the assumed exhaust pressure fell below ambient. Lab now marks that operating point as unavailable and withholds the thrust result.

The version 2.1 test run passed 215 domain, 77 app, 148 Worker and 10 instrumented tests, 450 in total. Android lint, Kotlin style, the offline evaluation self-test and the generated-file comparison also passed.

The [PICO lab walkthrough](../scripts/lab-smoke.sh) performed 46 control actions in one process. All 35 underlying parts loaded across the five subjects, then the engine loaded again. The run exercised both mechanical close-ups, head and temperature changes, a 4K synthetic workload, live stereo edits, and analysis of the modified score. Android reported an active media track. The paper showed 18 starts on 13 occupied slots after the first bass hit was removed.

During this walkthrough, 31 samples from Android dumpsys meminfo ranged from approximately 133 to 149 MiB of proportional set size for the app process. Sampling occurred about every four seconds. This range is specific to one emulator session and may miss peaks. The final framing adjustment reduced the maximum magnification to leave room for the caption. Hardware frame pacing, eye and hand input, subjective audio and prolonged thermal performance remain unmeasured.

After the framing adjustment the standard walkthrough passed on the signed debug APK, including the engine repair and original song playback. The installed package and standalone APK shared SHA-256 `2f5381953f6a62833880c599a1f858a0c57a45c0b1e5e0439ed2f1a5b259b6cb`. This identifies the tested local binary. Other debug signing keys can produce a different digest.

GitHub reported seven alerts on the optional proxy lockfile, six in development dependencies and one in its runtime validator. These Node packages are separate from the Android APK. The follow-up pins Zod 4.6.7 and Vitest 4.1.12 and removes the transitive Tinypool dependency. A clean npm install, TypeScript check and all 148 Worker tests passed. npm audit reported zero known vulnerabilities for the resulting lockfile. No service was deployed.

## Version 2.2.0 • Component exploration

The Golden Gate Bridge takes the second slot. Upgrading hides the previous language model from the library and review queue but keeps its stored record and progress. The other 19 mechanical models retain their original level of detail.

[WorkbenchTest](../app/src/test/java/com/lennie/exploded/state/WorkbenchTest.kt) traverses the component trees with the same state transitions used by the panels. It opens every component, selects each child by spatial part ID, validates its mesh buffers and checks that separated positions differ. It changes the spread, isolates a child and changes zoom before descending. Returning must restore the parent selection and both slider values. It also verifies that the original subject and lab station survive exploration.

| Subject | Primary parts | Diagram paths | Terminal paths | Maximum level |
| --- | ---: | ---: | ---: | ---: |
| Engine | 10 | 60 | 130 | 3 |
| Bridge | 9 | 71 | 155 | 4 |
| Computer | 9 | 95 | 191 | 5 |
| Music | 4 | 25 | 58 | 3 |
| Paper | 6 | 44 | 94 | 5 |
| Total | 38 | 295 | 628 | 5 |

Level one is the diagram opened from a primary part. Each path counts once even when another branch uses the same underlying mechanism. For example, several assemblies lead to the same rolling bearing. Only the current diagram needs a set of spatial entities. Its parent retains lightweight navigation state. Paths end at a named element with an explanation.

The bridge mesh uses a parabolic main span, straight side spans and repeated truss and hanger geometry. Its load lab checks 304 combinations of truck position and weight for equilibrium, left/right symmetry and the maximum center moment. The [lab guide](LABS.md) describes the model assumptions and source measurements. A shared fixture for separated plates exercises the same geometry check in Kotlin and TypeScript. Thin, unrotated boxes can have overlapping bounding spheres even with a clear gap along one axis.

The final run passed 216 domain, 78 app, 149 Worker and 10 instrumented tests, 453 in total. Android lint, Kotlin style, TypeScript, the offline evaluation and generated-file checks passed. Gradle now tracks the shared fixtures, curated models and Room schemas as inputs to the relevant test tasks.

The [depth walkthrough](../scripts/depth-smoke.sh) used 46 controls on the official PICO emulator, including assembly, isolation, zoom, backtracking and switching between all five subjects. The renderer reported zero failures across 16 nested diagram loads, including a repeat visit to the fan. The exhaustive test runs on the JVM. The emulator exercises representative paths. Physical headset ergonomics, tracking, thermals and sustained frame rate remain unverified.

The installed package and the local signed 2.2.0 debug APK matched SHA-256 `6ab8bd2ba877f90591e2f7d79bd8577b118e7f38152e86e7f840e429b289e2c2`.

The depth and workbench walkthroughs ran consecutively in one process. Together they exercised 76 actions, including song playback, a bass solo, the paper results and an engine repair. Renderer logs recorded 129 part loads across 24 scene loads, with zero failed parts. During the latter portion of the run, 46 samples from Android dumpsys meminfo gave approximately 133–149 MiB of proportional set size. Four-second sampling can miss peaks.

## Version 2.3.0 • Fitted components and motion

The prior renderer placed each detail model on the same diagonal and used one box size for most selections. Every level now defines a shared local reference frame. The mesh generator computes a center and a picking box for each child, then moves the mesh into that child's coordinates. The assembled transform puts it back at its original location. Parts can separate along their own axes, with the view adjusting as the span changes.

Moving parts rotate around their assembly pivots. For example, the inner race and cage turn at different rates inside a stationary bearing housing. Charge, heat and load markers illustrate direction and order. Signal and study plots use a moving cursor. Motion at an isolated static surface is a guide for inspection. The visualizations use illustrative proportions and rates. They cannot provide manufacturing tolerances, measured forces, a circuit simulation or a flow solution.

[WorkbenchTest](../app/src/test/java/com/lennie/exploded/state/WorkbenchTest.kt) covers all 295 paths. At assembly each child's padded bounding box has a neighbor no more than 6 mm away in the diagram's local frame. At full separation each pair has at most 1 mm of bounding box overlap on at least one axis. These checks catch gross gaps and crowding. They do not test triangle-level interference. Each path also has a changing transform or tracer, with samples at 21 points around its animation cycle. Geometry checks cover triangle indices, finite vertices, unit normals and mesh size.

The 2.3.0 checks passed 216 domain, 78 app, 149 Worker and 10 Android tests. Kotlin style, Android lint, TypeScript, generated assets and the offline evaluation passed. The local signed debug APK and installed package shared SHA-256 `8eb31d9b3b6085556fb49fe38ceef125560f70fe41de031827e5f66b5f8e6cb6`. The original Android application ID is retained for update compatibility. The author credit is Christopher Guerrero.

The [motion walkthrough](../scripts/motion-smoke.sh) performed 56 control actions and saved 20 screenshots in one PICO emulator process. Renderer logs showed 135 part loads over 27 scenes with no failed part loads. Android reported an active music AudioTrack while the bass stem was running. The walkthrough returned to the engine after the paper. Visual checks and screen recordings are from the emulator. Physical headset performance and subjective audio quality remain untested.
