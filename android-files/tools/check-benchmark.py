#!/usr/bin/env python3
"""Compares Macrobenchmark results with benchmark-limits.json. Exit 1 if a limit is exceeded or a limited metric is missing.

  check-benchmark.py benchmarkData.json benchmark-limits.json

A missing metric fails on purpose: a renamed test or metric must not turn the check off without anyone noticing.
Writes a markdown table to $GITHUB_STEP_SUMMARY when it is set.
"""
import json, os, sys


def stat(bench, path):
    """'timeToInitialDisplayMs.median' -> value, looking in metrics (min/median/max) and sampledMetrics (P50/P90/P95/P99)."""
    metric, _, name = path.rpartition(".")
    for group in ("metrics", "sampledMetrics"):
        v = bench.get(group, {}).get(metric, {}).get(name)
        if isinstance(v, (int, float)):
            return float(v)
    return None


def main():
    data = json.load(open(sys.argv[1]))
    limits = {k: v for k, v in json.load(open(sys.argv[2])).items() if not k.startswith("_")}
    by_name = {}
    for b in data.get("benchmarks", []):
        by_name[b["name"]] = b
    rows, failed = [], False
    for test, checks in limits.items():
        b = by_name.get(test)
        for path, limit in checks.items():
            v = stat(b, path) if b else None
            if v is None:
                status, shown = "MISSING", "-"
                failed = True
            else:
                status, shown = ("FAIL", f"{v:.1f}") if v > limit else ("ok", f"{v:.1f}")
                failed |= status == "FAIL"
            rows.append((test, path, shown, limit, status))
    lines = ["| test | metric | result | limit | |", "|---|---|---|---|---|"]
    lines += [f"| {t} | {p} | {s} | {l} | {st} |" for t, p, s, l, st in rows]
    text = "\n".join(lines)
    print(text)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
            f.write("### Zile benchmarks\n\n" + text + "\n")
    if failed:
        print("\nBenchmark check failed: a limit was exceeded or a metric is missing.", file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()
