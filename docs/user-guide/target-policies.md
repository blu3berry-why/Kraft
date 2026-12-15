# Target Policies

Two project-wide settings decide what Kraft does when a mapper cannot fill a target property from its source:

- [`unmappedTargets`](#unmappedtargets): a target property with no mapping source.
- [`nullCollections`](#nullcollections): a nullable source collection mapped into a non-null one.

Both defaults keep the behaviour Kraft has always had, so you only notice these settings when you turn them up.

```kotlin
// build.gradle.kts
kraft {
    unmappedTargets = WARN   // IGNORE (default) | WARN | STRICT
    nullCollections = ERROR  // EMPTY (default) | ERROR
}
```

The values are bare names inside the `kraft { }` block; no import is needed. They apply to every mapper in the module: `@MapConfig`, `@MapFrom`, `@MapTo`, reverse mappers from `@MapReverse`, and nested mappers Kraft generates implicitly. One property can always opt out, as described under each setting.

## unmappedTargets

A target property is *unmapped* when nothing supplies it: no same-named source property, no `@MapField` or `@FieldMapping` rename, no `@MapIgnore` or `@MapIgnoreField`, no `@MapUsing` and no `@MapConstant`. A required property (non-null, no default) is always the error [KRAFT-E004](errors.md#kraft-e004). This setting decides what happens to the other two kinds:

| Value | Unmapped property with a default | Unmapped nullable property without a default |
|---|---|---|
| `IGNORE` (default) | Left out of the constructor call, so the default applies. No diagnostic. | `null`, plus warning [KRAFT-W009](errors.md#kraft-w009). |
| `WARN` | Same code, plus warning [KRAFT-W012](errors.md#kraft-w012). | Same code, plus [KRAFT-W012](errors.md#kraft-w012) *instead of* W009. |
| `STRICT` | Error [KRAFT-E072](errors.md#kraft-e072). | Error [KRAFT-E072](errors.md#kraft-e072). |

Each property gets at most one diagnostic, whatever the policy.

```kotlin
data class PersonSource(val name: String)
data class PersonDto(val name: String, val score: Int = 0, val nickname: String?)

@MapConfig(source = PersonSource::class, target = PersonDto::class)
object PersonMapper
// IGNORE: PersonDto(name = this.name, nickname = null), W009 for nickname
// WARN:   the same code, W012 for score and for nickname
// STRICT: E072 for score and for nickname, no mapper
```

### Marking a property as intentionally unmapped

Under `WARN` and `STRICT`, say what you mean for each reported property:

- **Map it:** `@FieldMapping(source = "points", target = "score")` on the `@MapConfig` object, or `@MapField` on the property of a `@MapFrom` / `@MapTo` class.
- **Compute it:** `@MapUsing(target = "score")`, or `@MapConstant val score = 0` (see [Constant Values](constant-values.md)).
- **Keep the default on purpose:** `@MapIgnoreField("score")` on the `@MapConfig` object, or `@MapIgnore` on the property (see [Ignore Rules](ignore-rules.md)).

A nullable property *without* a default cannot simply be ignored, because an ignored property must have a default ([KRAFT-E013](errors.md#kraft-e013)). Give it one (`val nickname: String? = null`) and then ignore it, or set it with `@MapConstant val nickname: String? = null`.

Under `WARN`, `@Suppress("KRAFT-W012")` on the property, or on the `@MapConfig` object or `@MapFrom` / `@MapTo` class, silences the warning without changing the code. For a nullable property without a default, an existing `@Suppress("KRAFT-W009")` silences it too, so switching to `WARN` does not undo suppressions you already reviewed. Errors cannot be suppressed.

### Adopting STRICT

1. Turn on [`kraft.report`](processor-report.md) and look at the `mappers` section: every property listed with `"from": "default"` or `"from": "null"` is one that `STRICT` would reject.
2. Set `unmappedTargets = WARN` and build. Fix or mark each `KRAFT-W012`.
3. Switch to `STRICT` once the build is clean, so new unmapped properties fail the build instead of slipping through.

## nullCollections

A nullable source collection, array or map mapped into a non-null one (`List<Item>?` into `List<ItemDto>`) needs a value for `null`:

| Value | Generated code |
|---|---|
| `EMPTY` (default) | `items = this.items?.map { it.toItemDto() } ?: emptyList()`: `null` becomes an empty container. See [Collection Mapping](collection-mapping.md#why-null-becomes-empty-here-but-is-an-error-elsewhere). |
| `ERROR` | Error [KRAFT-E073](errors.md#kraft-e073): Kraft never turns `null` into empty. |

Both values decide only what happens where Kraft would generate an empty fallback. A nullable container of the *same kind and element type* as its target (`List<String>?` into `List<String>`) gets no fallback today: it is a type mismatch, [KRAFT-E005](errors.md#kraft-e005), under either value. Make the target nullable or write a `@MapUsing` for it.

Use `ERROR` when `null` and empty mean different things in your domain (for example "not loaded" and "loaded, nothing found"). It applies at every nesting level (`List<List<Item>?>` into `List<List<ItemDto>>` is an error too, and E073 names the inner `List<Item>?`) and to `Map` and `Array` the same way. It does not affect:

- a nullable target (`List<ItemDto>?`): `null` survives as `null`;
- nullable *elements* (`List<Item?>` into `List<ItemDto>`): they are dropped with `mapNotNull`, which is not an empty fallback.

To decide what `null` becomes for one property, write a whole-source `@MapUsing`:

```kotlin
@MapConfig(source = Item::class, target = ItemDto::class)
object ItemMapper // declares toItemDto(): the whole-source @MapUsing below does not create it

@MapConfig(source = Order::class, target = OrderDto::class)
object OrderMapper {
    @MapUsing(target = "items")
    fun items(order: Order): List<ItemDto> =
        requireNotNull(order.items) { "items not loaded" }.map { it.toItemDto() }
}
```

## Without the Gradle plugin

The settings are the KSP options `kraft.unmappedTargets` and `kraft.nullCollections`:

```kotlin
ksp {
    arg("kraft.unmappedTargets", "WARN")
    arg("kraft.nullCollections", "ERROR")
}
```

Values are matched ignoring case, and an empty value means the default. Any other value fails the build with [KRAFT-E074](errors.md#kraft-e074). See [KSP Options](ksp-options.md#kraftunmappedtargets).

## Related

- [Processor Report](processor-report.md): the `policies` and `mappers` sections show the policies in effect and where every target property gets its value.
- [Errors Reference](errors.md): KRAFT-W009, KRAFT-W012, KRAFT-E072, KRAFT-E073, KRAFT-E074.
