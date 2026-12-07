# Proposal

## Why

Kraft decides two things silently on every project. A target property with no source keeps its default, or gets `null` plus `KRAFT-W009`, and there is no way to make that stricter. A nullable source collection into a non-null target becomes an empty one, so "absent" and "empty" look the same, and there is no way to refuse that. JVM users expect MapStruct's `unmappedTargetPolicy`, and codebases where `null` and empty mean different things need the second case to fail. Both knobs belong in the same project-wide `kraft { }` block, and the report from #5 is the place to show where each target got its value.

Roadmap: #34, #3 (closes the open part: the flag that makes the nullable-collection case an error), and advances #5 (adds the per-mapper coverage section its report schema left room for).

## What Changes

- New `kraft { unmappedTargets = IGNORE | WARN | STRICT }` setting, default `IGNORE` (today's behaviour). Reaches the processor as the KSP option `kraft.unmappedTargets`.
  - `WARN`: every target property with no source (defaulted or nullable) gets the new warning `KRAFT-W012`, which replaces `KRAFT-W009` for that property.
  - `STRICT`: the same properties fail with the new error `KRAFT-E072` unless they are ignored with `@MapIgnoreField` / `@MapIgnore`, or claimed by `@MapUsing` / `@MapConstant`.
- New `kraft { nullCollections = EMPTY | ERROR }` setting, default `EMPTY` (today's behaviour). KSP option `kraft.nullCollections`.
  - `ERROR`: a nullable source collection, array or map into a non-null target, at any nesting level, fails with the new error `KRAFT-E073` instead of falling back to an empty one. `@MapUsing` on the property opts it out.
- An unknown value for either KSP option fails with the new error `KRAFT-E074`, naming the option and the valid values.
- `kraft.report` gains a `mappers` section: for every generated mapper, where each target property got its value from (a source property, a rename, a nested mapper, a converter, a constant, its default, `null`, or an ignore rule).
- New `errors.md` entries for `KRAFT-E072`, `KRAFT-E073`, `KRAFT-E074` and `KRAFT-W012`; a user-guide page for the two settings, linked from `collection-mapping.md`, `processor-report.md` and `ksp-options.md`.
- No existing DSL setting or KSP option changes; no generated function signature changes. Not breaking.

## Capabilities

### New Capabilities
- `mapping/target-policies`: the project-wide `unmappedTargets` and `nullCollections` settings, how they reach the processor, what each value generates or reports, and how a single property opts out.

### Modified Capabilities
- `mapping/missing-source-properties`: the default-and-null fallback and `KRAFT-W009` now describe the `IGNORE` policy; under `WARN` and `STRICT` the target-policies rules apply instead.
- `mapping/collection-mapping`: the empty fallback for a nullable source container holds under `nullCollections = EMPTY`; under `ERROR` it is a compile error.
- `mapping/map-mapping`: the same for a nullable source map.
- `diagnostics/processor-report`: a new `mappers` section with per-mapper target coverage. (The capability is introduced by the `kraft-report` change, which is merged but not archived yet; archive it first.)

## Impact

- `kraft-gradle-plugin`: two new properties on `KraftExtension`, two enum types, emission in `KraftKspArgEmitter`.
- `kraft-core`: policy model, `MappingContext` carries it, `PropertyResolver.missingSourceFallback` and `ContainerRule` consult it, four new `KraftDiagnostic` entries and their messages.
- `kraft-ksp`: option parsing in `AutoMapperProcessor`, the report's new section.
- Docs: `errors.md`, new `target-policies.md`, `ksp-options.md`, `collection-mapping.md`, `processor-report.md`, `mkdocs.yml` nav, the kraft-mappers skill.
