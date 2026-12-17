package com.lennie.exploded.domain

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MathAndRulesTest {

    private fun near(a: Vec3, b: Vec3) = abs(a.x - b.x) < 1e-5f && abs(a.y - b.y) < 1e-5f && abs(a.z - b.z) < 1e-5f

    @Test
    fun `90 degrees about Z turns +X into +Y`() {
        val q = Quat4.fromEulerDegrees(0f, 0f, 90f)
        assertTrue(near(Vec3(0f, 1f, 0f), q.rotate(Vec3(1f, 0f, 0f))))
    }

    @Test
    fun `90 degrees about X turns +Y into +Z`() {
        val q = Quat4.fromEulerDegrees(90f, 0f, 0f)
        assertTrue(near(Vec3(0f, 0f, 1f), q.rotate(Vec3(0f, 1f, 0f))))
    }

    @Test
    fun `euler order is X then Y then Z`() {
        // +Y -> (X 90) -> +Z -> (Y 90) -> +X
        val q = Quat4.fromEulerDegrees(90f, 90f, 0f)
        assertTrue(near(Vec3(1f, 0f, 0f), q.rotate(Vec3(0f, 1f, 0f))))
    }

    @Test
    fun `quaternions stay unit length`() {
        val q = Quat4.fromEulerDegrees(33f, -71f, 250f)
        val len = kotlin.math.sqrt(q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w)
        assertTrue(abs(1f - len) < 1e-5f)
    }

    @Test
    fun `zero vector normalizes to zero instead of NaN`() {
        assertEquals(Vec3.ZERO, Vec3.ZERO.normalized())
    }

    @Test
    fun `prompt boundaries`() {
        assertIs<PromptRules.Check.Rejected>(PromptRules.check(""))
        assertIs<PromptRules.Check.Rejected>(PromptRules.check("  ab  "))
        assertIs<PromptRules.Check.Ok>(PromptRules.check("abc"))
        assertIs<PromptRules.Check.Ok>(PromptRules.check("a".repeat(200)))
        assertIs<PromptRules.Check.Rejected>(PromptRules.check("a".repeat(201)))
        assertIs<PromptRules.Check.Rejected>(PromptRules.check("jet\u0000engine"))
    }

    @Test
    fun `normalization collapses whitespace and case`() {
        assertEquals("how does a jet engine work?", PromptRules.normalize("  How  does a\tJET engine\nwork?  "))
    }

    @Test
    fun `unicode prompts are accepted`() {
        val check = PromptRules.check("¿Cómo funciona un motor a reacción? ✈️")
        assertIs<PromptRules.Check.Ok>(check)
    }

    @Test
    fun `quiz scoring ignores unanswered and out of range answers`() {
        val q = listOf(
            QuizItem("a", listOf("1", "2", "3", "4"), 0, "e"),
            QuizItem("b", listOf("1", "2", "3", "4"), 3, "e"),
            QuizItem("c", listOf("1", "2", "3", "4"), 1, "e"),
        )
        assertEquals(2, QuizScoring.score(q, listOf(0, 3, null)))
        assertEquals(0, QuizScoring.score(q, listOf(9, -1)))
        assertEquals(3, QuizScoring.score(q, listOf(0, 3, 1, 2)))
    }

    @Test
    fun `oversized spec is rejected before parsing`() {
        val huge = "{\"x\":\"" + "a".repeat(SpecLimits.MAX_SPEC_BYTES) + "\"}"
        assertIs<ParseResult.Malformed>(SpecParser.parse(huge))
    }

    @Test
    fun `encode then parse round trips`() {
        val raw = java.io.File(
            System.getProperty("exploded.repoRoot") ?: "..",
            "schema/fixtures/valid_all_primitives.json",
        ).readText()
        val spec = (SpecParser.parse(raw) as ParseResult.Ok).spec
        val again = SpecParser.parse(SpecParser.encode(spec))
        assertEquals(ParseResult.Ok(spec), again)
    }
}
