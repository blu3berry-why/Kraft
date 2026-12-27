# Errors Reference

Every error and warning Kraft prints during compilation has a stable code. This page lists each code with its cause and fix.

## Reading a Kraft diagnostic

A Kraft diagnostic looks like this:

```text
----------------------------------------
Kraft KSP Warning
----------------------------------------

[KRAFT-W001] <what went wrong>
<details: the types and properties involved, and how to fix it>

----------------------------------------
See: https://blu3berry-why.github.io/Kraft/user-guide/errors/#kraft-w001
```

- The code in square brackets on the first line identifies the diagnostic. `KRAFT-E###` codes are errors, which fail compilation. `KRAFT-W###` codes are warnings, which do not.
- The `See:` line on the last line links to that code's entry below.
- A code keeps its meaning across releases. The message wording can change, but the code stays the same, so it is safe to search for a code in logs, issues or CI output.

## Suppressing a warning

A warning can be silenced on the declaration it points at, using Kotlin's standard `@Suppress` with the code:

```kotlin
@Suppress("KRAFT-W001")
fun List<RowDto>?.toRows(): List<Row> = this.orEmpty().filter { it.visible }.map { it.toRow() }
```

- The code must match exactly, including case: `@Suppress("kraft-w001")` does not suppress anything.
- A suppression only covers the code it names. `@Suppress("KRAFT-W002")` does not silence `KRAFT-W001`.
- The annotation goes on the declaration itself. A `@Suppress` on the enclosing class or file is not read.
  The exceptions are [`KRAFT-W009`](#kraft-w009) and [`KRAFT-W012`](#kraft-w012), which are also read from the mapping declaration (the `@MapConfig` object, or the `@MapFrom` / `@MapTo` class), so one annotation covers every property of that mapper.
- Errors cannot be suppressed: they mean Kraft cannot generate valid code.

## Errors

Examples omit imports. The annotations live in `com.blu3berry.kraft.config` and `com.blu3berry.kraft.mapping`.

### KRAFT-E001 — Annotation on the wrong target {#kraft-e001}

**Severity:** error

**Cause:** A Kraft annotation is placed on a declaration kind it does not support, for example `@MapFrom` or `@MapTo` on an object or interface.

```kotlin
data class Source(val value: Int)

@MapFrom(Source::class) // error: @MapFrom is only valid on class declarations
object NotAClass
```

**Fix:**

- Move the annotation onto a class, for example `@MapFrom(Source::class) data class Target(...)`.
- For a `@MapConfig` or `@MapEnum`, put it on an `object`.

### KRAFT-E002 — Missing annotation argument {#kraft-e002}

**Severity:** error

**Cause:** A required argument of a Kraft annotation could not be read from the annotation. Valid Kotlin source cannot normally produce this, so it points at a processor and annotations version mismatch or a broken classpath.

```kotlin
// No minimal input is known; the message names the annotation and the missing argument.
```

**Fix:**

- Provide the missing argument. The message shows an example that matches the argument's kind: `@MapConfig(source = MyType::class)` for a class, `@MapUsing(target = "propertyName")` for a string, or the enum's first entry such as `ConverterDirection.AUTO`.
- Arguments that have a default (such as `@MapUsing`'s `source` and `direction`) are never reported here; Kraft applies the declared default when the compiler leaves them out.
- Make sure the Kraft annotations artifact and the Kraft KSP processor are the same version.

### KRAFT-E003 — Argument is not a class literal {#kraft-e003}

**Severity:** error

**Cause:** An annotation argument that must be a class literal (`KClass<*>`) has a different type. Valid Kotlin source cannot normally produce this, so it points at a processor and annotations version mismatch.

```kotlin
// No minimal input is known; the message names the annotation, the argument and the type found.
```

**Fix:**

- Use a class literal like `MyType::class`.
- Make sure the Kraft annotations artifact and the Kraft KSP processor are the same version.

### KRAFT-E004 — Required property has no mapping source {#kraft-e004}

**Severity:** error

**Cause:** A non-nullable target property has no default value and no source property to map from.

```kotlin
data class User(val name: String)

@MapFrom(User::class)
data class UserDto(
    val name: String,
    val age: Int, // error: no 'age' in User, not nullable, no default
)
```

**Fix:**

- Add `@MapField("sourceName")` to the target property.
- Or add a config override: `@FieldMapping(source = "sourceName", target = "age")`.
- Or set it from the mapper object: `@MapConstant val age = ...` (see [Constant Values](constant-values.md)).
- Or make the property nullable (Kraft then passes null and warns [`KRAFT-W009`](#kraft-w009)).
- Or provide a default value in the target constructor.

### KRAFT-E005 — Property type mismatch {#kraft-e005}

**Severity:** error

**Cause:** A source property and the target property it maps to have different types, and no converter bridges them. A non-null source into the nullable form of its type (`String` into `String?`) is not a mismatch.

```kotlin
data class User(val id: Int)

@MapFrom(User::class)
data class UserDto(val id: String) // error: Int -> String has no converter
```

**Fix:**

- Register a `@KraftConverter` for the pair: `@KraftConverter fun Int.toString(): String = ...`.
- Or, if both types are enums, add `@MapEnum(source = A::class, target = B::class)`.
- Or override just this property with `@MapUsing` on the `@MapConfig` object.
- Or align the declared types, including nullability.
- When only nullability differs (`String?` to `String`), make the target nullable, give it a default and add `@MapIgnore`, or choose the fallback with a whole-source `@MapUsing(target = ...)`.

#### Converters Kraft knows for these types

The error lists every registered converter whose source matches the source property's type, or whose target matches the target property's type. Nullability is ignored, and for a `List`, `Set` or `Map` the element, key and value types count too. Each line gives the pair, the function and its origin:

```text
Registered converters touching these types:
  • app.Money → kotlin.Long (app.toCents, same-module)
```

A converter listed with the right source but the wrong target means the pair you need is missing. Declare it, or change the target type. When nothing touches the types, the error says `No registered converter has <source> as its source or <target> as its target.` If you expected one, check that it is a top-level `@KraftConverter` extension in this module, or in an upstream Kraft module on the classpath built with the same Kraft version.

Upstream (`classpath-delegate`) converters are found by name, from the exact pair a mapper needs, so the list only shows the ones resolved before this error. Turn on [`kraft.report`](processor-report.md) for the full table at the end of processing.

#### Map values that are nullable

When two maps differ only because the source value is nullable (`Map<String, ItemSource?>` into `Map<String, ItemDto>`), the error adds the hint `Map values cannot be dropped like list elements: removing a null value would also remove its key.` A list would drop the null element with `mapNotNull`, but a map cannot drop a value without dropping its key. Make the target values nullable, or filter first with a whole-source `@MapUsing`.

#### Duplicated generated types

When the two types share a simple name, live under different enclosing classes (`AuthResponse.User.Role` and `AuthMe200Response.Role`) and have identical enum entries or identical primary-constructor parameter names, the error opens with `Types differ only by enclosing class: ...`. That shape usually comes from a code generator (for example kmpgen) inlining the same `$ref` twice, so the real fix is in the generator. To bridge the pair anyway, use `@MapEnum(source = ..., target = ...)` for enums, or a `@MapConfig` or `@KraftConverter` for classes. The usual "How to fix" list still follows the hint. See [API-first client design](api-first-client-design.md) for how to structure generated clients.

### KRAFT-E006 — Invalid @MapField override {#kraft-e006}

**Severity:** error

**Cause:** `@MapField` names a source property that does not exist in the source type.

```kotlin
data class User(val fullName: String)

@MapFrom(User::class)
data class UserDto(
    @MapField("fulName") // error: User has no 'fulName'
    val name: String,
)
```

**Fix:**

- Correct the `@MapField` name; the message lists the available source properties and close matches.
- Or make sure the source class declares the referenced property.

### KRAFT-E007 — Missing primary constructor {#kraft-e007}

**Severity:** error

**Cause:** The target type of a mapping declares no primary constructor, so Kraft cannot build an instance.

```kotlin
data class User(val name: String)

@MapFrom(User::class)
class UserDto { // error: only a secondary constructor
    constructor(name: String)
}
```

**Fix:**

- Add a primary constructor to the target type: `data class UserDto(val name: String)`.

### KRAFT-E008 — Constructor parameter without property {#kraft-e008}

**Severity:** error

**Cause:** A constructor parameter of the target type has no matching property, so Kraft cannot read its type.

```kotlin
data class User(val name: String)

@MapFrom(User::class)
class UserDto(name: String) // error: 'name' is a parameter, not a property
```

**Fix:**

- Declare the parameter as a property: `val name` or `var name`.

### KRAFT-E009 — Unsupported constructor parameter type {#kraft-e009}

**Severity:** error

**Cause:** A constructor parameter of the target type has a type that is not a class declaration, such as a type parameter.

```kotlin
data class Source(val value: Int)

@MapConfig(source = Source::class, target = Target::class)
object SourceMapper

class Target<T>(val value: Int, val extra: T) // error: T is a type parameter, not a class
```

**Fix:**

- Use a concrete class type for the parameter.
- Or give the parameter a default value; an unsupported parameter with a default is skipped.

### KRAFT-E010 — Constructor and property mismatch {#kraft-e010}

**Severity:** error

**Cause:** A target constructor parameter was skipped as unsupported and has no default value, so the generated constructor call cannot line up with the properties. It is reported together with the error that explains the skipped parameter (for example `KRAFT-E009`).

```kotlin
data class Source(val value: Int)

@MapConfig(source = Source::class, target = Target::class)
object SourceMapper

class Target<T>(val value: Int, val extra: T) // error: KRAFT-E009 for 'extra', then this
```

**Fix:**

- Fix the error reported for the skipped parameter first.
- Ensure each constructor argument has a matching property and a supported type.

### KRAFT-E011 — Unsupported source property type {#kraft-e011}

**Severity:** error

**Cause:** A source property has a type that does not resolve to a concrete class declaration, such as a type parameter.

```kotlin
// No minimal input is known; the message names the property, its resolved type and
// the declaration kind.
```

**Fix:**

- Use a concrete type for the property in the source type.
- Or handle the property with a `@MapUsing` converter.

### KRAFT-E012 — Unmapped enum entries {#kraft-e012}

**Severity:** error

**Cause:** A source enum entry has no matching target entry, and no `FieldMapping` covers it.

```kotlin
enum class Status { ACTIVE, ARCHIVED }
enum class StatusDto { ACTIVE }

@MapEnum(source = Status::class, target = StatusDto::class) // error: ARCHIVED is unmapped
object StatusMapper
```

**Fix:**

- Add a `FieldMapping` for each unmapped entry: `fieldMappings = [FieldMapping(source = "ARCHIVED", target = "ACTIVE")]`.
- Or rename the target entry to match the source name for automatic 1:1 mapping.

### KRAFT-E013 — Ignored property has no default {#kraft-e013}

**Severity:** error

**Cause:** `@MapIgnore` or `@MapIgnoreField` ignores a target property that has no default value, so the generated constructor call would not compile.

```kotlin
data class User(val name: String)

@MapFrom(User::class)
data class UserDto(
    val name: String,
    @MapIgnore val age: Int, // error: ignored but has no default
)
```

**Fix:**

- Add a default value to the property in the target constructor.
- Or remove the ignore declaration.

### KRAFT-E014 — Nullable nested source {#kraft-e014}

**Severity:** error

**Cause:** A nullable nested source property maps to a non-null nested target property, so the generated nested call could fail at runtime.

```kotlin
data class Address(val city: String)
data class AddressDto(val city: String)
data class User(val address: Address?)

@MapFrom(User::class)
data class UserDto(val address: AddressDto) // error: nullable source, non-null target
```

**Fix:**

- Mark the target property as nullable.
- Or provide a `@MapUsing` converter that handles the null case.

### KRAFT-E015 — Nested type not mappable {#kraft-e015}

**Severity:** error

**Cause:** A nested mapping involves a type that is not a concrete class with a primary constructor, such as an interface, an abstract or sealed class, or a type parameter. For a collection property, the message names the element type that is not mappable.

```kotlin
interface Shape
data class Circle(val r: Int) : Shape
data class Source(val shape: Circle)

@MapFrom(Source::class)
data class Target(
    @MapNested val shape: Shape, // error: Shape is an interface
)
```

**Fix:**

- Use a `@MapUsing` converter for this property.
- Or make sure the collection's element type is a concrete mappable class.
- Or declare an explicit `@MapConfig` with a `@NestedMapping` for the pair.

### KRAFT-E016 — Ambiguous nested mapping {#kraft-e016}

**Severity:** error

**Cause:** Several `@NestedMapping` declarations in a `@MapConfig` share the same target type, so Kraft cannot pick one.

```kotlin
@MapConfig(
    source = Order::class,
    target = OrderDto::class,
    nestedMappings = [
        NestedMapping(source = Home::class, target = AddressDto::class),
        NestedMapping(source = Work::class, target = AddressDto::class), // error: same target twice
    ],
)
object OrderMapper
```

**Fix:**

- Remove duplicate `@NestedMapping` entries so only one targets the type.
- Or annotate the target property with `@MapNested` to resolve the ambiguity explicitly.

### KRAFT-E017 — Ambiguous nested source property {#kraft-e017}

**Severity:** error

**Cause:** Several source properties have the type an explicit `@NestedMapping` names as its source, so Kraft cannot pick the property.

```kotlin
data class Order(val billing: Address, val shipping: Address)

@MapConfig(
    source = Order::class,
    target = OrderDto::class,
    nestedMappings = [NestedMapping(source = Address::class, target = AddressDto::class)], // error: two Address properties
)
object OrderMapper
```

**Fix:**

- Annotate the target property with `@MapNested(sourceName = "propertyName")` to resolve the ambiguity explicitly.

### KRAFT-E018 — Nested mapping source not found {#kraft-e018}

**Severity:** error

**Cause:** An explicit `@NestedMapping` names a source type for which the source class has no property.

```kotlin
data class Order(val id: Int)

@MapConfig(
    source = Order::class,
    target = OrderDto::class,
    nestedMappings = [NestedMapping(source = Address::class, target = AddressDto::class)], // error: Order has no Address property
)
object OrderMapper
```

**Fix:**

- Add a property of the nested source type to the source class.
- Or remove the `@NestedMapping` declaration if it is no longer needed.

### KRAFT-E019 — Duplicate mapping {#kraft-e019}

**Severity:** error

**Cause:** Several `@MapConfig` objects declare the same source and target pair. Only one mapping per type pair is allowed.

```kotlin
@MapConfig(source = User::class, target = UserDto::class)
object FirstMapper

@MapConfig(source = User::class, target = UserDto::class) // error: pair already mapped by FirstMapper
object SecondMapper
```

**Fix:**

- Remove one of the `@MapConfig` objects, or merge their settings into one.

### KRAFT-E020 — Circular nested mapping {#kraft-e020}

**Severity:** error

**Cause:** Nested mappings reference each other in a cycle, which would generate mappers that call each other forever.

```kotlin
data class NodeSource(val value: Int, val next: NodeSource?)
data class NodeDto(val value: Int, val next: NodeDto?)

data class Container(val node: NodeSource)

@MapFrom(Container::class)
data class ContainerDto(val node: NodeDto) // error: NodeSource -> NodeDto nests itself
```

**Fix:**

- Break the cycle with a `@MapUsing` converter on one side.

### KRAFT-E021 — Nested mapper could not be built {#kraft-e021}

**Severity:** error

**Cause:** A mapper depends on a nested mapper that could not be built, so its generated code would not compile. It is reported together with the error that made the nested mapper fail.

```kotlin
data class Address(val city: String)
data class AddressDto(val city: String, val zip: String) // zip has no source: KRAFT-E004
data class Container(val address: Address)

@MapFrom(Container::class)
data class ContainerDto(val address: AddressDto) // error: the Address -> AddressDto mapper failed
```

**Fix:**

- Fix the error reported for the nested mapper first.
- Or map the property with a `@MapUsing` converter.

### KRAFT-E022 — @MapIgnoreField property not found {#kraft-e022}

**Severity:** error

**Cause:** `@MapIgnoreField` names a property that does not exist in the target constructor, for a `TARGET` or `SOURCE` direction.

```kotlin
@MapConfig(
    source = User::class,
    target = UserDto::class,
    ignoredMappings = [MapIgnoreField("nonExistent", IgnoreSide.TARGET)], // error: UserDto has no 'nonExistent'
)
object UserMapper
```

**Fix:**

- Correct the property name; the message lists the available target properties.
- Or remove the `@MapIgnoreField` declaration.

### KRAFT-E023 — Missing reverse converter {#kraft-e023}

**Severity:** error

**Cause:** `@MapReverse` reverses a mapping that uses a forward `@MapUsing` converter, but no reverse converter is defined.

```kotlin
@MapConfig(source = Source::class, target = Target::class)
@MapReverse
object SourceMapper {
    @MapUsing(source = "value", target = "text")
    fun format(v: Int): String = v.toString() // error: no reverse converter for text -> value
}
```

**Fix:**

- Add a reverse `@MapUsing` function in the same config object.
- Or add `@MapIgnoreField("name", direction = IgnoreSide.SOURCE)` to skip the property in reverse.

### KRAFT-E024 — Config override of unknown property {#kraft-e024}

**Severity:** error

**Cause:** A config-level `FieldMapping` names a source property that does not exist.

```kotlin
@MapConfig(
    source = User::class,
    target = UserDto::class,
    fieldMappings = [FieldMapping(source = "ghost", target = "name")], // error: User has no 'ghost'
)
object UserMapper
```

**Fix:**

- Correct the source name in the `FieldMapping`; the message lists the available source properties.

### KRAFT-E025 — Multiple @MapUsing converters for one property {#kraft-e025}

**Severity:** error

**Cause:** More than one `@MapUsing` converter targets the same property. Only one converter per target property is allowed.

```kotlin
@MapConfig(source = Src::class, target = Dst::class)
object SrcMapper {
    @MapUsing(source = "value", target = "text")
    fun convertFirst(v: Int): String = v.toString()

    @MapUsing(source = "value", target = "text") // error: 'text' already has a converter
    fun convertSecond(v: Int): String = "duplicate"
}
```

**Fix:**

- Keep one `@MapUsing` converter per target property and remove the others.

### KRAFT-E026 — Unknown property in @MapUsing {#kraft-e026}

**Severity:** error

**Cause:** `@MapUsing` names a source or target property that does not exist.

```kotlin
@MapConfig(source = Src::class, target = Dst::class)
object SrcMapper {
    @MapUsing(source = "ghost", target = "text") // error: Src has no 'ghost'
    fun convert(v: Int): String = v.toString()
}
```

**Fix:**

- Correct the property name; the message lists the available properties.
- Or add the missing property to the source or target class.

### KRAFT-E027 — @MapNested source property not found {#kraft-e027}

**Severity:** error

**Cause:** `@MapNested` resolves to a source property name that does not exist in the source type.

```kotlin
@MapFrom(User::class)
data class UserDto(
    @MapNested(sourceName = "typo") // error: User has no 'typo'
    val address: AddressDto,
)
```

**Fix:**

- Correct the `sourceName`, or remove it to use the target property's own name.
- Or add the property to the source class.

### KRAFT-E028 — @MapFrom and @MapTo on one class {#kraft-e028}

**Severity:** error

**Cause:** A class carries both `@MapFrom` and `@MapTo`. Only one mapping annotation is allowed per class.

```kotlin
@MapFrom(Source::class)
@MapTo(Other::class) // error: both @MapFrom and @MapTo
data class Both(val value: Int)
```

**Fix:**

- Keep one of the two annotations on the class.
- Declare the second direction on the other class, or use a `@MapConfig` object.

### KRAFT-E029 — @MapReverse without a mapping annotation {#kraft-e029}

**Severity:** error

**Cause:** `@MapReverse` is not paired with a mapping annotation (`@MapFrom`, `@MapTo`, `@MapConfig` or `@MapEnum`) on the same declaration.

```kotlin
@MapReverse // error: nothing to reverse
data class Orphan(val value: Int)
```

**Fix:**

- Add `@MapFrom`, `@MapTo`, `@MapConfig` or `@MapEnum` to the same declaration.
- Or remove `@MapReverse`.

### KRAFT-E030 — Ambiguous classpath converter {#kraft-e030}

**Severity:** error

**Cause:** Two dependency modules register a `@KraftConverter` for the same source and target pair, so Kraft cannot choose between them.

```kotlin
// module :upstream-a
@KraftConverter fun Int.toLabel(): String = "a$this"

// module :upstream-b
@KraftConverter fun Int.toLabel(): String = "b$this"

// module :app depends on both and maps an Int to a String // error: ambiguous
```

**Fix:**

- Add a same-module `@KraftConverter` for the pair; it takes precedence over dependencies.
- Or use a per-property `@MapUsing`.

### KRAFT-E031 — Reverse-only rule without @MapReverse {#kraft-e031}

**Severity:** error

**Cause:** A rule that applies only to the reverse mapper, `@MapUsing(direction = REVERSE)` or `@MapConstant(direction = REVERSE)`, sits in a `@MapConfig` that is not annotated with `@MapReverse`. No reverse mapper is generated, so the rule would never be used. (Before 0.15 this code covered `@MapUsing` only; a reverse `@MapConstant` was dropped without a message.) The `@MapIgnoreField` counterpart, `direction = SOURCE`, is the warning [KRAFT-W010](#kraft-w010).

```kotlin
@MapConfig(source = Src::class, target = Dst::class) // no @MapReverse
object SrcMapper {
    @MapUsing(source = "text", target = "value", direction = ConverterDirection.REVERSE) // error: no effect
    fun parse(s: String): Int = s.toInt()

    @MapConstant(direction = ConverterDirection.REVERSE) // error: no effect
    val origin = "api"
}
```

**Fix:**

- Remove the `direction` argument (or set `FORWARD`), if the rule belongs to the forward mapper.
- Or add `@MapReverse` to the config object.

### KRAFT-E032 — @MapUsing internal lookup failure {#kraft-e032}

**Severity:** error

**Cause:** Kraft validated a `@MapUsing` property name and then could not find the property in its own lookup. This is an internal inconsistency, not a mistake in your code.

```kotlin
// No minimal input is known; the message names the converter and the property.
```

**Fix:**

- Report it on the Kraft issue tracker with the converter and type names from the message.
- Work around it by moving the property mapping to a `FieldMapping` or a different `@MapUsing`.

### KRAFT-E033 — @MapUsing without a target {#kraft-e033}

**Severity:** error

**Cause:** `@MapUsing` has an empty `target` value, so Kraft does not know which property it converts.

```kotlin
@MapConfig(source = Src::class, target = Dst::class)
object SrcMapper {
    @MapUsing(target = "") // error: empty target
    fun convert(src: Src): String = ""
}
```

**Fix:**

- Set `target` to the name of the target property the function produces.

### KRAFT-E034 — @MapUsing unknown direction {#kraft-e034}

**Severity:** error

**Cause:** `@MapUsing` has a `direction` that names an enum entry the processor does not know. Valid source cannot normally produce this, so it points at a processor and annotations version mismatch.

```kotlin
// No minimal input is known; the message names the direction found.
```

**Fix:**

- Use one of the `ConverterDirection` values: `AUTO`, `FORWARD` or `REVERSE`.
- Make sure the Kraft annotations artifact and the Kraft KSP processor are the same version.

### KRAFT-E035 — Whole-source converter parameter mismatch {#kraft-e035}

**Severity:** error

**Cause:** A whole-source `@MapUsing` converter (no `source`) takes a parameter whose type is not the source class of the mapping.

```kotlin
@MapConfig(source = Src::class, target = Dst::class)
object SrcMapper {
    @MapUsing(target = "label")
    fun format(other: Other): String = "" // error: parameter must be Src
}
```

**Fix:**

- Change the parameter (or extension receiver) type to the source class of the `@MapConfig`.
- Or name a source property with `@MapUsing(source = ...)` for a single-property converter.

### KRAFT-E036 — @MapUsing return type mismatch {#kraft-e036}

**Severity:** error

**Cause:** The return type of a `@MapUsing` function does not match the type of the target property it fills.

```kotlin
data class Dst(val text: String)

@MapConfig(source = Src::class, target = Dst::class)
object SrcMapper {
    @MapUsing(source = "value", target = "text")
    fun convert(v: Int): Int = v // error: text is a String
}
```

**Fix:**

- Change the function's return type to the target property's type.
- Or point `target` at a property of the returned type.

### KRAFT-E037 — @MapUsing extension with parameters {#kraft-e037}

**Severity:** error

**Cause:** A `@MapUsing` extension function declares value parameters. Only the receiver is used as input.

```kotlin
@MapUsing(target = "text")
fun Src.format(prefix: String): String = prefix + value // error: extension takes no parameters
```

**Fix:**

- Remove the value parameters from the extension function; read what you need from the receiver.

### KRAFT-E038 — Invalid @MapUsing signature {#kraft-e038}

**Severity:** error

**Cause:** A `@MapUsing` function is neither an extension function nor a function with exactly one parameter.

```kotlin
@MapUsing(target = "text")
fun convert(a: Int, b: Int): String = "" // error: two parameters, not an extension
```

**Fix:**

- Give the function exactly one parameter, or make it an extension function.

### KRAFT-E039 — @MapUsing without a return type {#kraft-e039}

**Severity:** error

**Cause:** A `@MapUsing` function has no return type that Kraft can read. Kotlin infers return types even when they are not written, so this is a defensive check.

```kotlin
// No minimal input is known; the message points at the function.
```

**Fix:**

- Declare an explicit return type on the function.

### KRAFT-E040 — @MapUsing type is not a class {#kraft-e040}

**Severity:** error

**Cause:** The parameter or return type of a `@MapUsing` function is not a class, for example a type parameter.

```kotlin
@MapUsing(target = "text")
fun <T> convert(v: T): String = "" // error: parameter type is a type parameter
```

**Fix:**

- Use concrete class types for the parameter and the return type.

### KRAFT-E041 — @MapUsing parameter type mismatch {#kraft-e041}

**Severity:** error

**Cause:** The parameter type of a property-source `@MapUsing` function does not match the type of the source property it reads.

```kotlin
data class Src(val value: Int)

@MapConfig(source = Src::class, target = Dst::class)
object SrcMapper {
    @MapUsing(source = "value", target = "text")
    fun convert(v: String): String = v // error: value is an Int
}
```

**Fix:**

- Change the function's parameter type to the source property's type.
- Or point `source` at a property of the parameter's type.

### KRAFT-E042 — @MapIgnoreField with a blank name {#kraft-e042}

**Severity:** error

**Cause:** `@MapIgnoreField` has a blank `name`.

```kotlin
@MapConfig(
    source = User::class,
    target = UserDto::class,
    ignoredMappings = [MapIgnoreField(name = "")], // error: blank name
)
object UserMapper
```

**Fix:**

- Set `name` to the property to ignore.

### KRAFT-E043 — @MapIgnoreField unknown direction {#kraft-e043}

**Severity:** error

**Cause:** `@MapIgnoreField` has a `direction` that names an enum entry the processor does not know. Valid source cannot normally produce this, so it points at a processor and annotations version mismatch.

```kotlin
// No minimal input is known; the message names the direction and the property.
```

**Fix:**

- Use one of the `IgnoreSide` values: `TARGET`, `SOURCE` or `BOTH`.
- Make sure the Kraft annotations artifact and the Kraft KSP processor are the same version.

### KRAFT-E044 — @MapEnum type is not an enum {#kraft-e044}

**Severity:** error

**Cause:** A `@MapEnum` source or target (or a `from`/`to` type given to the enum generator) is not an enum class.

```kotlin
data class NotAnEnum(val value: Int)
enum class Status { ACTIVE }

@MapEnum(source = NotAnEnum::class, target = Status::class) // error: source is not an enum
object StatusMapper
```

**Fix:**

- Point `@MapEnum` `source` and `target` at enum classes.

### KRAFT-E045 — @MapEnum duplicate source entry {#kraft-e045}

**Severity:** error

**Cause:** A source enum entry appears more than once in the `fieldMappings` of a `@MapEnum`.

```kotlin
@MapEnum(
    source = Status::class,
    target = StatusDto::class,
    fieldMappings = [
        FieldMapping(source = "ACTIVE", target = "ON"),
        FieldMapping(source = "ACTIVE", target = "OFF"), // error: ACTIVE mapped twice
    ],
)
object StatusMapper
```

**Fix:**

- Keep one `FieldMapping` per source enum entry.

### KRAFT-E046 — @MapEnum malformed field mapping {#kraft-e046}

**Severity:** error

**Cause:** A `FieldMapping` inside `@MapEnum` has a `source` or `target` that is missing or not a String.

```kotlin
@MapEnum(
    source = Status::class,
    target = StatusDto::class,
    fieldMappings = [FieldMapping(source = 1, target = "ON")], // error: source must be a String
)
object StatusMapper
```

**Fix:**

- Give both `source` and `target` as String literals naming enum entries.

### KRAFT-E047 — @MapEnum unknown source entry {#kraft-e047}

**Severity:** error

**Cause:** A `FieldMapping` in `@MapEnum` names a source entry that is not a value of the source enum.

```kotlin
@MapEnum(
    source = Status::class,
    target = StatusDto::class,
    fieldMappings = [FieldMapping(source = "MISSING", target = "ON")], // error: Status has no MISSING
)
object StatusMapper
```

**Fix:**

- Correct the `source` name to an entry of the source enum.

### KRAFT-E048 — @MapEnum unknown target entry {#kraft-e048}

**Severity:** error

**Cause:** A `FieldMapping` in `@MapEnum` names a target entry that is not a value of the target enum.

```kotlin
@MapEnum(
    source = Status::class,
    target = StatusDto::class,
    fieldMappings = [FieldMapping(source = "ACTIVE", target = "MISSING")], // error: StatusDto has no MISSING
)
object StatusMapper
```

**Fix:**

- Correct the `target` name to an entry of the target enum.

### KRAFT-E049 — @KraftConverter with generic types {#kraft-e049}

**Severity:** error

**Cause:** A `@KraftConverter` has a parameterized receiver or return type. Converters are registered by their raw source and target class pair, so type arguments cannot be matched.

```kotlin
@KraftConverter
fun List<Int>.toLabel(): String = joinToString() // error: List<Int> has a type argument
```

**Fix:**

- Rely on element-wise conversion: `List`/`Set` properties whose element types map are already converted without a `@KraftConverter`.
- For any other parameterized conversion, use a per-property `@MapUsing` on the mapper.

### KRAFT-E050 — Ambiguous @KraftConverter {#kraft-e050}

**Severity:** error

**Cause:** Two `@KraftConverter` functions in the same module register the same source and target pair.

```kotlin
@KraftConverter fun Int.toLabel(): String = "a$this"
@KraftConverter fun Int.toLabelAgain(): String = "b$this" // error: Int -> String already registered
```

**Fix:**

- Remove one of the two converters.
- Or wrap the alternative call site with `@MapUsing`.

### KRAFT-E051 — @KraftConverter not top-level {#kraft-e051}

**Severity:** error

**Cause:** A `@KraftConverter` function is declared inside a class or object instead of at the top level of a file.

```kotlin
object Converters {
    @KraftConverter
    fun Int.toLabel(): String = "$this" // error: member function
}
```

**Fix:**

- Move the function to the top level of a file.

### KRAFT-E052 — @KraftConverter not an extension {#kraft-e052}

**Severity:** error

**Cause:** A `@KraftConverter` function has no receiver. The receiver type is the source type of the conversion.

```kotlin
@KraftConverter
fun toLabel(value: Int): String = "$value" // error: not an extension function
```

**Fix:**

- Turn the function into an extension: `fun Int.toLabel(): String`.

### KRAFT-E053 — @KraftConverter with parameters {#kraft-e053}

**Severity:** error

**Cause:** A `@KraftConverter` extension function declares value parameters. Only the receiver is used as input.

```kotlin
@KraftConverter
fun Int.toLabel(prefix: String): String = prefix + this // error: parameter not allowed
```

**Fix:**

- Remove the value parameters; read what you need from the receiver.

### KRAFT-E054 — @KraftConverter without a return type {#kraft-e054}

**Severity:** error

**Cause:** A `@KraftConverter` function has no return type that Kraft can read. Kotlin infers return types even when they are not written, so this is a defensive check.

```kotlin
// No minimal input is known; the message points at the function.
```

**Fix:**

- Declare an explicit return type: `fun Int.toLabel(): String`.

### KRAFT-E055 — Annotation argument is not a String {#kraft-e055}

**Severity:** error

**Cause:** An annotation argument that must be a String has a different type.

```kotlin
@MapConfig(
    source = A::class,
    target = B::class,
    fieldMappings = [FieldMapping(source = 1, target = "a")], // error: source must be a String
)
object M
```

**Fix:**

- Pass a String literal for the argument.

### KRAFT-E056 — Annotation argument is not an enum value {#kraft-e056}

**Severity:** error

**Cause:** An annotation argument that must be an enum value has a different type.

```kotlin
@MapUsing(target = "text", direction = 1) // error: direction must be a ConverterDirection
fun convert(v: Int): String = v.toString()
```

**Fix:**

- Pass an enum constant, for example `ConverterDirection.FORWARD`.

### KRAFT-E057 — Annotation argument is not an array {#kraft-e057}

**Severity:** error

**Cause:** An annotation argument that must be an array or list (such as `fieldMappings`) has a different type.

```kotlin
@MapConfig(source = A::class, target = B::class, fieldMappings = FieldMapping("a", "b")) // error: not an array
```

**Fix:**

- Pass an array literal: `fieldMappings = [FieldMapping("a", "b")]`.

### KRAFT-E058 — Invalid side configuration {#kraft-e058}

**Severity:** error

**Cause:** The `kraft { }` side options (`kraft.side.*` KSP arguments) are invalid, for example two side patterns that overlap.

```kotlin
kraft {
    side("outer") { packagePattern = "**.data.**" }
    side("inner") { packagePattern = "**.data.api.**" } // error: pattern is a subset of 'outer'
}
```

**Fix:**

- Fix the side configuration in `build.gradle.kts`; the message states which rule it broke.
- Make the package patterns of different sides disjoint.

### KRAFT-E059 — Delegate name collision {#kraft-e059}

**Severity:** error

**Cause:** Two distinct converter type pairs hash to the same generated delegate name. This is not a mistake in your code.

```kotlin
// No minimal input is known; the message names the colliding type pairs.
```

**Fix:**

- Report it on the Kraft issue tracker with the type names from the message.

### KRAFT-E060 — Ambiguous @MapEnum {#kraft-e060}

**Severity:** error

**Cause:** More than one `@MapEnum` declaration registers the same source and target pair.

```kotlin
@MapEnum(source = Status::class, target = StatusDto::class)
object FirstEnumMapper

@MapEnum(source = Status::class, target = StatusDto::class) // error: pair already registered
object SecondEnumMapper
```

**Fix:**

- Remove one of the `@MapEnum` declarations.
- Or change one of the source/target pairs.

### KRAFT-E061 — Enum converter conflict {#kraft-e061}

**Severity:** error

**Cause:** A hand-written `@KraftConverter` and a `@MapEnum`-generated mapper register the same enum pair.

```kotlin
@MapEnum(source = Status::class, target = StatusDto::class)
object StatusMapper

@KraftConverter
fun Status.toDto(): StatusDto = StatusDto.valueOf(name) // error: Status -> StatusDto is also @MapEnum-generated
```

**Fix:**

- Remove one of the two; the `@MapEnum`-generated mapper already auto-resolves for this enum pair.

### KRAFT-E062 — Alias collision {#kraft-e062}

**Severity:** error

**Cause:** Two mappers generate the same side alias name for the same source class, so one would shadow the other.

```kotlin
// package app.shared is configured as side "Shared"
@MapConfig(source = Source::class, target = TargetA::class)
object SourceToTargetAMapper

@MapConfig(source = Source::class, target = TargetB::class) // error: both generate Source.toShared()
object SourceToTargetBMapper
```

**Fix:**

- Disambiguate via the side template, for example `to{side}{target}` instead of `to{side}`.
- Or set `aliasEmitMode = AliasEmitMode.FULL_NAME_ONLY` on one of the mappers.

### KRAFT-E063 — Lossy collection conversion {#kraft-e063}

**Severity:** error

**Cause:** A collection property would be converted into a `Set` or `MutableSet` from something that is not a `Set` or `MutableSet`. Duplicate elements would be dropped without a trace, so Kraft refuses to generate the conversion. It applies at every nesting level and to the reverse mapper that `@MapReverse` generates: a mapper from `Set` to `List` forward is fine, but its reverse would turn a `List` into a `Set`.

The deprecated `@MapNested` and `nestedMappings` paths are frozen at their 0.13 behaviour and are not checked.

```kotlin
data class ItemSource(val id: Int)
data class ItemDto(val id: Int)

data class Source(val items: List<ItemSource>)
data class Target(val items: Set<ItemDto>) // error: converting List<ItemSource> to Set<ItemDto> would drop duplicate elements

@MapConfig(source = Source::class, target = Target::class)
object SourceToTargetMapper
```

**Fix:**

- Change the target to `List<ItemDto>` (or another collection that keeps duplicates).
- Or map the property with `@MapUsing` and call `.toSet()` explicitly, which makes the dropped duplicates your decision.

### KRAFT-E064 — Map key mapping can merge entries {#kraft-e064}

**Severity:** error

**Cause:** The key types of a `Map` or `MutableMap` property differ, and the key operation is one Kraft cannot prove one-to-one. If two different source keys became the same target key, all but one of their entries would be dropped without a trace. Kraft maps keys only through a value-class wrap or unwrap, or an enum mapping that maps no two source entries to the same target entry (auto-derived enum mappings always qualify). It refuses a nested mapper, a `@KraftConverter`, a `@MapEnum` that maps two or more source entries to one target entry, and an enum mapper or converter compiled in another module, whose entry table it cannot see. The message names the operation.

```kotlin
enum class StatusDto { OPEN, REOPENED, CLOSED }
enum class Status { ACTIVE, CLOSED }

@MapEnum(
    source = StatusDto::class,
    target = Status::class,
    fieldMappings = [
        FieldMapping(source = "OPEN", target = "ACTIVE"),
        FieldMapping(source = "REOPENED", target = "ACTIVE"),
    ]
)
object StatusMapping

data class Source(val counts: Map<StatusDto, Int>)
data class Target(val counts: Map<Status, Int>) // error: @MapEnum StatusDto → Status maps OPEN, REOPENED to ACTIVE and would silently drop entries

@MapConfig(source = Source::class, target = Target::class)
object SourceToTargetMapper
```

The same `@MapEnum` is fine for map values (`Map<String, StatusDto>` into `Map<String, Status>`): merging values loses nothing.

**Fix:**

- Keep the key type the same on both sides.
- Or use a value-class key, or an enum key whose mapping is one-to-one.
- Or map the property with `@MapUsing`, which makes the merge your decision.

### KRAFT-E065 — Mapper dropped without a diagnostic {#kraft-e065}

**Severity:** error

**Cause:** Kraft found no way to map a target property and no rule reported an error for it, so the mapper would have vanished without a word. This is an internal guard: with the built-in rules every unmappable property already gets a more specific error, so only a custom rule chain or a Kraft bug can reach it.

**Fix:**

- Report it as a Kraft bug, with the source and target types of the mapper.

### KRAFT-E066 — Rule declared in both annotation forms {#kraft-e066}

**Severity:** error

**Cause:** One `@MapConfig` object gives a `@FieldMapping` for the same `target`, or a `@MapIgnoreField` for the same `name`, both in the `@MapConfig` array (`fieldMappings` / `ignoredMappings`) and as an annotation on the object. Kraft refuses it even when the two rules are identical, because it cannot tell which one you meant. For `@MapIgnoreField` the direction does not matter: the same name in both forms is a conflict. Two rules for one target inside the *same* form are not reported: the last one wins, as before.

```kotlin
@MapConfig(
    source = UserDto::class,
    target = User::class,
    fieldMappings = [FieldMapping(source = "name", target = "fullName")]
)
@FieldMapping(source = "name", target = "fullName") // error: 'fullName' is declared in both forms
object UserMapper
```

The error reads:

```text
[KRAFT-E066] @FieldMapping for target 'fullName' is declared both in @MapConfig.fieldMappings and as an annotation on 'UserMapper'. Keep one.
```

**Fix:**

- Delete one of the two declarations.
- Prefer one form per object: the annotations on the object, or the `@MapConfig` array.

### KRAFT-E067 — @MapConstant target not found {#kraft-e067}

**Severity:** error

**Cause:** A `@MapConstant` member fills a target that is not a constructor parameter of the class the mapper builds. The target is the member's name, or `@MapConstant(target = ...)` when that is set. On a `@MapReverse` mapper the check uses the class of the constant's direction: the `@MapConfig` target for a forward constant, the `@MapConfig` source for a reverse one.

```kotlin
data class User(val name: String)

@MapConfig(source = UserDto::class, target = User::class)
object UserMapper {
    @MapConstant val curency = "HUF" // error: User has no parameter 'curency'
}
```

The error reads:

```text
[KRAFT-E067] @MapConstant 'UserMapper.curency' targets 'curency', which is not a constructor parameter of 'User'.
```

**Fix:**

- Name the member after the parameter, or set `@MapConstant(target = "<parameter>")`.
- On a `@MapReverse` mapper, check `direction`: `FORWARD` fills the `@MapConfig` target, `REVERSE` fills the source.

### KRAFT-E068 — @MapConstant type mismatch {#kraft-e068}

**Severity:** error

**Cause:** The type of a `@MapConstant` member (a property's type or a function's return type, declared or inferred) cannot be assigned to its target parameter. A non-null member may fill a nullable target; a nullable member cannot fill a non-null one. A type Kraft cannot resolve is shown as `<unresolved>`.

```kotlin
data class User(val name: String, val isActive: Boolean)

@MapConfig(source = UserDto::class, target = User::class)
object UserMapper {
    @MapConstant val isActive = "yes" // error: String is not Boolean
}
```

The error reads:

```text
[KRAFT-E068] @MapConstant 'UserMapper.isActive' has type String, but target 'isActive' in 'User' has type Boolean.
```

**Fix:**

- Give the member the target's type, for example by declaring it: `@MapConstant val isActive: Boolean = true`.
- For a nullable member, make it non-null, or make the target nullable.

### KRAFT-E069 — Invalid @MapConstant member {#kraft-e069}

**Severity:** error

**Cause:** The generated mapper must be able to read a `@MapConstant` member as `UserMapper.member` or call it as `UserMapper.member()`. So the member must be declared directly in a `@MapConfig` object, must not be `private`, and, for a function, must take no parameters and must not be an extension. Each rejected member gets one error, with one of these first lines:

```text
[KRAFT-E069] @MapConstant 'UserMapper.currency' must not be private: the generated mapper cannot read it.
[KRAFT-E069] @MapConstant function 'UserMapper.currency' must take no parameters. To compute a value from the source, use @MapUsing.
[KRAFT-E069] @MapConstant function 'UserMapper.currency' must not be an extension function. To compute a value from the source, use @MapUsing.
[KRAFT-E069] @MapConstant 'Defaults.currency' must be declared in a @MapConfig object.
```

```kotlin
@MapConfig(source = UserDto::class, target = User::class)
object UserMapper {
    @MapConstant fun UserDto.currency() = "HUF" // error: extension function
}
```

**Fix:**

- Remove `private` (`internal` and public members both work), the parameters, or the receiver.
- To compute the value from the source object, use `@MapUsing` instead.
- Move a member outside a `@MapConfig` object into the `@MapConfig` object of its mapper.

### KRAFT-E070 — More than one rule for one target {#kraft-e070}

**Severity:** error

**Cause:** A target property filled by a `@MapConstant` is also claimed, in the same direction, by another `@MapConstant`, a `@FieldMapping` (either form), a `@MapUsing` converter or a `@MapIgnoreField`. Kraft does not pick one. On a `@MapReverse` mapper the directions are checked separately: in reverse, a `@FieldMapping` claims its `source` name, and a `@MapIgnoreField` claims its name when its direction is `SOURCE` or `BOTH`.

```kotlin
@MapConfig(source = UserDto::class, target = User::class)
@FieldMapping(source = "cur", target = "currency")
object UserMapper {
    @MapConstant val currency = "HUF" // error: 'currency' is also renamed from 'cur'
}
```

The error reads:

```text
[KRAFT-E070] Target 'currency' in 'User' has more than one rule on 'UserMapper': @MapConstant 'currency' and @FieldMapping(source = "cur", target = "currency"). Keep one.
```

The other rule is shown as `@FieldMapping(source = "...", target = "...")`, `@MapUsing '<function>'`, `@MapIgnoreField("<name>")` or `@MapConstant '<member>'`.

**Fix:**

- Delete the rule you do not want for that target.
- On a `@MapReverse` mapper, set `@MapConstant(direction = ...)` when the two rules are meant for different directions.

### KRAFT-E071 — Flat rule without @MapConfig {#kraft-e071}

**Severity:** error

**Cause:** A `@FieldMapping` or `@MapIgnoreField` is written directly on a declaration that has no `@MapConfig`. Kraft reads these annotations only from a `@MapConfig` object, so on any other class they would be ignored without a word. A typical case is a `@MapFrom` / `@MapTo` class, where the per-property annotations are `@MapField` and `@MapIgnore`.

```kotlin
@MapFrom(UserDto::class)
@FieldMapping(source = "name", target = "fullName") // error: no @MapConfig on User
data class User(val fullName: String)
```

The error reads:

```text
[KRAFT-E071] @FieldMapping on 'User' requires @MapConfig on the same object. Use @MapField on the property for @MapFrom/@MapTo classes.
```

For `@MapIgnoreField` the hint is `Use @MapIgnore on the property for @MapFrom/@MapTo classes.`

**Fix:**

- On a `@MapFrom` / `@MapTo` class, remove the annotation and put `@MapField(counterPartName = ...)` (rename) or `@MapIgnore` (ignore) on the property.
- Or move the rule to a `@MapConfig` object for the same source and target.

### KRAFT-E072 — Target property has no mapping source {#kraft-e072}

**Severity:** error

**Cause:** The build sets [`unmappedTargets = STRICT`](target-policies.md#unmappedtargets), and a target property that has a default value, or is nullable, has no mapping source: no same-named source property, no `@MapField` / `@FieldMapping` rename, no `@MapIgnore` / `@MapIgnoreField` entry, no `@MapUsing` and no `@MapConstant`. Under the default policy, `IGNORE`, Kraft would use the default or pass `null` (with [`KRAFT-W009`](#kraft-w009)) instead.

```kotlin
// build.gradle.kts: kraft { unmappedTargets = STRICT }
data class PersonSource(val name: String)
data class PersonDto(val name: String, val score: Int = 0) // error: 'score' has no source

@MapConfig(source = PersonSource::class, target = PersonDto::class)
object PersonMapper
```

The error reads:

```text
[KRAFT-E072] Property 'score' in target type 'PersonDto' has no mapping source, and unmappedTargets = STRICT requires one.
```

**Fix:**

- Map it: `@FieldMapping(source = "...", target = "score")` on the `@MapConfig` object, or `@MapField` on the property.
- Or set it with `@MapUsing(target = "score")`, or `@MapConstant val score = ...` (see [Constant Values](constant-values.md)).
- Or keep the default on purpose: `@MapIgnoreField("score")` on the `@MapConfig` object, or `@MapIgnore` on the property of a `@MapFrom` / `@MapTo` class.
- For a nullable property **without** a default, an ignore alone is [`KRAFT-E013`](#kraft-e013): give it a default (`= null`) and then ignore it, or use `@MapConstant val nickname: String? = null`.
- Or relax the policy to `WARN`, which reports the same properties as [`KRAFT-W012`](#kraft-w012) without failing.

### KRAFT-E073 — Nullable collection would become empty {#kraft-e073}

**Severity:** error

**Cause:** The build sets [`nullCollections = ERROR`](target-policies.md#nullcollections), and a nullable source collection, array or map is mapped into a non-null one, at the top level or at any nesting level. Under the default policy, `EMPTY`, Kraft would generate an empty fallback (`?: emptyList()`, see [Collection Mapping](collection-mapping.md#why-null-becomes-empty-here-but-is-an-error-elsewhere)), which makes `null` and empty indistinguishable.

```kotlin
// build.gradle.kts: kraft { nullCollections = ERROR }
data class Order(val items: List<Item>?)
data class OrderDto(val items: List<ItemDto>) // error: null would become emptyList()

@MapConfig(source = Order::class, target = OrderDto::class)
object OrderMapper
```

The error reads:

```text
[KRAFT-E073] Property 'items' in target type 'OrderDto' would turn a null List<Item>? into an empty List<ItemDto>, and nullCollections = ERROR forbids that.
```

When the fallback is at an inner level (`List<List<Item>?>` into `List<List<ItemDto>>`), the message names that container: `would turn a null List<Item>? inside List<List<Item>?> into an empty List<ItemDto>`, and the fix is to make that inner container nullable in the target.

Nullable *elements* (`List<Item?>` into `List<ItemDto>`) are not affected: they are dropped with `mapNotNull`, which is not an empty fallback. A same-kind container that differs only in nullability (`List<String>?` into `List<String>`) is not reported here either: Kraft generates no fallback for it, so it is [KRAFT-E005](#kraft-e005).

**Fix:**

- Make the target nullable (`List<ItemDto>?`) so `null` survives.
- Or decide what `null` becomes for this one property with a whole-source `@MapUsing(target = "items")`.
- Or allow the fallback again with `nullCollections = EMPTY`.

### KRAFT-E074 — Invalid target policy option {#kraft-e074}

**Severity:** error

**Cause:** The KSP option `kraft.unmappedTargets` or `kraft.nullCollections` has a value that is not one of its policies. Values are matched ignoring case; an empty value means the default. Kraft generates nothing in that round, so no mapper is built against a policy you did not ask for.

```kotlin
// build.gradle.kts
ksp {
    arg("kraft.unmappedTargets", "loud") // error: not IGNORE, WARN or STRICT
}
```

The error reads:

```text
[KRAFT-E074] KSP option 'kraft.unmappedTargets' has the value 'loud', which is not one of IGNORE, WARN, STRICT.
```

**Fix:**

- Use one of the listed values. With the Kraft Gradle plugin, prefer the typed DSL (`kraft { unmappedTargets = WARN }`), which cannot hold an invalid value.
- Or remove the option to get the default (`IGNORE`, `EMPTY`).

### KRAFT-E075 — Sealed subtype has no counterpart {#kraft-e075}

**Severity:** error

**Cause:** A mapping between two sealed types leaves a source subtype without a target subtype, or a `@FieldMapping` names a subtype that does not exist. Subtypes are paired by simple name, and `@FieldMapping(source, target)` overrides the pairing. Every direct subtype of the source must be paired; a target subtype that no source subtype maps to is allowed in the forward direction. A reverse mapping built with `@MapReverse` fails the same way for a target subtype that has no forward pair.

```kotlin
sealed interface Shape
data class Circle(val r: Int) : Shape
data class Square(val side: Int) : Shape

sealed interface ShapeDto
data class CircleDto(val r: Int) : ShapeDto

@MapConfig(source = Shape::class, target = ShapeDto::class) // error: Square has no counterpart
object ShapeMapping
```

```text
[KRAFT-E075] @MapConfig on 'ShapeMapping': source subtype 'Square' of 'Shape' has no counterpart in 'ShapeDto'.
```

**Fix:**

- Add a subtype with the same simple name to the target sealed type.
- Or pair it explicitly: `@FieldMapping(source = "Square", target = "<target subtype>")`.
- Fix the spelling of a subtype named in `@FieldMapping`.

### KRAFT-E076 — Sealed mapping cannot be reversed {#kraft-e076}

**Severity:** error

**Cause:** `@MapReverse` is on a sealed mapping in which two source subtypes map to the same target subtype. The reverse would have to choose one of them, so Kraft refuses it, as it does for enums. The forward mapping compiles without `@MapReverse`.

**Fix:**

- Remove `@MapReverse` and write the reverse by hand.
- Or give each source subtype its own target subtype.

### KRAFT-E077 — Unsupported sealed mapping {#kraft-e077}

**Severity:** error

**Cause:** A mapping involves a sealed type in a shape Kraft does not map yet: a sealed target with a source that is not sealed, a sealed type with type parameters, or a subtype pair that is not class to class, object to object, enum to enum or sealed to sealed. A sealed source mapped to a concrete target class is not affected and keeps mapping the sealed base's properties.

```kotlin
sealed interface ShapeDto
data class ShapeFlat(val kind: String, val size: Int)

@MapConfig(source = ShapeFlat::class, target = ShapeDto::class) // error: source is not sealed
object ShapeMapping
```

**Fix:**

- Map between two sealed hierarchies, or map the sealed source to a concrete class.
- For an enum subtype pair of distinct enums from a dependency module, declare `@MapEnum` for the pair.
- Otherwise write the conversion with a `@MapUsing` converter.

## Warnings

### KRAFT-W001 — Redundant @MapUsing {#kraft-w001}

**Severity:** warning

**Cause:** A property-source `@MapUsing` (one with a `source`) claims a target property that Kraft would map on its own: a direct copy, a nested or element-wise collection mapping, a value-class wrap or unwrap, or a registered `@KraftConverter`. Kraft still calls your converter and still generates the mapper. The warning shows the assignment Kraft would have generated instead, so you can check that it is equivalent. Kraft cannot read function bodies, so it compares outcomes, not code. Whole-source `@MapUsing` (no `source`) is never reported. Neither is a `@MapUsing` that replaces a global `@KraftConverter` for the same property types: Kraft treats that as a deliberate per-mapper override. A global converter applied element-wise to a collection, or through `?.` to a nullable value, is still reported.

```kotlin
data class RowDto(val id: Int)
data class Row(val id: Int)

data class ReportDto(val rows: List<RowDto>?)
data class Report(val rows: List<Row>)

@MapConfig(source = RowDto::class, target = Row::class)
object RowMapper

@MapConfig(source = ReportDto::class, target = Report::class)
object ReportMapper {
    @MapUsing(source = "rows", target = "rows") // warning: Kraft already maps List<RowDto>? to List<Row>
    fun List<RowDto>?.toRows(): List<Row> = this?.map { it.toRow() } ?: emptyList()
}
```

The warning reads:

```text
[KRAFT-W001] @MapUsing 'toRows' on target property 'rows' duplicates a mapping Kraft already generates.

Kraft would generate:
    rows = this.rows?.map { it.toRow() } ?: emptyList()

Remove 'toRows', or add @Suppress("KRAFT-W001") to it if its body intentionally differs (filtering, sorting, defaults).
```

**Fix:**

- Delete the converter. Kraft generates the assignment shown in the warning.
- If the converter deliberately does something different (it filters, sorts, or supplies a different default), keep it and suppress the warning on the function:

```kotlin
@Suppress("KRAFT-W001")
@MapUsing(source = "rows", target = "rows")
fun List<RowDto>?.toRows(): List<Row> = this.orEmpty().filter { it.id > 0 }.map { it.toRow() }
```

Suppressing the warning does not change the generated code.

### KRAFT-W002 — Nullable-twin @KraftConverter {#kraft-w002}

**Severity:** warning

**Cause:** A same-module `@KraftConverter` maps `S? → T?` while a `S → T` converter is also registered, in the same module or upstream. Kraft already reuses the `S → T` converter for nullable `S? → T?` properties through a safe call (`this.<property>?.<fn>()`), so the nullable converter only lifts it through null. Both converters stay registered and the generated code is unchanged. A nullable converter in an upstream module is never reported.

```kotlin
@KraftConverter
fun ReasonDto.toReason(): Reason = Reason(code)

@KraftConverter // warning: only lifts toReason through null
fun ReasonDto?.toReasonNullable(): Reason? = this?.toReason()
```

The warning reads:

```text
[KRAFT-W002] @KraftConverter 'toReasonNullable' (ReasonDto? → Reason?) only lifts 'toReason' (ReasonDto → Reason) through null.

Kraft already generates 'this.<property>?.toReason()' for nullable ReasonDto? → Reason? properties. Remove 'toReasonNullable', or add @Suppress("KRAFT-W002") if it does more than a safe call.
```

When the non-null converter comes from an upstream module, the message names the generated delegate function instead of your original function.

**Fix:**

- Delete the nullable converter. Kraft generates the safe call for you.
- If it does more than a safe call (for example it supplies a different value for `null`), keep it and suppress the warning on the function:

```kotlin
@Suppress("KRAFT-W002")
@KraftConverter
fun ReasonDto?.toReasonNullable(): Reason? = this?.toReason() ?: Reason.UNKNOWN
```

### KRAFT-W003 — @MapIgnoreField(BOTH) property not found {#kraft-w003}

**Severity:** warning

**Cause:** A `BOTH`-direction `@MapIgnoreField` names a property that is missing from the target of one direction. The ignore is skipped for that direction.

```kotlin
@MapConfig(
    source = User::class,
    target = UserDto::class,
    ignoredMappings = [MapIgnoreField("legacyId")], // warning: UserDto has no 'legacyId'
)
object UserMapper
```

**Fix:**

- Remove the `@MapIgnoreField`, or limit it to the direction where the property exists with `direction = IgnoreSide.SOURCE` or `TARGET`.

### KRAFT-W004 — @MapNested overrides @MapField {#kraft-w004}

**Severity:** warning

**Cause:** `@MapNested` and `@MapField` are both on one property. `@MapNested` takes precedence and `@MapField` is ignored.

```kotlin
@MapFrom(User::class)
data class UserDto(
    @MapField("home")
    @MapNested // warning: @MapNested takes precedence
    val address: AddressDto,
)
```

**Fix:**

- Remove `@MapField`, and use `@MapNested(sourceName = "home")` for the rename.

### KRAFT-W005 — Redundant @MapNested sourceName {#kraft-w005}

**Severity:** warning

**Cause:** `@MapNested(sourceName = ...)` repeats the property's own name, so the argument has no effect.

```kotlin
@MapFrom(User::class)
data class UserDto(
    @MapNested(sourceName = "address") // warning: same as the property name
    val address: AddressDto,
)
```

**Fix:**

- Remove the `sourceName` argument.

### KRAFT-W006 — Multiple mapper generator providers {#kraft-w006}

**Severity:** warning

**Cause:** More than one `MapperGeneratorProvider` service is on the processor classpath. Kraft uses the first one it finds.

```kotlin
// Two artifacts on the KSP classpath each ship a META-INF/services entry
// for MapperGeneratorProvider. // warning
```

**Fix:**

- Remove the extra generator artifact from the `ksp` configuration so a single provider remains.

### KRAFT-W007 — Multiple enum generator providers {#kraft-w007}

**Severity:** warning

**Cause:** More than one `EnumMapperGeneratorProvider` service is on the processor classpath. Kraft uses the first one it finds.

```kotlin
// Two artifacts on the KSP classpath each ship a META-INF/services entry
// for EnumMapperGeneratorProvider. // warning
```

**Fix:**

- Remove the extra generator artifact from the `ksp` configuration so a single provider remains.

### KRAFT-W008 — Mapper generation skipped {#kraft-w008}

**Severity:** warning

**Cause:** Kraft skipped generating a mapper because neither the source nor the target class has an originating file, which KSP needs for incremental processing.

```kotlin
// Both types come from outside the module's source files (for example synthetic or
// generated classes with no containing file). // warning
```

**Fix:**

- Declare the source or target type in a source file of the module.
- Or write the mapping by hand.

### KRAFT-W009 — Nullable property set to null {#kraft-w009}

**Severity:** warning

**Cause:** A nullable target property has no mapping source (no same-named source property, no `@MapField` or `FieldMapping` rename, no `@MapIgnore` / `@MapIgnoreField` entry and no `@MapUsing`) and no default value. Kraft still generates the mapper and passes `null` for it, which may hide a forgotten mapping. A property with a default value is left out of the constructor call instead, with no warning.

```kotlin
data class PersonSource(val name: String)
data class PersonDto(val name: String, val nickname: String?) // warning: 'nickname' has no source

@MapConfig(source = PersonSource::class, target = PersonDto::class)
object PersonMapper
// generates PersonDto(name = this.name, nickname = null)
```

**Fix:**

- Give the property a default (`val nickname: String? = null`) to make null the intended value.
- Or map it explicitly with `@MapUsing(target = "nickname")`.
- Or set it from the mapper object: `@MapConstant val nickname = ...` (see [Constant Values](constant-values.md)).
- Or add `@Suppress("KRAFT-W009")` to the property or to the mapping declaration (the `@MapConfig` object, or the `@MapFrom` / `@MapTo` class). Suppression does not change the generated code.

This warning is what the default [`unmappedTargets = IGNORE`](target-policies.md#unmappedtargets) policy reports. Under `WARN` it is replaced by [`KRAFT-W012`](#kraft-w012), and under `STRICT` by the error [`KRAFT-E072`](#kraft-e072).

### KRAFT-W010 — @MapIgnoreField SOURCE without @MapReverse {#kraft-w010}

**Severity:** warning

**Cause:** A `@MapIgnoreField(direction = IgnoreSide.SOURCE)` sits in a `@MapConfig` that is not annotated with `@MapReverse`. `SOURCE` applies only to the reverse mapper, which is not generated, so the rule does nothing. Often the intent was `TARGET`, to skip the property in the forward mapper. This is a warning rather than an error like [KRAFT-E031](#kraft-e031), so configs that already carry such a rule keep compiling; it may become an error in a later release.

```kotlin
@MapConfig(source = UserDto::class, target = User::class) // no @MapReverse
@MapIgnoreField("secret", direction = IgnoreSide.SOURCE)   // warning: no effect
object UserMapper
```

**Fix:**

- To skip the property in the forward mapper, use `direction = IgnoreSide.TARGET`, or leave the default, `BOTH`.
- Or add `@MapReverse` to the config object, if a reverse mapper is wanted.
- Or delete the rule. To keep it without the warning, add `@Suppress("KRAFT-W010")` to the config object.

### KRAFT-W011 — Conflicting @FieldMapping rules {#kraft-w011}

**Severity:** warning

**Cause:** Either of two conflicts between rules on one `@MapConfig` object. The second is described after the example below.

First conflict: two or more `@FieldMapping` rules on one `@MapConfig` object, all in the array or all flat, claim the same target. Kraft uses the last one it reads (array first, then flat) and drops the rest. With `@MapReverse`, renames from one `source` claim that source as the reverse mapper's target, which is the same conflict seen from the reverse side. The identical rule written twice is reported as a duplicate. The same target in *both* forms is the error [KRAFT-E066](#kraft-e066) instead. `@MapIgnoreField` rules never trigger this: they combine.

```kotlin
@MapConfig(source = UserDto::class, target = User::class)
@FieldMapping(source = "first", target = "name")
@FieldMapping(source = "second", target = "name")  // warning: only this one is used
object UserMapper
// generates User(name = this.second)
```

Second conflict: a `@MapUsing` claims the target of a `@FieldMapping` rename. The converter wins in the direction it applies to, so the rename is never used there. With `@MapReverse`, a reverse `@MapUsing` on the rename's `source` overrides the rename in the reverse mapper in the same way.

```kotlin
@MapConfig(source = UserDto::class, target = User::class)
@FieldMapping(source = "first", target = "name")  // warning: never used, the converter wins
object UserMapper {
    @MapUsing(target = "name")
    fun UserDto.shout(): String = first.uppercase()
}
```

**Fix:**

- Delete the renames you do not want for the target.
- For a rename that a `@MapUsing` overrides, delete the `@MapUsing` if the rename is what you want. If the converter is what you want, delete the rename only when the other direction of a `@MapReverse` mapper does not need it. If it does, keep the rename and add `@Suppress("KRAFT-W011")`.
- For the identical rule written more than once, keep the last copy and delete the earlier ones. Kraft uses the last copy, so deleting it instead can change which rule wins.
- On a `@MapReverse` mapper where one source feeds several targets, keep the forward renames and choose the reverse value with `@MapUsing(target = "<source>", direction = ConverterDirection.REVERSE)`. This removes the warning about several rules claiming the same target, because a target that a `@MapUsing` claims is not reported as duplicated. Each forward rename whose source that converter claims still gets the override warning above; the forward mapper needs those renames, so add `@Suppress("KRAFT-W011")` to keep them without the warning.
- Or add `@Suppress("KRAFT-W011")` to the config object to keep the current behaviour without the warning. A later release may make this an error.

### KRAFT-W012 — Target property has no mapping source {#kraft-w012}

**Severity:** warning

**Cause:** The build sets [`unmappedTargets = WARN`](target-policies.md#unmappedtargets), and a target property that has a default value, or is nullable, has no mapping source. Kraft generates the same code as under the default policy (the default is used, or `null` is passed) and warns once for the property. For a nullable property without a default, this warning replaces [`KRAFT-W009`](#kraft-w009): you never get both.

```kotlin
// build.gradle.kts: kraft { unmappedTargets = WARN }
data class PersonSource(val name: String)
data class PersonDto(val name: String, val score: Int = 0, val nickname: String?)

@MapConfig(source = PersonSource::class, target = PersonDto::class)
object PersonMapper
// warning for 'score': ... so Kraft uses its default value.
// warning for 'nickname': ... so Kraft passes null.
```

**Fix:**

- Map it, or set it with `@MapUsing` / `@MapConstant`, as for [`KRAFT-E072`](#kraft-e072).
- Or keep the default on purpose with `@MapIgnoreField("score")` (`@MapIgnore` in a `@MapFrom` / `@MapTo` class).
- Or add `@Suppress("KRAFT-W012")` to the property, its constructor parameter, or the mapping declaration (the `@MapConfig` object, or the `@MapFrom` / `@MapTo` class). Like `KRAFT-W009`, it is read from the mapping declaration too, so one annotation covers the whole mapper.
- For a nullable property without a default, an existing `@Suppress("KRAFT-W009")` also silences this warning, so switching a project to `WARN` does not undo suppressions you already reviewed. It does not cover defaulted properties.
