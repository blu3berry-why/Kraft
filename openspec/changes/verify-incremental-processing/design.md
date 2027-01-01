# Design

Does not change the signature of generated functions. No `PropertyMappingStrategy` is touched: this change adds tests and docs only.

## D1. Reuse the #46 functional-test setup

`IncrementalProcessingFunctionalTest` already builds a throwaway project against the locally published plugin. The new tests copy its runner setup rather than extracting a shared base class, so the #46 file stays untouched and reviewable on its own. (A shared helper is a later cleanup, not worth a churn diff here.)

## D2. What "untouched" means for an unrelated edit

On kotlin-jvm, KSP processes only dirty files and keeps outputs of clean ones. The test asserts the generated mapper's bytes and `lastModified` are unchanged after editing an unrelated file. On KMP the metadata compilation reprocesses every file (see the #46 test comment), so the precision assertion is JVM-only and the KMP case only asserts the UP-TO-DATE no-op rebuild.

## D3. Benchmark is opt-in

The benchmark takes minutes and its numbers depend on the machine, so it is skipped unless `-Pkraft.benchmark=true` (forwarded as a system property by `kraft-gradle-plugin/build.gradle.kts`). It never asserts on timings. It reports the median of 3 measured runs after 1 warm-up run per scenario, in milliseconds of wall-clock time for the Gradle invocation (`compileKotlin`), plus the `kspKotlin` task's own duration is not available through TestKit without a build scan, so wall-clock of the whole invocation is the metric.

## D4. Finding: a KMP module settles after one extra KSP run

Measured with `--info` on a `kotlin-multiplatform` module with one `@MapConfig` mapper: build 1 runs `kspCommonMainKotlinMetadata`; build 2 runs it again because `kspConfig.commonSourceRoots` gained `build/generated/ksp/metadata/commonMain/kotlin/.../UserDtoToUserMapper.kt` (the plugin wires that directory into `commonMain`, so the file KSP wrote last time is now an input); build 3 is `UP-TO-DATE`. On kotlin-jvm build 2 is already `UP-TO-DATE`. The cost is one extra KSP run per clean build, not per build, so this change records it and does not change the plugin. If it matters, a later change can exclude the generated directory from the task's `commonSourceRoots`; that is a roadmap candidate, not part of #36.

## Assumptions (worker, reversible)

- **Metric is wall-clock of the whole `compileKotlin` invocation**, alternative: parse `--profile` output for the KSP task alone. Chosen for simplicity; a later PR can add `--profile` parsing.
- **Mapper counts 10 / 50 / 200 / 500.** Alternative: 1 / 100 / 1000. 500 shows the slope and keeps the run under about 5 minutes.
- **No timing assertions anywhere.** Alternative: a generous regression threshold in CI. Rejected: CI runners are noisy and would flake.
