import { checkAnswer, checkChain, checkComparison, checkTexts, LANGUAGES, type ModelContext } from "./contracts";
import type { ToolCall } from "./claude";

/** Prompts and tool schemas for the add-on endpoints (ask, what-if, rewrite, compare). */

const str = (max: number) => ({ type: "string", maxLength: max });

export function askCall(context: ModelContext, partId: string, question: string): ToolCall<{ answer: string; mentionedPartIds: string[] }> {
  return {
    system: `You explain one part of a 3D teaching model to a curious person looking at it in mixed reality.
Answer the question using the model context (JSON) and correct physics, in 2 to 5 sentences and at most 120 words of plain language.
If the question isn't about this object, or asks for anything unsafe, say briefly that you can only explain how this object works.
Put the ids of the context's parts you mention in mentionedPartIds.`,
    user: `Model context:\n${JSON.stringify(context)}\n\nSelected part: ${partId}\nQuestion: ${question}`,
    tool: {
      name: "answer_question",
      description: "Answer the question about the selected part.",
      input_schema: {
        type: "object",
        additionalProperties: false,
        required: ["answer"],
        properties: { answer: str(600), mentionedPartIds: { type: "array", maxItems: 8, items: { type: "string" } } },
      },
    },
    allowDecline: false,
    check: (input) => checkAnswer(input, context),
    maxTokens: 4000,
  };
}

export function whatIfCall(context: ModelContext, partId: string, scenario?: string) {
  return {
    system: `You trace how a failure spreads through a mechanism, for a 3D teaching model.
Given the model context (JSON) and the part that fails, return the chain in the order it happens:
the first link is the failed part itself, then each part affected next, each with a one-sentence effect.
Usually 2 to 8 links. Use only part ids from the context. The summary says, in one or two sentences, what the user would notice.`,
    user: `Model context:\n${JSON.stringify(context)}\n\nFailed part: ${partId}${scenario ? `\nHow it fails: ${scenario}` : ""}`,
    tool: {
      name: "emit_failure_chain",
      description: "Return the failure chain.",
      input_schema: {
        type: "object",
        additionalProperties: false,
        required: ["summary", "links"],
        properties: {
          summary: str(280),
          links: {
            type: "array",
            minItems: 1,
            maxItems: 12,
            items: { type: "object", additionalProperties: false, required: ["partId", "effect"], properties: { partId: { type: "string" }, effect: str(200) } },
          },
        },
      },
    },
    allowDecline: false,
    check: (input: unknown) => checkChain(input, context, partId),
    maxTokens: 4000,
  } satisfies ToolCall<unknown>;
}

const DEPTH_GUIDE: Record<string, string> = {
  kid: "for a curious 10-year-old: short sentences, everyday comparisons, no jargon",
  student: "for a high-school or early college student: correct terms, each briefly explained",
  engineer: "for an engineer: precise terminology and mechanisms, with typical numbers only where well established",
};

export function rewriteCall(
  context: ModelContext,
  quiz: Array<{ question: string; options: string[]; explanation: string }>,
  depth: string,
  language: keyof typeof LANGUAGES,
) {
  return {
    system: `You rewrite every reader-facing string of a 3D teaching model ${DEPTH_GUIDE[depth] ?? DEPTH_GUIDE.student}.
Write everything in ${LANGUAGES[language]}. Keep the facts. Keep every part id exactly, one caption per step in the same order,
and the three quiz items in the same order with their options in the same order, so the correct option stays in the same position.
Limits: title 60, summary 400, name 40, function and failureEffect 280, caption 160, question 200, option 100, explanation 280 characters.`,
    user: `Model context (JSON, all text):\n${JSON.stringify(context)}\n\nQuiz:\n${JSON.stringify(quiz)}`,
    tool: {
      name: "emit_texts",
      description: "Return the rewritten texts.",
      input_schema: {
        type: "object",
        additionalProperties: false,
        required: ["title", "summary", "parts", "steps", "quiz"],
        properties: {
          title: str(60),
          summary: str(400),
          parts: {
            type: "array",
            items: {
              type: "object",
              additionalProperties: false,
              required: ["id", "name", "function", "failureEffect"],
              properties: { id: { type: "string" }, name: str(40), function: str(280), failureEffect: str(280) },
            },
          },
          steps: { type: "array", items: str(160) },
          quiz: {
            type: "array",
            minItems: 3,
            maxItems: 3,
            items: {
              type: "object",
              additionalProperties: false,
              required: ["question", "options", "explanation"],
              properties: { question: str(200), options: { type: "array", minItems: 4, maxItems: 4, items: str(100) }, explanation: str(280) },
            },
          },
        },
      },
    },
    allowDecline: false,
    check: (input: unknown) => checkTexts(input, context),
    maxTokens: 40000,
  } satisfies ToolCall<unknown>;
}

export function compareCall(a: ModelContext, b: ModelContext) {
  return {
    system: `You compare how two mechanisms work, for people looking at both 3D models side by side.
Be concrete about the parts each uses and why. summary: 2 or 3 sentences. Up to 5 similarities and 6 differences, one sentence each (160 characters max).`,
    user: `Model A:\n${JSON.stringify(a)}\n\nModel B:\n${JSON.stringify(b)}`,
    tool: {
      name: "emit_comparison",
      description: "Return the comparison.",
      input_schema: {
        type: "object",
        additionalProperties: false,
        required: ["summary", "similarities", "differences"],
        properties: {
          summary: str(400),
          similarities: { type: "array", maxItems: 5, items: str(160) },
          differences: { type: "array", minItems: 1, maxItems: 6, items: str(160) },
        },
      },
    },
    allowDecline: false,
    check: (input: unknown) => checkComparison(input),
    maxTokens: 4000,
  } satisfies ToolCall<unknown>;
}
