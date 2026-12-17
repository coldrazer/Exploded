import { describe, expect, it } from "vitest";
import { parseSpecText } from "../src/schema";
import { fixture } from "./helpers";

interface Entry {
  file: string;
  expect: "ok" | "malformed" | "invalid";
  path?: string;
}

const manifest = JSON.parse(fixture("manifest.json")) as Entry[];

describe("shared SceneSpec fixtures (same files the Kotlin domain tests read)", () => {
  it("has at least 50 fixtures", () => {
    expect(manifest.length).toBeGreaterThanOrEqual(50);
  });

  for (const entry of manifest) {
    it(`${entry.file} -> ${entry.expect}`, () => {
      const outcome = parseSpecText(fixture(entry.file));
      expect(outcome.kind).toBe(entry.expect);
      if (entry.expect === "invalid" && outcome.kind === "invalid") {
        expect(outcome.issues.map((i) => i.path)).toContain(entry.path);
      }
    });
  }
});
