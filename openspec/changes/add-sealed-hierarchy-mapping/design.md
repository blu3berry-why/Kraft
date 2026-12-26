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
- Non-sealed to sealed (discriminator-field style DTOs). Fails with `KRAFT-E077`; a follow-up change can add it. A sealed source mapped to a concrete target class keeps today's behaviour: the existing class-mapping path maps the sealed base's declared properties to the target's primary constructor, and the sealed scanner does not claim the pair (see D1).
- Generic sealed hierarchies.
- Mapping properties declared on the sealed base; each branch maps its own subtype's constructor.
- `Map`-key use of sealed types (keys go through the existing `KRAFT-E064` injectivity rule; a sealed mapper is always refused as a key, see D4).

## Decisions

**D1. No new annotation: a sealed pair is detected from the existing declaration.** `@MapConfig(source, target)` and `@MapFrom` / `@MapTo` already name two classes. When both resolve to a sealed class or interface, the descriptor builder takes the sealed path. A pair whose target is sealed but whose source is not also reaches `SealedMappingScanner`, but only to report `KRAFT-E077` before the class path's target-constructor check runs. Otherwise nothing changes (in particular a sealed source with a concrete target stays on the existing class path). `ClassAnnotationScanner` currently filters `@MapFrom` / `@MapTo` / `@MapReverse` declarations to `ClassKind.CLASS` (and `OBJECT` for `@MapReverse`) and reports an error for the rest, so a sealed interface would be rejected before the sealed scanner runs. The sealed detection therefore runs first and routes sealed-interface declarations to `SealedMappingScanner`; `ClassAnnotationScanner` accepts `ClassKind.INTERFACE` only when it is sealed and the pair's other side is sealed too, and its validation of `@MapReverse` gets the same exception. `@FieldMapping` entries in `fieldMappings` name subtype simple names, exactly as `@MapEnum` names entries. This keeps the annotation surface, KDoc and user guide small. The alternative, a dedicated `@MapSealed`, is open question Q4.

**D2. A new `SealedMappingDescriptor` mirrors `EnumMappingDescriptor`.** It holds `sourceType`, `targetType`, ordered `branches` (source subtype, target subtype, kind `CLASS | OBJECT | ENUM | SEALED`), the declaring `KSClassDeclaration` for diagnostics and incremental dependencies, and `aliasEmitMode`. It is built by a `SealedMappingScanner` (declared pairs) next to `EnumMapScanner`. It is not a `PropertyMappingStrategy`; the strategy that consumes it is the existing `GlobalConverterRule` result, because of D4. No new `PropertyMappingStrategy`.

**D3. Subtype pairing is computed once, in the scanner.** For each direct source subtype from `KSClassDeclaration.getSealedSubclasses()`, in declaration order: an explicit `fieldMappings` entry, else the same-simple-name direct target subtype, else `KRAFT-E075`. Entries naming a missing source or target subtype report `KRAFT-E075` with the "names source subtype" wording. Unpaired target subtypes are ignored forward. Several source subtypes may name the same target subtype (D3 many-to-one, Q6 A); the config scanner's `KRAFT-W011` duplicate-target check ("last rule wins") is made sealed-aware so it does not fire for a sealed pair's `fieldMappings`, while it keeps its behaviour for every non-sealed config. The branch kind comes from `classKind` of the pair: both `OBJECT`, both `ENUM_CLASS`, both sealed, or both concrete classes with a primary constructor; any other combination is `KRAFT-E077`. A subtype pair whose two sides are the same type (same qualified name, e.g. a class, enum or sealed type that implements both sealed interfaces) is an identity branch: the generator returns the value itself and no subtype mapper is derived or called, because `AutoEnumMappingDeriver` rejects identical pairs. Identity takes precedence over derivation and over the dependency-module rule in D5/A1, which therefore applies only to distinct enum types. The one exception is a same-type pair (class, sealed or enum) with an applicable declared mapper (`@MapConfig` / `@MapFrom` for classes and sealed types, `@MapEnum` or an existing converter for enums, e.g. `Shared -> Shared` with field overrides): the declared mapper is looked up first, wins (D5) and is called, so its non-identity mappings are preserved; with no applicable declared mapper the identity shortcut applies, before any derivation or dependency-module check.

**D4. The sealed mapper is registered as a synthetic converter, like an enum mapper, with its own `keyCollision`.** A sealed property, list element or map value then resolves through `GlobalConverterRule` and `ContainerShapeBuilder` with no change to `NestedRule`. Subtype mappers do not need this: the sealed generator calls them by the coordinates the existing nested-mapper machinery already exposes. `ConverterEntry.Synthetic.keyCollision` is null for a one-to-one mapper and non-null for a many-to-one one (`MapKeyInjectivity` refuses a `Map` key only when it is non-null); for enums it comes from the entry table (`EnumKeyCollision.of`). A sealed entry always carries a non-null `keyCollision`, so a sealed type as a `Map` key is refused with `KRAFT-E064`. The existing formatter describes a non-null `keyCollision` as an `@MapEnum` collision ("these sources map to one target"), which would be false for a one-to-one sealed pairing, so the collision value gets a distinct variant for "injectivity not proven" and `KRAFT-E064` renders its own reason for it (the sealed type's subtype mappers are not proven injective; use a non-sealed key). The code stays `KRAFT-E064`. The refusal: a one-to-one subtype pairing does not prove each subtype mapper is injective (a class mapper can map `Key(id, revision)` to `KeyDto(id)`, and two distinct keys would then collapse in `mapKeys`), and the existing rule already refuses ordinary nested mappers as keys for the same reason. Relaxing this would need every branch proven injective, including nested sealed and enum branches; that is a follow-up. The `isMappableClass` predicate stays as is (a sealed type is still not a nested-mapper candidate); a new `isSealedMappable` is used only by the sealed scanner and by the `KRAFT-E015` wording.

**D5. Subtype class pairs reuse the nested-mapper derivation; enum subtype pairs need an explicit derivation.** A branch whose pair is two concrete classes calls the mapper for that pair; if none is declared, the same implicit derivation `NestedRule` uses for auto-detected nested pairs builds one, so a plain `data class Circle(val r: Int)` pair needs no annotation. A declared `@MapConfig` / `@MapFrom` for the pair wins. Rename and ignore rules for a subtype pair therefore live on that pair's own config, not on the sealed config. The nested-mapper machinery does not derive enum pairs on its own: `AutoEnumMappingDeriver` discovers enum pairs through mapped properties, not through sealed branches. The sealed scanner therefore first looks for an existing mapper for each enum-to-enum subtype pair of two distinct enums (an `@MapEnum`, or a hand-written `@KraftConverter` covering the pair; global converters are consulted only when the sealed config has `useGlobalConverters = true`, the default, and with `false` only declared `@MapEnum` mappings count, so a pair with none falls through to derivation or `KRAFT-E077`) and calls it; only when none exists does it feed the pair into the same derivation (as if a property of that pair existed). `AutoEnumMappingDeriver` returns no descriptor when a source entry has no same-named target entry, and its property-path fallback does not apply to a sealed branch, so, once no existing mapper or converter covers the pair, the scanner treats a missing descriptor as `KRAFT-E077` naming the pair, with a fix line saying to declare `@MapEnum` (`KRAFT-E077` is reserved for genuinely unmappable pairs; a pair an existing converter already covers is never reported, which also avoids the `ENUM_CONVERTER_CONFLICT` that the suggested `@MapEnum` would cause); it never emits a call to a missing function. A pair of the same enum on both sides is an identity branch (D3) and is not subject to this or to the dependency-module rule. `AutoEnumMappingDeriver` needs both enums to have source files in the module being compiled, so an enum subtype pair of two distinct enums where either comes from a dependency module is not derived: it requires an explicit `@MapEnum` for the pair unless an existing mapper or `@KraftConverter` already covers it (that is called, as above, and `@MapEnum` would add `KRAFT-E061`); with neither, the scanner reports `KRAFT-E077` naming the pair, with a fix line saying to declare `@MapEnum` (see Assumptions A1).

**D6. The generator emits `when (this)` with `is` for class, sealed and enum subtypes and the bare name for object subtypes, no `else`.** Kotlin's exhaustiveness check over a sealed receiver is the second line of defence if the processor and the source ever disagree. The function is named by the existing rule (`to<TargetSimpleName>`), placed in the usual generated package, honours `aliasEmitMode` and `functionNameFormat`, and respects visibility the way `EnumMapperGeneratorProvider` does. It goes behind a `SealedMapperGeneratorSpi` with the same `generatedPackage` / `generatedFunctionName` contract as the enum SPI, marked `@ExperimentalKraftApi`.

**D7. Reverse is a descriptor transform, like `ReverseDescriptorBuilder` for classes.** `@MapReverse` swaps source and target, inverts `fieldMappings`, and builds the reverse branches from the completed forward pairs (each forward pair `A -> B` becomes `B -> A`) rather than re-pairing by name on the swapped pair. A target subtype that is absent from the forward pairs therefore has no reverse branch and is reported with `KRAFT-E075`, even when a same-named source subtype would otherwise have paired with it (e.g. forward `A -> B` with `A` unused on the target side: reverse does not silently pair `A -> A`). If two forward source subtypes share a target the reverse fails with `KRAFT-E076` before any branch is built. Subtype mappers are auto-reversed by the existing child-reverse rule unless declared.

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

## Assumptions (worker, reversible)

**A1. Enum subtype pairs from a dependency module need an explicit `@MapEnum`.** Alternatives: (a) extend `AutoEnumMappingDeriver` to derive from binary (dependency) enums, which touches the shared derivation and its incremental story; (b) generate no branch mapper and fail late. Chosen: explicit `@MapEnum` plus `KRAFT-E077` with a fix line, because it is the smaller change and can later be relaxed to auto-derivation without breaking any code that compiles. Test: a cross-module enum subtype pair (tasks 2.4).

**A2. A sealed type as a `Map` key is always refused (`KRAFT-E064`).** Alternative: accept it when the subtype pairing is one-to-one. Rejected because pairing does not prove injectivity of each subtype mapper; relaxing later is not breaking.

## Risks / Trade-offs

- Derived subtype mappers (D5) make a deep hierarchy generate many functions with no annotation naming them. They are internal to the sealed mapping's visibility, and the `kraft.report` mapper coverage lists them. Mitigation: none beyond documentation.
- Simple-name pairing (Q2 A) means a typo'd subtype name yields `KRAFT-E075` naming the source subtype, not "did you mean". The message lists the target's subtype names to make the fix mechanical.
- `KRAFT-E077` for the sealed-to-flat-DTO shape is a hard stop on a common API-first layout. This is deliberate scope control; the error text should say it is not supported yet.
- Error codes may collide with another in-flight change; see D10.
