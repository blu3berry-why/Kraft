# Proposal

## Why

#46 proved that a mapper follows an edit without `clean`, but nothing checks the other half of the incremental story: that Kraft does not redo work it does not need to, and nobody has measured what Kraft costs a build. Users ask both ("does it slow my build?", "does an unrelated edit re-run the processor?") and the docs have no number or guarantee to point at. This change pins the incremental behaviour with functional tests and adds a repeatable benchmark with a first set of numbers.

Roadmap: #36 (closes).

## What Changes

- **Incremental-precision functional tests** in `kraft-gradle-plugin` (TestKit, on the JVM and KMP module shapes #46 already uses): a rebuild with no change leaves the KSP task `UP-TO-DATE` (on a KMP module from the second rebuild on, see design D4); an edit to a file that neither contributes to nor is named by any mapper leaves the generated mapper file untouched (same bytes, same modified time) on a kotlin-jvm module.
- **A benchmark harness**: a TestKit-based test that generates N mappers (each with a small source/target pair), then times a clean build, a no-op rebuild, a rebuild after editing one mapped class and a rebuild after editing an unrelated file. It runs only when `-Pkraft.benchmark=true` is passed and writes a markdown table to `kraft-gradle-plugin/build/reports/kraft-benchmark.md`.
- **`docs/developer-guide/benchmarks.md`**: how to run the harness, what it measures, and one recorded result set with the machine it came from and the caveat that absolute numbers do not transfer.
- **User-guide note** on what Kraft guarantees for incremental builds.
- **Not in this change:** any processor change to make incremental processing finer-grained than it is today (a finding here becomes its own roadmap item), CI gating on timings, comparison with other mapper libraries.

No generated function signature changes, nothing breaking, no processor behaviour change.

## Capabilities

### New Capabilities
- `build/incremental-processing`: what Kraft promises about rebuilds: mapper follows edits, a no-change rebuild is up to date, unrelated edits leave mappers alone.

## Impact

- **Code:** test sources and a docs page only; no production code.
- **Tests:** `kraft-gradle-plugin/src/test/.../IncrementalPrecisionFunctionalTest.kt`, `BuildTimeBenchmarkTest.kt`.
- **Docs:** `docs/developer-guide/benchmarks.md` (+ mkdocs nav), `docs/user-guide` incremental note, `docs/ROADMAP.md` #36 status.
