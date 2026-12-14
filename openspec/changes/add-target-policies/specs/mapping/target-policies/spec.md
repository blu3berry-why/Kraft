# Spec Delta

## Purpose

Project-wide policies that decide what Kraft does with a target property that has no source (`unmappedTargets`) and with a nullable source collection mapped into a non-null one (`nullCollections`), set once in `kraft { }` and opted out of per property.

Unless a scenario says otherwise, scenarios use `data class PersonSource(val name: String)`, a `PersonDto` target with the stated extra property, and `@MapConfig(source = PersonSource::class, target = PersonDto::class) object PersonMapper`. "Unmapped" has the meaning given in `mapping/missing-source-properties`. Options are KSP options passed to the processor.

## ADDED Requirements

### Requirement: Policies are read from KSP options
The processor SHALL read `kraft.unmappedTargets` (`IGNORE`, `WARN` or `STRICT`, default `IGNORE`) and `kraft.nullCollections` (`EMPTY` or `ERROR`, default `EMPTY`), case-insensitively. An absent or blank option SHALL mean its default. Any other value SHALL fail compilation with `KRAFT-E074` and no mapper SHALL be generated in that round.

#### Scenario: Options absent
- **WHEN** `data class PersonDto(val name: String, val nickname: String?)` compiles with neither option set
- **THEN** the outcome is exactly the `IGNORE` / `EMPTY` behaviour: the mapper passes `nickname = null` and `KRAFT-W009` is emitted

#### Scenario: Lower-case value
- **WHEN** the same sources compile with `kraft.unmappedTargets=warn`
- **THEN** the outcome is the same as with `kraft.unmappedTargets=WARN`

#### Scenario: Unknown value
- **WHEN** any mapper compiles with `kraft.unmappedTargets=loud`
- **THEN** compilation fails with an error whose first line is `[KRAFT-E074] KSP option 'kraft.unmappedTargets' has the value 'loud', which is not one of IGNORE, WARN, STRICT.`

#### Scenario: Unknown nullCollections value
- **WHEN** any mapper compiles with `kraft.nullCollections=drop`
- **THEN** compilation fails with an error whose first line is `[KRAFT-E074] KSP option 'kraft.nullCollections' has the value 'drop', which is not one of EMPTY, ERROR.`

### Requirement: IGNORE keeps today's behaviour
Under `unmappedTargets = IGNORE`, an unmapped defaulted target SHALL use its default with no diagnostic, and an unmapped nullable target without a default SHALL receive `null` and `KRAFT-W009`, exactly as `mapping/missing-source-properties` describes. `KRAFT-W012` and `KRAFT-E072` SHALL NOT be emitted.

#### Scenario: Explicit IGNORE
- **WHEN** `data class PersonDto(val name: String, val score: Int = 0, val nickname: String?)` compiles with `kraft.unmappedTargets=IGNORE`
- **THEN** compilation succeeds, the mapper is `PersonDto(name = this.name, nickname = null)`, `KRAFT-W009` is emitted for `nickname` only, and no `KRAFT-W012` is emitted

### Requirement: WARN reports every unmapped target once
Under `unmappedTargets = WARN`, every unmapped target property that has a default, or is nullable, SHALL get warning `KRAFT-W012`. For such a property Kraft SHALL NOT also emit `KRAFT-W009`. The generated code SHALL be the same as under `IGNORE`.

#### Scenario: Defaulted target
- **WHEN** `data class PersonDto(val name: String, val score: Int = 0)` compiles with `kraft.unmappedTargets=WARN`
- **THEN** compilation succeeds, the mapper is `PersonDto(name = this.name)`, and a warning is emitted whose first line is `[KRAFT-W012] Property 'score' in target type 'PersonDto' has no mapping source, so Kraft uses its default value.`

#### Scenario: Nullable target without a default
- **WHEN** `data class PersonDto(val name: String, val nickname: String?)` compiles with `kraft.unmappedTargets=WARN`
- **THEN** compilation succeeds, the mapper passes `nickname = null`, a warning is emitted whose first line is `[KRAFT-W012] Property 'nickname' in target type 'PersonDto' has no mapping source, so Kraft passes null.`, and no `KRAFT-W009` is emitted

#### Scenario: Fix lines
- **WHEN** the defaulted-target scenario is compiled
- **THEN** the warning body contains `Or mark it @MapIgnoreField("score") to keep its default on purpose.` and `Or add @Suppress("KRAFT-W012") to the property or to the mapping declaration.`

### Requirement: KRAFT-W012 is suppressible
Kraft SHALL NOT emit `KRAFT-W012` for a property when `@Suppress("KRAFT-W012")` is on the target property, its constructor parameter, or the mapping declaration. For a nullable target without a default, a `@Suppress("KRAFT-W009")` in the same places SHALL also silence it. Suppression SHALL NOT change the generated code.

#### Scenario: Suppressed on the mapping declaration
- **WHEN** the WARN defaulted-target scenario's `PersonMapper` is annotated `@Suppress("KRAFT-W012")`
- **THEN** compilation succeeds with no `KRAFT-W012`

#### Scenario: An existing W009 suppression carries over
- **WHEN** the WARN nullable-target scenario's `PersonMapper` is annotated `@Suppress("KRAFT-W009")`
- **THEN** compilation succeeds with neither `KRAFT-W009` nor `KRAFT-W012`

#### Scenario: A W009 suppression does not cover a defaulted target
- **WHEN** the WARN defaulted-target scenario's `PersonMapper` is annotated `@Suppress("KRAFT-W009")`
- **THEN** `KRAFT-W012` is still emitted for `score`

### Requirement: STRICT rejects unmapped targets
Under `unmappedTargets = STRICT`, every unmapped target property that has a default, or is nullable, SHALL fail compilation with `KRAFT-E072`, and no `KRAFT-W009` or `KRAFT-W012` SHALL be emitted for it.

#### Scenario: Defaulted target
- **WHEN** `data class PersonDto(val name: String, val score: Int = 0)` compiles with `kraft.unmappedTargets=STRICT`
- **THEN** compilation fails with an error whose first line is `[KRAFT-E072] Property 'score' in target type 'PersonDto' has no mapping source, and unmappedTargets = STRICT requires one.`
- **AND** the error body contains `Or mark it @MapIgnoreField("score") to keep its default on purpose.` and `Or relax the policy: kraft { unmappedTargets = WARN }.`

#### Scenario: Nullable target without a default
- **WHEN** `data class PersonDto(val name: String, val nickname: String?)` compiles with `kraft.unmappedTargets=STRICT`
- **THEN** compilation fails with `[KRAFT-E072]` for `nickname`, the body contains `Or give it a default and mark it @MapIgnoreField("nickname") to keep null on purpose.`, and no `KRAFT-W009` is emitted

### Requirement: Explicit rules opt a property out of WARN and STRICT
A target property claimed by `@MapIgnoreField`, `@MapIgnore`, `@MapUsing`, `@MapConstant`, `@FieldMapping` or `@MapField` is not unmapped, so Kraft SHALL NOT emit `KRAFT-W012` or `KRAFT-E072` for it under any policy.

#### Scenario: @MapIgnoreField under STRICT
- **WHEN** `data class PersonDto(val name: String, val score: Int = 0)`, the config object is annotated `@com.blu3berry.kraft.config.MapIgnoreField("score")`, and the build uses `kraft.unmappedTargets=STRICT`
- **THEN** compilation succeeds and the mapper is `PersonDto(name = this.name)`

#### Scenario: @MapIgnore under STRICT
- **WHEN** `@com.blu3berry.kraft.mapping.MapFrom(PersonSource::class) data class PersonDto(val name: String, @com.blu3berry.kraft.mapping.MapIgnore val score: Int = 0)` compiles with `kraft.unmappedTargets=STRICT`
- **THEN** compilation succeeds

#### Scenario: @MapUsing under STRICT
- **WHEN** `data class PersonDto(val name: String, val nickname: String?)` and `PersonMapper` declares `@com.blu3berry.kraft.config.MapUsing(target = "nickname") fun nick(s: PersonSource): String? = s.name` with `kraft.unmappedTargets=STRICT`
- **THEN** compilation succeeds and the mapper calls the converter for `nickname`

#### Scenario: @MapConstant under STRICT
- **WHEN** `data class PersonDto(val name: String, val score: Int = 0)` and `PersonMapper` declares `@com.blu3berry.kraft.config.MapConstant val score = 7` with `kraft.unmappedTargets=STRICT`
- **THEN** compilation succeeds and the mapper passes `score = PersonMapper.score`

### Requirement: Required targets fail the same way under every policy
An unmapped non-nullable target without a default SHALL fail with `KRAFT-E004` alone under every `unmappedTargets` value, with no `KRAFT-E072` or `KRAFT-W012` for the same property.

#### Scenario: Required target under STRICT
- **WHEN** `data class PersonDto(val name: String, val age: Int)` compiles with `kraft.unmappedTargets=STRICT`
- **THEN** compilation fails with `[KRAFT-E004]` for `age` and the output contains no `KRAFT-E072`

### Requirement: The unmapped-target policy applies to every mapper kind
`unmappedTargets` SHALL apply equally to mappers from `@MapConfig`, `@MapFrom`, `@MapTo`, reverse mappers from `@MapReverse`, and nested mappers Kraft generates implicitly.

#### Scenario: Reverse mapper under STRICT
- **WHEN** `data class PersonSource(val name: String, val createdAt: Long = 0L)`, `data class PersonDto(val name: String)`, `@MapConfig(source = PersonSource::class, target = PersonDto::class) @com.blu3berry.kraft.config.MapReverse object PersonMapper`, with `kraft.unmappedTargets=STRICT`
- **THEN** compilation fails with `[KRAFT-E072] Property 'createdAt' in target type 'PersonSource' has no mapping source, and unmappedTargets = STRICT requires one.`

#### Scenario: @MapFrom under WARN
- **WHEN** `@com.blu3berry.kraft.mapping.MapFrom(PersonSource::class) data class PersonDto(val name: String, val score: Int = 0)` compiles with `kraft.unmappedTargets=WARN`
- **THEN** compilation succeeds with `[KRAFT-W012]` for `score`

### Requirement: EMPTY keeps the empty-collection fallback
Under `nullCollections = EMPTY`, a nullable source collection, array or map mapped into a non-null target SHALL fall back to the target's empty value, as `mapping/collection-mapping` and `mapping/map-mapping` describe, and `KRAFT-E073` SHALL NOT be emitted.

#### Scenario: Explicit EMPTY
- **WHEN** `data class ItemSource(val id: Int)`, `data class ItemDto(val id: Int)`, `data class Src(val items: List<ItemSource>?)`, `data class Tgt(val items: List<ItemDto>)`, `@MapConfig(source = Src::class, target = Tgt::class) object M` compile with `kraft.nullCollections=EMPTY`
- **THEN** the mapper assigns `items = this.items?.map { it.toItemDto() } ?: emptyList()`

### Requirement: ERROR rejects the empty-collection fallback
Under `nullCollections = ERROR`, a property whose generated code would replace a null source container (collection, array or map, at any nesting level) with an empty one SHALL fail compilation with `KRAFT-E073` instead.

#### Scenario: Top-level nullable list
- **WHEN** the EMPTY scenario's sources compile with `kraft.nullCollections=ERROR`
- **THEN** compilation fails with an error whose first line is `[KRAFT-E073] Property 'items' in target type 'Tgt' would turn a null List<ItemSource>? into an empty List<ItemDto>, and nullCollections = ERROR forbids that.`
- **AND** the body contains `Or decide what null becomes with @MapUsing(target = "items").`

#### Scenario: Nullable map
- **WHEN** `Src.byId: Map<String, ItemSource>?` and `Tgt.byId: Map<String, ItemDto>` compile with `kraft.nullCollections=ERROR`
- **THEN** compilation fails with `[KRAFT-E073]` for `byId`

#### Scenario: Inner nullable level
- **WHEN** `Src.grid: List<List<ItemSource>?>` and `Tgt.grid: List<List<ItemDto>>` compile with `kraft.nullCollections=ERROR`
- **THEN** compilation fails with `[KRAFT-E073]` for `grid`, naming the inner level: `would turn a null List<ItemSource>? inside List<List<ItemSource>?> into an empty List<ItemDto>`
- **AND** the body contains `Make that inner container nullable in the target (List<ItemDto>?) so null survives.`

#### Scenario: Same-kind container is a type mismatch, not a fallback
- **WHEN** `Src.items: List<String>?` and `Tgt.items: List<String>` compile with `kraft.nullCollections=EMPTY` or `kraft.nullCollections=ERROR`
- **THEN** compilation fails with `[KRAFT-E005]` and no `KRAFT-E073` is emitted, because Kraft generates no empty fallback when only the container's nullability differs

#### Scenario: Nullable target is allowed
- **WHEN** `Src.items: List<ItemSource>?` and `Tgt.items: List<ItemDto>?` compile with `kraft.nullCollections=ERROR`
- **THEN** compilation succeeds and the mapper assigns `items = this.items?.map { it.toItemDto() }`

#### Scenario: Nullable elements are not affected
- **WHEN** `Src.items: List<ItemSource?>` and `Tgt.items: List<ItemDto>` compile with `kraft.nullCollections=ERROR`
- **THEN** compilation succeeds and the mapper assigns `items = this.items.mapNotNull { it?.toItemDto() }`

#### Scenario: @MapUsing opts a property out
- **WHEN** the top-level scenario's `M` declares `@com.blu3berry.kraft.config.MapUsing(target = "items") fun items(s: Src): List<ItemDto> = s.items.orEmpty().map { ItemDto(it.id) }` with `kraft.nullCollections=ERROR`
- **THEN** compilation succeeds, no `KRAFT-E073` is emitted, and no `KRAFT-W001` is emitted for the converter

### Requirement: The Gradle DSL sets both policies
The `kraft { }` extension SHALL offer `unmappedTargets` (`IGNORE`, `WARN`, `STRICT`) and `nullCollections` (`EMPTY`, `ERROR`), usable as bare names inside the block, and SHALL pass a set value to KSP as `kraft.unmappedTargets` / `kraft.nullCollections`. An unset property SHALL pass nothing.

#### Scenario: Both set
- **WHEN** a build script applies the Kraft plugin with `kraft { unmappedTargets = STRICT; nullCollections = ERROR }`
- **THEN** the KSP arguments contain `kraft.unmappedTargets=STRICT` and `kraft.nullCollections=ERROR`

#### Scenario: Neither set
- **WHEN** a build script applies the Kraft plugin with an empty `kraft { }`
- **THEN** the KSP arguments contain neither key
