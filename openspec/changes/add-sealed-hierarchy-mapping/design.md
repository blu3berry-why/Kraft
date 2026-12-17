# Design

## Context

See proposal.md for why. Today:

- `isMappableClass` (`MappableTypes.kt`) rejects `Modifier.SEALED`, and `NestedRule` only claims mappable classes, so a sealed property type never reaches a nested mapper; the user gets `KRAFT-E015` (`@MapNested`) or `KRAFT-E005`.
- A `@MapConfig` / `@MapFrom` needs a target primary constructor, which a sealed type does not have.
- Enums already have the right shape for this feature: `@MapEnum` or `AutoEnumMappingDeriver` produces an `EnumMappingDescriptor`, a generator emits one extension function, and the function is registered as a synthetic converter (`enumMappingsToConverterEntries` plus `@KraftConverterDelegate` trampolines) so any property pair of those enums resolves through `GlobalConverterRule`. Pairing is by name, `fieldMappings` renames entries, an uncovered source entry is an error, and `@MapReverse` inverts renames and refuses a many-to-one reverse.
- Diagnostics are numbered in `KraftDiagnostic`; the highest in use is `KRAFT-E074` / `KRAFT-W012` (from `add-target-policies`).

## Goals / Non-Goals

**Goals:**
- Sealed-to-sealed mapping through the existing annotations, reusing the enum precedent end to end.
- Exhaustive, executable generated code covered by the round-trip suite on every KMP target the consumer has.
- No behaviour change for any code that compiles today.

**Non-Goals:**
- Sealed to non-sealed or non-sealed to sealed (discriminator-field style DTOs). Fails with `KRAFT-E077`; a follow-up change can add it.
- Generic sealed hierarchies.
- Mapping properties declared on the sealed base; each branch maps its own subtype's constructor.
- `Map`-key use of sealed types (keys go through the existing `KRAFT-E064` injectivity rule; a sealed mapper is a many-to-one candidate and so is refused as a key).

## Decisions

**D1. No new annotation: a sealed pair is detected from the existing declaration.** `@MapConfig(source, target)` and `@MapFrom` / `@MapTo` already name two classes. When both resolve to a sealed class or interface, the descriptor builder takes the sealed path; otherwise nothing changes. `@FieldMapping` entries in `fieldMappings` name subtype simple names, exactly as `@MapEnum` names entries. This keeps the annotation surface, KDoc and user guide small. The alternative, a dedicated `@MapSealed`, is open question Q4.

**D2. A new `SealedMappingDescriptor` mirrors `EnumMappingDescriptor`.** It holds `sourceType`, `targetType`, ordered `branches` (source subtype, target subtype, kind `CLASS | OBJECT | ENUM | SEALED`), the declaring `KSClassDeclaration` for diagnostics and incremental dependencies, and `aliasEmitMode`. It is built by a `SealedMappingScanner` (declared pairs) next to `EnumMapScanner`. It is not a `PropertyMappingStrategy`; the strategy that consumes it is the existing `GlobalConverterRule` result, because of D4. No new `PropertyMappingStrategy`.

**D3. Subtype pairing is computed once, in the scanner.** For each direct source subtype from `KSClassDeclaration.getSealedSubclasses()`, in declaration order: an explicit `fieldMappings` entry, else the same-simple-name direct target subtype, else `KRAFT-E075`. Entries naming a missing source or target subtype report `KRAFT-E075` with the "names source subtype" wording. Unpaired target subtypes are ignored forward. The branch kind comes from `classKind` of the pair: both `OBJECT`, both `ENUM_CLASS`, both sealed, or both concrete classes with a primary constructor; any other combination is `KRAFT-E077`.

**D4. The sealed mapper is registered as a synthetic converter, like an enum mapper.** A sealed property, list element or map value then resolves through `GlobalConverterRule` and `ContainerShapeBuilder` with no change to `NestedRule`. Subtype mappers do not need this: the sealed generator calls them by the coordinates the existing nested-mapper machinery already exposes. The `isMappableClass` predicate stays as is (a sealed type is still not a nested-mapper candidate); a new `isSealedMappable` is used only by the sealed scanner and by the `KRAFT-E015` wording.

**D5. Subtype class pairs reuse the nested-mapper derivation.** A branch whose pair is two concrete classes calls the mapper for that pair; if none is declared, the same implicit derivation `NestedRule` uses for auto-detected nested pairs builds one, so a plain `data class Circle(val r: Int)` pair needs no annotation. A declared `@MapConfig` / `@MapFrom` for the pair wins. Rename and ignore rules for a subtype pair therefore live on that pair's own config, not on the sealed config.

**D6. The generator emits `when (this)` with `is` for class, sealed and enum subtypes and the bare name for object subtypes, no `else`.** Kotlin's exhaustiveness check over a sealed receiver is the second line of defence if the processor and the source ever disagree. The function is named by the existing rule (`to<TargetSimpleName>`), placed in the usual generated package, honours `aliasEmitMode` and `functionNameFormat`, and respects visibility the way `EnumMapperGeneratorProvider` does. It goes behind a `SealedMapperGeneratorSpi` with the same `generatedPackage` / `generatedFunctionName` contract as the enum SPI, marked `@ExperimentalKraftApi`.

**D7. Reverse is a descriptor transform, like `ReverseDescriptorBuilder` for classes.** `@MapReverse` swaps source and target, inverts `fieldMappings`, re-runs D3 on the swapped pair (so extra target subtypes become `KRAFT-E075` there), and fails with `KRAFT-E076` before that if two forward source subtypes share a target. Subtype mappers are auto-reversed by the existing child-reverse rule unless declared.

**D8. Incremental processing: every file declaring a direct subtype of either sealed type is added to the generated file's `Dependencies`** (the same mechanism #162 used so a contributing file change regenerates mappers). Sealed subtypes may live in other files of the same package and module.

**D9. KMP.** Generated code is common Kotlin: `when`, `is`, object references, ordinary calls. No reflection, `KClass` or `sealedSubclasses`. `getSealedSubclasses()` is KSP's resolved view and works for common source sets. Cross-module: a sealed type from a dependency module resolves the same way; its subtypes must all be visible, which Kotlin already guarantees for sealed hierarchies.

**D10. Diagnostics: `KRAFT-E075`, `KRAFT-E076`, `KRAFT-E077`, no new warning.** They follow the existing format (`[KRAFT-E###] ...`, fix lines, trailing `See:` link) and need entries in `errors.md`, which the diagnostic-catalogue test checks. Numbers are the next free ones at the time of writing; if another change lands codes first, renumber at apply time. A forward-direction target-only subtype is silent (Q3).

**This change does not alter any existing generated function signature. It adds functions and turns some compile errors into mappings.**

## Open questions for the owner

Each choice below changes behaviour and the docs do not settle it. The specs and tasks assume the option marked "(recommended)"; if you pick another, the named spec requirement changes.

**Q1. Unmatched source subtype: error, skip, or warn? (spec: "Every source subtype must be paired")**
- A. Error `KRAFT-E075` (recommended). Matches `@MapEnum` ("every source entry must be covered") and Kraft's strictness; a silently missing branch would make `when` throw or the compile fail somewhere unrelated.
- B. Generate `else -> throw IllegalArgumentException(...)`. Never fails the build; fails at runtime on the new subtype. Hides exactly the drift a generator should catch.
- C. Error by default, with an opt-out `@MapIgnoreField("Square")`-style entry that maps the subtype to a throw. Safest long-term but adds an annotation semantic (ignoring a subtype) this change would otherwise not need; can be a follow-up.

**Q2. How subtypes are paired between hierarchies. (spec: "Subtypes are paired by simple name or by fieldMappings")**
- A. Same simple name, overridden by `fieldMappings` entries (recommended). The `@MapEnum` rule, so one mental model.
- B. Same simple name after stripping a common suffix such as `Dto` / `Response` (`CircleDto` pairs with `Circle`). Convenient for API-first code but a guessing rule, and `ShapeDto.CircleDto` vs `Shape.Circle` is where most real code lives; could be a later opt-in.
- C. Only explicit `fieldMappings`, no name matching. Most explicit, most boilerplate.

Note on A: with it, `Circle -> CircleDto` needs a `fieldMappings` entry. If that is the common case in the owner's projects, B is worth a separate follow-up.

**Q3. Target-only subtypes. (spec: "Every source subtype must be paired", extra target scenario)**
- A. Allowed silently forward; an error only when `@MapReverse` makes them source subtypes (recommended). A server `oneOf` often has more variants than a client uses.
- B. Warn `KRAFT-W013` in the forward direction.
- C. Error in both directions (the two hierarchies must correspond exactly).

**Q4. Is a dedicated annotation needed? (design D1)**
- A. No; reuse `@MapConfig` / `@MapFrom` / `@MapTo` and detect sealed types (recommended). No annotation signature changes.
- B. Add `@MapSealed(source, target, fieldMappings)` parallel to `@MapEnum`. Clearer at a glance and could carry sealed-only options, but a new annotation (a public API addition) to learn for what is today the same declaration.

**Q5. Is a sealed pair derived when only used as a property type, with no declared mapper? (spec: "A sealed pair maps wherever a property of that type appears")**
- A. Declared only (recommended for this change). The property fails with the existing `KRAFT-E005` unless a `@MapConfig` / `@MapFrom` for the sealed pair exists. Keeps this change's size at "L" and avoids implicit `when` generation from a type coincidence.
- B. Auto-derive, as enums are, when every source subtype has a same-named target subtype in the same module. Less boilerplate, but means generated public functions appear without any annotation naming them.

**Q6. Many-to-one subtype mapping. (spec: reverse requirement, `KRAFT-E076`)**
- A. Allowed forward, refused for `@MapReverse` with `KRAFT-E076` (recommended). Same as enums.
- B. Refused outright; each target subtype may have at most one source subtype.

## Risks / Trade-offs

- Derived subtype mappers (D5) make a deep hierarchy generate many functions with no annotation naming them. They are internal to the sealed mapping's visibility, and the `kraft.report` mapper coverage lists them. Mitigation: none beyond documentation.
- Simple-name pairing (Q2 A) means a typo'd subtype name yields `KRAFT-E075` naming the source subtype, not "did you mean". The message lists the target's subtype names to make the fix mechanical.
- `KRAFT-E077` for the sealed-to-flat-DTO shape is a hard stop on a common API-first layout. This is deliberate scope control; the error text should say it is not supported yet.
- Error codes may collide with another in-flight change; see D10.
