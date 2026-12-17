# Exploded 2.5 • Workbench guide

Each section describes an independently checked addition. Physical behavior is illustrative.

### 1. guided assembly physics

Enable **Tools → Assembly physics**, then assemble the model. Pull along a component’s axis. The computer cover swings, the memory clips resist short pulls and threaded pieces rotate during extraction. A swept contact check between simplified cores limits overlap. This is a teaching approximation, with independent grips and forgiving magnetic seating.

### 2. component inspection lens

Open a part, choose **Inspection lens** and drag the circular viewport. Turn, zoom or center the selected geometry. Higher zoom reveals triangle edges, then labeled scale illustrations for grains, lattices, print or sound. The diagrams are finite and schematic.

### 3. reversible failure simulations

Use **Tools → Failure simulator**. Run a three-stage cascade or step forward and rewind. The five authored examples change the damaged parts, pose or audio mix. Restore system leaves the original data intact. These are qualitative examples, not engineering predictions.

### 4. persistent parts tray

Open **Parts tray** in Tools or a detail view. Sort loose pieces or the full assembly into miniature rows, then pick a piece up to work at full size. Save and restore the view, loose poses and seats per scene. Pins are local to the movable spatial volume. Use Compare for two assemblies. Physical room anchors are outside this MVP.

### 5. scientific visualization layers

Choose an overlay under Tools. Thermal colors use the cycle model. Pressure, current, magnetism, load and evidence routes are illustrative. Markers follow moved parts. Spectrum samples the first active 64 ms of each original stem and colors by peak frequency weighted by mix level. Lab settings supply the numerical readouts. Tap the selected mode to clear.

### 6. contextual spatial instructor

Open Instructor from Tools or a detail. Ask about the last handled component, review highlights, and start its motion. The configured proxy supplies AI responses. Offline mode uses authored notes. Dictate uses a system recognition activity when available. Confirm the transcript before sending it. Read aloud needs a TTS engine. This emulator had neither speech service. The AI response path was tested with a fake provider.

### 7. reversible visual time controls

In Tools or an open component, choose Time control. Scrub the 240-step cycle, freeze, reverse, advance by one frame or use 0.01× playback. Mark A and B, then jump between the two poses. The song uses a silent visual cursor and the paper advances through its sections. Exit time control to return to normal playback.

### 8. spatial measurement tools

Choose Measure in Tools or in a detail. Pinch two centers for a dotted ruler and projected bounding-box clearance. A third point gives angle ABC. The caliper reports local bounds. Negative projected gap means the boxes overlap on that axis. Values use diagram coordinates with separate scaled estimates when available. In a detail, move the section slider through the mesh to see its intersection contour.

### 9. Academy repair missions and badges

Learn contains a guided repair and a 60-second test per subject. Detach the faulty piece, snap it back and answer the assessment. Guided mode identifies the part. Badges persist on the device alongside the existing rebuild scores and spaced review. These are practice achievements.

### 10. local model creation and file imports

Choose **Tools → Create model** while freely exploring a curated subject. Select a file in the system picker, or copy it to `/sdcard/Android/data/com.lennie.exploded/files/imports/` and choose **Refresh**. Picker selections are copied to this device folder. Files stay local. Reopen a file from the inbox to start over. Each file is limited to 16 MiB.

- **GLB or glTF 2.0** opens the default scene with hierarchy transforms, one embedded buffer, up to 32 triangle primitives and 80,000 triangles. Each primitive becomes a grabbable part with a workbench finish. Use static geometry without skins, external resources or compression. Texture and animation playback are outside this importer.
- **PDF** maps up to 32 pages into suggested claims, evidence, interpretation and context using heading keywords. Pinch to see the opening text. This requires a text layer for meaningful results. The app does no OCR or claim verification.
- **PCM WAV** splits 16-bit mono or stereo audio into eight selectable windows. The preview plays the selected interval. Peak and frequency analysis use the first channel, with a 256-sample spectrum at the start of each interval.
- **PNG or JPEG** creates a coarse relief from up to four brightness bands. This illustrates visible tonal regions only. It cannot infer hidden geometry.
- **Text** builds an illustrative stack of 2–24 named pieces from typed input or a comma- or line-separated TXT file up to 8 KiB. For a natural-language request, **Describe to AI** opens Build when a proxy is configured.

Select a piece by pinching it, or use **Next part** and **Previous**. Pull, turn and snap parts or move the spread slider. **Exit studio** restores the original subject. Local imports have one selectable level. Nested lessons are authored for the five curated subjects.
