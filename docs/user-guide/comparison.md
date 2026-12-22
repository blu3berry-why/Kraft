# Kraft compared with MapStruct and Konvert

This page helps you decide whether Kraft fits your project. It is written to be fair: it says where Kraft is the weaker choice, and it dates every claim about another library, because those change.

*Competitor statements below were checked on 2026-10-11 (Konvert's Kotlin Multiplatform status again on 2026-12-07). Check the other library's own documentation before you rely on them.*

## At a glance

| | Kraft | Konvert | MapStruct |
|---|---|---|---|
| Processing | KSP, at compile time | KSP, at compile time | Java annotation processor (kapt from Kotlin) |
| Runtime cost | None: plain generated Kotlin | None | None |
| Kotlin Multiplatform | Yes: generated sources go into `commonMain` | Not in a release as of 2026-12-07; a multiplatform branch exists as a draft pull request | No: JVM only |
| Mapper shape | An annotated `object` (`@MapConfig`) or an annotation on the source or target class (`@MapTo` / `@MapFrom`), generating extension functions | An annotated interface or class (`@Konverter`) | An annotated interface or abstract class (`@Mapper`) |
| Output you call | `user.toUserDto()` | A mapper instance or the generated extension | A mapper instance |
| Layer-aware short names (`.toDomain()`) | Yes, [side aliases](side-aliases.md) | Not documented | No |
| Gradle setup | One [plugin](getting-started.md#the-gradle-plugin-recommended) line | KSP plus dependencies | kapt (or the annotation processor path) plus dependencies |

## Where Kraft is the better fit

- **You share code between Android, iOS and desktop.** Kraft is the one of the three built for Kotlin Multiplatform from the start: the mappers live in `commonMain`, and the build is covered by CI across a KSP, Gradle and Kotlin matrix (see [Getting Started](getting-started.md)).
- **You layer your code** (DTO, domain, entity) and want `.toDomain()` / `.toEntity()` without a hand-written wrapper file per feature.
- **You want mapper mistakes at compile time, with a stable code.** Every Kraft error and warning has a `KRAFT-` code in the [errors reference](errors.md), and a required target property with no source fails the build ([`KRAFT-E004`](errors.md#kraft-e004)) instead of producing a half-filled object.
- **You want generated code you can read.** The output is ordinary Kotlin in `build/generated`; the [processor report](processor-report.md) lists what was decided for each property.

## Where it is not

Be honest with yourself about these before you switch:

- **You are JVM-only and already happy with MapStruct.** MapStruct is mature, widely known, and has years of edge cases handled. Kraft gives you little on that side except Kotlin-native output.
- **You rely on a feature Kraft does not have.** Konvert ships built-in type converters (dates, numbers and similar) that Kraft leaves to your own [`@KraftConverter`](custom-converters.md); the [roadmap](../ROADMAP.md) lists what is open. Check the [features](basic-mapping.md) your mappers need first.
- **You want a runtime-configurable mapper.** Kraft generates plain functions; there is nothing to configure at runtime.

## And the small Kotlin Multiplatform mappers?

There are several small multiplatform mappers (komap, kMapper, KMapper, MapKt, kautoMapper). They are multiplatform-native but narrower in what they map. Where Kraft differs is type coverage (collections, maps, nested objects, enums, value classes) and the diagnostics around it, not the platform list.

## Moving from Konvert

See [Migrating from Konvert](migrating-from-konvert.md).
