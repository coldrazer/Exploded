import { readdirSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { parseSpecText } from "../src/schema";
import { repoRoot } from "./helpers";

const dir = resolve(repoRoot, "app", "src", "main", "assets", "curated");
const files = readdirSync(dir).filter((f) => f.endsWith(".json") && f !== "index.json");

describe("curated models pass the proxy validator too", () => {
  it("ships 24 models", () => expect(files).toHaveLength(24));
  for (const f of files) {
    it(f, () => {
      const outcome = parseSpecText(readFileSync(resolve(dir, f), "utf8"));
      if (outcome.kind !== "ok") throw new Error(`${f}: ${JSON.stringify(outcome)}`);
    });
  }
});
