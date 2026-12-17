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

## Version 2.1 lab verification

The [lab guide](LABS.md) covers the five new experiments. The additional automated tests exercise both spool work balances across 1,024 control combinations, out-of-range cycle behavior, frame bottlenecks, causal attention, temperature, stereo gains, dense and silent patterns, the exact phase distribution, station mapping and shared score state. A failing engine test exposed a case where the assumed exhaust pressure fell below ambient. Lab now marks that operating point as unavailable and withholds the thrust result.

The version 2.1 test run passed 215 domain, 77 app, 148 Worker and 10 instrumented tests, 450 in total. Android lint, Kotlin style, the offline evaluation self-test and the generated-file comparison also passed.

The [PICO lab walkthrough](../scripts/lab-smoke.sh) performed 46 control actions in one process. All 35 underlying parts loaded across the five subjects, then the engine loaded again. The run exercised both mechanical close-ups, head and temperature changes, a 4K synthetic workload, live stereo edits, and analysis of the modified score. Android reported an active media track. The paper showed 18 starts on 13 occupied slots after the first bass hit was removed.

During this walkthrough, 31 samples from Android dumpsys meminfo ranged from approximately 133 to 149 MiB of proportional set size for the app process. Sampling occurred about every four seconds. This range is specific to one emulator session and may miss peaks. The final framing adjustment reduced the maximum magnification to leave room for the caption. Hardware frame pacing, eye and hand input, subjective audio and prolonged thermal performance remain unmeasured.

After the framing adjustment the standard walkthrough passed on the signed debug APK, including the engine repair and original song playback. The installed package and standalone APK shared SHA-256 `2f5381953f6a62833880c599a1f858a0c57a45c0b1e5e0439ed2f1a5b259b6cb`. This identifies the tested local binary. Other debug signing keys can produce a different digest.

GitHub reported seven alerts on the optional proxy lockfile, six in development dependencies and one in its runtime validator. These Node packages are separate from the Android APK. The follow-up pins Zod 4.6.7 and Vitest 4.1.12 and removes the transitive Tinypool dependency. A clean npm install, TypeScript check and all 148 Worker tests passed. npm audit reported zero known vulnerabilities for the resulting lockfile. No service was deployed.
