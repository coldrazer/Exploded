# Exploded 2.3 lab guide

Open **Lab** beside Settings on the selected exhibit. The native PICO volume keeps the controls in reach while the scene changes. Drag a chart to see depth. **Reset view** restores its orientation. For small targets, use the station, step, row, column and bar controls in the panels.

## 1. Where does turbine work go?

Set throttle to **Max** and increase the bypass ratio by one. Watch the static thrust estimate, then compare the fan, high-pressure turbine and low-pressure turbine readings. White markers follow the core before combustion, orange markers follow the heated stream and turquoise markers show bypass. The markers are schematic routes through the moving parts.

Use **Isolate** on the low-pressure compressor, then **Next station** for the high-pressure compressor. Compare three and five staggered rotor rows. In isolation the spread slider controls magnification. Drag to turn and tilt, then use **Show all** to return.

The cycle starts with static air at 288 K. Each compressor raises total temperature by T × (pressure ratio^(2/7) − 1) / efficiency. The high turbine supplies high compressor work. The low turbine also powers the fan on both streams. The model assumes a 5% burner pressure loss, constant air properties, negligible fuel mass and ideal expansion. The estimated static thrust sums the two momentum streams. See NASA Glenn on [compressor thermodynamics](https://www.grc.nasa.gov/www/k-12/airplane/compth.html) and [turbofan thrust](https://www.grc.nasa.gov/www/k-12/airplane/turbfan.html).

Try 55% throttle, 8 to 1 bypass and 80% compressor efficiency. The assumed cycle leaves insufficient pressure to discharge the core. The app pauses flow and suppresses the thrust estimate until the cycle recovers. This is a teaching model with illustrative settings and slowed motion.

## 2. How does a truck load reach the ground?

Select **Assemble**, then **Center** and set the load to 200 kN. The two vertical reactions are 100 kN each. Select **Right** to move the truck to 75% of the main span. The left reaction falls to 50 kN and the right rises to 150 kN. The bending moment under the truck drops from 64 to 48 MN·m. Step through the stations to see which parts carry tension, compression and shear.

The calculation treats the 1,280 m main span as a simply supported beam. For a point load W at distance x from the left support of a span L, the right reaction is W × x / L. Subtract it from W to get the left reaction. Multiply the left reaction by x for the bending moment at the load. This idealization omits dead load, side spans, cable stiffness, wind and dynamics. Use it to study equilibrium only. It cannot predict actual bridge stresses or capacity.

At **Main cables**, press **Inside**. Each dot represents one of the 61 strands in a cable. Follow **Parallel strand → Galvanized wire → Zinc coating** to see how a scratch exposes steel and why zinc can still protect it. The [Golden Gate Bridge District’s design and construction statistics](https://www.goldengate.org/bridge/history-research/statistics-data/design-construction-stats/) give the main span, wire diameter, 27,572 wires per cable and suspender spacing. The scene exaggerates vertical dimensions and shows a sample of the suspenders for legibility.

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
