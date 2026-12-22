# Proposal

> DRAFT for owner review. Behaviour-changing choices the docs do not settle are listed under "Open questions for the owner" in design.md; the specs and tasks assume each question's recommended option.

## Why

Kraft maps a class to a class, and enums to enums, but a sealed hierarchy on both sides (an API-first client's `oneOf`, a domain `Result`, a UI state) has no mapping at all: `NestedRule` and `isMappableClass` exclude sealed types, so a property of sealed type fails with `KRAFT-E015` or `KRAFT-E005`, and `@MapConfig` between two sealed types has no primary constructor to build. Users write the `when` by hand, which is exactly the boilerplate a mapper exists to remove, and add a branch by hand every time the API grows a subtype. Positioning puts Kraft's gap in type coverage, and few KSP mappers do this well.

Roadmap: #30 (closes it).

## What Changes

- A `@MapConfig(source = S::class, target = T::class)` object, or a `@MapFrom` / `@MapTo` pair, where `S` and `T` are both sealed classes or sealed interfaces, now generates one extension function whose body is an exhaustive `when (this)` over the source's direct subtypes. Each branch calls the mapper for that subtype pair (an object subtype maps to the target's object).
- Subtypes are paired by simple name; `fieldMappings = [FieldMapping(source = "Circle", target = "Round")]` pairs differently-named subtypes, as `@MapEnum` does.
- Every source subtype must be paired. An unpaired one fails with the new error `KRAFT-E075`. A target subtype that no source subtype maps to is allowed (it is unreachable in this direction).
- Subtype mappers (`Circle -> CircleDto`) are derived like implicit nested mappers when no mapper is declared; a declared one wins.
- Nested sealed subtypes recurse: a sealed subtype paired with a sealed subtype gets its own `when`.
- `@MapReverse` generates the inverse `when`; renames are inverted. Two source subtypes mapped to one target subtype cannot be reversed: `KRAFT-E076`.
- A sealed target paired with a non-sealed source, a generic sealed type, or a subtype pair that is none of class-to-class, object-to-object, enum-to-enum or sealed-to-sealed (a sealed-to-sealed pair of distinct types is supported and needs an inner mapper, line above; a pair whose two sides are the same type is an identity branch unless a declared mapper applies to it, design D3) fails with `KRAFT-E077`. A sealed source mapped to a concrete target class with a primary constructor keeps working through the existing class-mapping path (the sealed base's declared properties map to the constructor); this change does not touch it.
- The sealed mapper is registered like an auto-derived enum mapper, so a property, collection element or map value of the sealed type maps through it with no extra annotation.
- Generated function signatures: new functions only, no existing function changes. Not breaking. No annotation gains a parameter in the recommended option set.

## Capabilities

### New Capabilities
- `mapping/sealed-hierarchy-mapping`: when a sealed pair is mapped, how subtypes are paired, what each branch calls, the three new errors, reverse mapping and use as a property type.

### Modified Capabilities
- None. `KRAFT-E015`'s wording ("an abstract or sealed class") is narrowed in the user guide only; its behaviour for sealed types that have no sealed mapping is unchanged.

## Impact

- `kraft-core`: a `SealedMappingDescriptor` model, a scanner/deriver next to `AutoEnumMappingDeriver`, `MappableTypes` (a `isSealedMappable` predicate), three `KraftDiagnostic` entries and messages, subtype-file dependencies for incremental processing.
- `kraft-ksp`: a generator for the `when` function behind the existing generator SPI pattern, and wiring in `AutoMapperProcessor`.
- `kraft-annotations`: unchanged in the recommended option set (kdoc of `MapConfig`, `MapFrom`, `MapTo`, `MapReverse` gains a sealed paragraph).
- Tests: new `kraft-ksp/src/jvmTest/.../sealed/` package; sealed fixtures added to the round-trip suite in `integration-tests/kmp-consumer` (#153), which runs on the JVM and JS targets.
- Docs: `errors.md`, a new `sealed-mapping.md` user-guide page and `mkdocs.yml` nav, `reverse-mapping.md`, `api-first-client-design.md`, the kraft-mappers skill.
