# Migrating from Konvert

If you use Konvert on a JVM project and want your mappers to live in Kotlin Multiplatform code, or you want Kraft's side aliases and diagnostics, this page shows what each Konvert construct becomes. Read [the comparison](comparison.md) first if you are not sure you should move.

The Konvert snippets follow its documented `@Konverter` / `@Mapping` shape. Check them against the Konvert version you run: the names below are the ones to look for, not a promise about every release.

## The shape changes

Konvert puts mappers in an interface; Kraft puts the configuration on an `object` (or on the class) and generates extension functions.

=== "Konvert"

    ```kotlin
    @Konverter
    interface UserMapper {
        @Mapping(target = "fullName", source = "name")
        @Mapping(target = "currency", constant = "\"HUF\"")
        fun toUser(dto: UserDto): User
    }

    val user = Konverter.get<UserMapper>().toUser(dto)
    ```

=== "Kraft"

    ```kotlin
    @MapConfig(source = UserDto::class, target = User::class)
    @FieldMapping(source = "name", target = "fullName")
    object UserMapper {
        @MapConstant val currency = "HUF"
    }

    val user = dto.toUser()
    ```

## Concept table

| Konvert | Kraft | Notes |
|---|---|---|
| `@Konverter` interface | [`@MapConfig`](basic-mapping.md#mapconfig) on an `object` | Kraft generates `Source.toTarget()` extension functions; there is no instance to create or inject. |
| `@Mapping(target, source)` | [`@FieldMapping(source, target)`](field-renaming.md) | Note the order: Kraft writes `source` first. Repeatable. |
| `@Mapping(target, constant = ...)` | [`@MapConstant`](constant-values.md) | The value is a Kotlin property on the mapper object, not a string of source code. |
| `@Mapping(target, expression = ...)` | [`@MapUsing`](custom-converters.md) | A real function, so the compiler and IDE check it. |
| `@Mapping(target, ignore = true)` | [`@MapIgnoreField`](ignore-rules.md) | The ignored target property needs a default value in its constructor. |
| A custom converter for a type pair | [`@KraftConverter`](custom-converters.md) | A top-level extension function, found across the module and its upstream modules. |
| Enum conversion | [`@MapEnum`](enum-mapping.md) | Matches entries by name; pin exceptions with custom entry pairs. |
| `@KonvertTo` / `@KonvertFrom` on a class | [`@MapTo` / `@MapFrom`](basic-mapping.md) | Annotation on the class, as in Konvert. |
| Mapping both ways | [`@MapReverse`](reverse-mapping.md) | Renames are applied swapped. |

## Steps

1. **Add the Kraft Gradle plugin** next to KSP, following [Getting Started](getting-started.md#the-gradle-plugin-recommended). Both processors can run side by side, so you can migrate one mapper at a time.
2. **Move one mapper.** Write the `@MapConfig` object, delete the Konvert interface method, and fix the call sites from `mapper.toUser(dto)` to `dto.toUser()`.
3. **Read the compile errors.** Kraft reports a required target property with no source ([`KRAFT-E004`](errors.md#kraft-e004)) or a type mismatch ([`KRAFT-E005`](errors.md#kraft-e005)); that is the signal that a Konvert converter or expression needs a [`@MapUsing`](custom-converters.md) or [`@KraftConverter`](custom-converters.md).
4. **Register your layers** once with [side aliases](side-aliases.md) if you want `.toDomain()` style call sites.
5. **Remove Konvert** from the module when its last mapper is gone.

## Differences that can bite

- **No mapper instance.** Code that injected a Konvert mapper now calls an extension function. If a test mocked the mapper, it needs to call the real function instead.
- **Built-in converters.** Konvert converts some types for you (dates and numbers, for example). Kraft maps same-type, collection, map, enum and value-class properties itself and asks you for anything else with a converter, so a type pair that mapped silently before can now stop the build.
- **Null handling is checked, with exceptions.** A nullable scalar source going into a non-null target is a compile-time error ([`KRAFT-E005`](errors.md#kraft-e005)), not a runtime exception. A nullable collection, array or map falls back to an empty container by default. Set [`nullCollections = ERROR`](target-policies.md#nullcollections) to make it a compile error ([`KRAFT-E073`](errors.md#kraft-e073)). A nullable nested object is a compile error ([`KRAFT-E014`](errors.md#kraft-e014)). See [Collection Mapping](collection-mapping.md#why-null-becomes-empty-here-but-is-an-error-elsewhere) and [Basic Mapping](basic-mapping.md#non-null-source-into-a-nullable-target).
- **Warnings can fail the build.** If your build treats KSP warnings as errors, read [Upgrading](upgrading.md) for the warnings Kraft raises.
