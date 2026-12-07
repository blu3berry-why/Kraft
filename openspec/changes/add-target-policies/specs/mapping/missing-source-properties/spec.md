# Spec Delta

## MODIFIED Requirements

### Requirement: Unmapped defaulted targets use their default
Under `unmappedTargets = IGNORE` (the default; see `mapping/target-policies` for `WARN` and `STRICT`), when a target property is unmapped and its constructor parameter has a default value, Kraft SHALL generate the mapper and SHALL leave that property out of the constructor call, so Kotlin applies the default. Kraft SHALL NOT emit a diagnostic for it. This holds whether the property is nullable or not.

#### Scenario: Non-null property with a default
- **WHEN** `data class PersonDto(val name: String, val score: Int = 0)`
- **THEN** compilation succeeds, the generated `PersonSource.toPersonDto()` is `PersonDto(name = this.name)` with no `score` argument, and no `KRAFT-` diagnostic is emitted

#### Scenario: Nullable property with a null default
- **WHEN** `data class PersonDto(val name: String, val nickname: String? = null)`
- **THEN** compilation succeeds, the generated mapper has no `nickname` argument, and no `KRAFT-` diagnostic is emitted

#### Scenario: Calling the generated mapper
- **WHEN** the non-null-default scenario is compiled and `PersonSource("Ada").toPersonDto()` is evaluated
- **THEN** the result equals `PersonDto(name = "Ada", score = 0)`

### Requirement: Unmapped nullable targets without a default receive null and a warning
Under `unmappedTargets = IGNORE` (the default; see `mapping/target-policies` for `WARN` and `STRICT`), when a target property is unmapped, nullable, and has no default, Kraft SHALL generate the mapper passing `<name> = null`, and SHALL emit warning `KRAFT-W009`, unless it is suppressed.

#### Scenario: Nullable property without a default
- **WHEN** `data class PersonDto(val name: String, val nickname: String?)`
- **THEN** compilation succeeds and the generated mapper is `PersonDto(name = this.name, nickname = null)`
- **AND** a warning is emitted whose first line is `[KRAFT-W009] Nullable property 'nickname' in target type 'PersonDto' has no mapping source, so Kraft passes null.`
- **AND** the warning body contains each of these fix lines: `Give 'nickname' a default (= null) to make null the intended value.`, `Or map it explicitly with @MapUsing(target = "nickname").`, `Or add @Suppress("KRAFT-W009") to the property or to the mapping declaration.`

#### Scenario: Warning fails a warnings-as-errors build
- **WHEN** the previous scenario is compiled with all warnings treated as errors
- **THEN** compilation fails on `KRAFT-W009`
