package com.lennie.exploded.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class AddOnEnginesTest {

    private val root = File(System.getProperty("exploded.repoRoot") ?: "..")
    private fun fixture(name: String): SceneSpec =
        (SpecParser.parse(File(root, "schema/fixtures/$name").readText()) as ParseResult.Ok).spec
    private fun curated(id: String): SceneSpec =
        (SpecParser.parse(File(root, "app/src/main/assets/curated/$id.json").readText()) as ParseResult.Ok).spec

    private val base = fixture("valid_base.json")
    private val moving = fixture("valid_v11_motion_tour.json")
    private fun near(a: Vec3, b: Vec3, eps: Float = 1e-4f) = (a - b).length() < eps

    // ---- 1 living mechanism ----

    @Test
    fun `motion at zero cycles leaves positions unchanged except slide phase`() {
        val poses = PoseEngine.poses(moving, ViewMode.Free(0f))
        val moved = MotionEngine.apply(moving, poses, 0f).associateBy { it.partId }
        assertTrue(near(Vec3.of(moving.parts[1].position), moved.getValue("battery_a").position))
        // battery_b slides with a 90 degree phase: sin(90) = 1, so it starts at +amplitude.
        assertTrue(near(Vec3(0.025f + 0.01f, 0f, 0f), moved.getValue("battery_b").position))
    }

    @Test
    fun `a full spin returns to the start and a half spin turns 180 degrees`() {
        val poses = PoseEngine.poses(moving, ViewMode.Free(0f))
        val start = poses.first { it.partId == "battery_a" }.rotation
        val full = MotionEngine.apply(moving, poses, 1f).first { it.partId == "battery_a" }.rotation
        // Local +X; the part's [0,0,90] rotation turns it to +Y, perpendicular to the X spin axis.
        val v = Vec3(1f, 0f, 0f)
        assertTrue(near(start.rotate(v), full.rotate(v)))
        val half = MotionEngine.apply(moving, poses, 0.5f).first { it.partId == "battery_a" }.rotation
        assertTrue(near(start.rotate(v) * -1f, half.rotate(v)))
    }

    @Test
    fun `orbit moves a part around its pivot and keeps its explode offset`() {
        val exploded = PoseEngine.poses(moving, ViewMode.Free(1f))
        val reflector0 = exploded.first { it.partId == "reflector" }.position
        // ratio 0.5: one input cycle is half a turn about X through the origin.
        val after = MotionEngine.apply(moving, exploded, 1f).first { it.partId == "reflector" }.position
        assertTrue(near(reflector0, after), "a turn about X leaves a point on the X axis in place")
        val tilted = moving.copy(
            parts = moving.parts.map {
                if (it.id == "reflector") it.copy(position = listOf(0.085f, 0.02f, 0f)) else it
            },
        )
        val p0 = PoseEngine.poses(tilted, ViewMode.Free(1f))
        val p1 = MotionEngine.apply(tilted, p0, 1f).first { it.partId == "reflector" }.position
        // Half a turn about X flips y, the explode offset (+0.1 X) is kept.
        assertTrue(near(Vec3(0.085f + 0.1f, -0.02f, 0f), p1), "got $p1")
    }

    @Test
    fun `swing rocks within its amplitude`() {
        val poses = PoseEngine.poses(moving, ViewMode.Free(0f))
        val v = Vec3(1f, 0f, 0f)
        var maxAngle = 0f
        for (i in 0..40) {
            val q = MotionEngine.apply(moving, poses, i / 40f).first { it.partId == "led" }.rotation
            val r = q.rotate(v)
            val angle = Math.toDegrees(kotlin.math.acos((r dot v).coerceIn(-1f, 1f)).toDouble()).toFloat()
            maxAngle = maxOf(maxAngle, angle)
        }
        assertTrue(maxAngle in 25f..30.5f, "max swing $maxAngle")
    }

    @Test
    fun `specs without motion and NaN cycles are untouched`() {
        val poses = PoseEngine.poses(base, ViewMode.Free(0.5f))
        assertEquals(poses, MotionEngine.apply(base, poses, 3f))
        val p2 = PoseEngine.poses(moving, ViewMode.Free(0.5f))
        assertEquals(p2, MotionEngine.apply(moving, p2, Float.NaN))
    }

    @TestFactory
    fun `every curated mechanism runs without NaN`(): List<DynamicTest> = File(
        root,
        "app/src/main/assets/curated",
    ).listFiles { f -> f.name.endsWith(".json") && f.name != "index.json" }!!
        .sortedBy { it.name }.map { f ->
            DynamicTest.dynamicTest(f.nameWithoutExtension) {
                val spec = curated(f.nameWithoutExtension)
                val conceptual = spec.id in setOf("language_model", "song", "paper")
                if (!conceptual) assertNotNull(spec.realSizeMeters)
                if (!conceptual && spec.id != "spark_plug") assertNotNull(spec.motion)
                listOf(0f, 0.37f, 1.9f, 12.5f).forEach { c ->
                    MotionEngine.apply(spec, PoseEngine.poses(spec, ViewMode.Free(0.5f)), c).forEach { p ->
                        assertTrue(p.position.x.isFinite() && p.position.y.isFinite() && p.rotation.w.isFinite())
                    }
                }
            }
        }

    @Test
    fun `planetary gear speeds follow the tooth counts`() {
        val spec = curated("planetary_gearset")
        val carrier = spec.motion!!.drivers.first { it.partId == "carrier" }.ratio
        assertTrue(abs(carrier - 18f / 68f) < 1e-3f)
    }

    // ---- 7 hands-on disassembly ----

    @Test
    fun `pulls add travel along the explode axis and carry children`() {
        val poses = PoseEngine.poses(
            base,
            ViewMode.Free(0f),
            pulls = mapOf("reflector" to 0.05f),
        ).associateBy { it.partId }
        assertTrue(near(Vec3(0.085f + 0.05f, 0f, 0f), poses.getValue("reflector").position))
        assertTrue(near(Vec3(0.08f + 0.05f, 0f, 0f), poses.getValue("led").position), "led rides on the reflector")
    }

    @Test
    fun `pull projection and clamping`() {
        val reflector = base.parts.first { it.id == "reflector" }
        assertEquals(0.03f, PullMath.project(reflector, Vec3(0.03f, 0.5f, 0f)), 1e-6f)
        assertEquals(0f, PullMath.clamp(reflector, -1f, 0.2f))
        assertEquals(PullMath.maxPull(reflector, 0.2f), PullMath.clamp(reflector, 9f, 0.2f))
        assertEquals(0f, PullMath.clamp(reflector, Float.NaN, 0.2f))
        val noAxis = reflector.copy(explodeAxis = listOf(0f, 0f, 0f), explodeDistance = 0f)
        assertEquals(0f, PullMath.maxPull(noAxis, 0.2f))
    }

    @Test
    fun `owner to model delta round trips through yaw and scale`() {
        val fit = Fit(Vec3(0.1f, 0f, 0f), 2f)
        val delta = Vec3(0.02f, 0.01f, -0.04f)
        val model = PullMath.ownerDeltaToModel(delta, fit, 0.7f)
        val back = Quat4.axisAngle(Vec3(0f, 1f, 0f), 0.7f).rotate(model * fit.scale)
        assertTrue(near(delta, back))
    }

    // ---- 8 reassembly challenge ----

    @Test
    fun `challenge accepts parts of the current step in any order and finishes`() {
        var s = ChallengeEngine.start(base, 0L)
        assertEquals(setOf("body"), s.placed, "base parts start placed")
        assertEquals(ChallengeEngine.Outcome.WRONG, ChallengeEngine.select(s, "led", 1000L).second)
        var r = ChallengeEngine.select(s, "battery_b", 1000L)
        assertEquals(ChallengeEngine.Outcome.CORRECT, r.second)
        r = ChallengeEngine.select(r.first, "battery_a", 2000L)
        assertEquals(ChallengeEngine.Outcome.STEP_COMPLETE, r.second)
        r = ChallengeEngine.select(r.first, "battery_a", 2000L)
        assertEquals(ChallengeEngine.Outcome.ALREADY_PLACED, r.second)
        r = ChallengeEngine.select(r.first, "led", 3000L)
        r = ChallengeEngine.select(r.first, "reflector", 10_000L)
        assertEquals(ChallengeEngine.Outcome.FINISHED, r.second)
        s = r.first
        assertTrue(s.finished)
        assertEquals(10L, ChallengeEngine.elapsedSeconds(s, 99_999L))
        assertEquals(1000 - 4 * 10, ChallengeEngine.score(s, 99_999L))
        assertEquals(ChallengeEngine.Outcome.IGNORED, ChallengeEngine.select(s, "led", 11_000L).second)
    }

    @Test
    fun `hints appear after two misses on a step and reset on the next`() {
        var s = ChallengeEngine.start(base, 0L)
        s = ChallengeEngine.select(s, "led", 0L).first
        assertTrue(ChallengeEngine.hints(s).isEmpty())
        s = ChallengeEngine.select(s, "reflector", 0L).first
        assertEquals(setOf("battery_a", "battery_b"), ChallengeEngine.hints(s))
        s = ChallengeEngine.select(s, "battery_a", 0L).first
        s = ChallengeEngine.select(s, "battery_b", 0L).first
        assertTrue(ChallengeEngine.hints(s).isEmpty())
        assertEquals(2, s.mistakes)
    }

    @Test
    fun `score floors at zero and stars map to thresholds`() {
        val s = ChallengeEngine.start(base, 0L).copy(mistakes = 30)
        assertEquals(0, ChallengeEngine.score(s, 600_000L))
        assertEquals(3, ChallengeEngine.stars(800))
        assertEquals(2, ChallengeEngine.stars(799))
        assertEquals(1, ChallengeEngine.stars(0))
    }

    @Test
    fun `challenge view scatters unplaced parts beyond the full explode`() {
        val poses = PoseEngine.poses(
            base,
            ViewMode.Challenge(setOf("body"), hints = setOf("led")),
        ).associateBy { it.partId }
        assertTrue(near(Vec3(0.025f, 0.16f * 1.25f, 0f), poses.getValue("battery_b").position))
        assertEquals(Emphasis.CURRENT, poses.getValue("led").emphasis)
        assertTrue(near(Vec3(0f, 0f, 0f), poses.getValue("body").position))
    }

    // ---- 9 cutaway ----

    @Test
    fun `cutaway sweeps from nothing to everything, front first`() {
        val poses = listOf(
            PartPose("front", Vec3(0f, 0f, 0.2f), Quat4.IDENTITY, 0f, Emphasis.NORMAL),
            PartPose("mid", Vec3(0f, 0f, 0f), Quat4.IDENTITY, 0f, Emphasis.NORMAL),
            PartPose("back", Vec3(0f, 0f, -0.2f), Quat4.IDENTITY, 0f, Emphasis.NORMAL),
        )
        val fit = Fit(Vec3.ZERO, 1f)
        assertTrue(Cutaway.cutParts(poses, fit, 0f, 0f).isEmpty())
        assertEquals(setOf("front"), Cutaway.cutParts(poses, fit, 0f, 0.3f))
        assertEquals(setOf("front", "mid"), Cutaway.cutParts(poses, fit, 0f, 0.6f))
        assertEquals(setOf("front", "mid", "back"), Cutaway.cutParts(poses, fit, 0f, 1f))
        // Turned 180 degrees, the back part faces the viewer and is cut first.
        assertEquals(setOf("back"), Cutaway.cutParts(poses, fit, Math.PI.toFloat(), 0.3f))
    }

    // ---- 11 real size ----

    @Test
    fun `real scale knows when life size fits and picks a reference`() {
        val spec = fixture("valid_v11_motion_tour.json")
        val size = PoseEngine.assembledSize(spec)
        val modelSize = maxOf(size.x, size.y, size.z)
        val life = RealScale.info(spec, shownScale = 0.17f / modelSize, maxShown = 0.8f)!!
        assertTrue(life.fits)
        assertEquals("1:1", life.ratioText)
        assertEquals(RealScale.Reference.HAND, life.reference)
        val small = RealScale.info(spec.copy(realSizeMeters = 3.5f), shownScale = 0.5f / modelSize, maxShown = 0.8f)!!
        assertFalse(small.fits)
        assertEquals("1:7", small.ratioText)
        assertEquals(RealScale.Reference.PERSON, small.reference)
        assertEquals(1.75f * 0.5f / 3.5f, small.referenceShownMeters, 1e-4f)
        assertNull(RealScale.info(base, 1f, 1f))
        assertEquals("19 cm", RealScale.describe(0.19f))
        assertEquals("3.5 m", RealScale.describe(3.5f))
    }

    // ---- 12 labels ----

    @Test
    fun `labels go to the part's side, keep their spacing and stay in bounds`() {
        val anchors = (0 until 10).associate { i -> "p$i" to Vec3(if (i % 2 == 0) 0.1f else -0.1f, 0.01f * i, 0f) }
        val labels = LabelLayout.layout(anchors, Vec3.ZERO, radius = 0.4f, spacing = 0.06f, limit = 0.3f)
        assertEquals(10, labels.size)
        labels.forEach { l ->
            assertEquals(if (l.anchor.x >= 0f) 0.4f else -0.4f, l.position.x)
            assertTrue(l.position.y in -0.3001f..0.3001f)
        }
        listOf(1f, -1f).forEach { side ->
            val ys = labels.filter { it.position.x * side > 0 }.map { it.position.y }.sortedDescending()
            ys.zipWithNext().forEach { (a, b) -> assertTrue(a - b >= 0.06f - 1e-5f, "spacing $a $b") }
        }
        val crowded = (0 until 12).associate { "c$it" to Vec3(0.1f, -0.29f, 0f) }
        val placed = LabelLayout.layout(crowded, Vec3.ZERO, 0.4f, 0.05f, 0.3f)
        assertTrue(placed.all { it.position.y >= -0.3001f }, "pushed up from the floor")
        assertTrue(LabelLayout.pick(curated("v8_engine"), 5).size == 5)
    }

    // ---- 13 tour ----

    @Test
    fun `built tour covers intro, explode, every step and an outro`() {
        val tour = TourBuilder.build(base)
        assertEquals(base.steps.size + 3, tour.size)
        assertEquals(1f, tour[1].explode)
        assertEquals(0, tour[2].stepIndex)
        assertEquals(base.steps[1].partIds, tour[3].partIds)
        assertTrue(tour.all { it.text.isNotBlank() })
    }

    @Test
    fun `authored tour is used when present`() {
        val tour = TourBuilder.build(moving)
        assertEquals(3, tour.size)
        assertEquals("A flashlight.", tour[0].text)
        assertEquals(0.5f, tour[2].explode)
        assertTrue(TourBuilder.secondsFor("one two three") >= 3f)
        assertTrue(TourBuilder.secondsFor("word ".repeat(52)) > 20f)
    }

    // ---- 14 review ----

    @Test
    fun `leitner moves missed questions up boxes and retires them`() {
        val now = 1_000_000L
        assertNull(Leitner.onAnswer(null, "m", 0, correct = true, nowMs = now), "never missed: nothing to review")
        var item = Leitner.onAnswer(null, "m", 0, correct = false, nowMs = now)!!
        assertEquals(1, item.box)
        assertEquals(now, item.dueAtMs)
        item = Leitner.onAnswer(item, "m", 0, correct = true, nowMs = now)!!
        assertEquals(2, item.box)
        assertEquals(now + 86_400_000L, item.dueAtMs)
        repeat(3) { item = Leitner.onAnswer(item, "m", 0, correct = true, nowMs = now)!! }
        assertEquals(5, item.box)
        assertNull(Leitner.onAnswer(item, "m", 0, correct = true, nowMs = now))
        assertEquals(1, Leitner.onAnswer(item, "m", 0, correct = false, nowMs = now)!!.box)
        val due = Leitner.due(
            listOf(item.copy(dueAtMs = now + 5), item.copy(questionIndex = 1, dueAtMs = now - 5)),
            now,
        )
        assertEquals(listOf(1), due.map { it.questionIndex })
        assertTrue(Badge.mastered(Badge.entries.toSet()))
        assertFalse(Badge.mastered(setOf(Badge.QUIZ_PERFECT)))
    }

    // ---- 5 and 20 overlays ----

    private fun overlay(spec: SceneSpec, mark: String) = TextOverlay(
        depth = Depth.KID,
        language = Language.ES,
        title = "$mark ${spec.title}",
        summary = "$mark summary",
        parts = spec.parts.map { PartText(it.id, "$mark ${it.name}".take(40), "$mark f", "$mark x") },
        steps = spec.steps.map { "$mark step" },
        quiz = spec.quiz.map { QuizText("$mark q", listOf("a", "b", "c", "d"), "$mark e") },
    )

    @Test
    fun `overlay replaces text only and keeps geometry and answers`() {
        val o = overlay(base, "ES")
        assertTrue(Overlays.validate(base, o).isEmpty())
        val out = Overlays.apply(base, o)
        assertEquals("ES Flashlight", out.title)
        assertEquals(base.parts.map { it.position }, out.parts.map { it.position })
        assertEquals(base.quiz.map { it.answerIndex }, out.quiz.map { it.answerIndex })
        assertTrue(SpecValidator.isValid(out))
    }

    @Test
    fun `overlay that misses parts or breaks limits is rejected and not applied`() {
        val missing = overlay(base, "x").let { it.copy(parts = it.parts.drop(1)) }
        assertFalse(Overlays.validate(base, missing).isEmpty())
        assertEquals(base, Overlays.apply(base, missing))
        val tooLong = overlay(base, "x").copy(summary = "s".repeat(500))
        assertEquals(base, Overlays.apply(base, tooLong))
        val threeOptions = overlay(base, "x").let { o ->
            o.copy(
                quiz = o.quiz.map {
                    it.copy(options = listOf("a", "b", "c"))
                },
            )
        }
        assertFalse(Overlays.validate(base, threeOptions).isEmpty())
        assertEquals(base, Overlays.apply(base, null))
    }

    // ---- 2, 3, 16 contracts ----

    @Test
    fun `context is compact and keeps full text for the focus part`() {
        val spec = curated("v8_engine")
        val ctx = ContextBuilder.build(spec, focusPartId = "crankshaft")
        assertEquals("crankshaft", ctx.focusPartId)
        assertNotNull(ctx.parts.first { it.id == "crankshaft" }.failureEffect)
        assertNull(ctx.parts.first { it.id == "flywheel" }.failureEffect)
        assertTrue(ContextBuilder.encode(ctx).length < 24_000)
        assertNull(ContextBuilder.build(spec, focusPartId = "ghost").focusPartId)
        assertTrue(ContextBuilder.build(spec, fullText = true).parts.all { it.failureEffect != null })
    }

    @Test
    fun `answers and failure chains drop unknown parts and cap sizes`() {
        val a = AskAnswer("x".repeat(900), listOf("fan", "ghost", "fan")).sanitized(curated("jet_engine"))
        assertEquals(600, a.answer.length)
        assertEquals(listOf("fan"), a.mentionedPartIds)
        val chain = FailureChain(
            "s",
            (0 until 20).map { FailureLink(if (it == 3) "ghost" else "piston_l1", "e") } +
                listOf(FailureLink("crankshaft", "e")),
        ).sanitized(curated("v8_engine"))
        assertEquals(listOf("piston_l1", "crankshaft"), chain.links.map { it.partId })
        val offline = FailureChain.offline(base, "reflector")!!
        assertTrue(offline.offline)
        assertEquals(listOf("reflector", "led"), offline.links.map { it.partId })
        assertNull(FailureChain.offline(base, "ghost"))
    }

    @Test
    fun `offline comparison finds shared parts and counts`() {
        val c = Comparison.offline(curated("gearbox"), curated("planetary_gearset"))
        assertTrue(c.offline)
        assertTrue(c.similarities.any { "gears" in it })
        assertTrue(c.differences.first().contains("parts"))
        assertTrue(c.similarities.any { it.startsWith("Both have:") && "input shaft" in it })
    }

    // ---- 15 share codes ----

    @Test
    fun `share codes normalize and reject lookalikes`() {
        assertEquals("K7M2QX", ShareCode.normalize("k7m-2qx"))
        assertEquals("K7M2QX", ShareCode.normalize(" K7M 2QX "))
        assertNull(ShareCode.normalize("K7M2Q"))
        assertNull(ShareCode.normalize("K7M2Q0"))
        assertNull(ShareCode.normalize("K7M2QI"))
    }

    @Test
    fun `fromTo rotates one direction onto another, including opposites`() {
        listOf(Vec3(1f, 0f, 0f), Vec3(0f, -1f, 0f), Vec3(0.3f, 0.4f, -0.8f), Vec3(0f, 1f, 0f)).forEach { to ->
            val q = Quat4.fromTo(Vec3(0f, 1f, 0f), to)
            assertTrue(near(to.normalized(), q.rotate(Vec3(0f, 1f, 0f))), "to $to")
        }
    }

    // ---- 17 geometry checker ----

    @Serializable
    data class GeoCase(val file: String, val codes: List<String>)

    @TestFactory
    fun `geometry fixtures report exactly the expected issue codes`(): List<DynamicTest> {
        val dir = File(root, "schema/fixtures/geometry")
        val cases = Json.decodeFromString<List<GeoCase>>(File(dir, "manifest.json").readText())
        val json = Json { encodeDefaults = true }
        return cases.map { c ->
            DynamicTest.dynamicTest(c.file) {
                val parsed = SpecParser.parse(File(dir, c.file).readText()) as? ParseResult.Ok
                val spec = parsed?.spec ?: fail("${c.file} invalid")
                val codes = GeometryLint.check(spec).issues.map {
                    json.encodeToString(GeometryLint.Code.serializer(), it.code).trim('"')
                }.toSet().sorted()
                assertEquals(c.codes, codes, c.file)
            }
        }
    }

    @TestFactory
    fun `curated models have no geometry errors`(): List<DynamicTest> = File(
        root,
        "app/src/main/assets/curated",
    ).listFiles { f -> f.name.endsWith(".json") && f.name != "index.json" }!!
        .sortedBy { it.name }.map { f ->
            DynamicTest.dynamicTest(f.nameWithoutExtension) {
                val report = GeometryLint.check(curated(f.nameWithoutExtension))
                assertEquals(0, report.errors, "${f.name}: ${report.issues}")
                assertTrue(report.score >= 60, "${f.name} scored ${report.score}: ${report.issues}")
            }
        }
}
