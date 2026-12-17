# Exploded 2.0.0 rebuild audit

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
