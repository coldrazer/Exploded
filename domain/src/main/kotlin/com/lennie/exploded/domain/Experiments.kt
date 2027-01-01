package com.lennie.exploded.domain

import java.util.Locale
import kotlin.math.pow

/** Independent controls survive switching subjects during a session. */
data class Bench(
    val engine: Engine = Engine(),
    val bridge: BridgeLoad = BridgeLoad(),
    val pc: Workload = Workload(),
    val score: Score = Score(),
    val study: Study = Study(),
    val station: Int = 0,
    val row: Int = 0,
    val column: Int = 0,
    val isolate: Boolean = false,
) {
    companion object {
        val subjects = setOf("jet_engine", "golden_gate", "computer", "song", "paper")
    }
}

fun Double.reading() = String.format(Locale.US, "%.1f", this)
fun Double.percent() = (this * 100).reading() + "%"

data class Station(val id: String, val label: String, val value: String, val explanation: String)

/** Static, constant-property separate-stream teaching cycle. Ignore fuel mass and pressure thrust.
 * Station temperatures are total temperatures. Each turbine supplies its own spool's work.
 */
data class Engine(val throttle: Int = 75, val bypass: Int = 5, val efficiency: Int = 88) {
    private val load = throttle / 100.0
    private val fanRatio = 1 + .55 * load
    private val lowRatio = 1 + 1.4 * load
    private val highRatio = 1 + 10 * load
    private val eta = efficiency / 100.0
    private fun compress(t: Double, ratio: Double) = t * (1 + (ratio.pow(2.0 / 7) - 1) / eta)
    private val inlet = 288.0
    val fan = compress(inlet, fanRatio)
    val low = compress(fan, lowRatio)
    val high = compress(low, highRatio)
    val burner = 920 + 780 * load
    val hpt = burner - (high - low)
    val lpt = hpt - (low - fan) - (bypass + 1) * (fan - inlet)
    val pressure = fanRatio * lowRatio * highRatio
    private fun expansion(start: Double, end: Double) = (1 - (1 - end / start) / .9).coerceAtLeast(0.0).pow(3.5)
    val exitRatio = pressure * .95 * expansion(burner, hpt) * expansion(hpt, lpt)
    private fun velocity(t: Double, pr: Double) =
        kotlin.math.sqrt(2 * 1005 * t * (1 - pr.coerceAtLeast(1.0).pow(-2.0 / 7)))
    val core = velocity(lpt, exitRatio)
    val cold = velocity(fan, fanRatio)
    val flow = 24 + 96 * load

    // If the LP spool demands too much work the assumed flow cannot discharge to ambient.
    val thrust = if (exitRatio > 1) flow * (core + bypass * cold) / (1 + bypass) / 1000 else null
    val stations get() = listOf(
        Station(
            "spinner",
            "Inlet",
            "288 K",
            "Static air enters at 101 kPa. Total intake flow is ${flow.reading()} kg/s in this example.",
        ),
        Station(
            "fan",
            "Fan",
            "${fan.reading()} K",
            "Fan pressure ratio ${fanRatio.reading()}. This stage compresses both streams. " +
                "Bypass exit speed is ${cold.reading()} m/s.",
        ),
        Station(
            "lp_compressor",
            "LP compressor",
            "${low.reading()} K",
            "Only ${(flow / (1 + bypass)).reading()} kg/s enters the core. The low spool " +
                "powers this stage and the fan.",
        ),
        Station(
            "hp_compressor",
            "HP compressor",
            "${high.reading()} K",
            "Overall pressure ratio ${pressure.reading()}. Lower compressor efficiency " +
                "adds heat for the same pressure rise.",
        ),
        Station(
            "combustor",
            "Burner",
            "${burner.reading()} K",
            "Heat input ≈ ${(1.005 * (burner - high)).reading()} kJ/kg of core air. The " +
                "model assumes a 5% total pressure loss.",
        ),
        Station(
            "hp_turbine",
            "HP turbine",
            "${hpt.reading()} K",
            "The temperature drops ${(burner - hpt).reading()} K to pay for high compressor work.",
        ),
        Station(
            "lp_turbine",
            "LP turbine",
            "${lpt.reading()} K",
            "Increasing bypass loads the low spool. More air must pass through the fan per kg of core air.",
        ),
        Station(
            "exhaust_cone",
            "Core nozzle",
            "${core.reading()} m/s",
            "Nozzle pressure ratio ${exitRatio.reading()}. Ideal expansion converts excess " +
                "total pressure to jet speed.",
        ),
        Station(
            "shaft",
            "Spool balance",
            "${((fan - inlet) * (1 + bypass) + low - fan).reading()} K",
            "Equivalent LP work per kg of core air, divided by specific heat. HP and LP rotate independently.",
        ),
        Station(
            "nacelle",
            "Bypass duct",
            "${(flow * bypass / (1 + bypass)).reading()} kg/s",
            if (thrust == null) {
                "The assumed bypass flow cannot be sustained at this operating point."
            } else {
                "The duct carries the cold stream. Its momentum supplies " +
                    "${(flow * bypass * cold / (1 + bypass) / 1000).reading()} kN of static thrust."
            },
        ),
        Station("intake", "Inlet lip", "${flow.reading()} kg/s", "The lip admits the full flow before the split."),
        Station("outlet_guide", "Fan outlet", "${fan.reading()} K", "Fixed vanes remove swirl without shaft work."),
        Station(
            "lower_cowl",
            "Lower duct",
            "${cold.reading()} m/s",
            "The duct delivers bypass air to the cold outlet.",
        ),
        Station("fan_frame", "Fan frame", "${fan.reading()} K", "Struts carry rotor loads across the fan stream."),
        Station("lp_stator", "Booster stator", "${lowRatio.reading()}×", "Pressure ratio across the low compressor."),
        Station("booster", "Booster", "${low.reading()} K", "This is the low compressor delivery temperature."),
        Station("hp_stator", "HP stator", "${highRatio.reading()}×", "Pressure ratio across the high compressor."),
        Station("rear_rotor", "Final rotor", "${high.reading()} K", "Compression heats the air entering the diffuser."),
        Station("diffuser", "Diffuser", "${pressure.reading()}×", "Overall pressure ratio before combustion."),
        Station(
            "manifold",
            "Fuel manifold",
            "${burner.reading()} K",
            "Fuel delivery controls burner exit temperature.",
        ),
        Station(
            "nozzle_guide",
            "Hot vanes",
            "${burner.reading()} K",
            "Gas enters these vanes straight from the burner.",
        ),
        Station(
            "rear_turbine",
            "Last stage",
            "${lpt.reading()} K",
            "The last stage discharges into the exhaust frame.",
        ),
        Station("exhaust_frame", "Exhaust frame", "${lpt.reading()} K", "Struts support the hub in the hot exhaust."),
        Station(
            "hp_shaft",
            "HP shaft",
            "${(high - low).reading()} K",
            "HP shaft work per kg divided by specific heat.",
        ),
        Station("bearing", "Fan bearing", "LP spool", "The bearing supports the shaft that drives the fan."),
        Station("gearbox", "Accessories", "HP spool", "The cycle neglects the power drawn by accessory pumps."),
        Station("lines", "Service lines", "Fuel and oil", "This cycle does not model fuel or oil flow separately."),
        Station("nozzle", "Nozzle exit", "${core.reading()} m/s", "Ideal expansion accelerates the core exhaust."),
    )
}

/** Synthetic overlapping pipeline. Each stage cost is a service time per frame, in ms. */
data class Workload(val pixels: Int = 1440, val drawCalls: Int = 2000, val channels: Int = 2, val stream: Int = 12) {
    val mp = pixels * pixels * 16.0 / 9e6
    val memory = (80 + 28 * mp) / (channels * 22)
    val cpu = 1.2 + drawCalls * .002
    val gpu = 1.5 + mp * 1.75
    val disk = stream / 3.0
    val bus = (stream + 12) / 12.0
    val costs get() = linkedMapOf("ssd" to disk, "memory" to memory, "cpu" to cpu, "board" to bus, "gpu" to gpu)
    val limit = costs.maxBy { it.value }.key
    val frame = costs.getValue(limit)
    val fps = 1000 / frame
    val power = 38 + 70 * cpu / frame + 235 * gpu / frame
    val stations get() = listOf(
        Station(
            "ssd",
            "Storage",
            "${disk.reading()} ms",
            "Read $stream MB of fresh assets per frame at 3 GB/s. Streaming from cache would reduce this stage.",
        ),
        Station(
            "memory",
            "DRAM",
            "${memory.reading()} ms",
            "Read ${(memory * channels * 22).reading()} MB per frame at ${channels * 22} " +
                "GB/s. Compare one and two memory channels.",
        ),
        Station(
            "cpu",
            "CPU",
            "${cpu.reading()} ms",
            "Simulation takes 1.2 ms plus 2 µs per draw call. Batching objects reduces command submission time.",
        ),
        Station(
            "board",
            "PCIe",
            "${bus.reading()} ms",
            "Uploads share an effective 12 GB/s path. Each frame moves $stream MB of " +
                "assets plus 12 MB of commands and buffers.",
        ),
        Station(
            "gpu",
            "GPU",
            "${gpu.reading()} ms",
            "At ${mp.reading()} megapixels, the shader pass costs 1.75 ms/MP plus 1.5 ms fixed overhead.",
        ),
        Station(
            "psu",
            "Power",
            "${power.reading()} W",
            "Synthetic load sums 38 W base, CPU duty × 70 W and GPU duty × 235 W.",
        ),
        Station(
            "fan",
            "Cooling",
            "${(power * .12).reading()} K",
            "Illustrative steady-state temperature rise at 0.12 K/W. Heat and fan speed respond to the workload.",
        ),
        Station(
            "tray",
            "Chassis",
            "${(power / 12).reading()} A",
            "Equivalent current at 12 V. The chassis supports the boards and provides a return path for shielding.",
        ),
        Station(
            "cover",
            "Air intake",
            "${(power * .12 + 22).reading()} °C",
            "Illustrative internal temperature at 22 °C ambient with unobstructed airflow.",
        ),
    )
}

/** Incremental reactions for a point load on a simply supported equivalent main span.
 * This omits self weight, dynamic effects, side spans and the actual cable stiffness. */
data class BridgeLoad(val position: Int = 50, val force: Int = 200) {
    val right = force * position / 100.0
    val left = force - right
    val moment = left * 1280 * position / 100000.0
    val stations get() = listOf(
        Station(
            "truck",
            "Vehicle",
            "$force kN",
            "The applied load is ${(position * 12.8).reading()} m from the left support.",
        ),
        Station(
            "deck",
            "Deck",
            "${moment.reading()} MN·m",
            "Moment = left reaction × distance. Compare the midpoint and the quarter point.",
        ),
        Station(
            "truss",
            "Truss",
            "${left.reading()} kN",
            "The shear just left of the load equals the left reaction. At the load it drops by $force kN.",
        ),
        Station(
            "hangers",
            "Suspenders",
            "250 pairs",
            "Load reaches the main cables through vertical tension members. Spacing along the actual span is 50 ft.",
        ),
        Station(
            "cables",
            "Main cables",
            "27,572 wires",
            "Each cable contains 61 strands. Many fine wires can bend together over a saddle.",
        ),
        Station(
            "saddles",
            "Saddles",
            "2 towers",
            "A saddle redirects tension, transferring a downward resultant to the supporting tower.",
        ),
        Station(
            "towers",
            "Tower legs",
            "746 ft",
            "The towers carry compression. The reaction readouts describe the simplified span only.",
        ),
        Station(
            "piers",
            "Piers",
            "${(left + right).reading()} kN",
            "Both support reactions sum to the applied vertical load at every position.",
        ),
        Station(
            "anchors",
            "Anchorages",
            "2 ends",
            "The side spans take cable tension to anchorages. Horizontal cable forces are outside this beam model.",
        ),
    )
}

data class Score(
    val tracks: List<Int> = Afterglow.pattern.values.map { slots -> slots.fold(0) { m, i -> m or (1 shl i) } },
    val levels: List<Int> = List(4) { 100 },
    val pans: List<Int> = List(4) { 0 },
    val solo: Int? = null,
) {
    fun hit(row: Int, col: Int) = tracks[row] and (1 shl col) != 0
    fun toggle(row: Int, col: Int) = copy(tracks = tracks.mapIndexed { i, m -> if (i == row) m xor (1 shl col) else m })
    fun starts(row: Int) = (0..15).filter { hit(row, it) }
    fun gains(row: Int): Pair<Float, Float> {
        val gain = if (solo == null || solo == row) levels[row] / 100f else 0f
        val pan = pans[row] / 100f
        return gain * (1 - pan.coerceAtLeast(0f)) to gain * (1 + pan.coerceAtMost(0f))
    }
}

/** Hold the kick fixed and rotate the other three tracks independently. Enumeration is exact
 * for this phase-randomization null, including repeated phases of periodic patterns. */
data class Study(val excluded: Int? = null, val shift: Int = 0, val histogram: Boolean = false) {
    private fun rotate(mask: Int, n: Int) = ((mask shl n) or (mask ushr (16 - n))) and 65535
    fun analyze(score: Score): Evidence {
        val tracks = score.tracks.mapIndexed { i, m ->
            when (i) {
                excluded -> 0
                2 -> rotate(m, shift)
                else -> m
            }
        }
        val counts = List(16) { i -> tracks.count { it and (1 shl i) != 0 } }
        val distribution = MutableList(17) { 0 }
        val phases = tracks.map { m -> IntArray(16) { rotate(m, it) } }
        for (a in phases[1]) for (b in phases[2]) {
            val union = tracks[0] or a or b
            for (c in phases[3]) distribution[Integer.bitCount(union or c)]++
        }
        return Evidence(counts, distribution)
    }
}

data class Evidence(val counts: List<Int>, val distribution: List<Int>) {
    val coverage = counts.count { it > 0 }
    val collisions = counts.sum() - coverage
    val tail = distribution.drop(coverage).sum() / 4096.0
    val mean = distribution.indices.sumOf { it * distribution[it] } / 4096.0
}
