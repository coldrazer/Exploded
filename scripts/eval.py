#!/usr/bin/env python3
"""Generation eval (add-on 18): runs a fixed prompt set through the proxy and reports quality.

Runs on its own, no Claude session needed. Standard library only.

  scripts/eval.py --proxy https://exploded-proxy.<you>.workers.dev --limit 8
  scripts/eval.py --proxy http://127.0.0.1:8787 --prompts scripts/eval_prompts.txt --min-pass 0.8
  scripts/eval.py --selftest            # offline: runs the whole pipeline against a fake proxy

The proxy's EVAL_KEY secret (env EXPLODED_EVAL_KEY, or --eval-key) makes every request a fresh
generation: no cache reads and no per-install limits. The daily spend cap still applies.

Writes to --out (default eval_out/<UTC timestamp>/):
  results.csv   one row per prompt: status, seconds, repaired, quality, issues, parts, steps, cost
  summary.md    pass rate, repair rate, median latency, mean quality, total cost, worst prompts
  chart.html    quality and latency per prompt as a self-contained SVG chart

Exit code 0 when the pass rate (HTTP 200 with quality >= --min-quality) is at least --min-pass.
"""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import html
import json
import os
import statistics
import sys
import threading
import time
import urllib.error
import urllib.request
from dataclasses import dataclass, field
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FIELDS = [
    "prompt", "status", "error", "seconds", "repaired", "quality",
    "issues", "parts", "steps", "motion", "input_tokens", "output_tokens", "usd",
]


@dataclass
class Result:
    prompt: str
    status: int
    error: str = ""
    seconds: float = 0.0
    repaired: bool = False
    quality: int | None = None
    issues: list[str] = field(default_factory=list)
    parts: int = 0
    steps: int = 0
    motion: bool = False
    input_tokens: int = 0
    output_tokens: int = 0
    usd: float = 0.0

    def passed(self, min_quality: int) -> bool:
        return self.status == 200 and self.quality is not None and self.quality >= min_quality

    def row(self) -> dict:
        return {
            "prompt": self.prompt,
            "status": self.status,
            "error": self.error,
            "seconds": f"{self.seconds:.2f}",
            "repaired": int(self.repaired),
            "quality": "" if self.quality is None else self.quality,
            "issues": " ".join(self.issues),
            "parts": self.parts,
            "steps": self.steps,
            "motion": int(self.motion),
            "input_tokens": self.input_tokens,
            "output_tokens": self.output_tokens,
            "usd": f"{self.usd:.5f}",
        }


# ---- HTTP ----

def post(url: str, body: dict, headers: dict, timeout: float) -> tuple[int, dict]:
    data = json.dumps(body).encode()
    req = urllib.request.Request(url, data=data, method="POST", headers={"content-type": "application/json", **headers})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as res:
            return res.status, json.loads(res.read() or b"{}")
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read() or b"{}")
        except json.JSONDecodeError:
            return e.code, {}


def register(proxy: str, timeout: float) -> str:
    status, body = post(f"{proxy}/register", {}, {}, timeout)
    if status != 200 or "token" not in body:
        raise SystemExit(f"register failed: HTTP {status} {body}")
    return body["token"]


def run_prompt(proxy: str, token: str, eval_key: str | None, prompt: str, timeout: float) -> Result:
    headers = {"authorization": f"Bearer {token}"}
    if eval_key:
        headers["x-eval-key"] = eval_key
    started = time.monotonic()
    try:
        status, body = post(f"{proxy}/generate", {"prompt": prompt}, headers, timeout)
    except (urllib.error.URLError, TimeoutError, OSError) as e:
        return Result(prompt, 0, error=f"network: {e}", seconds=time.monotonic() - started)
    seconds = time.monotonic() - started
    if status != 200:
        err = body.get("error", {}) if isinstance(body, dict) else {}
        return Result(prompt, status, error=str(err.get("code", "unknown")), seconds=seconds)
    spec = body.get("spec", {})
    quality = body.get("quality", {})
    usage = body.get("usage", {})
    return Result(
        prompt=prompt,
        status=status,
        seconds=seconds,
        repaired=bool(body.get("repaired")),
        quality=quality.get("score"),
        issues=sorted({i.get("code", "?") for i in quality.get("issues", [])}),
        parts=len(spec.get("parts", [])),
        steps=len(spec.get("steps", [])),
        motion=bool(spec.get("motion")),
        input_tokens=int(usage.get("inputTokens", 0)),
        output_tokens=int(usage.get("outputTokens", 0)),
        usd=float(usage.get("usd", 0.0)),
    )


# ---- reports ----

def summarize(results: list[Result], min_quality: int) -> dict:
    ok = [r for r in results if r.status == 200]
    qualities = [r.quality for r in ok if r.quality is not None]
    return {
        "prompts": len(results),
        "passed": sum(r.passed(min_quality) for r in results),
        "pass_rate": (sum(r.passed(min_quality) for r in results) / len(results)) if results else 0.0,
        "repair_rate": (sum(r.repaired for r in ok) / len(ok)) if ok else 0.0,
        "median_seconds": statistics.median([r.seconds for r in ok]) if ok else 0.0,
        "mean_quality": statistics.fmean(qualities) if qualities else 0.0,
        "usd": sum(r.usd for r in results),
        "errors": sorted({r.error for r in results if r.error}),
    }


def write_csv(path: Path, results: list[Result]) -> None:
    with path.open("w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=FIELDS)
        w.writeheader()
        for r in results:
            w.writerow(r.row())


def write_summary(path: Path, results: list[Result], s: dict, args: argparse.Namespace) -> None:
    worst = sorted(results, key=lambda r: (r.status == 200, r.quality if r.quality is not None else -1))[:5]
    lines = [
        "# EXPLODED generation eval",
        "",
        f"- Run: {dt.datetime.now(dt.timezone.utc).strftime('%Y-%m-%d %H:%M UTC')} against `{args.proxy}`",
        f"- Prompts: {s['prompts']}, passed {s['passed']} (quality >= {args.min_quality}): **{s['pass_rate']:.0%}**",
        f"- Repaired on the second round: {s['repair_rate']:.0%}",
        f"- Median latency: {s['median_seconds']:.1f} s; mean quality {s['mean_quality']:.1f} / 100",
        f"- Estimated cost: ${s['usd']:.4f}",
        f"- Error codes seen: {', '.join(s['errors']) or 'none'}",
        "",
        "## Lowest scoring prompts",
        "",
        "| Prompt | Status | Quality | Issues | Seconds |",
        "|---|---|---|---|---|",
    ]
    for r in worst:
        q = "" if r.quality is None else r.quality
        lines.append(f"| {r.prompt} | {r.status or r.error} | {q} | {' '.join(r.issues) or r.error} | {r.seconds:.1f} |")
    path.write_text("\n".join(lines) + "\n")


def write_chart(path: Path, results: list[Result], s: dict) -> None:
    """Two horizontal bar charts in one SVG: quality (0-100) and seconds, one row per prompt."""
    row_h, label_w, bar_w, gap = 22, 300, 260, 40
    height = 60 + row_h * len(results)
    max_s = max([r.seconds for r in results] + [1.0])
    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{label_w + 2 * bar_w + gap + 40}" height="{height}" '
        'font-family="system-ui, sans-serif" font-size="12">',
        f'<text x="{label_w}" y="20" font-weight="600">Quality (0-100)</text>',
        f'<text x="{label_w + bar_w + gap}" y="20" font-weight="600">Seconds</text>',
    ]
    for i, r in enumerate(results):
        y = 40 + i * row_h
        label = html.escape(r.prompt if len(r.prompt) <= 44 else r.prompt[:43] + "…")
        parts.append(f'<text x="{label_w - 8}" y="{y + 13}" text-anchor="end">{label}</text>')
        if r.status == 200 and r.quality is not None:
            w = bar_w * r.quality / 100
            color = "#2e7d32" if r.quality >= 80 else "#f9a825" if r.quality >= 60 else "#c62828"
            parts.append(f'<rect x="{label_w}" y="{y}" width="{w:.1f}" height="{row_h - 6}" fill="{color}"/>')
            parts.append(f'<text x="{label_w + w + 4:.1f}" y="{y + 13}">{r.quality}{" R" if r.repaired else ""}</text>')
        else:
            parts.append(f'<text x="{label_w}" y="{y + 13}" fill="#c62828">✗ {html.escape(r.error or str(r.status))}</text>')
        w2 = bar_w * r.seconds / max_s
        x2 = label_w + bar_w + gap
        parts.append(f'<rect x="{x2}" y="{y}" width="{w2:.1f}" height="{row_h - 6}" fill="#546e7a"/>')
        parts.append(f'<text x="{x2 + w2 + 4:.1f}" y="{y + 13}">{r.seconds:.1f}</text>')
    parts.append("</svg>")
    title = f"Pass {s['pass_rate']:.0%} · median {s['median_seconds']:.1f}s · mean quality {s['mean_quality']:.0f} · ${s['usd']:.4f}"
    path.write_text(
        "<!doctype html><meta charset='utf-8'><title>EXPLODED eval</title>"
        f"<body style='margin:24px'><h2 style='font-family:system-ui'>{html.escape(title)}</h2>"
        "<p style='font-family:system-ui;color:#555'>R = repaired on the second round.</p>"
        + "".join(parts)
        + "</body>"
    )


# ---- self-test: a fake proxy with every outcome ----

def _fake_proxy() -> tuple[ThreadingHTTPServer, str]:
    curated = ROOT / "app" / "src" / "main" / "assets" / "curated"
    spec = json.loads((curated / "flashlight.json").read_text())
    outcomes = {
        "clean": (200, {"spec": spec, "cached": False, "repaired": False,
                        "quality": {"score": 100, "issues": []},
                        "usage": {"inputTokens": 2000, "outputTokens": 3000, "usd": 0.051}}),
        "repaired": (200, {"spec": spec, "cached": False, "repaired": True,
                           "quality": {"score": 90, "issues": [{"code": "floating"}, {"code": "no_separation"}]},
                           "usage": {"inputTokens": 4000, "outputTokens": 6000, "usd": 0.102}}),
        "weak": (200, {"spec": spec, "cached": False, "repaired": False,
                       "quality": {"score": 45, "issues": [{"code": "coincident"}]}, "usage": {}}),
        "refused": (400, {"error": {"code": "content_refused", "message": "no"}}),
        "failed": (422, {"error": {"code": "generation_failed", "message": "no"}}),
    }

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):  # keep the console clean
            pass

        def _send(self, status: int, body: dict) -> None:
            data = json.dumps(body).encode()
            self.send_response(status)
            self.send_header("content-type", "application/json")
            self.send_header("content-length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_POST(self):  # noqa: N802 (http.server API)
            length = int(self.headers.get("content-length", "0"))
            body = json.loads(self.rfile.read(length) or b"{}")
            if self.path == "/register":
                return self._send(200, {"token": "tok"})
            if self.path == "/generate":
                if self.headers.get("authorization") != "Bearer tok" or self.headers.get("x-eval-key") != "k" * 24:
                    return self._send(401, {"error": {"code": "unauthorized"}})
                status, out = outcomes[body.get("prompt", "").split()[0]]
                return self._send(status, out)
            return self._send(404, {})

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return server, f"http://127.0.0.1:{server.server_address[1]}"


def selftest() -> int:
    import tempfile

    server, url = _fake_proxy()
    try:
        with tempfile.TemporaryDirectory() as tmp:
            prompts = Path(tmp) / "p.txt"
            prompts.write_text("# comment\nclean one\n\nrepaired two\nweak three\nrefused four\nfailed five\n")
            out = Path(tmp) / "out"
            code = main(["--proxy", url, "--eval-key", "k" * 24, "--prompts", str(prompts), "--out", str(out),
                         "--min-pass", "0.4", "--quiet"])
            rows = list(csv.DictReader((out / "results.csv").open()))
            summary = (out / "summary.md").read_text()
            chart = (out / "chart.html").read_text()
            checks = [
                (code == 0, "exit 0 at 40% when 2 of 5 pass"),
                ([r["status"] for r in rows] == ["200", "200", "200", "400", "422"], "statuses in prompt order"),
                (rows[1]["repaired"] == "1" and rows[1]["issues"] == "floating no_separation", "repair and issues recorded"),
                (rows[3]["error"] == "content_refused", "error code recorded"),
                ("**40%**" in summary and "$0.1530" in summary, "summary has pass rate and cost"),
                (chart.count("<rect") == 8 and "✗ content_refused" in chart, "chart draws every row"),
                (main(["--proxy", url, "--eval-key", "k" * 24, "--prompts", str(prompts), "--out", str(out),
                       "--min-pass", "0.5", "--quiet"]) == 1, "exit 1 below the pass bar"),
            ]
    finally:
        server.shutdown()
    failed = [msg for ok, msg in checks if not ok]
    for msg in failed:
        print(f"FAIL: {msg}")
    print("eval selftest:", "ok" if not failed else f"{len(failed)} failed")
    return 1 if failed else 0


# ---- main ----

def main(argv: list[str] | None = None) -> int:
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument("--proxy", default=os.environ.get("EXPLODED_PROXY_URL", ""), help="proxy base URL")
    p.add_argument("--eval-key", default=os.environ.get("EXPLODED_EVAL_KEY"), help="the proxy's EVAL_KEY secret")
    p.add_argument("--prompts", default=str(ROOT / "scripts" / "eval_prompts.txt"))
    p.add_argument("--limit", type=int, default=0, help="only the first N prompts (0 = all)")
    p.add_argument("--out", default="", help="output folder (default eval_out/<timestamp>)")
    p.add_argument("--min-quality", type=int, default=60)
    p.add_argument("--min-pass", type=float, default=0.8)
    p.add_argument("--timeout", type=float, default=120.0)
    p.add_argument("--quiet", action="store_true")
    p.add_argument("--selftest", action="store_true", help="run offline against a fake proxy")
    args = p.parse_args(argv)
    if args.selftest:
        return selftest()
    if not args.proxy:
        p.error("--proxy (or EXPLODED_PROXY_URL) is required")
    if not args.eval_key and not args.quiet:
        print("note: no eval key, so cached answers and per-install limits apply", file=sys.stderr)
    args.proxy = args.proxy.rstrip("/")

    prompts = [ln.strip() for ln in Path(args.prompts).read_text().splitlines() if ln.strip() and not ln.startswith("#")]
    if args.limit:
        prompts = prompts[: args.limit]
    out = Path(args.out or ROOT / "eval_out" / dt.datetime.now(dt.timezone.utc).strftime("%Y%m%dT%H%M%SZ"))
    out.mkdir(parents=True, exist_ok=True)

    token = register(args.proxy, args.timeout)
    results: list[Result] = []
    for i, prompt in enumerate(prompts, 1):
        r = run_prompt(args.proxy, token, args.eval_key, prompt, args.timeout)
        results.append(r)
        if not args.quiet:
            mark = "ok " if r.passed(args.min_quality) else "BAD"
            q = "-" if r.quality is None else r.quality
            print(f"[{i:>2}/{len(prompts)}] {mark} q={q:<3} {r.seconds:5.1f}s {'R ' if r.repaired else '  '}{r.error:<18} {prompt}")

    s = summarize(results, args.min_quality)
    write_csv(out / "results.csv", results)
    write_summary(out / "summary.md", results, s, args)
    write_chart(out / "chart.html", results, s)
    if not args.quiet:
        print(f"\npass {s['pass_rate']:.0%} · repaired {s['repair_rate']:.0%} · median {s['median_seconds']:.1f}s · "
              f"mean quality {s['mean_quality']:.1f} · ${s['usd']:.4f}\nreports in {out}")
    return 0 if s["pass_rate"] >= args.min_pass else 1


if __name__ == "__main__":
    sys.exit(main())
