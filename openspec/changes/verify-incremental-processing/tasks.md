# Tasks

> Branch: `worker/incremental-processing` off `main`. Test-first. Execution: inline (all groups are small and share one setup).

## 1. Incremental-precision tests

- [x] 1.1 Write `IncrementalPrecisionFunctionalTest` (kraft-gradle-plugin test): no-change rebuild gives the KSP task `UP-TO-DATE` (JVM on build 2, KMP on build 3, design D4); edit to an unrelated file leaves the generated mapper's bytes and modified time unchanged (JVM only, design D2). Verify with `./gradlew :kraft-gradle-plugin:test --tests '*IncrementalPrecisionFunctionalTest*'`. If a scenario fails because the processor really does extra work, record it as a roadmap finding instead of weakening the test.

## 2. Benchmark harness

- [x] 2.1 Write `BuildTimeBenchmarkTest`, skipped unless `-Pkraft.benchmark=true`, generating N mappers and timing clean, no-op, one-mapped-class edit and unrelated edit builds (design D3); write `build/reports/kraft-benchmark.md`. Forward the `kraft.benchmark` system property in `kraft-gradle-plugin/build.gradle.kts`. Verify it is skipped by a plain run and produces a table with `-Pkraft.benchmark=true`.
- [x] 2.2 Run the harness once and record the numbers in `docs/developer-guide/benchmarks.md` (machine, JDK, Gradle and Kotlin versions, the table, the caveat). Add the mkdocs nav entry.

## 3. Docs sweep and gate

- [x] 3.1 Docs sweep: grep `docs/ROADMAP.md`, `docs/user-guide/` and `.claude/skills/kraft-mappers/SKILL.md` for "incremental", "#36", "benchmark", "build time"; add the incremental-contract note to the user guide and set roadmap #36's heading to `done in <version> (verify-incremental-processing)`.
- [ ] 3.2 Full gate: detekt, `:kraft-ksp:jvmTest`, `:kraft-gradle-plugin:test`, KMP integration tests (CI is the authority for any of these the sandbox cannot run; say which).
