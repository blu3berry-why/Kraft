# Design

## Context

See proposal.md for why. Today two decisions are hard-coded:

- `PropertyResolver.missingSourceFallback` runs after the rule chain when no rule resolved a target property and none reported an error. It leaves a defaulted property out of the constructor call (`Ignored`), gives a nullable one `null` plus `KRAFT-W009` (`Constant("null")`), and otherwise trips the `KRAFT-E065` guard. `KRAFT-E004` for a required property is reported earlier, by `RequiredFieldErrorRule`.
- `ContainerRule` / `ContainerShapeBuilder` build a `ContainerShape` tree whose nodes record source and target nullability. `ContainerShapeRenderer` appends `?: <empty>` at every `Linear` or `Keyed` node whose source is nullable and target is not. That is the only place an empty fallback is generated.

The `kraft { }` DSL (`KraftExtension`) is a typed front-end: `KraftKspArgEmitter` turns each set property into one `kraft.*` KSP option in `afterEvaluate`, and the processor reads `env.options`. `kraft.report` (#152) writes versioned JSON whose sections are additive.

## Decisions from the board
- #46: 0.15 waits for this change.
- #47: the default keeps today's behaviour (`IGNORE`); `WARN` and `STRICT` are opt-in.
- #49 / #52: one `kraft { }` block holds both `unmappedTargets = IGNORE | WARN | STRICT` and
  `nullCollections = EMPTY | ERROR` (default `EMPTY`), both in this change. A single field can always
  opt out with `@MapUsing`.
- #53: a per-`@MapConfig` override is out of scope (only one consumer today); leave room for it.
- #54: under `STRICT`, a defaulted or nullable target with no source is an error unless it is marked
  `@MapIgnoreField`. This change narrows it for a nullable target *without* a default; see D6.
- #55: per-mapper target coverage (which target got its value from where) is a new section of
  `kraft.report`, not build-log output.

## Goals / Non-Goals

**Goals:**
- Both policies project-wide, settable from the DSL or as raw KSP options, defaults unchanged.
- One diagnostic per property, whatever the policy.
- Coverage of every generated mapper in `kraft.report`.

**Non-Goals:**
- A per-`@MapConfig` override (board #53). D2 keeps the seam for it.
- Changing `KRAFT-E013` (an ignored property with no default is still an error, nullable or not). This narrows board #54; see D6.
- Reporting source properties that no target reads (MapStruct's `unmappedSourcePolicy`).

## Decisions

**D1. The policies are two enums in `kraft-core`, carried as one `TargetPolicies` value.**
`UnmappedTargetPolicy { IGNORE, WARN, STRICT }`, `NullCollectionPolicy { EMPTY, ERROR }`, `data class TargetPolicies(unmappedTargets, nullCollections)` with `DEFAULT` = (`IGNORE`, `EMPTY`) and `parseFromOptions(options)`, which throws `IllegalArgumentException` with the `KRAFT-E074` message for an unknown value. Values are matched case-insensitively; an absent or blank option is the default. Alternative: two loose fields on `MappingContext`; rejected because the per-mapper override (D2) wants one value to swap.

**D2. `MappingContext` carries `policies: TargetPolicies = TargetPolicies.DEFAULT`; the builders pass it in.**
`DescriptorBuilder(logger, policies)` hands it to `ClassDescriptorBuilder`, `ConfigDescriptorBuilder` and `ReverseDescriptorBuilder`, which put it on every context they build, so reverse and implicit nested mappers follow the same policy. A future `@MapConfig(unmappedTargets = …)` only needs to build a different `TargetPolicies` for that object's contexts. The defaulted parameter keeps hand-built contexts (tests, SPI) on today's behaviour.

**D3. The unmapped-target policy lands in `PropertyResolver.missingSourceFallback`; no new `PropertyMappingStrategy`.**
The fallback is reached only for properties no rule claimed and no rule reported, which is exactly "unmapped" (ignore rules, `@MapUsing`, `@MapConstant` and renames all resolve earlier). So:
- `IGNORE`: unchanged (`Ignored` / `Constant("null")` + `W009`).
- `WARN`: same strategies; `KRAFT-W012` instead of `W009`, unless suppressed (D5).
- `STRICT`: report `KRAFT-E072` and return null; the mapper is dropped with that error, which satisfies the "never dropped without a diagnostic" guard.
A required property never reaches the fallback (`RequiredFieldErrorRule` reports `E004` first), so it gets `E004` alone under every policy. The `KRAFT-W001` shadow probe excludes the fallback, so it is unaffected. The nested-mapper check behind `W001` (`ShadowNestedCheck`) builds its candidates with the same policies, so a converter is never called redundant when removing it would make the nested mapper fail with `E072` or `E073`.

**D4. Under `WARN`, `KRAFT-W012` replaces `KRAFT-W009` for that property: one warning per property, never two. Under `IGNORE`, `W009` behaves exactly as today.** (Decided for this change.)

**D5. `KRAFT-W012` is suppressed like `W009`: on the target property, its constructor parameter, or the mapping declaration. For a nullable target without a default, an existing `@Suppress("KRAFT-W009")` also silences it.** A `W009` suppression already says "null is intended here"; making a team re-annotate every such property when they switch to `WARN` would punish the people who already reviewed them. It does not cover defaulted targets, which `W009` never applied to.

**D6. Under `STRICT`, the escape hatch is the existing ignore rule; `KRAFT-E013` is unchanged.** A defaulted target is opted out with `@MapIgnoreField` (or `@MapIgnore` in `@MapFrom` / `@MapTo`). A nullable target *without* a default cannot be ignored today (`E013`, pinned by `MapIgnoreNullableNoDefaultTest`), so `E072`'s fix list tells the user to give it a default and then ignore it, or to set it with `@MapConstant val x: T? = null` or `@MapUsing`.
*Deviation from board #54:* #54 makes `@MapIgnoreField` alone the `STRICT` exception; for a nullable target without a default, this change requires a default as well. A global relaxation of `E013` is ruled out by #47 (it would change `IGNORE`). A `STRICT`-only relaxation would not, but it would make the same `@MapIgnoreField` valid or `E013` depending on the module's policy, so switching policy could break a build that did not otherwise change. Pending board confirmation; revisit if consumers ask (see Risks).

**D7. The null-collection policy lands in `ContainerRule`: after a `ContainerMapping` is built, a `fallsBackToEmpty()` walk over its `ContainerShape` decides.**
Under `ERROR`, if any `Linear` / `Keyed` node has `sourceNullable && !targetNullable`, `ContainerRule` reports `KRAFT-E073` and returns `RuleOutcome.Reported`, so no `E005` or `E004` follows. Checking the built shape, not the source types, keeps the rule identical to what the renderer would generate, at every depth, for lists, sets, arrays and maps. `PropertyMappingStrategy.ContainerMapping` is the strategy affected; no new strategy. Nullable *elements* into non-null elements (`mapNotNull`) are not an empty fallback and are unaffected. `@MapUsing` opts out because `ConverterRule` runs before `ContainerRule`. In the `W001` probe (muted logger) the rule returns `Reported`, so a `@MapUsing` that replaces a forbidden fallback is never called redundant.

**D8. New diagnostics take the next free codes.** `KRAFT-E072` (unmapped target under `STRICT`), `KRAFT-E073` (empty fallback under `ERROR`), `KRAFT-E074` (unknown policy option value), `KRAFT-W012` (unmapped target under `WARN`). Each gets an `errors.md` entry in the existing format; `W012` documents its `@Suppress` support. (Decided for this change.)

**D9. Invalid option values stop the round, like an invalid side configuration.** `AutoMapperProcessor` parses the policies next to `parseSideRegistryOrNull()`, reports `E074` and returns the deferred symbols, so nothing is generated against a policy the user did not ask for. The report is still written on `onError()`.

**D10. The DSL uses typed enums in the plugin, with bare names available inside the block.** `com.blu3berry.kraft.gradle.UnmappedTargetPolicy` / `NullCollectionPolicy` (the plugin cannot depend on `kraft-core`), exposed as `Property<…>` on `KraftExtension`, plus read-only members `IGNORE`, `WARN`, `STRICT`, `EMPTY`, `ERROR` so `kraft { unmappedTargets = STRICT }` needs no import. The emitter writes `enum.name`, so a typo is a compile error in the build script rather than a processor error. The DSL reaches the processor the same way existing settings do (KSP options, decided for this change); no existing setting or option changes, so no breaking change.

**D11. Coverage is a `mappers` section plus a `policies` object in `kraft/report.json`; `schemaVersion` stays 1.** The collector receives the descriptors after generation. Each property maps from its strategy: `Direct` → `property`, `Renamed` → `renamed`, `NestedMapper` → `nested`, `ValueClassWrap`/`Unwrap` → `value-class`, `ContainerMapping` → `container`, `ConverterFunction` → `converter` (`function` = called function; `source` only for a property-source converter), `ConstantMember` → `constant`, `Constant("null")` → `null`, `Ignored` → `default` when the fallback produced it, `ignored` when an ignore rule did. To tell the two `Ignored` apart, `PropertyMappingStrategy.Ignored` gains `byFallback: Boolean = false` (SPI is `@ExperimentalKraftApi`; generators ignore the flag). Only generated mappers appear; a mapper dropped by an error has no entry (the error is in the build log).

**Generated function signatures:** unchanged. No generated declaration gains, loses or changes a parameter or return type under any policy value.

## Risks / Trade-offs

- [A team turns on `STRICT` and gets many `E072`s at once] → The `E072` text names the `WARN` step, `kraft.report`'s coverage shows the defaults per mapper, and the docs recommend `WARN` first.
- [`Ignored.byFallback` widens a data class in the SPI] → Defaulted parameter, `@ExperimentalKraftApi` contract; no ABI validation runs on `kraft-core`.
- [The `processor-report` capability is introduced by the unarchived `kraft-report` change] → Archive `kraft-report` before this change, so this delta's ADDED requirements land on an existing spec.
- [`STRICT` with a nullable no-default target needs a default *and* an ignore] → Documented in `E072` and the user guide; revisit `E013` separately if consumers ask.

## Migration Plan

None required: both defaults reproduce 0.14 output byte for byte. Adoption path in the user guide: `WARN`, fix or ignore what it reports, then `STRICT`.
