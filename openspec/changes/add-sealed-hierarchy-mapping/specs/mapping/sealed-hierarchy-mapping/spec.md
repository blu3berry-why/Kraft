# Spec Delta

## Purpose

Defines how Kraft maps one sealed class or interface hierarchy to another: the generated `when`, how subtypes are paired, the errors for pairs it cannot map, reverse mapping and use of a sealed type as a property type.

Unless a scenario says otherwise, scenarios are in package `app` and use `sealed interface Shape`, `data class Circle(val r: Int) : Shape`, `data object Dot : Shape`, `sealed interface ShapeDto`, `data class CircleDto(val r: Int) : ShapeDto`, `data object DotDto : ShapeDto`, and `@MapConfig(source = Shape::class, target = ShapeDto::class) object ShapeMapper`. "Sealed mapping" means the pair described by the config. Names of generated subtype mappers follow the function name format in effect (`toCircleDto()` by default). Behaviour that depends on an open question in design.md assumes the recommended option.

## ADDED Requirements

### Requirement: A sealed pair maps through an exhaustive when
When the source and target of a `@MapConfig`, or the `@MapFrom` / `@MapTo` pair, are both sealed classes or sealed interfaces, Kraft SHALL generate one extension function on the source type, named by the usual rule, whose body is `when (this)` with one branch per direct subtype of the source, in declaration order and with no `else`. Each branch SHALL call the mapper for that subtype pair.

#### Scenario: Class and object subtypes
- **WHEN** `Shape` has subtypes `Circle` and `Dot` and `ShapeDto` has `CircleDto` and `DotDto`, with `fieldMappings = [FieldMapping(source = "Circle", target = "CircleDto"), FieldMapping(source = "Dot", target = "DotDto")]` on `ShapeMapper`
- **THEN** the generated code is `fun Shape.toShapeDto(): ShapeDto = when (this) { is Circle -> this.toCircleDto(); Dot -> DotDto }`, with `Circle -> CircleDto` mapped property by property as any class pair and no `else` branch

#### Scenario: Declared subtype mapper wins
- **WHEN** the setup above also declares `@MapConfig(source = Circle::class, target = CircleDto::class) object CircleMapper` with a `@FieldMapping(source = "r", target = "radius")` rename
- **THEN** the `Circle` branch calls the function generated from `CircleMapper`, and no second mapper for the pair is derived

### Requirement: Subtypes are paired by simple name or by fieldMappings
Kraft SHALL pair each direct source subtype with the direct target subtype of the same simple name, unless `fieldMappings` names it: a `@FieldMapping(source = "<source subtype simple name>", target = "<target subtype simple name>")` entry pairs those two and overrides name matching for that source subtype.

#### Scenario: Same simple name
- **WHEN** `sealed interface Shape { data class Circle(val r: Int) : Shape }` and `sealed interface ShapeDto { data class Circle(val r: Int) : ShapeDto }` and `@MapConfig(source = Shape::class, target = ShapeDto::class) object ShapeMapper`
- **THEN** the mapper contains `is Shape.Circle -> this.toCircle()` for a derived subtype mapper `Shape.Circle -> ShapeDto.Circle` (named by the target's simple name), and the generated file compiles without name or import clashes

#### Scenario: Renamed subtype
- **WHEN** `Shape` has `Circle` and `ShapeDto` has `Round`, and `ShapeMapper` has `fieldMappings = [FieldMapping(source = "Circle", target = "Round")]`
- **THEN** the `Circle` branch maps to `Round`

#### Scenario: fieldMappings names a subtype that does not exist
- **WHEN** `fieldMappings = [FieldMapping(source = "Square", target = "Round")]` and `Shape` has no `Square`
- **THEN** compilation fails with `[KRAFT-E075] Sealed mapping Shape -> ShapeDto names source subtype 'Square', but Shape has no direct subtype with that name.`

### Requirement: Every source subtype must be paired
Kraft SHALL fail compilation with `KRAFT-E075` when a direct source subtype has neither a same-named target subtype nor a `fieldMappings` entry. A target subtype that no source subtype maps to SHALL NOT be an error or a warning in the forward direction.

#### Scenario: Unmatched source subtype
- **WHEN** `Shape` has `Circle`, `Dot` and `Square`, `ShapeDto` has `CircleDto` and `DotDto`, and the pairing for `Circle` and `Dot` is declared
- **THEN** compilation fails with `[KRAFT-E075] Sealed mapping Shape -> ShapeDto has no target subtype for source subtype 'Square'.`
- **AND** the error contains `Add a subtype named Square to ShapeDto, or pair it with @FieldMapping(source = "Square", target = "<target subtype>") in @MapConfig.fieldMappings.`

#### Scenario: Extra target subtype is allowed
- **WHEN** `ShapeDto` also has `SquareDto` that no source subtype maps to
- **THEN** the mapper is generated without `SquareDto` and no warning is emitted

### Requirement: Nested sealed subtypes recurse
When a source subtype and its paired target subtype are both sealed, Kraft SHALL map the pair with its own sealed mapping, so the outer `when` branch calls the inner `when` function. The inner pairing follows the same rules and errors.

#### Scenario: Two levels
- **WHEN** `sealed interface Shape { sealed interface Round : Shape { data class Circle(val r: Int) : Round; data class Oval(val a: Int, val b: Int) : Round } }` and `sealed interface ShapeDto { sealed interface Round : ShapeDto { data class Circle(val r: Int) : Round; data class Oval(val a: Int, val b: Int) : Round } }` with `@MapConfig(source = Shape::class, target = ShapeDto::class) object ShapeMapper`
- **THEN** `Shape.toShapeDto()` has one branch `is Shape.Round -> this.toRound()` and the generated `Shape.Round.toRound()` has `is Shape.Round.Circle` and `is Shape.Round.Oval` branches

#### Scenario: Inner pairing error is reported once
- **WHEN** the inner `Round` sealed types above differ so that `Shape.Round.Oval` has no target counterpart
- **THEN** compilation fails with one `[KRAFT-E075] Sealed mapping Shape.Round -> ShapeDto.Round has no target subtype for source subtype 'Oval'.` and no second error for the outer mapping

### Requirement: Enum and object subtypes
A direct subtype that is an object SHALL map to the target's object subtype as the bare object reference. A direct subtype that is an enum class SHALL map through the enum mapper for the pair (declared by `@MapEnum`, covered by an existing `@KraftConverter`, or auto-derived; a global `@KraftConverter` is considered only when the sealed config has `useGlobalConverters = true`); `KRAFT-E077` is reported only when none of these exists and derivation fails.

#### Scenario: Enum subtype
- **WHEN** `sealed interface Mode`, `enum class Fixed : Mode { ON, OFF }`, `sealed interface ModeDto`, `enum class FixedDto : ModeDto { ON, OFF }` and `@MapConfig(source = Mode::class, target = ModeDto::class) @FieldMapping(source = "Fixed", target = "FixedDto") object ModeMapper`
- **THEN** the mapper has the branch `is Fixed -> this.toFixedDto()`, with `toFixedDto()` the auto-derived enum mapper

### Requirement: Unsupported shapes fail
Kraft SHALL fail compilation with `KRAFT-E077` when the target is sealed and the source is not, when either sealed type has type parameters, or when a paired subtype pair is none of class-to-class, object-to-object, enum-to-enum or sealed-to-sealed.

#### Scenario: Only the target is sealed
- **WHEN** `data class FlatShape(val kind: String)`, `sealed interface ShapeDto`, and the config is `@MapConfig(source = FlatShape::class, target = ShapeDto::class)`
- **THEN** compilation fails with `[KRAFT-E077] Cannot map FlatShape to sealed type ShapeDto: both sides of a sealed mapping must be sealed classes or sealed interfaces.`

#### Scenario: Sealed source to a concrete target keeps working
- **WHEN** `sealed class Shape(val id: Int)` and `data class ShapeDto(val id: Int)` with `@MapConfig(source = Shape::class, target = ShapeDto::class)`
- **THEN** the existing class mapping is generated (`id = this.id`) and no sealed diagnostic is reported

#### Scenario: Generic sealed type
- **WHEN** `sealed interface Result<T>` and `sealed interface ResultDto<T>` are mapped with `@MapConfig`
- **THEN** compilation fails with `[KRAFT-E077] Cannot map sealed type Result to ResultDto: sealed types with type parameters are not supported.`

#### Scenario: Object paired with class
- **WHEN** `Dot` is a `data object` and its paired target subtype `DotDto` is a `data class DotDto(val x: Int)`
- **THEN** compilation fails with `[KRAFT-E077] Cannot map sealed subtype Dot to DotDto: an object subtype must be paired with an object subtype.`

### Requirement: Reverse mapping inverts the pairing
`@MapReverse` on a sealed `@MapConfig` SHALL generate the inverse sealed mapping, with `fieldMappings` inverted and subtype mappers auto-reversed as for class pairs. Every target subtype is then a source of the reverse mapping, so `KRAFT-E075` applies to target subtypes with no counterpart. When two source subtypes map to the same target subtype, the forward mapping SHALL still generate and `@MapReverse` SHALL fail with `KRAFT-E076`.

#### Scenario: Round trip
- **WHEN** `Shape` and `ShapeDto` as in "Renamed subtype", with `@MapReverse`
- **THEN** both `Shape.toShapeDto()` and `ShapeDto.toShape()` are generated, and `ShapeDto.Round -> Shape.Circle` is the inverse branch

#### Scenario: Extra target subtype breaks the reverse
- **WHEN** the forward mapping from "Extra target subtype is allowed" also has `@MapReverse`
- **THEN** compilation fails with `[KRAFT-E075] Sealed mapping ShapeDto -> Shape has no target subtype for source subtype 'SquareDto'.`

#### Scenario: Two source subtypes, one target subtype
- **WHEN** `fieldMappings` maps both `Circle` and `Oval` to `Round`, and the config has `@MapReverse`
- **THEN** compilation fails with `[KRAFT-E076] Cannot reverse sealed mapping Shape -> ShapeDto: source subtypes Circle, Oval both map to Round, so the reverse cannot pick one.`
- **AND** without `@MapReverse` the same config compiles and both branches call the mapper for `Round`

### Requirement: A sealed pair maps wherever a property of that type appears
A property whose source and target types are a sealed pair for which a sealed mapping exists SHALL map through it, as a single property, as a list, set or array element, and as a map value, with the same nullability rules as any nested mapper.

#### Scenario: Property and list
- **WHEN** `data class Drawing(val main: Shape, val extras: List<Shape>?)`, `data class DrawingDto(val main: ShapeDto, val extras: List<ShapeDto>)`, `@MapConfig(source = Drawing::class, target = DrawingDto::class) object DrawingMapper`, and `ShapeMapper` as in "Class and object subtypes"
- **THEN** the mapper assigns `main = this.main.toShapeDto()` and `extras = this.extras?.map { it.toShapeDto() } ?: emptyList()`

#### Scenario: No sealed mapping declared
- **WHEN** the same `DrawingMapper` compiles without any mapper for the `Shape -> ShapeDto` pair
- **THEN** compilation fails with the existing type-mismatch error `[KRAFT-E005]` for `main`, as today

### Requirement: Subtype changes regenerate the mapper
The sealed mapper SHALL declare every file that declares a direct subtype of either sealed type as a dependency of the generated file, so adding, removing or editing a subtype in another file regenerates it.

#### Scenario: Subtype added in another file
- **WHEN** `Shape` is declared in `Shape.kt`, its subtype `Square` is added in `Square.kt` in the same package and module, and `ShapeDto` already has a subtype named `Square` (same simple name, so it needs no `fieldMappings` entry); the existing subtypes `Circle` and `Dot` are paired with `CircleDto` and `DotDto` by `@FieldMapping` entries that are part of the `ShapeMapper` declaration, which is identical in the baseline and the incremental build
- **THEN** the next incremental compile regenerates `Shape.toShapeDto()` with a `Square` branch
