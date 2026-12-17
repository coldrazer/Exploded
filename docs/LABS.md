# Exploded 2.1 lab guide

Open **Lab** beside Settings on the selected exhibit. The native PICO volume keeps the controls in reach while the scene changes. Drag a chart to see depth. **Reset view** restores its orientation. For small targets, use the station, step, row, column and bar controls in the panels.

## 1. Where does turbine work go?

Set throttle to **Max** and increase the bypass ratio by one. Watch the static thrust estimate, then compare the fan, high-pressure turbine and low-pressure turbine readings. White markers follow the core before combustion, orange markers follow the heated stream and turquoise markers show bypass. The markers are schematic routes through the moving parts.

Use **Isolate** on the low-pressure compressor, then **Next station** for the high-pressure compressor. Compare three and five staggered rotor rows. In isolation the spread slider controls magnification. Drag to turn and tilt, then use **Show all** to return.

The cycle starts with static air at 288 K. Each compressor raises total temperature by T × (pressure ratio^(2/7) − 1) / efficiency. The high turbine supplies high compressor work. The low turbine also powers the fan on both streams. The model assumes a 5% burner pressure loss, constant air properties, negligible fuel mass and ideal expansion. The estimated static thrust sums the two momentum streams. See NASA Glenn on [compressor thermodynamics](https://www.grc.nasa.gov/www/k-12/airplane/compth.html) and [turbofan thrust](https://www.grc.nasa.gov/www/k-12/airplane/turbfan.html).

Try 55% throttle, 8 to 1 bypass and 80% compressor efficiency. The assumed cycle leaves insufficient pressure to discharge the core. The app pauses flow and suppresses the thrust estimate until the cycle recovers. This is a teaching model with illustrative settings and slowed motion.

## 2. What can a token see?

The grid follows the prompt in both directions. Read queries from top to bottom and keys from left to right. Tap a cell to inspect its dot product and normalized attention weight. Greater depth means more weight. Select row 1 and column 5, then alternate **Causal** and **Unmasked**. With the mask on, no probability can reach that later position.

The two-dimensional content head uses noun and verb features. The local head uses sine and cosine position pairs. Each head computes a scaled dot product, masks future positions when requested and normalizes each row with softmax. The selected row mixes scalar values. Five hand-designed readout functions turn that context into logits. The lower bars show softmax of the logits divided by temperature. Inspect the entropy in bits as you change temperature. The attention matrix stays the same.

This small calculation illustrates [scaled dot-product attention](https://arxiv.org/abs/1706.03762) using fixed synthetic weights. It does not load a language checkpoint or contact a provider.

## 3. Which stage limits frame rate?

Start at 1440p, 2,000 draw calls and 12 MB streamed per frame. Compare one memory channel with two, then try 4K. **Find bottleneck** selects the stage with the longest service time. Use **Previous** and **Isolate** to inspect the bus and its board.

The synthetic desktop model assumes complete overlap across different frames. Steady-state frame time is the maximum of storage, memory, CPU, upload and GPU time. The sum in the side panel gives the serial alternative. The model assumes 3 GB/s storage, 22 GB/s per memory channel, 12 GB/s uploads, 2 µs per draw call and 1.75 ms per megapixel plus fixed costs. The power and temperature figures are rough load estimates. The FPS value describes the simulated desktop workload only.

## 4. Can you change the groove without changing coverage?

Press **Play song** and tap the first bass pad. Alternatively select **Bass** and use **Toggle hit** at step 1. This removes one of the 19 starts, leaving the kick at that time. Try panning bass right and reducing its level. Select **Solo** to hear that instrument, then **Full mix** to hear all enabled rows.

Each row repeats its timing across four bars. Pitches follow the four chords, cycling through the row's pitch pattern when you add notes. The app synthesizes changed stems off the UI thread and swaps them into the running stereo mix. At 96 BPM a 16th note is 156.25 ms. The moving line uses the playback head. **Restore score** restores the original timing, levels and pans.

## 5. Can the result be reproduced?

Switch to **Explore → Research paper → Lab** after removing the bass hit. You should see 18 starts across 13 occupied slots. The original paper remains available via **Read study**. The experiment counts written starts, independent of solo, volume and pan. Exclusions and bass shifts here affect analysis only.

Choose **Null distribution**. The kick is fixed and each other instrument can rotate by 0 through 15 slots. Enumerating 16³ combinations preserves the spacing within every track. Repeated alignments of periodic tracks keep their multiplicity. Tap a bar to inspect how often that coverage occurs. Orange marks the selected bin. Purple marks other bins at or above observed coverage. The upper tail is the fraction of all alignments at least as dense as the observed mix.

Shifting the bass changes the observed alignment while leaving the null distribution unchanged. Excluding a track changes the experiment. The conclusions concern the supplied score and these circular shifts only. A slot with no start may still contain sustained sound.

## Implementation and verification

[Experiments.kt](../domain/src/main/kotlin/com/lennie/exploded/domain/Experiments.kt) holds the calculations. [Instruments.kt](../app/src/main/java/com/lennie/exploded/scene/Instruments.kt) reuses up to 64 interactive cells, 32 flow markers and a playhead. Cells share a mesh and update their transforms and materials. Creation yields every eight cells. The mechanical parts batch details such as GPU fins and compressor blades into material layers.

Run the [lab smoke test](../scripts/lab-smoke.sh) on a fresh launch with the engine selected. The script drives semantic controls and captures the five labs and two close-ups. Its evidence covers process continuity and successful model loading. Direct ray accuracy, audio quality, thermal behavior and sustained frame timing still need headset testing.
