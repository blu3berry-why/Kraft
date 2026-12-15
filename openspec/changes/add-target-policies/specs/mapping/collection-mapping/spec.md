# Spec Delta

## MODIFIED Requirements

### Requirement: Nullability at the container level
A nullable source container SHALL be safe-called. When the target container is non-null and `nullCollections = EMPTY` (the default), the result SHALL fall back to the target type's empty value: `emptyList()` for `List`, `Collection` and `Iterable`, `mutableListOf()` for `MutableList` and `MutableCollection`, `emptySet()` for `Set`, `mutableSetOf()` for `MutableSet`, and `emptyArray()` for `Array`. Under `nullCollections = ERROR` it SHALL fail with `KRAFT-E073` instead wherever that fallback would be generated (see `mapping/target-policies`).

#### Scenario: Nullable Array into non-null List
- **WHEN** `Src.items: Array<ItemSource>?` and `Tgt.items: List<ItemDto>`
- **THEN** the mapper assigns `items = this.items?.map { it.toItemDto() } ?: emptyList()`

#### Scenario: Nullable into nullable
- **WHEN** `Src.items: Collection<ItemSource>?` and `Tgt.items: Collection<ItemDto>?`
- **THEN** the mapper assigns `items = this.items?.map { it.toItemDto() }`
