package com.lennie.exploded.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Field(val name: String, val weights: Map<String, Float>, val legend: String) {
    fun color(id: String, accessible: Boolean): String? {
        val weight = weights[id] ?: return null
        val palette = if (accessible) {
            listOf("#344476", "#629FDB", "#FADE63", "#FEFADE")
        } else {
            listOf("#306AD1", "#30CFC2", "#FFC545", "#FC6444")
        }
        return palette[(weight * 4).toInt().coerceIn(0, 3)]
    }
    fun markers(poses: List<PartPose>, phase: Float): List<Vec3> {
        val airflow = name == "Case airflow"
        val points = weights.keys.mapNotNull { id ->
            val part = poses.firstOrNull { it.partId == id } ?: return@mapNotNull null
            if (!airflow) return@mapNotNull part.position
            // Follow the parts as they separate, ending at the roof radiator.
            val offset = when (id) {
                "gpu" -> v(.04, .02, .05)
                "cpu" -> v(0, 0, .105)
                "tray" -> v(-.07, .24, .03)
                else -> Vec3.ZERO
            }
            part.position + part.rotation.rotate(offset)
        }
        if (points.size < 2) return emptyList()
        if (name == "Magnetism") {
            return List(30) {
                val a = (it / 15f + phase) * PI
                points.first() + Vec3(.085f * cos(a).toFloat(), .045f * sin(a).toFloat(), .04f)
            }
        }
        val lift = if (airflow) Vec3.ZERO else Vec3(0f, .018f, .058f)
        return List(24) { i ->
            val t = ((phase + i / 24f) % 1f) * points.lastIndex
            val k = t.toInt().coerceAtMost(points.lastIndex - 1)
            Vec3.lerp(points[k], points[k + 1], t - k) + lift
        }
    }
}
object Fields {
    fun options(subject: String) = when (subject) {
        "jet_engine" -> listOf("Thermal", "Pressure", "Airflow")
        "computer" -> listOf("Current", "Case airflow", "Magnetism")
        "golden_gate" -> listOf("Load path")
        "song" -> listOf("Spectrum")
        "paper" -> listOf("Evidence")
        else -> emptyList()
    }

    fun field(name: String, b: Bench): Field {
        val e = b.engine
        val flow =
            listOf("fan", "lp_compressor", "hp_compressor", "combustor", "hp_turbine", "lp_turbine", "exhaust_cone")
        fun path(ids: List<String>, weights: List<Number>, legend: String) =
            Field(name, ids.zip(weights.map { it.toFloat().coerceIn(0f, 1f) }).toMap(), legend)
        return when (name) {
            "Thermal" -> path(
                flow,
                listOf(e.fan, e.low, e.high, e.burner, e.hpt, e.lpt, e.lpt).map { it / 1700 },
                "Gas temperature · burner ${e.burner.toInt()} K",
            )
            "Pressure" -> path(
                flow,
                listOf(.08, .24, 1, .95, .6, .32, .14),
                "Relative pressure · compressor ratio ${e.pressure.toInt()} to 1",
            )
            "Airflow" -> path(flow, List(7) { e.flow / 120 }, "Core path · inlet ${e.flow.toInt()} kg/s")
            "Case airflow" -> path(
                listOf("fan", "gpu", "cpu", "tray"),
                listOf(.08, .4, .7, 1),
                "Front intake → graphics card → CPU cooler → roof exhaust · illustrative",
            )
            "Current" -> path(
                listOf("psu", "board", "cpu", "memory", "gpu"),
                listOf(1, .8, .6, .3, .9),
                "Power delivery · ${b.pc.power.toInt()} W estimated",
            )
            "Magnetism" -> path(listOf("fan", "psu"), listOf(1, .4), "Motor field loops · illustrative")
            "Load path" -> path(
                listOf("truck", "deck", "hangers", "cables", "towers", "piers"),
                listOf(1, .8, .5, .9, .65, .4),
                "Support reactions · ${b.bridge.left.toInt()} / ${b.bridge.right.toInt()} kN",
            )
            "Spectrum" -> Field(
                name,
                buildMap {
                    Afterglow.pattern.keys.forEachIndexed { i, id ->
                        val weight = (peaks.getValue(id) / 2000f * b.score.levels[i] / 100f).coerceIn(0f, 1f)
                        listOf("", "_source", "_env", "_mix", "_out").forEach { put(id + it, weight) }
                    }
                },
                "Peak Hz · " + peaks.values.joinToString(" / "),
            )
            else -> path(
                listOf("question", "hypothesis", "method", "data", "results", "limits"),
                listOf(.1, .22, .41, .56, .8, 1),
                "Question → method → data → findings → limits",
            )
        }
    }

    // Peak frequency in the first active 64 ms of each original stem.
    val peaks by lazy {
        Afterglow.pattern.keys.associateWith { id ->
            val samples = Afterglow.render(id, 8000)
            val start = samples.indexOfFirst { it.toInt() != 0 }.coerceAtLeast(0)
            val bin = (1..255).maxBy { k ->
                var x = 0.0
                var y = 0.0
                for (i in 0..511) {
                    val a = 2 * PI * i * k / 512
                    val s = samples[start + i].toDouble()
                    x += s * cos(a)
                    y += s * sin(a)
                }
                sqrt(x * x + y * y)
            }
            bin * 8000 / 512
        }
    }
}
