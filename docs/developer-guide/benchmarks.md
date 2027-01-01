# Build-time benchmark

`BuildTimeBenchmarkTest` in `kraft-gradle-plugin` measures what Kraft costs a build and what an incremental rebuild costs. It is opt-in and never asserts on timings: CI runners are too noisy for a threshold that would not flake.

## Run it

```
./gradlew :kraft-gradle-plugin:test --tests '*BuildTimeBenchmarkTest*' -Pkraft.benchmark=true
```

The table lands in `kraft-gradle-plugin/build/reports/kraft-benchmark.md` and is printed in the test output. Without `-Pkraft.benchmark=true` the test is skipped.

## What it measures

For each mapper count N (10, 50, 200, 500) it generates a kotlin-jvm project with N data-class pairs and N `@MapConfig` objects, each pair having four properties (one a `List<String>`), and times the whole `compileKotlin` Gradle invocation through TestKit:

| Column | Scenario |
|---|---|
| clean, no Kraft | `clean` then build, same N model pairs, no KSP and no Kraft plugin |
| clean, Kraft | `clean` then build with KSP and the Kraft plugin |
| no-op rebuild | build again with no change |
| edit one mapped class | touch one file that holds a mapped class, rebuild |
| edit unrelated file | touch a file no mapper uses, rebuild |

Each number is the median of 3 runs after 1 warm-up run. The metric is wall-clock of the whole invocation (Gradle's configuration phase included), not the KSP task alone. The builds reuse one warm Gradle daemon, so daemon and Kotlin compiler start-up costs are not in the numbers.

## Recorded result

Recorded 2027-01-01 in a 4-CPU cloud container, JDK 21, Kotlin 2.2.21, KSP 2.3.3, Kraft 0.15.0, default Gradle of the build (8.13):

| mappers | clean, no Kraft | clean, Kraft | no-op rebuild | edit one mapped class | edit unrelated file |
|---|---|---|---|---|---|
| 10 | 1101 ms | 1503 ms | 221 ms | 713 ms | 488 ms |
| 50 | 1260 ms | 2300 ms | 174 ms | 743 ms | 531 ms |
| 200 | 2285 ms | 4190 ms | 169 ms | 738 ms | 511 ms |
| 500 | 3054 ms | 7127 ms | 144 ms | 804 ms | 627 ms |

How to read it:

- Kraft adds about 0.4 s at 10 mappers and about 4 s at 500, roughly 8 ms per mapper on a clean build.
- Incremental cost does not grow with the mapper count: editing a mapped class costs about 0.2 s more than editing an unrelated file, from 10 to 500 mappers. KSP reprocesses only the dirty mapper.
- A no-change rebuild is 150 to 220 ms, which is Gradle's own up-to-date check.

Absolute numbers do not transfer: another machine, a cold daemon, a module with real model classes or a larger Kotlin compilation will differ. Compare runs on the same machine only. The benchmark also does not cover a Kotlin Multiplatform module, where KSP reprocesses every file and the first rebuild after a clean build runs it once more (see `IncrementalPrecisionFunctionalTest`).
