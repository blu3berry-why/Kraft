# Tasks

> Branch: a feature branch off `main` after the owner answers the open questions in design.md. Test-first: every group writes its failing compile-tests before the code. `kraft-core` has no test source set, so all tests live in `kraft-ksp/src/jvmTest` (package `sealed`). Per-group command: `./gradlew :kraft-ksp:jvmTest --tests '*sealed*'`. Tasks assume the recommended option of every open question; if an answer differs, adjust the named group first.

## 1. Model, scanning and pairing

- [ ] 1.1 Add `SealedMappingDescriptor` and `SealedBranch` (kind `CLASS | OBJECT | ENUM | SEALED`) to `kraft-core/.../model/descriptor`, `KRAFT-E075`, `KRAFT-E076`, `KRAFT-E077` to `KraftDiagnostic` with messages, and an `isSealedMappable` predicate in `MappableTypes.kt`; verify `:kraft-core` compiles
- [ ] 1.2 Add `SealedMappingScanner` for `@MapConfig` / `@MapFrom` / `@MapTo` pairs where both sides are sealed: pairing per design D3 (explicit `fieldMappings`, then same simple name), branch-kind classification, `E075` / `E077` reporting; route sealed interfaces past the `ClassKind.CLASS` filter in `ClassAnnotationScanner` (incl. `@MapReverse`) and route pairs whose target is sealed but whose source is not to the scanner's `E077` validation before the class path's target-constructor check, make the `KRAFT-W011` duplicate-target check sealed-aware, and wire the scanner into `AutoMapperProcessor` next to the enum scanner
- [ ] 1.3 Test `SealedPairingTest`: same-name pairing, renamed subtype, unknown `fieldMappings` source (exact `E075` line), unmatched source subtype (exact `E075` lines incl. fix line), extra target subtype silent; verify with `:kraft-ksp:jvmTest --tests '*SealedPairingTest'`
- [ ] 1.4 Test `SealedUnsupportedShapeTest`: only target sealed (E077), sealed source to concrete target unchanged, generic sealed pair, object paired with class (exact `E077` lines); a sealed type that is not mapped keeps today's `E015` / `E005` outcome

## 2. Generator

- [ ] 2.1 Add `SealedMapperGeneratorSpi` and its default provider mirroring `EnumMapperGeneratorSpi` / `EnumMapperGeneratorProvider` (`@ExperimentalKraftApi`, same `generatedPackage` / `generatedFunctionName` contract); emit `when (this)` with `is` branches and bare object references, no `else`, honouring visibility, `functionNameFormat` and `aliasEmitMode`
- [ ] 2.2 Resolve each class-pair branch to its subtype mapper: declared mapper wins, else the implicit nested derivation (design D5); sealed-pair branches of distinct sealed types call the inner sealed function; enum branches of distinct enums call the existing enum mapper or `@KraftConverter` for the pair, else derive it through the `AutoEnumMappingDeriver` path, and report `E077` with an `@MapEnum` fix line only when no mapper exists and the deriver returns no descriptor (design D5); a pair with the same type on both sides (class, enum or sealed) first looks for an applicable declared mapper and calls it, else is an identity branch checked before any derivation or the dependency-module rule (design D3); a pair of distinct enums with a dependency-module side requires `@MapEnum`, else `E077` (design A1)
- [ ] 2.3 Add the declaring file and every direct-subtype file of both sealed types to the generated file's `Dependencies` (design D8)
- [ ] 2.4 Test `SealedGeneratedCodeTest`: class and object subtypes (exact `when` shape), declared subtype mapper wins, nested sealed two-level mapping, inner pairing error reported once, enum subtype branch, identity branch for a shared enum subtype (including one from a dependency module), identity branch for a shared sealed subtype, shared concrete, sealed and enum subtypes each with and without a declared same-type mapper (declared non-identity mappings preserved; identity when none applies), an enum pair covered by an existing `@KraftConverter` (called, no `E077`), same-module enum pair with an unmatched entry (`E077` with `@MapEnum` fix line), cross-module enum pair of distinct enums with and without `@MapEnum`; verify with `:kraft-ksp:jvmTest --tests '*SealedGeneratedCodeTest'`
- [ ] 2.5 Test `SealedIncrementalTest`: a subtype added in a second file regenerates the mapper with the new branch (follow the existing incremental-regeneration test from #162)

## 3. Registration as a property mapper

- [ ] 3.1 Register each sealed mapper as a synthetic converter as `enumMappingsToConverterEntries` does for enums, including the `@KraftConverterDelegate` trampoline and a non-null `keyCollision` carried as a distinct "injectivity not proven" variant with its own `KRAFT-E064` reason text, not the `@MapEnum` collision wording (design D4), so single properties, list/set/array elements and map values resolve through it; keep the registered package and function name on the element operation, because `LeafOperationResolver.resolveElement` returns `ElementOp.Nested` for any synthetic entry and `CtorCallBuilder.nestedMapperMemberName` rebuilds default coordinates (a custom `SealedMapperGeneratorSpi` with other coordinates would otherwise call a missing function for list/set/array/map-value elements; the same defect exists on the enum path and is noted for a follow-up, not fixed here)
- [ ] 3.2 Test `SealedAsPropertyTest`: single property, `List<Shape>?` into non-null list (exact generated assignment), `Map<String, Shape>`, nullable property, and the unchanged `E005` when no sealed mapper is declared; a sealed type as a `Map` key is always refused by the existing `KRAFT-E064` rule (the sealed entry's `keyCollision` is non-null), for a many-to-one pairing and for a one-to-one pairing alike, with the exact `E064` reason text for the one-to-one case (no `@MapEnum` collision claim); a custom-coordinate sealed generator used through `List<Shape>` and a map value

## 4. Reverse mapping

- [ ] 4.1 Extend the reverse descriptor path: invert `fieldMappings`, build reverse branches from the completed forward pairs, reject target subtypes absent from them with `KRAFT-E075`, report `KRAFT-E076` first when two source subtypes share a target (design D7)
- [ ] 4.2 Test `SealedReverseTest`: round-trip config generates both functions, renamed subtype inverted, extra target subtype fails the reverse with `E075` (including a same-named unused target subtype that would pair by name), many-to-one fails with exact `E076` and compiles without `@MapReverse`

## 5. Round-trip suite

- [ ] 5.1 Add sealed fixtures to `integration-tests/kmp-consumer/src/commonMain/.../roundtrip/RoundTripModels.kt`: a two-level sealed pair with a class, an object, a renamed and a nested-sealed subtype, a `@MapReverse` config, and a parent class holding a sealed property and a `List` of the sealed type
- [ ] 5.2 Extend `RoundTripTest` in `commonTest`: map each subtype forward and assert the forward value, map back and assert equality, and assert a list mixes subtypes correctly (a swapped branch must fail the test); verify with `:integration-tests:kmp-consumer:jvmTest` and `:integration-tests:kmp-consumer:compileKotlinJs`, and the JS test task if the consumer defines one

## 6. Docs

- [ ] 6.1 Add `KRAFT-E075`, `KRAFT-E076`, `KRAFT-E077` entries to `docs/user-guide/errors.md` (cause, example, fix); narrow the `KRAFT-E015` cause text so it no longer says sealed classes cannot be mapped; verify the diagnostic-catalogue test passes
- [ ] 6.2 Write `docs/user-guide/sealed-mapping.md` (declaration, pairing rules, renames, nested sealed, reverse, as a property type, what is not supported), add it to `mkdocs.yml` nav, and link it from `reverse-mapping.md`, `enum-mapping.md` and `api-first-client-design.md`
- [ ] 6.3 Add a sealed paragraph to the KDoc of `MapConfig`, `MapFrom`, `MapTo` and `MapReverse`, and to `.claude/skills/kraft-mappers/SKILL.md`
- [ ] 6.4 Docs sweep: grep `docs/ROADMAP.md`, `docs/user-guide/` and `.claude/skills/kraft-mappers/SKILL.md` for every limitation this change lifts ("sealed", "oneOf", "#30", "not supported", "not yet") and update each hit; set the heading status of "Roadmap: #30" in `docs/ROADMAP.md` to "done in <version> (add-sealed-hierarchy-mapping)", or "partial (<what remains>)" if an open question was answered to defer part of it

## 7. Full gate

- [ ] 7.1 Run `./gradlew detekt :kraft-ksp:jvmTest :kraft-gradle-plugin:test :integration-tests:kmp-consumer:jvmTest :integration-tests:kmp-consumer:compileKotlinJs --continue` and verify it passes with the test tasks actually executed (not UP-TO-DATE / FROM-CACHE)
