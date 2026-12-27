package com.blu3berry.kraft.sealed

import com.google.common.truth.Truth.assertThat
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.blu3berry.kraft.TestKspRunner
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCompilerApi::class)
class SealedPairingTest {

    private fun models(config: String, extraSource: String = "", extraTarget: String = ""): SourceFile =
        SourceFile.kotlin(
            "Models.kt",
            """
            package models

            import com.blu3berry.kraft.config.FieldMapping
            import com.blu3berry.kraft.config.MapConfig

            sealed interface Shape
            data class Circle(val r: Int) : Shape
            data class Square(val side: Int) : Shape
            $extraSource

            sealed interface ShapeDto
            data class CircleDto(val r: Int) : ShapeDto
            data class SquareDto(val side: Int) : ShapeDto
            $extraTarget

            $config
            """
        )

    @Test
    fun `subtypes with the same simple name pair without any rule`() {
        val a = SourceFile.kotlin(
            "A.kt",
            """
            package a
            sealed interface Shape
            data class Circle(val r: Int) : Shape
            object Origin : Shape
            """
        )
        val b = SourceFile.kotlin(
            "B.kt",
            """
            package b
            import com.blu3berry.kraft.config.MapConfig

            sealed interface Shape
            data class Circle(val r: Int) : Shape
            object Origin : Shape
            data class Extra(val x: Int) : Shape

            @MapConfig(source = a.Shape::class, target = Shape::class)
            object ShapeMapping
            """
        )
        val result = TestKspRunner.compile(a, b)

        assertThat(result.messages).doesNotContain("KRAFT-E075")
        assertThat(result.messages).doesNotContain("KRAFT-E077")
    }

    @Test
    fun `renamed subtypes pair through fieldMappings`() {
        val result = TestKspRunner.compile(
            models(
                config = """
                @MapConfig(
                    source = Shape::class,
                    target = ShapeDto::class,
                    fieldMappings = [
                        FieldMapping(source = "Circle", target = "CircleDto"),
                        FieldMapping(source = "Square", target = "SquareDto")
                    ]
                )
                object ShapeMapping
                """,
            )
        )

        assertThat(result.messages).doesNotContain("KRAFT-E075")
        assertThat(result.messages).doesNotContain("KRAFT-E077")
    }

    @Test
    fun `a rename pairs one subtype and leaves the others to name matching`() {
        val result = TestKspRunner.compile(
            models(
                config = """
                @MapConfig(
                    source = Shape::class,
                    target = ShapeDto::class,
                    fieldMappings = [FieldMapping(source = "Circle", target = "SquareDto")]
                )
                object ShapeMapping
                """,
            )
        )

        // Circle -> SquareDto is explicit; Square has no same-named target subtype.
        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("source subtype 'Square' of 'Shape' has no counterpart in 'ShapeDto'")
        assertThat(result.messages).doesNotContain("source subtype 'Circle'")
    }

    @Test
    fun `unknown source subtype in fieldMappings is reported`() {
        val result = TestKspRunner.compile(
            models(
                config = """
                @MapConfig(
                    source = Shape::class,
                    target = ShapeDto::class,
                    fieldMappings = [FieldMapping(source = "Triangle", target = "CircleDto")]
                )
                object ShapeMapping
                """,
            )
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains("[KRAFT-E075]")
        assertThat(result.messages).contains(
            "a @FieldMapping names source subtype 'Triangle', which is not a direct subtype of 'Shape'"
        )
        assertThat(result.messages).contains("Direct source subtypes: Circle, Square")
    }

    @Test
    fun `unknown target subtype in fieldMappings is reported`() {
        val result = TestKspRunner.compile(
            models(
                config = """
                @MapConfig(
                    source = Shape::class,
                    target = ShapeDto::class,
                    fieldMappings = [FieldMapping(source = "Circle", target = "RoundDto")]
                )
                object ShapeMapping
                """,
            )
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains(
            "a @FieldMapping names target subtype 'RoundDto', which is not a direct subtype of 'ShapeDto'"
        )
    }

    @Test
    fun `an unmatched source subtype is reported with the target subtypes and a fix line`() {
        val result = TestKspRunner.compile(
            models(
                extraSource = "data class Triangle(val base: Int) : Shape",
                config = """
                @MapConfig(source = Shape::class, target = ShapeDto::class)
                object ShapeMapping
                """,
            )
        )

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains(
            "[KRAFT-E075] @MapConfig on 'ShapeMapping': source subtype 'Triangle' of 'Shape' " +
                "has no counterpart in 'ShapeDto'."
        )
        // Pairing is by simple name: CircleDto is not 'Circle', so Circle and Square are unmatched too.
        assertThat(result.messages).contains("Target subtypes: CircleDto, SquareDto")
        assertThat(result.messages).contains(
            "Fix: add a subtype named 'Triangle' to 'ShapeDto', or pair it with " +
                "@FieldMapping(source = \"Triangle\", target = \"<target subtype>\")."
        )
    }

    @Test
    fun `an extra target subtype is silent in the forward direction`() {
        val a = SourceFile.kotlin(
            "A.kt",
            """
            package a
            sealed interface Shape
            data class Circle(val r: Int) : Shape
            """
        )
        val b = SourceFile.kotlin(
            "B.kt",
            """
            package b
            import com.blu3berry.kraft.config.MapConfig

            sealed interface Shape
            data class Circle(val r: Int) : Shape
            data class Hexagon(val side: Int) : Shape

            @MapConfig(source = a.Shape::class, target = Shape::class)
            object ShapeMapping
            """
        )
        val result = TestKspRunner.compile(a, b)

        assertThat(result.messages).doesNotContain("KRAFT-E075")
    }

    @Test
    fun `a sealed interface can host MapFrom and is paired`() {
        val a = SourceFile.kotlin(
            "A.kt",
            """
            package a
            sealed interface Shape
            data class Circle(val r: Int) : Shape
            data class Square(val side: Int) : Shape
            """
        )
        val b = SourceFile.kotlin(
            "B.kt",
            """
            package b
            import com.blu3berry.kraft.mapping.MapFrom

            @MapFrom(a.Shape::class)
            sealed interface Shape
            data class Circle(val r: Int) : Shape
            """
        )
        val result = TestKspRunner.compile(a, b)

        assertThat(result.exitCode).isNotEqualTo(KotlinCompilation.ExitCode.OK)
        assertThat(result.messages).contains(
            "[KRAFT-E075] @MapFrom on 'Shape': source subtype 'Square' of 'Shape' has no counterpart in 'Shape'."
        )
        assertThat(result.messages).doesNotContain("KRAFT-E001")
    }

    @Test
    fun `two source subtypes may name one target subtype without a duplicate-rule warning`() {
        val result = TestKspRunner.compile(
            models(
                config = """
                @MapConfig(
                    source = Shape::class,
                    target = ShapeDto::class,
                    fieldMappings = [
                        FieldMapping(source = "Circle", target = "CircleDto"),
                        FieldMapping(source = "Square", target = "CircleDto")
                    ]
                )
                object ShapeMapping
                """,
            )
        )

        assertThat(result.messages).doesNotContain("KRAFT-W011")
        assertThat(result.messages).doesNotContain("KRAFT-E075")
    }
}
