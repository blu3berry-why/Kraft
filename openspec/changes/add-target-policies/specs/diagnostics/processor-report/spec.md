# Spec Delta

## ADDED Requirements

### Requirement: Report records the active target policies
The report SHALL contain a top-level `policies` object with `unmappedTargets` and `nullCollections`, each the upper-case value in effect for the compilation, defaults included. `schemaVersion` SHALL stay 1.

#### Scenario: Defaults
- **WHEN** a module with one `@MapFrom` mapper compiles with `kraft.report=true` and neither policy option
- **THEN** `kraft/report.json` contains `"policies": { "unmappedTargets": "IGNORE", "nullCollections": "EMPTY" }` and `"schemaVersion": 1`

### Requirement: Report lists per-mapper target coverage
The report SHALL contain a top-level `mappers` array with one entry per generated class mapper, sorted by `source` then `target` (qualified names). Each entry SHALL give `declaredBy` (the `@MapConfig` object or the `@MapFrom` / `@MapTo` class) and `properties`, one object per target constructor property in declaration order with `target` (its name) and `from`.

#### Scenario: One entry per mapper
- **WHEN** `data class A(val x: Int)`, `@MapFrom(A::class) data class B(val x: Int)` in package `app` compile with `kraft.report=true`
- **THEN** `mappers` contains exactly one entry with `"source": "app.A"`, `"target": "app.B"`, `"declaredBy": "app.B"` and `"properties": [ { "target": "x", "from": "property", "source": "x" } ]`

#### Scenario: No mappers
- **WHEN** a module with only a `@KraftConverter` and no mappers compiles with `kraft.report=true`
- **THEN** the report contains `"mappers": []`

### Requirement: Coverage names where each target got its value
Each property's `from` SHALL be one of `property`, `renamed`, `nested`, `value-class`, `container`, `converter`, `constant`, `default`, `null` or `ignored`. `source` SHALL name the source property it reads, when it reads one. A `converter` or `constant` entry SHALL give `function`, the qualified name of the function or member called.

#### Scenario: Every kind in one mapper
- **WHEN** `data class Inner(val v: Int)`, `data class InnerDto(val v: Int)`, `data class S(val name: String, val first: String, val tags: List<Inner>?)`, `data class T(val name: String, val full: String, val tags: List<InnerDto>, val score: Int = 0, val nickname: String?, val hidden: Int = 1, val currency: String)` and `@MapConfig(source = S::class, target = T::class) @FieldMapping(source = "first", target = "full") @MapIgnoreField("hidden") object M { @MapConstant val currency = "HUF" }` in package `app` compile with `kraft.report=true`
- **THEN** the `app.S` -> `app.T` entry's properties are, in order: `name` from `property` (source `name`), `full` from `renamed` (source `first`), `tags` from `container` (source `tags`), `score` from `default`, `nickname` from `null`, `hidden` from `ignored`, and `currency` from `constant` with `"function": "app.M.currency"`

#### Scenario: Reverse mapper
- **WHEN** the mapper object is annotated `@MapReverse` and the module compiles with `kraft.report=true`
- **THEN** `mappers` contains one entry for each direction, both with `declaredBy` naming the `@MapConfig` object
