# Spec Delta

## MODIFIED Requirements

### Requirement: Map nullability
A nullable source map SHALL be safe-called and, into a non-null target, fall back to `emptyMap()` (`mutableMapOf()` for `MutableMap`) under `nullCollections = EMPTY` (the default). Under `nullCollections = ERROR`, the mapper SHALL fail with `KRAFT-E073` wherever that empty fallback would be generated; a property mapped by `@MapUsing` generates no fallback and SHALL NOT report `KRAFT-E073`. Nullable values SHALL map to nullable values through a safe call. Nullable values into non-null values SHALL fail with the KRAFT-E005 type-mismatch error, because dropping an entry would lose its key.

#### Scenario: Nullable map into non-null map
- **WHEN** `Src.byId: Map<String, ItemSource>?` and `Tgt.byId: Map<String, ItemDto>`
- **THEN** the mapper assigns `byId = this.byId?.mapValues { it.value.toItemDto() } ?: emptyMap()`

#### Scenario: Nullable values kept
- **WHEN** `Src.byId: Map<String, ItemSource?>` and `Tgt.byId: Map<String, ItemDto?>`
- **THEN** the mapper assigns `byId = this.byId.mapValues { it.value?.toItemDto() }`

#### Scenario: Nullable values into non-null values
- **WHEN** `Src.byId: Map<String, ItemSource?>` and `Tgt.byId: Map<String, ItemDto>`
- **THEN** compilation fails with the KRAFT-E005 type-mismatch error for `byId`, and the error contains `Map values cannot be dropped like list elements: removing a null value would also remove its key.`
